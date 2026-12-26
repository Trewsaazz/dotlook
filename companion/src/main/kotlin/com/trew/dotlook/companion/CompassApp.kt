package com.trew.dotlook.companion

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trew.dotlook.core.DeviceInfo
import com.trew.dotlook.design.*
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import com.trew.dotlook.core.R as Core

private data class Heading(val degrees: Float, val accurate: Boolean)

/** Moves [old] a part of the way to [new] around the circle, so 359° to 1° does not turn the long way. */
internal fun smooth(old: Float, new: Float, share: Float = 0.2f): Float { val d = (new - old + 540) % 360 - 180; return (old + d * share + 360) % 360 }

@Composable
fun CompassApp(onBack: () -> Unit) = DotScreen(stringResource(Core.string.wi_compass), onBack) {
    item {
        val context = LocalContext.current; val look = Dot.look
        val manager = remember { context.getSystemService(SensorManager::class.java) }
        val sensor = remember { manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) }
        val heading by produceState<Heading?>(null) {
            val listener = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) { val h = DeviceInfo.heading(e.values); value = Heading(value?.let { smooth(it.degrees, h) } ?: h, value?.accurate ?: true) }
                override fun onAccuracyChanged(s: Sensor?, a: Int) { value = value?.copy(accurate = a >= SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM) }
            }
            sensor?.let { manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
            awaitDispose { manager.unregisterListener(listener) }
        }
        if (sensor == null) { DotEmpty("compass", stringResource(Core.string.compass_none)); return@item }
        val h = heading?.degrees ?: 0f
        val names = stringResource(Core.string.compass_points).split(' ')
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
            GlyphIcon("down", size = 28.dp, color = look.accent)
            Box(Modifier.widthIn(max = 420.dp).fillMaxWidth().aspectRatio(1f), Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val r = size.minDimension / 2
                    for (i in 0 until 72) {
                        val a = Math.toRadians(i * 5.0 - h - 90); val big = i % 18 == 0; val mid = i % 6 == 0
                        val far = r * 0.96f
                        for (k in 0 until if (big) 4 else if (mid) 2 else 1) drawCircle(if (i == 0) look.accent else if (mid) look.text else look.line, r * 0.017f, center + Offset(((far - k * r * 0.05f) * cos(a)).toFloat(), ((far - k * r * 0.05f) * sin(a)).toFloat()))
                    }
                }
                listOf(0, 2, 4, 6).forEach { i ->
                    val a = Math.toRadians(i * 45.0 - h - 90)
                    MatrixText(names[i], 22.dp, Modifier.offset((118 * cos(a)).dp, (118 * sin(a)).dp), if (i == 0) look.accent else look.text)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MatrixText("${h.roundToInt() % 360}°", 48.dp); DotText(names[(h / 45).roundToInt() % 8], style = Type.title)
                }
            }
            if (heading?.accurate == false) DotText(stringResource(Core.string.compass_calibrate), color = look.accent)
            DotText(stringResource(Core.string.compass_note), style = Type.small, color = look.dim)
        }
    }
}
