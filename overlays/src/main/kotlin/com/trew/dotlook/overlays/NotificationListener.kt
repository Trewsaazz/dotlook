package com.trew.dotlook.overlays

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.trew.dotlook.core.AppScope
import com.trew.dotlook.core.DataEvents
import com.trew.dotlook.core.MediaHub
import com.trew.dotlook.core.Notices
import com.trew.dotlook.core.NowPlaying
import com.trew.dotlook.core.Occasion
import com.trew.dotlook.core.Signal
import com.trew.dotlook.core.Signals
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import com.trew.dotlook.core.R as Core

/** What the panel shows of one notification. Lives in memory only; nothing is written to storage. */
data class Notice(
    val key: String, val pkg: String, val app: String, val title: String, val text: String, val time: Long, val importance: Int, val ongoing: Boolean,
    val clearable: Boolean, val category: String?, val actions: List<Notification.Action>, val open: PendingIntent?, val autoCancel: Boolean, val people: List<String>, val progress: Float?,
)

/** Shared between the listener (writes) and the overlays (read). */
object NoticeHub {
    val current = MutableStateFlow<List<Notice>>(emptyList())
    /** The last notifications that went away since the listener started. */
    val history = MutableStateFlow<List<Notice>>(emptyList())
    val fresh = MutableSharedFlow<Notice>(extraBufferCapacity = 8)
    val media = MutableStateFlow<NowPlaying?>(null)
    @Volatile internal var listener: NotificationListener? = null
    val connected get() = listener != null

    fun dismiss(n: Notice) { runCatching { listener?.cancelNotification(n.key) } }
    fun clearAll() { runCatching { listener?.cancelAllNotifications() } }
    fun snooze(n: Notice, minutes: Int) { runCatching { listener?.snoozeNotification(n.key, minutes * 60_000L) } }

    fun send(c: Context, intent: PendingIntent, fill: Intent? = null) = runCatching {
        // We are visible, so we may pass on the right to open a screen.
        val options = android.app.ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle()
        intent.send(c, 0, fill, null, null, null, options)
    }.isSuccess

    fun open(c: Context, n: Notice) { n.open?.let { send(c, it) }; if (n.autoCancel) dismiss(n) }

    /** Fills the app's own reply field, the same way the system notification does. */
    fun reply(c: Context, action: Notification.Action, text: String): Boolean {
        val inputs = action.remoteInputs ?: return false
        val intent = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        RemoteInput.addResultsToIntent(inputs, intent, Bundle().apply { inputs.forEach { putCharSequence(it.resultKey, text) } })
        return send(c, action.actionIntent, intent)
    }
}

class NotificationListener : NotificationListenerService() {
    private val sessions by lazy { getSystemService(MediaSessionManager::class.java) }
    private val me by lazy { ComponentName(this, NotificationListener::class.java) }
    private var watched: List<MediaController> = emptyList()
    private val player = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = mediaChanged()
        override fun onMetadataChanged(metadata: android.media.MediaMetadata?) = mediaChanged()
        override fun onSessionDestroyed() = mediaChanged()
    }
    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { watch(it.orEmpty()) }

    override fun onListenerConnected() {
        NoticeHub.listener = this
        sessions.addOnActiveSessionsChangedListener(sessionsChanged, me)
        watch(sessions.getActiveSessions(me))
        publish()
    }

    override fun onListenerDisconnected() {
        NoticeHub.listener = null
        sessions.removeOnActiveSessionsChangedListener(sessionsChanged)
        watch(emptyList())
        NoticeHub.current.value = emptyList(); Notices.packages.value = emptySet()
    }

    private fun watch(list: List<MediaController>) {
        watched.forEach { it.unregisterCallback(player) }
        watched = list.onEach { it.registerCallback(player) }
        mediaChanged()
    }

    private fun mediaChanged() {
        val before = NoticeHub.media.value; val now = MediaHub.now(this)
        NoticeHub.media.value = now
        if (now?.playing == true && now.title != before?.title) Signals.send(Signal(Occasion.MUSIC))
        AppScope.launch { DataEvents.send(this@NotificationListener, DataEvents.MUSIC) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, ranking: RankingMap) {
        val before = NoticeHub.current.value.find { it.key == sbn.key }
        publish()
        val now = NoticeHub.current.value.find { it.key == sbn.key } ?: return
        // An update of a progress bar is not news; new text is.
        val quiet = sbn.notification.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0 && before != null
        if (!now.ongoing && !quiet && (before == null || before.text != now.text)) NoticeHub.fresh.tryEmit(now)
        if (now.importance >= NotificationManager.IMPORTANCE_DEFAULT && (before == null || !quiet && !now.ongoing)) Signals.notification(now.pkg, now.category, now.people)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification, ranking: RankingMap) {
        NoticeHub.current.value.find { it.key == sbn.key && !it.ongoing }?.let { gone -> NoticeHub.history.value = (listOf(gone) + NoticeHub.history.value.filter { it.key != gone.key }).take(40) }
        Signals.removed(sbn.packageName, sbn.notification.category)
        publish()
    }

    override fun onNotificationRankingUpdate(ranking: RankingMap) = publish()

    private fun publish() {
        val order = runCatching { currentRanking }.getOrNull() ?: return
        val r = Ranking()
        val list = runCatching { activeNotifications }.getOrNull().orEmpty().mapNotNull { n ->
            // The group header only repeats what its children say.
            if (n.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0 || n.id == 1 && n.packageName == packageName) return@mapNotNull null
            // The song already has its own card above the list.
            if (n.notification.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return@mapNotNull null
            order.getRanking(n.key, r)
            describe(n, r.importance)
        }
        NoticeHub.current.value = list
        Notices.packages.value = list.filter { !it.ongoing && it.importance > NotificationManager.IMPORTANCE_MIN }.mapTo(HashSet()) { it.pkg }
    }

    private fun describe(s: StatusBarNotification, importance: Int): Notice {
        val n = s.notification; val x = n.extras
        val label = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(s.packageName, 0)).toString() }.getOrDefault(s.packageName)
        val text = (x.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: x.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString("\n") ?: x.getCharSequence(Notification.EXTRA_TEXT) ?: "").toString()
        val max = x.getInt(Notification.EXTRA_PROGRESS_MAX)
        @Suppress("DEPRECATION") val people = x.getParcelableArrayList<android.app.Person>(Notification.EXTRA_PEOPLE_LIST).orEmpty().mapNotNull { it.uri } 
        return Notice(s.key, s.packageName, label, (x.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) ?: x.getCharSequence(Notification.EXTRA_TITLE) ?: "").toString(), text, s.postTime, importance, s.isOngoing, s.isClearable,
            n.category, n.actions?.toList().orEmpty(), n.contentIntent, n.flags and Notification.FLAG_AUTO_CANCEL != 0, people + listOfNotNull(x.getCharSequence(Notification.EXTRA_TITLE)?.toString()),
            if (max > 0) x.getInt(Notification.EXTRA_PROGRESS).toFloat() / max else null)
    }
}
