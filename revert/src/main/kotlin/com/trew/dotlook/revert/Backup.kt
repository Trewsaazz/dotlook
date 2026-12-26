package com.trew.dotlook.revert

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/** Builds the restore script. Pure functions, so they can be tested without a phone. */
object RestoreScript {
    /** PowerShell single quoted text: only the quote itself is special and it is doubled. */
    private fun ps(s: String) = "'" + s.replace("'", "''") + "'"

    fun build(open: List<Change>, targets: TargetResolver, home: String?): String = buildString {
        val (byAdb, byHand) = open.partition { it.adb(targets) != null }
        appendLine("# DotLook restore script. Puts back every value DotLook changed, even if the app does not open.")
        appendLine("# Use: connect the phone with USB debugging on, then run   .\\dotlook-restore.ps1")
        appendLine("# Options: -Adb path to adb.exe   -Uninstall also removes DotLook at the end")
        appendLine("param([string]\$Adb = 'adb', [switch]\$Uninstall)")
        appendLine("if (-not (Get-Command \$Adb -ErrorAction SilentlyContinue)) { \$Adb = \"\$env:LOCALAPPDATA\\Android\\Sdk\\platform-tools\\adb.exe\" }")
        appendLine("\$script:failed = 0")
        appendLine("function Restore-Value([string]\$Name, [string]\$Command, [string]\$Check, [string]\$Expected) {")
        appendLine("    & \$Adb shell \$Command | Out-Null")
        appendLine("    if (\$Check) {")
        appendLine("        \$now = (& \$Adb shell \$Check | Out-String).Trim()")
        appendLine("        if (\$now -ne \$Expected) { Write-Host \"FAILED   \$Name (now: \$now)\" -ForegroundColor Red; \$script:failed++; return }")
        appendLine("    }")
        appendLine("    Write-Host \"RESTORED \$Name\" -ForegroundColor Green")
        appendLine("}")
        appendLine("\$state = (& \$Adb get-state | Out-String).Trim()")
        appendLine("if (\$state -ne 'device') { Write-Host 'No phone found. Turn on USB debugging and accept the prompt on the phone.'; exit 1 }")
        appendLine()
        appendLine("# 1. Remove everything drawn over other apps")
        appendLine("& \$Adb shell 'am broadcast -n com.trew.dotlook/.core.EmergencyReceiver' | Out-Null")
        appendLine("# 2. Original values")
        for (c in byAdb) {
            val check = c.target.split(':', limit = 3).takeIf { it[0] == "setting" }?.let { "settings get ${it[1]} ${it[2]}" }.orEmpty()
            appendLine("Restore-Value ${ps(c.target)} ${ps(c.adb(targets)!!)} ${ps(check)} ${ps(c.original ?: "null")}")
        }
        if (byAdb.isEmpty()) appendLine("Write-Host 'No system values to restore.'")
        appendLine("# 3. Home app and keyboard")
        if (home != null) appendLine("& \$Adb shell ${ps("cmd role add-role-holder android.app.role.HOME ${home.shellQuote()}")} | Out-Null")
        appendLine("& \$Adb shell 'ime disable com.trew.dotlook/.keyboard.DotKeyboard' | Out-Null")
        for (c in byHand) appendLine("Write-Host ${ps("BY HAND  ${c.target}: choose your own again in the phone's settings.")} -ForegroundColor Yellow")
        appendLine("if (\$Uninstall) { & \$Adb uninstall com.trew.dotlook }")
        appendLine("if (\$script:failed) { exit 1 }")
    }

    private fun Change.adb(targets: TargetResolver) = targets.find(target)?.adb(original)

    fun json(open: List<Change>): String = JSONArray(open.map {
        JSONObject().put("owner", it.owner.name).put("target", it.target).put("original", it.original ?: JSONObject.NULL)
            .put("exact", it.exact).put("applied", it.applied ?: JSONObject.NULL).put("time", it.time)
    }).toString(2)
}

/**
 * Keeps dotlook-restore.ps1 and dotlook-journal.json in Documents/DotLook on the phone.
 * Files there survive even if DotLook is uninstalled.
 */
@Singleton
class Backup @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val targets: Targets,
) : JournalListener {

    override suspend fun onJournalChanged(open: List<Change>) = withContext(Dispatchers.IO) {
        // PowerShell 5 needs the byte order mark to read UTF-8 correctly.
        write(SCRIPT, "\uFEFF" + RestoreScript.build(open, targets, originalHome()).replace("\n", "\r\n"))
        write(JOURNAL, RestoreScript.json(open))
    }

    /** The first system home app that is not DotLook. */
    fun originalHome(): String? {
        val intent = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME)
        return context.packageManager.queryIntentActivities(intent, 0).map { it.activityInfo }
            .filter { it.packageName != context.packageName && it.packageName != "com.android.settings" }
            .sortedByDescending { it.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM }
            .firstOrNull()?.packageName
    }

    private fun write(name: String, text: String) {
        val resolver = context.contentResolver
        val files = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = find(name) ?: resolver.insert(files, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream")
            put(MediaStore.MediaColumns.RELATIVE_PATH, FOLDER)
        }) ?: return
        resolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) }
    }

    fun find(name: String): Uri? {
        val files = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        return context.contentResolver.query(
            files, arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ?", arrayOf(name, FOLDER), null,
        )?.use { if (it.moveToFirst()) ContentUris.withAppendedId(files, it.getLong(0)) else null }
    }

    companion object {
        const val SCRIPT = "dotlook-restore.ps1"
        const val JOURNAL = "dotlook-journal.json"
        val FOLDER = "${Environment.DIRECTORY_DOCUMENTS}/DotLook/"
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RevertBindings {
    @Binds abstract fun resolver(targets: Targets): TargetResolver
    @Binds abstract fun listener(backup: Backup): JournalListener
}
