package com.avante.launcher.data.media

import android.app.Notification
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.content.ContextCompat
import com.avante.launcher.data.lyrics.LrcParser
import com.avante.launcher.data.model.LyricLine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Inline lyric payload extracted from MediaSession custom extras, notification extras,
 * or player broadcasts.
 */
data class InlineLyricsPayload(
    val packageName: String,
    val title: String = "",
    val artist: String = "",
    val rawLrc: String? = null,
    val currentLineText: String? = null,
    val lines: List<LyricLine> = emptyList(),
    val receivedAtMs: Long = System.currentTimeMillis()
)

/**
 * System NotificationListenerService that observes active MediaControllers
 * (prioritizing BitChord `com.music.bitchord`) and captures inline lyrics from
 * notification extras or player broadcasts.
 *
 * Note: Never posts notifications (avoiding Android 9 SystemUI Icon.BITMAP crashes).
 */
class MediaNotificationListener : NotificationListenerService() {

    private var sessionManager: MediaSessionManager? = null
    private var listenerComponent: ComponentName? = null
    private var sessionsListener: MediaSessionManager.OnActiveSessionsChangedListener? = null
    private var lyricsReceiver: BroadcastReceiver? = null

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isListenerConnected.value = true

        val component = ComponentName(applicationContext, MediaNotificationListener::class.java)
        listenerComponent = component
        val manager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
        sessionManager = manager

