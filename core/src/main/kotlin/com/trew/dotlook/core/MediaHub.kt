package com.trew.dotlook.core

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState

data class NowPlaying(val title: String, val artist: String, val art: Bitmap?, val playing: Boolean, val duration: Long, val pkg: String)

/** The current media player of any app. Android only shows sessions to apps with notification access. */
object MediaHub {
    private fun listener(c: Context) = ComponentName(c.packageName, "com.trew.dotlook.overlays.NotificationListener")

    fun controllers(c: Context): List<MediaController> =
        if (!Permission.NOTIFICATION_ACCESS.granted(c)) emptyList()
        else runCatching { c.getSystemService(MediaSessionManager::class.java).getActiveSessions(listener(c)) }.getOrDefault(emptyList())

    /** The playing one first, otherwise the most recent. */
    fun controller(c: Context): MediaController? =
        controllers(c).let { all -> all.find { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: all.firstOrNull { it.metadata != null } }

    fun now(c: Context): NowPlaying? = controller(c)?.let(::describe)

    fun describe(m: MediaController): NowPlaying? {
        val d = m.metadata ?: return null
        val art = d.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: d.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: d.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        return NowPlaying(
            d.getString(MediaMetadata.METADATA_KEY_TITLE) ?: d.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE).orEmpty(),
            d.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: d.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE).orEmpty(),
            art, m.playbackState?.state == PlaybackState.STATE_PLAYING, d.getLong(MediaMetadata.METADATA_KEY_DURATION), m.packageName,
        )
    }

    fun send(c: Context, command: String) {
        val t = controller(c)?.transportControls ?: return
        when (command) {
            "previous" -> t.skipToPrevious()
            "next" -> t.skipToNext()
            else -> if (controller(c)?.playbackState?.state == PlaybackState.STATE_PLAYING) t.pause() else t.play()
        }
    }
}
