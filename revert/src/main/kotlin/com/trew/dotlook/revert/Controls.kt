package com.trew.dotlook.revert

import android.app.NotificationManager
import android.content.Context
import android.provider.Settings
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

/** The switches and sliders of widgets, panel and volume keys. Every one goes through the journal. */
@Singleton
class Controls @Inject constructor(private val engine: RevertEngine, private val targets: Targets) {
    private suspend fun set(target: Target, value: Any) = engine.apply(Owner.CONTROLS, target, value.toString())

    suspend fun volume(stream: Int, level: Int) = set(targets.volume(stream), level)
    suspend fun ringer(mode: Int) = set(targets.ringer(), mode)
    suspend fun dnd(filter: Int) = set(targets.dnd(), filter)
    suspend fun radio(name: String, on: Boolean) = set(targets.radio(name), if (on) 1 else 0)
    suspend fun radioOn(name: String) = targets.radio(name).read() == "1"
    suspend fun rotation(auto: Boolean) = set(targets.setting(Table.SYSTEM, Settings.System.ACCELEROMETER_ROTATION), if (auto) 1 else 0)

    /** [level] 0..255. A manual level needs automatic brightness off, so both are saved. */
    suspend fun brightness(level: Int) { autoBrightness(false); set(targets.setting(Table.SYSTEM, Settings.System.SCREEN_BRIGHTNESS), level) }
    suspend fun autoBrightness(on: Boolean) = set(targets.setting(Table.SYSTEM, Settings.System.SCREEN_BRIGHTNESS_MODE), if (on) 1 else 0)

    /** Needs Shizuku. Belongs to the dark mode setting, so undoing that also undoes this. */
    suspend fun dark(on: Boolean) = engine.apply(Owner.DARK_MODE, targets.night(), if (on) "yes" else "no")

    suspend fun toggleDnd(context: Context) = dnd(
        if (context.dndOn) NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_PRIORITY)
    suspend fun toggleRotation(context: Context) = rotation(!context.rotationOn)
}

val Context.dndOn get() = getSystemService(NotificationManager::class.java).currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL
val Context.rotationOn get() = Settings.System.getInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1

@EntryPoint
@InstallIn(SingletonComponent::class)
interface RevertEntryPoint { fun controls(): Controls; fun engine(): RevertEngine; fun targets(): Targets }

private val Context.revertPoint get() = EntryPointAccessors.fromApplication(applicationContext, RevertEntryPoint::class.java)
val Context.controls: Controls get() = revertPoint.controls()
val Context.revertEngine: RevertEngine get() = revertPoint.engine()
val Context.revertTargets: Targets get() = revertPoint.targets()
