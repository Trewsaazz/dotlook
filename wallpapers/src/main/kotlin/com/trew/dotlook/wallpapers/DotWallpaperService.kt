package com.trew.dotlook.wallpapers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.text.format.DateFormat
import android.view.SurfaceHolder
import com.trew.dotlook.core.settings
import com.trew.dotlook.design.DotFont
import com.trew.dotlook.design.Glyphs
import com.trew.dotlook.design.Look
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Live wallpaper: one of the patterns, with an optional dot clock.
 * It moves for a few seconds after the screen becomes visible and then rests, so it costs almost no battery.
 */
class DotWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = DotEngine()

    private inner class DotEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private val store = settings
        private var started = 0L
        private var elapsed = 0f
        private var visible = false
        private val frame = Runnable { tick() }
        private val minute = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = drawFrame()
        }

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            DotFont.load(this@DotWallpaperService); Glyphs.load(this@DotWallpaperService)
        }

        override fun onVisibilityChanged(nowVisible: Boolean) {
            if (visible == nowVisible) return
            visible = nowVisible
            if (nowVisible) {
                registerReceiver(minute, IntentFilter(Intent.ACTION_TIME_TICK).apply { addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED) })
                started = System.nanoTime()
                tick()
            } else {
                unregisterReceiver(minute)
                handler.removeCallbacks(frame)
            }
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) = drawFrame()
        override fun onDestroy() { onVisibilityChanged(false); super.onDestroy() }

        private fun tick() {
            drawFrame()
            val seconds = (System.nanoTime() - started) / 1e9f
            val moving = store.now(WallPrefs.LIVE_MOVE) && !Look.reducedMotion(this@DotWallpaperService)
            if (visible && moving && seconds < MOVE_SECONDS) {
                // Slow down smoothly towards the end instead of stopping dead.
                elapsed += 0.033f * (1 - seconds / MOVE_SECONDS)
                handler.postDelayed(frame, 33)
            }
        }

        private fun drawFrame() {
            val holder = surfaceHolder
            if (!holder.surface.isValid) return
            val canvas = holder.lockHardwareCanvas() ?: return
            try { drawAll(canvas) } finally { holder.unlockCanvasAndPost(canvas) }
        }

        private fun drawAll(canvas: Canvas) {
            val context = this@DotWallpaperService
            val palette = WallColors.at(store.now(WallPrefs.COLORS)).of(Look.palette(context, store))
            val pattern = Pattern.entries[store.now(WallPrefs.LIVE_PATTERN).coerceIn(0, Pattern.entries.size - 1)]
            pattern.paint(canvas, canvas.width, canvas.height, palette, store.now(Look.DOT), store.now(WallPrefs.SEED), elapsed, store.now(WallPrefs.GRID))
            if (!store.now(WallPrefs.LIVE_CLOCK)) return
            val text = LocalTime.now().format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"))
            val pitch = canvas.width * 0.6f / DotFont.width("00:00")
            val x = (canvas.width - DotFont.width(text) * pitch) / 2
            val y = canvas.height * 0.17f
            val back = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.background }
            val pad = pitch * 1.5f
            canvas.drawRoundRect(x - pad, y - pad, canvas.width - x + pad, y + 7 * pitch + pad, pad * 2, pad * 2, back)
            DotFont.draw(canvas, text, x, y, pitch, store.now(Look.DOT), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.text })
        }
    }

    private companion object { const val MOVE_SECONDS = 8f }
}
