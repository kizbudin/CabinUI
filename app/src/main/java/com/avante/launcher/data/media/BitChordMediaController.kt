package com.avante.launcher.data.media

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import com.avante.launcher.data.lyrics.LrcParser
import com.avante.launcher.data.model.MediaState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Wraps [MediaSessionManager] and [MediaController.Callback] to expose unified playback
 * metadata, album art Palette pastel accents, and transport controls for BitChord
 * (or the currently active media session).
 */
class BitChordMediaController(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _mediaState = MutableStateFlow(MediaState())
    val mediaState: StateFlow<MediaState> = _mediaState.asStateFlow()

    val inlineLyrics: StateFlow<InlineLyricsPayload?> = MediaNotificationListener.inlineLyrics

    private var boundController: MediaController? = null
    private var paletteJob: Job? = null
    private var artDecodeJob: Job? = null
    private var lastTrackIdentity: String? = null
    private var lastArtSignature: String? = null
    private var sessionsObserverJob: Job? = null

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            val controller = boundController ?: return
            extractInlineLyricsFromMetadata(controller.packageName.orEmpty(), metadata)
            syncStateFromController(controller)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            val controller = boundController ?: return
            syncStateFromController(controller)
        }

        override fun onSessionDestroyed() {
            unbindCurrentController()
            MediaNotificationListener.refreshSessions(appContext)
        }

        override fun onSessionEvent(event: String, extras: Bundle?) {
            val controller = boundController ?: return
            if (extras != null) {
                extractInlineLyricsFromBundle(
                    packageName = controller.packageName.orEmpty(),
                    title = controller.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(),
                    artist = controller.metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
                    bundle = extras
                )
            }
        }
    }

    init {
        sessionsObserverJob = scope.launch {
            MediaNotificationListener.activeController.collect { controller ->
                bindController(controller)
            }
        }
        MediaNotificationListener.refreshSessions(appContext)
    }

    fun refreshSessions() {
        MediaNotificationListener.refreshSessions(appContext)
        boundController?.let { syncStateFromController(it) }
    }

    fun playPause() {
        val controller = boundController ?: run {
            openBitChord()
            return
        }
        val state = controller.playbackState?.state
        if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) {
            controller.transportControls.pause()
        } else {
            controller.transportControls.play()
        }
    }

    fun play() {
        boundController?.transportControls?.play() ?: openBitChord()
    }

    fun pause() {
        boundController?.transportControls?.pause()
    }

    fun next() {
        boundController?.transportControls?.skipToNext()
    }

    fun previous() {
        boundController?.transportControls?.skipToPrevious()
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        boundController?.transportControls?.seekTo(clamped)
        _mediaState.value = _mediaState.value.copy(
            positionMs = clamped,
            lastUpdatedElapsedRealtimeMs = SystemClock.elapsedRealtime()
        )
    }

    /**
     * Launches BitChord (`com.music.bitchord`), falling back to `LauncherDefault` or alt package.
     */
    fun openBitChord(): Boolean {
        val pm = appContext.packageManager
        val launchIntent = pm.getLaunchIntentForPackage(MediaNotificationListener.BITCHORD_PACKAGE)
            ?: pm.getLaunchIntentForPackage(MediaNotificationListener.BITCHORD_ALT_PACKAGE)
            ?: Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                component = ComponentName(
                    MediaNotificationListener.BITCHORD_PACKAGE,
                    "${MediaNotificationListener.BITCHORD_PACKAGE}.LauncherDefault"
                )
            }

        return runCatching {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    /**
     * Computes live playback position extrapolated from PlaybackState when playing.
     */
    fun getInterpolatedPositionMs(): Long {
        val state = _mediaState.value
        if (!state.hasActiveSession) return state.positionMs
        if (!state.isPlaying || state.lastUpdatedElapsedRealtimeMs <= 0L) {
            return state.positionMs
        }
        val delta = (SystemClock.elapsedRealtime() - state.lastUpdatedElapsedRealtimeMs)
            .coerceAtLeast(0L)
        val advanced = state.positionMs + (delta * state.playbackSpeed).toLong()
        return if (state.durationMs > 0L) {
            advanced.coerceIn(0L, state.durationMs)
        } else {
            advanced.coerceAtLeast(0L)
        }
    }

    fun release() {
        sessionsObserverJob?.cancel()
        paletteJob?.cancel()
        artDecodeJob?.cancel()
        unbindCurrentController()
        scope.cancel()
    }

    @Synchronized
    private fun bindController(controller: MediaController?) {
        if (boundController?.sessionToken == controller?.sessionToken) {
            controller?.let { syncStateFromController(it) }
            return
        }
        unbindCurrentController()
        boundController = controller
        if (controller == null) {
            lastTrackIdentity = null
            lastArtSignature = null
            _mediaState.value = MediaState(hasActiveSession = false)
            return
        }
        runCatching {
            controller.registerCallback(controllerCallback, mainHandler)
        }
        extractInlineLyricsFromMetadata(controller.packageName.orEmpty(), controller.metadata)
        syncStateFromController(controller)
    }

    @Synchronized
    private fun unbindCurrentController() {
        boundController?.let { existing ->
            runCatching { existing.unregisterCallback(controllerCallback) }
        }
        boundController = null
    }

    private fun syncStateFromController(controller: MediaController) {
        val metadata = controller.metadata
        val playbackState = controller.playbackState

        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: ""
        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_WRITER)
            ?: ""
        val album = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
        val durationMs = (metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L)
            .coerceAtLeast(0L)

        val stateCode = playbackState?.state ?: PlaybackState.STATE_NONE
        val isPlaying = stateCode == PlaybackState.STATE_PLAYING ||
            stateCode == PlaybackState.STATE_BUFFERING
        val speed = playbackState?.playbackSpeed?.takeIf { it > 0f } ?: 1f
        val rawPosition = (playbackState?.position ?: 0L).coerceAtLeast(0L)
        val lastPositionTime = playbackState?.lastPositionUpdateTime ?: 0L
        val elapsedNow = SystemClock.elapsedRealtime()
        val adjustedPosition = if (isPlaying && lastPositionTime > 0L && elapsedNow > lastPositionTime) {
            rawPosition + ((elapsedNow - lastPositionTime) * speed).toLong()
        } else {
            rawPosition
        }.let { pos ->
            if (durationMs > 0L) pos.coerceIn(0L, durationMs) else pos
        }

        val current = _mediaState.value
        val pkg = controller.packageName.orEmpty()
        val trackIdentity = "$pkg|$title|$artist|$album|$durationMs"
        val isSameTrack = current.hasActiveSession && trackIdentity == lastTrackIdentity
        val canReuseExistingArt = isSameTrack &&
            current.albumArt != null &&
            !current.albumArt.isRecycled

        if (canReuseExistingArt) {
            _mediaState.value = current.copy(
                title = title,
                artist = artist,
                album = album,
                packageName = pkg,
                durationMs = durationMs,
                positionMs = adjustedPosition,
                playbackSpeed = speed,
                isPlaying = isPlaying,
                albumArt = current.albumArt,
                accentColorLight = current.accentColorLight,
                accentColorDark = current.accentColorDark,
                hasActiveSession = true,
                isDemo = false,
                lastUpdatedElapsedRealtimeMs = elapsedNow
            )
            return
        }

        val bitmapArt = (metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON))
            ?.takeUnless { it.isRecycled }
        val artUriString = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ART_URI)

        val isTrackChanged = !isSameTrack
        lastTrackIdentity = trackIdentity

        val artSignature = when {
            bitmapArt != null -> "$trackIdentity|bmp"
            !artUriString.isNullOrBlank() -> "$trackIdentity|$artUriString"
            else -> "$trackIdentity|none"
        }

        val resolvedAccentLight = if (isTrackChanged) null else current.accentColorLight
        val resolvedAccentDark = if (isTrackChanged) null else current.accentColorDark

        _mediaState.value = current.copy(
            title = title,
            artist = artist,
            album = album,
            packageName = pkg,
            durationMs = durationMs,
            positionMs = adjustedPosition,
            playbackSpeed = speed,
            isPlaying = isPlaying,
            albumArt = bitmapArt,
            accentColorLight = resolvedAccentLight,
            accentColorDark = resolvedAccentDark,
            hasActiveSession = true,
            isDemo = false,
            lastUpdatedElapsedRealtimeMs = elapsedNow
        )

        if (isTrackChanged || artSignature != lastArtSignature) {
            lastArtSignature = artSignature
            if (bitmapArt != null) {
                artDecodeJob?.cancel()
                extractPastelPaletteAsync(bitmapArt, artSignature)
            } else if (!artUriString.isNullOrBlank()) {
                paletteJob?.cancel()
                decodeArtUriAsync(artUriString, artSignature)
            } else {
                artDecodeJob?.cancel()
                paletteJob?.cancel()
                _mediaState.value = _mediaState.value.copy(
                    accentColorLight = null,
                    accentColorDark = null
                )
            }
        }
    }

    private fun decodeArtUriAsync(uriString: String, signature: String) {
        artDecodeJob?.cancel()
        artDecodeJob = scope.launch(Dispatchers.IO) {
            val decoded = runCatching {
                val uri = Uri.parse(uriString)
                appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }.getOrNull() ?: return@launch

            if (lastArtSignature != signature) return@launch
            _mediaState.value = _mediaState.value.copy(albumArt = decoded)
            extractPastelPaletteAsync(decoded, signature)
        }
    }

    private fun extractPastelPaletteAsync(bitmap: Bitmap, signature: String) {
        paletteJob?.cancel()
        paletteJob = scope.launch(Dispatchers.Default) {
            val palette = runCatching {
                Palette.from(bitmap)
                    .maximumColorCount(12)
                    .generate()
            }.getOrNull() ?: return@launch

            val baseColor = palette.getLightVibrantColor(
                palette.getVibrantColor(
                    palette.getMutedColor(
                        palette.getDominantColor(DEFAULT_ACCENT_BASE)
                    )
                )
            )

            // Soften into Open Canvas M3 Pastel tones for radial ambient wash
            val lightPastel = ColorUtils.blendARGB(LIGHT_SURFACE_COLOR, baseColor, 0.26f)
            val darkPastel = ColorUtils.blendARGB(DARK_SURFACE_COLOR, baseColor, 0.30f)

            if (lastArtSignature == signature) {
                _mediaState.value = _mediaState.value.copy(
                    accentColorLight = lightPastel,
                    accentColorDark = darkPastel
                )
            }
        }
    }

    private fun extractInlineLyricsFromMetadata(packageName: String, metadata: MediaMetadata?) {
        metadata ?: return
        val title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()

        for (key in MediaNotificationListener.LYRIC_EXTRA_KEYS) {
            val value = runCatching { metadata.getString(key) }.getOrNull()
            if (!value.isNullOrBlank()) {
                val parsed = LrcParser.parseSynced(value)
                MediaNotificationListener.publishInlineLyrics(
                    InlineLyricsPayload(
                        packageName = packageName,
                        title = title,
                        artist = artist,
                        rawLrc = if (parsed.isNotEmpty()) value else null,
                        currentLineText = if (parsed.isEmpty()) value.trim() else null,
                        lines = parsed
                    )
                )
                return
            }
        }
    }

    private fun extractInlineLyricsFromBundle(
        packageName: String,
        title: String,
        artist: String,
        bundle: Bundle
    ) {
        val raw = MediaNotificationListener.LYRIC_EXTRA_KEYS.firstNotNullOfOrNull { key ->
            bundle.getString(key)?.takeIf { it.isNotBlank() }
                ?: bundle.getCharSequence(key)?.toString()?.takeIf { it.isNotBlank() }
        } ?: return

        val parsed = LrcParser.parseSynced(raw)
        MediaNotificationListener.publishInlineLyrics(
            InlineLyricsPayload(
                packageName = packageName,
                title = title,
                artist = artist,
                rawLrc = if (parsed.isNotEmpty()) raw else null,
                currentLineText = if (parsed.isEmpty()) raw.trim() else null,
                lines = parsed
            )
        )
    }

    companion object {
        private const val LIGHT_SURFACE_COLOR = 0xFFF4F5F0.toInt()
        private const val DARK_SURFACE_COLOR = 0xFF141716.toInt()
        private const val DEFAULT_ACCENT_BASE = Color.LTGRAY
    }
}
