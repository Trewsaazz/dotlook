package com.trew.dotlook.design

import android.content.Context
import android.graphics.RuntimeShader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect

/** Where glass can be used. Each place has its own switch. */
enum class GlassPlace { APP, PANEL, POPUP, HOME, SAMPLE, PLAIN }

/**
 * Settings of the glass material, ready to draw.
 * [solid]: the glass lies on DotLook's own page, so it can bend that page's pattern for real. Over other apps it cannot:
 * Android never gives an app the pixels behind it, only a blur that the system draws itself.
 */
class Glass(
    val tint: Float, val rim: Float, val bend: Float, val grain: Float, val sheen: Float, val texture: Boolean,
    val color: Color, val solid: Boolean, val blurs: Boolean, val blur: Int, val light: State<Offset>,
) {
    /** How much of the page colour a full screen layer keeps, so text stays readable when nothing is blurred behind it. */
    val veil get() = if (blurs) 0.5f + 0.35f * tint else 0.68f + 0.27f * tint

    companion object {
        const val OFF = 0; const val FROSTED = 1; const val CLEAR = 2; const val LIQUID = 3

        /** Strength of the parts for each style: tint, bend, grain, sheen. */
        internal fun mix(style: Int, tint: Float, bend: Float): FloatArray = when (style) {
            FROSTED -> floatArrayOf((tint + 0.18f).coerceAtMost(0.95f), 0f, 1f, 0.4f)
            CLEAR -> floatArrayOf(tint * 0.6f, bend * 0.35f, 0f, 0.7f)
            else -> floatArrayOf(tint, bend, 0f, 1f)
        }

        /** Least tint that keeps text readable over an unknown, sharp picture. */
        const val SHARP_TINT = 0.78f
    }
}

/** Page background: 0 plain, 1 dots, 2 lines, 3 crosses, 4 scan lines. */
private const val SHADER = """
uniform float2 size; uniform float2 origin; uniform float2 page; uniform float2 light;
uniform float px; uniform float radius; uniform float mode; uniform float glow; uniform float solid;
uniform float bend; uniform float rim; uniform float grain; uniform float sheen; uniform float glass;
uniform half4 back; uniform half4 ink; uniform half4 accent; uniform half4 tint;

float box(float2 p) { float2 q = abs(p - size * 0.5) - size * 0.5 + radius; return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius; }

half4 scene(float2 p) {
  half4 c = back * solid;
  if (glow > 0.0) {
    float2 a = (p - page * float2(0.12, 0.16)) / page.x; float2 b = (p - page * float2(0.95, 0.72)) / page.x;
    c = mix(c, accent, half(glow * (0.55 * exp(-dot(a, a) * 5.0) + 0.38 * exp(-dot(b, b) * 4.0))));
  }
  float v = 0.0;
  if (mode > 0.5 && mode < 1.5) { float g = 13.0 * px; float2 q = mod(p, g) - g * 0.5; v = 1.0 - smoothstep(1.0 * px, 1.7 * px, length(q)); }
  else if (mode < 2.5) { float g = 26.0 * px; float2 q = abs(mod(p, g) - g * 0.5); v = (1.0 - smoothstep(0.4 * px, 1.0 * px, min(q.x, q.y))) * 0.6; }
  else if (mode < 3.5) { float g = 30.0 * px; float2 q = abs(mod(p, g) - g * 0.5); v = (1.0 - smoothstep(0.5 * px, 1.0 * px, min(q.x, q.y))) * (1.0 - step(3.6 * px, max(q.x, q.y))); }
  else { float g = 5.0 * px; v = (1.0 - smoothstep(0.7 * px, 1.4 * px, abs(mod(p.y, g) - g * 0.5))) * 0.35; }
  if (mode < 0.5) v = 0.0;
  half4 k = ink * half(v * (solid > 0.5 ? 0.20 : 0.14));
  return k + c * (1.0 - k.a);
}

half4 main(float2 p) {
  if (glass < 0.5) return scene(p + origin);
  float d = -box(p);
  float cover = clamp(d + 0.5, 0.0, 1.0);
  if (cover <= 0.0) return half4(0.0);
  float2 n = float2(box(p + float2(1.0, 0.0)) - box(p - float2(1.0, 0.0)), box(p + float2(0.0, 1.0)) - box(p - float2(0.0, 1.0)));
  n = n / max(length(n), 0.001);
  float w = min(22.0 * px, min(size.x, size.y) * 0.5);
  float e = 1.0 - clamp(d / w, 0.0, 1.0);
  float2 shift = n * e * e * bend * 34.0 * px;
  float2 at = p + origin;
  half4 c = scene(at - shift);
  if (bend > 0.0) { half4 r = scene(at - shift * 1.18); half4 b = scene(at - shift * 0.84); c = half4(r.r, c.g, b.b, max(c.a, max(r.a, b.a))); }
  c = tint + c * (1.0 - tint.a);
  float grit = (fract(sin(dot(floor(p / px * 1.5), float2(12.9898, 78.233))) * 43758.5453) - 0.5) * grain * 0.05;
  c.rgb = clamp(c.rgb + half(grit) * c.a, half3(0.0), half3(c.a));
  float2 l = light / max(length(light), 0.001);
  float f = dot(n, l);
  float hot = pow(max(f, 0.0), 3.0) + 0.45 * pow(max(-f, 0.0), 3.0);
  float hair = 1.0 - smoothstep(0.6 * px, 1.7 * px, d);
  half4 edge = ink * half(hair * 0.14);
  c = edge + c * (1.0 - edge.a);
  float band = dot(p - size * 0.5, l) / max(length(size) * 0.5, 1.0);
  float add = rim * (hair * (0.18 + 0.82 * hot) + e * e * hot * 0.30) + sheen * 0.07 * smoothstep(0.1, 1.0, band);
  c += half4(half(clamp(add, 0.0, 1.0))) * (1.0 - c);
  return c * half(cover);
}
"""

