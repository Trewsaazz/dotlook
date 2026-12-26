package com.trew.dotlook.launcher

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.pm.LauncherApps
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.res.stringResource
import com.trew.dotlook.design.ConfirmDialog
import com.trew.dotlook.design.DotTheme
import com.trew.dotlook.core.R as Core

/** Asks before another app may add a shortcut or widget to our home screen. */
class PinActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val request = getSystemService(LauncherApps::class.java).getPinItemRequest(intent)
        if (request == null || !request.isValid) return finish()
        val label = (request.shortcutInfo?.shortLabel ?: request.getAppWidgetProviderInfo(this)?.loadLabel(packageManager) ?: "").toString()
        setContent {
            DotTheme {
                ConfirmDialog(stringResource(Core.string.add_to_home), label, stringResource(Core.string.add), onDismiss = { finish() }) { add(request, label); finish() }
            }
        }
    }

    private fun add(request: LauncherApps.PinItemRequest, label: String) {
        val shortcut = request.shortcutInfo
        if (shortcut != null) {
            if (request.accept()) homeStore.edit { it.add(Item(it.nextId(), Kind.SHORTCUT, key = apps.key(shortcut), label = label)) }
            return
        }
        val info = request.getAppWidgetProviderInfo(this) ?: return
        val host = AppWidgetHost(applicationContext, HomeStore.HOST)
        val id = host.allocateAppWidgetId()
        // Accepting binds the widget to our id without another permission question.
        if (!request.accept(Bundle().apply { putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, id) })) return host.deleteAppWidgetId(id)
        homeStore.edit { it.add(Item(it.nextId(), Kind.WIDGET, w = info.targetCellWidth.coerceAtLeast(2), h = info.targetCellHeight.coerceAtLeast(1), widget = id, label = label)) }
    }
}
