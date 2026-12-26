package com.trew.dotlook.wallpapers

import android.app.WallpaperManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.trew.dotlook.core.SettingsStore
import com.trew.dotlook.core.pref
import com.trew.dotlook.revert.Owner
import com.trew.dotlook.revert.RevertEngine
import com.trew.dotlook.revert.Targets
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

object WallPrefs {
    val SEED = pref("wall_seed", 1)
    /** 0 off, 1 with the light/dark theme, 2 by hour. */
    val SCHEDULE = pref("wall_schedule", 0)
    val DAY_FROM = pref("wall_day_from", 7)
    val NIGHT_FROM = pref("wall_night_from", 20)
    internal val SLOT = pref("wall_slot", "")
    /** See [WallColors]. Used for new pictures and for the live wallpaper. */
    val COLORS = pref("wall_colors", 0); val GRID = pref("wall_grid", 1f)
    val LIVE_PATTERN = pref("wall_live_pattern", 0)
    val LIVE_CLOCK = pref("wall_live_clock", true)
    val LIVE_MOVE = pref("wall_live_move", true)
}

/** Sets wallpapers through the journal, and remembers the owner's own pictures for the way back. */
@Singleton
class WallpaperApplier @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val engine: RevertEngine,
    private val targets: Targets,
    private val store: SettingsStore,
) {
    private val folder = File(context.filesDir, "wallpapers").apply { mkdirs() }

    private fun original(which: Int) = File(folder, "original_$which.png")
    fun hasOriginal(which: Int) = original(which).exists()

    /** Stores the picture the owner says is their current wallpaper. */
    suspend fun saveOriginal(uri: Uri, which: Int) = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)!!.use { input -> original(which).outputStream().use { input.copyTo(it) } }
    }

    /** True when a DotLook wallpaper is already journaled for [which], so the original question is settled. */
    suspend fun isJournaled(which: Int) = engine.open().any { it.target == "wallpaper:$which" }

    /** [which] is FLAG_SYSTEM (home), FLAG_LOCK, or both combined. */
    suspend fun apply(picture: Bitmap, which: Int) {
        for (flag in listOf(WallpaperManager.FLAG_SYSTEM, WallpaperManager.FLAG_LOCK)) if (which and flag != 0) {
            // A new name each time, so the journal value changes too.
            val file = File(folder, "applied_${flag}_${System.currentTimeMillis()}.png")
            withContext(Dispatchers.IO) { file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            applyFile(file, flag)
            folder.listFiles { f -> f.name.startsWith("applied_${flag}_") && f != file }?.forEach { it.delete() }
        }
    }

    private suspend fun applyFile(file: File, flag: Int) {
        val saved = original(flag)
        engine.apply(
            Owner.WALLPAPER, targets.wallpaper(flag), "file:${file.path}",
            original = if (saved.exists()) "file:${saved.path}" else null, originalKnown = true, exact = saved.exists(),
        )
    }

    // ---- day and night pictures ----

    fun slot(name: String) = File(folder, "slot_$name.png")

    suspend fun saveSlot(name: String, picture: Bitmap) = withContext(Dispatchers.IO) {
        slot(name).outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        store.set(WallPrefs.SLOT, "")
    }

    /** Applies the picture that belongs to the current theme or hour, if it is not already on screen. */
    suspend fun checkSchedule() {
        val mode = store.now(WallPrefs.SCHEDULE)
        if (mode == 0) return
        val night = if (mode == 1) {
            context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        } else isNight(LocalTime.now().hour, store.now(WallPrefs.DAY_FROM), store.now(WallPrefs.NIGHT_FROM))
        val name = if (night) "night" else "day"
        if (store.now(WallPrefs.SLOT) == name || !slot(name).exists()) return
        applyFile(slot(name), WallpaperManager.FLAG_SYSTEM)
        applyFile(slot(name), WallpaperManager.FLAG_LOCK)
        store.set(WallPrefs.SLOT, name)
    }

    fun updateSchedule() {
        val work = WorkManager.getInstance(context)
        if (store.now(WallPrefs.SCHEDULE) == 0) work.cancelUniqueWork("wallpaper")
        else work.enqueueUniquePeriodicWork("wallpaper", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<WallpaperWorker>(15, TimeUnit.MINUTES).build())
    }

    companion object {
        /** Works for nights that cross midnight and for reversed settings. */
        internal fun isNight(hour: Int, dayFrom: Int, nightFrom: Int) =
            if (dayFrom <= nightFrom) hour < dayFrom || hour >= nightFrom else hour in nightFrom until dayFrom
    }
}

@HiltWorker
class WallpaperWorker @AssistedInject constructor(
    @Assisted context: Context, @Assisted params: WorkerParameters, private val applier: WallpaperApplier,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        applier.checkSchedule()
        return Result.success()
    }
}