private class GlassBrush {
    val shader = RuntimeShader(SHADER)
    val brush = ShaderBrush(shader)
    var origin = Offset.Zero
    var moved by androidx.compose.runtime.mutableIntStateOf(0)

    fun DrawScope.paint(look: DotLookValues, glass: Glass?, tint: Color, radius: Float, mode: Int, solid: Boolean, page: Offset) = shader.run {
        setFloatUniform("size", size.width, size.height); setFloatUniform("origin", origin.x, origin.y); setFloatUniform("page", page.x, page.y)
        val l = glass?.light?.value ?: Offset(-0.5f, -0.86f)
        setFloatUniform("light", l.x, l.y)
        setFloatUniform("px", density); setFloatUniform("radius", radius.coerceAtMost(minOf(size.width, size.height) / 2)); setFloatUniform("mode", mode.toFloat())
        setFloatUniform("glow", if (solid) look.glow else 0f); setFloatUniform("solid", if (solid) 1f else 0f)
        setFloatUniform("bend", glass?.bend ?: 0f); setFloatUniform("rim", glass?.rim ?: 0f); setFloatUniform("grain", glass?.grain ?: 0f)
        setFloatUniform("sheen", glass?.sheen ?: 0f); setFloatUniform("glass", if (glass == null) 0f else 1f)
        color("back", look.background); color("ink", look.text); color("accent", look.accent); color("tint", tint)
        drawRect(brush)
    }

    /** The shader works with premultiplied colours, as Android's canvas does. */
    private fun color(name: String, c: Color) = shader.setFloatUniform(name, c.red * c.alpha, c.green * c.alpha, c.blue * c.alpha, c.alpha)
}

/** Page background with the chosen pattern and colour glow. */
@Composable
fun Modifier.backdrop(): Modifier {
    val look = Dot.look
    if (look.backdrop == 0 && look.glow == 0f) return background(look.background)
    val g = remember { GlassBrush() }
    return drawBehind { with(g) { paint(look, null, Color.Transparent, 0f, look.backdrop, true, Offset(size.width, size.height)) } }
}

/**
 * The surface every card, tile and popup is made of: a plain colour, or glass where the owner switched it on.
 * [scale] is the corner size as in [DotLookValues.shape]; [pill] rounds the ends fully; [outline] is for cards that lie on their own colour.
 */
@Composable
fun Modifier.sheet(color: Color = Dot.look.surface, scale: Float = 1f, pill: Boolean = false, outline: Boolean = false): Modifier {
    val look = Dot.look
    val shape: Shape = if (pill) CircleShape else look.shape(scale)
    val glass = look.glass
    if (glass == null) return clip(shape).background(color).then(when {
        look.outline == 2 -> Modifier.border(1.dp, look.accent, shape)
        outline || look.outline == 1 -> Modifier.border(1.dp, look.line, shape)
        else -> Modifier
    })
    val g = remember { GlassBrush() }
    // A sharp picture may lie behind small windows, so they need more colour than a page that Android blurs.
    val alpha = if (glass.solid || glass.blurs) glass.tint else maxOf(glass.tint, Glass.SHARP_TINT)
    val tint = Color(androidx.core.graphics.ColorUtils.blendARGB(color.copy(alpha = 1f).toArgb(), glass.color.toArgb(), if (glass.color == Color.Unspecified) 0f else 0.16f)).copy(alpha = alpha * color.alpha)
    val page = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    val placed = if (glass.solid) Modifier.onGloballyPositioned { val at = it.positionInWindow(); if (at != g.origin) { g.origin = at; g.moved++ } } else Modifier
    return this.then(placed).clip(shape).drawBehind {
        g.moved // read here, so scrolling repaints the glass without composing it again
        val r = if (pill) size.minDimension / 2 else look.radius(scale).toPx()
        with(g) { paint(look, glass, tint, r, if (glass.solid) look.backdrop else if (glass.texture) 1 else 0, glass.solid, Offset(page.width.toFloat(), page.height.toFloat())) }
    }.then(if (look.outline == 2) Modifier.border(1.dp, look.accent, shape) else Modifier)
}

fun Context.canBlur() = getSystemService(WindowManager::class.java).isCrossWindowBlurEnabled

/** Direction the light comes from. With [tilt] it follows how the phone is held, only while the window is visible. */
@Composable
internal fun rememberLight(tilt: Boolean): State<Offset> {
    val context = LocalContext.current
    val light = remember { mutableStateOf(REST) }
    LifecycleStartEffect(tilt) {
        val manager = context.getSystemService(SensorManager::class.java)
        val listener = object : SensorEventListener {
            override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
            override fun onSensorChanged(e: SensorEvent) {
                val old = light.value
                val new = old + (Offset(REST.x - e.values[0] / 5f, REST.y + (e.values[1] - 6f) / 8f) - old) * 0.2f
                if ((new - old).getDistance() > 0.015f) light.value = new // a phone lying still must not redraw
            }
        }
        if (tilt) manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) } else light.value = REST
        onStopOrDispose { manager.unregisterListener(listener) }
    }
    return light
}

private val REST = Offset(-0.5f, -0.86f)
