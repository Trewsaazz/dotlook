package com.trew.dotlook.design

import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate

/**
 * How a single dot looks, for the whole app. DotApp keeps this equal to the settings.
 * Snapshot state, because Compose then redraws by itself when it changes; plain canvas code can read it from any thread.
 */
object Dots {
    const val ROUND = 0; const val SQUARE = 1; const val DIAMOND = 2; const val PLUS = 3; const val DASH = 4
    var shape by mutableIntStateOf(ROUND)
    /** Soft light around the dots of numbers, 0..1. */
    var glow by mutableFloatStateOf(0f)

    /** Half width and half height of the bars a shape is made of, for a dot of radius 1. None reaches further than a round dot's cell. */
    internal fun bars(shape: Int): List<Pair<Float, Float>> = when (shape) {
        SQUARE -> listOf(0.89f to 0.89f)
        PLUS -> listOf(1f to 0.36f, 0.36f to 1f)
        DASH -> listOf(1f to 0.42f)
        else -> emptyList()
    }
}

/** One dot in the chosen shape. */
fun Canvas.dot(x: Float, y: Float, r: Float, paint: Paint) {
    when (val shape = Dots.shape) {
        Dots.ROUND -> drawCircle(x, y, r, paint)
        Dots.DIAMOND -> { save(); rotate(45f, x, y); drawRect(x - r * 0.75f, y - r * 0.75f, x + r * 0.75f, y + r * 0.75f, paint); restore() }
        else -> for ((w, h) in Dots.bars(shape)) drawRect(x - r * w, y - r * h, x + r * w, y + r * h, paint)
    }
}

fun DrawScope.dot(color: Color, r: Float, center: Offset) {
    fun bar(w: Float, h: Float) = drawRect(color, Offset(center.x - r * w, center.y - r * h), Size(2 * r * w, 2 * r * h))
    when (val shape = Dots.shape) {
        Dots.ROUND -> drawCircle(color, r, center)
        Dots.DIAMOND -> rotate(45f, center) { bar(0.75f, 0.75f) }
        else -> for ((w, h) in Dots.bars(shape)) bar(w, h)
    }
}