        val listener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            updateSessions(controllers.orEmpty())
        }
        sessionsListener = listener

        runCatching {
            manager?.addOnActiveSessionsChangedListener(listener, component)
            updateSessions(manager?.getActiveSessions(component).orEmpty())
        }

        registerLyricsBroadcastReceiver()
        scanActiveNotifications()
    }

    override fun onListenerDisconnected() {
        cleanup()
        _isListenerConnected.value = false
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        cleanup()
        _isListenerConnected.value = false
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        extractInlineLyricsFromNotification(sbn)
        refreshSessionsInternal()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshSessionsInternal()
    }

    private fun refreshSessionsInternal() {
        val manager = sessionManager ?: return
        val component = listenerComponent ?: return
        runCatching {
            updateSessions(manager.getActiveSessions(component))
        }
    }

    private fun scanActiveNotifications() {
        runCatching {
            activeNotifications?.forEach { sbn ->
                extractInlineLyricsFromNotification(sbn)
            }
        }
    }

    private fun extractInlineLyricsFromNotification(sbn: StatusBarNotification) {
        val pkg = sbn.packageName.orEmpty()
        if (pkg != BITCHORD_PACKAGE && pkg != BITCHORD_ALT_PACKAGE &&
            _activeController.value?.packageName != pkg
        ) {
            return
        }

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val artist = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()

        val rawLyrics = LYRIC_EXTRA_KEYS.firstNotNullOfOrNull { key ->
            extras.getCharSequence(key)?.toString()?.takeIf { it.isNotBlank() }
                ?: extras.getString(key)?.takeIf { it.isNotBlank() }
        } ?: return

        val parsed = LrcParser.parseSynced(rawLyrics)
        _inlineLyrics.value = InlineLyricsPayload(
            packageName = pkg,
            title = title,
            artist = artist,
            rawLrc = if (parsed.isNotEmpty()) rawLyrics else null,
            currentLineText = if (parsed.isEmpty()) rawLyrics.trim() else null,
            lines = parsed
        )
    }

    private fun registerLyricsBroadcastReceiver() {
        if (lyricsReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                intent ?: return
                val pkg = intent.getStringExtra("package")
                    ?: intent.`package`
                    ?: BITCHORD_PACKAGE
                val title = intent.getStringExtra("track")
                    ?: intent.getStringExtra("title")
                    ?: intent.getStringExtra("trackName")
                    ?: ""
                val artist = intent.getStringExtra("artist")
                    ?: intent.getStringExtra("artistName")
                    ?: ""
                val rawLrc = LYRIC_EXTRA_KEYS.firstNotNullOfOrNull { key ->
                    intent.getStringExtra(key)?.takeIf { it.isNotBlank() }
                } ?: return

                val parsed = LrcParser.parseSynced(rawLrc)
                _inlineLyrics.value = InlineLyricsPayload(
                    packageName = pkg,
                    title = title,
                    artist = artist,
                    rawLrc = if (parsed.isNotEmpty()) rawLrc else null,
                    currentLineText = if (parsed.isEmpty()) rawLrc.trim() else null,
                    lines = parsed
                )
            }
        }

        val filter = IntentFilter().apply {
            LYRIC_BROADCAST_ACTIONS.forEach { addAction(it) }
        }
        ContextCompat.registerReceiver(
            applicationContext,
            receiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        lyricsReceiver = receiver
    }

    private fun cleanup() {
        sessionsListener?.let { listener ->
            runCatching { sessionManager?.removeOnActiveSessionsChangedListener(listener) }
        }
        sessionsListener = null
        lyricsReceiver?.let { receiver ->
            runCatching { applicationContext.unregisterReceiver(receiver) }
        }
        lyricsReceiver = null
    }

    companion object {
        const val BITCHORD_PACKAGE = "com.music.bitchord"
        const val BITCHORD_ALT_PACKAGE = "com.bitchord.player"

        val LYRIC_EXTRA_KEYS = listOf(
            "lyrics",
            "lyric",
            "lrc",
            "synced_lyrics",
            "com.music.bitchord.LYRICS",
            "android.media.metadata.LYRICS",
            "extra_lyrics"
        )

        private val LYRIC_BROADCAST_ACTIONS = listOf(
            "com.music.bitchord.LYRICS",
            "com.music.bitchord.LYRIC_UPDATE",
            "com.bitchord.player.LYRICS",
            "com.android.music.metachanged",
            "com.android.music.playstatechanged"
        )

        private val _isListenerConnected = MutableStateFlow(false)
        val isListenerConnected: StateFlow<Boolean> = _isListenerConnected.asStateFlow()

        private val _activeSessions = MutableStateFlow<List<MediaController>>(emptyList())
        val activeSessions: StateFlow<List<MediaController>> = _activeSessions.asStateFlow()

        private val _activeController = MutableStateFlow<MediaController?>(null)
        val activeController: StateFlow<MediaController?> = _activeController.asStateFlow()

        private val _inlineLyrics = MutableStateFlow<InlineLyricsPayload?>(null)
        val inlineLyrics: StateFlow<InlineLyricsPayload?> = _inlineLyrics.asStateFlow()

        /**
         * Queries MediaSessionManager directly when NotificationListener permission is granted.
         */
        fun refreshSessions(context: Context) {
            val appContext = context.applicationContext
            val manager = appContext.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
                ?: return
            val component = ComponentName(appContext, MediaNotificationListener::class.java)
            runCatching {
                updateSessions(manager.getActiveSessions(component))
            }
        }

        internal fun publishInlineLyrics(payload: InlineLyricsPayload?) {
            _inlineLyrics.value = payload
        }

        private fun updateSessions(controllers: List<MediaController>) {
            _activeSessions.value = controllers
            _activeController.value = pickPreferredController(controllers)
        }

        private fun pickPreferredController(controllers: List<MediaController>): MediaController? {
            if (controllers.isEmpty()) return null

            val playingBitChord = controllers.firstOrNull {
                isBitChordPackage(it.packageName) && isControllerPlaying(it)
            }
            if (playingBitChord != null) return playingBitChord

            val anyPlaying = controllers.firstOrNull { isControllerPlaying(it) }
            if (anyPlaying != null) return anyPlaying

            val anyBitChord = controllers.firstOrNull { isBitChordPackage(it.packageName) }
            return anyBitChord ?: controllers.firstOrNull()
        }

        private fun isBitChordPackage(packageName: String?): Boolean {
            return packageName == BITCHORD_PACKAGE || packageName == BITCHORD_ALT_PACKAGE
        }

        private fun isControllerPlaying(controller: MediaController): Boolean {
            val state = controller.playbackState?.state ?: return false
            return state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
        }
    }
}
