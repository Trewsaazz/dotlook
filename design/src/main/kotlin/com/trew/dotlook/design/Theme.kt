package com.trew.dotlook.design

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trew.dotlook.core.asState

@OptIn(ExperimentalTextApi::class)
private val Doto = FontFamily(
    Font(R.font.doto, FontWeight.Black, variationSettings = FontVariation.Settings(
        FontVariation.weight(900), FontVariation.Setting("ROND", 100f),
    )),
)

@OptIn(ExperimentalTextApi::class)
private val Geist = FontFamily(listOf(400, 500, 600).map {
    Font(R.font.geist, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
})

object Type {
    val display = TextStyle(fontFamily = Doto, fontWeight = FontWeight.Black, fontSize = 38.sp, lineHeight = 42.sp)
    val title = TextStyle(fontFamily = Doto, fontWeight = FontWeight.Black, fontSize = 23.sp, lineHeight = 28.sp)
    val body = TextStyle(fontFamily = Geist, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 22.sp)
    val strong = body.copy(fontWeight = FontWeight.Medium)
    val small = TextStyle(fontFamily = Geist, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp)
}

@Immutable
class DotLookValues(
    val palette: Palette,
    val dot: Float,
    private val density: Float,
    private val radius: Int,
    val opacity: Float,
    private val motion: Float,
    val ghost: Boolean = false,
    val backdrop: Int = 0,
    val glow: Float = 0f,
    val outline: Int = 0,
    /** Null where surfaces are plain colours. */
    val glass: Glass? = null,
) {
    val background = Color(palette.background)
    val surface = Color(palette.surface)
    val raised = Color(palette.raised).let { if (glass == null) it else it.copy(alpha = 0.6f) } // buttons on glass let it through
    val line = Color(palette.line)
    val text = Color(palette.text)
    /** Over other apps the background can be any brightness, so secondary text moves closer to the main colour there. */
    val dim = Color(palette.dim).let { if (glass == null || glass.solid) it else androidx.compose.ui.graphics.lerp(it, text, 0.6f) }
    val accent = Color(palette.accent)

    /** Spacing that follows the density setting. */
    fun space(dp: Int): Dp = (dp * density).dp

    /** Corner radius that follows the radius setting; [scale] makes inner corners smaller than outer ones. */
    fun shape(scale: Float = 1f): Shape = RoundedCornerShape(radius(scale))
    fun radius(scale: Float = 1f): Dp = (radius * scale).dp

    /** Precise, mechanical easing: quick start, no bounce. */
    fun <T> move(ms: Int = 220): FiniteAnimationSpec<T> =
        if (motion == 0f) snap() else tween((ms / motion).toInt(), easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))
}

private val LocalLook = staticCompositionLocalOf<DotLookValues> { error("DotTheme is missing") }

/** Shorthand used by all components: `Dot.look.text`. */
object Dot {
    val look: DotLookValues @Composable get() = LocalLook.current
}

@Composable
fun DotTheme(forceDark: Boolean = false, place: GlassPlace = GlassPlace.APP, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val theme by Look.THEME.asState()
    val accent by Look.ACCENT.asState()
    val dot by Look.DOT.asState()
    val density by Look.DENSITY.asState()
    val radius by Look.RADIUS.asState()
    val opacity by Look.OPACITY.asState()
    val motion by Look.MOTION.asState()
    val wanted by Look.CONTRAST.asState()
    // The phone's own contrast setting counts too. Android changes the configuration when it changes.
    val contrast = wanted || LocalContext.current.getSystemService(android.app.UiModeManager::class.java).contrast > 0.3f
    val dark = forceDark || if (theme == Look.AUTO) isSystemInDarkTheme() else theme != Look.LIGHT
    remember(context) { DotFont.load(context); Glyphs.load(context); true }
    val ghost by Look.GHOST.asState(); val backdrop by Look.BACKDROP.asState(); val aura by Look.AURA.asState(); val outline by Look.OUTLINE.asState()
    val glass = rememberGlass(place, Look.palette(dark, theme == Look.OLED, accent, contrast), contrast)
    val look = remember(dark, theme, accent, dot, density, radius, opacity, motion, contrast, ghost, backdrop, aura, outline, glass) {
        DotLookValues(
            Look.palette(dark, theme == Look.OLED, accent, contrast), dot, density, radius, opacity,
            if (Look.reducedMotion(context)) 0f else motion, ghost, backdrop, aura, outline, glass,
        )
    }
    CompositionLocalProvider(LocalLook provides look, content = content)
}

/** High contrast wins over glass: see-through surfaces are the opposite of what it is for. */
@Composable
private fun rememberGlass(place: GlassPlace, palette: Palette, contrast: Boolean): Glass? {
    val style by Look.GLASS.asState(); val here by Look.glassIn(place).asState()
    val on = style != Glass.OFF && (here || place == GlassPlace.SAMPLE) && place != GlassPlace.PLAIN && !contrast
    val tilt by Look.GLASS_TILT.asState()
    val context = LocalContext.current
    val light = rememberLight(on && tilt && !Look.reducedMotion(context))
    val tint by Look.GLASS_TINT.asState(); val bend by Look.GLASS_BEND.asState(); val rim by Look.GLASS_RIM.asState(); val blur by Look.GLASS_BLUR.asState()
    val color by Look.GLASS_COLOR.asState(); val texture by Look.GLASS_TEXTURE.asState()
    return remember(on, style, tint, bend, rim, blur, color, texture, palette, place) {
        if (!on) return@remember null
        val m = Glass.mix(style, tint, bend)
        Glass(m[0], rim, m[1], m[2], m[3], texture, when (color) { 1 -> Color(palette.accent); 2 -> Color(0xFF4C8DFF); 3 -> Color(0xFFFFA25C); else -> Color.Unspecified },
            solid = place == GlassPlace.APP, blurs = (place == GlassPlace.PANEL || place == GlassPlace.HOME || place == GlassPlace.SAMPLE) && blur > 0 && context.canBlur(), blur, light)
    }
}
