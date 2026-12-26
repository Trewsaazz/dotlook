package com.trew.dotlook.sounds

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trew.dotlook.core.Feature
import com.trew.dotlook.core.Permission
import com.trew.dotlook.core.asState
import com.trew.dotlook.core.rememberSettings
import com.trew.dotlook.design.*
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.launch
import com.trew.dotlook.core.R as Core

@EntryPoint
@InstallIn(SingletonComponent::class)
interface SoundEntryPoint { fun sounds(): SoundInstaller }

val Context.sounds: SoundInstaller get() = EntryPointAccessors.fromApplication(applicationContext, SoundEntryPoint::class.java).sounds()

@Composable
fun SoundScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val installer = remember { context.sounds }
    var refresh by remember { mutableIntStateOf(0) }
    var asking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val current by produceState(emptyMap<SoundKind, String?>(), refresh) { value = SoundKind.entries.associateWith { installer.current(it) } }
    DisposableEffect(Unit) { onDispose { installer.stop() } }
    DotScreen(stringResource(Core.string.cat_sound), onBack) {
        item { FeatureRow(Feature.HAPTICS) }
        item { FeatureRow(Feature.UI_SOUNDS) }
        error?.let { item { DotText(it, color = Dot.look.accent) } }
        SoundKind.entries.forEach { kind ->
            item { SectionTitle(stringResource(kind.title)) }
            DotSound.entries.filter { it.kind == kind }.forEach { sound ->
                item(key = sound.name) {
                    val active = current[kind] != null && current[kind]?.substringBefore('?') == remember(refresh) { installer.uriOf(sound) }
                    DotRow(sound.label, summary = if (active) stringResource(Core.string.in_use) else null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DotIconButton("play", stringResource(Core.string.play_x, sound.label), size = 44.dp) { scope.launch { installer.preview(sound) } }
                            DotIconButton("check", stringResource(Core.string.use_x, sound.label), active = active, size = 44.dp) {
                                if (!Permission.MODIFY_SETTINGS.granted(context)) asking = true
                                else scope.launch { error = runCatching { installer.assign(sound) }.exceptionOrNull()?.message; refresh++ }
                            }
                        }
                    }
                }
            }
        }
        item { SectionTitle(stringResource(Core.string.haptic_patterns)) }
        item { DotText(stringResource(Core.string.haptic_patterns_sum), color = Dot.look.dim) }
        Moment.entries.forEach { m -> item(key = "h$m") { HapticRow(m) } }
    }
    if (asking) PermissionDialog(Permission.MODIFY_SETTINGS) { asking = false }
}

/** Tapping goes to the next pattern and plays it. */
@Composable
private fun HapticRow(moment: Moment) {
    val store = rememberSettings()
    val feedback = rememberFeedback()
    val index by moment.haptic.asState()
    val pattern = HapticPattern.entries[index.coerceIn(0, HapticPattern.entries.size - 1)]
    NavRow(stringResource(moment.title), stringResource(pattern.title), moment.glyph) {
        val next = (index + 1) % HapticPattern.entries.size
        store.put(moment.haptic, next)
        HapticPattern.entries[next].play(feedback.vibrator)
    }
}
