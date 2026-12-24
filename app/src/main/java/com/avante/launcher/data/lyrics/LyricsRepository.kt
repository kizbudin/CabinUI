package com.avante.launcher.data.lyrics

import com.avante.launcher.data.db.LauncherPrefs
import com.avante.launcher.data.db.LyricsDao
import com.avante.launcher.data.db.LyricsEntity
import com.avante.launcher.data.media.BitChordMediaController
import com.avante.launcher.data.media.InlineLyricsPayload
import com.avante.launcher.data.model.LyricLine
import com.avante.launcher.data.model.LyricSourceMode
import com.avante.launcher.data.model.LyricsSource
import com.avante.launcher.data.model.LyricsState
import com.avante.launcher.data.model.MediaState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Coordinates 2-tier synced lyrics resolution honoring [LauncherPrefs.lyricSourceMode]:
 * - [LyricSourceMode.MEDIASESSION]: prioritizes MediaSession / broadcast inline lyrics
 *   from BitChord, falling back to Room offline LRC cache (`sha1(artist|title)`) and LRCLIB API.
 * - [LyricSourceMode.LRCLIB]: prioritizes Room offline cache and LRCLIB API directly
 *   (skipping MediaSession inline lyrics), allowing manual toggling from Fullscreen Lyrics & Settings.
 *
 * Runs a 100ms interpolation ticker while playing, with drift correction against PlaybackState.
 */
class LyricsRepository(
    private val mediaController: BitChordMediaController,
    private val lyricsDao: LyricsDao,
    private val lrclibApi: LrclibApi,
    private val prefs: LauncherPrefs? = null
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val fallbackSourceMode = MutableStateFlow(LyricSourceMode.MEDIASESSION)
    val lyricSourceMode: StateFlow<LyricSourceMode> = prefs?.lyricSourceMode ?: fallbackSourceMode.asStateFlow()

    private val _lyricsState = MutableStateFlow(LyricsState())
    val lyricsState: StateFlow<LyricsState> = _lyricsState.asStateFlow()

    private var currentResolvedKey: String = ""
    private var currentResolvedMode: LyricSourceMode? = null
    private var resolveJob: Job? = null
    private var tickerJob: Job? = null
    private var observerJob: Job? = null

    init {
        observerJob = scope.launch {
            combine(
                mediaController.mediaState,
                mediaController.inlineLyrics,
                lyricSourceMode
            ) { media, inline, mode -> Triple(media, inline, mode) }
                .collect { (media, inline, mode) ->
                    handleMediaUpdate(media, inline, mode)
                }
        }
    }

    fun setLyricSourceMode(mode: LyricSourceMode) {
        if (prefs != null) {
            prefs.setLyricSourceMode(mode)
        } else {
            fallbackSourceMode.value = mode
        }
    }

    fun seekToLine(line: LyricLine) {
        mediaController.seekTo(line.timeMs)
        val lines = _lyricsState.value.lines
        _lyricsState.value = _lyricsState.value.copy(
            positionMs = line.timeMs,
            activeLineIndex = LrcParser.findActiveLineIndex(lines, line.timeMs)
        )
    }

    fun refreshCurrentTrack() {
        val media = mediaController.mediaState.value
        if (!media.hasActiveSession || media.title.isBlank()) return
        val mode = lyricSourceMode.value
        currentResolvedKey = ""
        currentResolvedMode = null
        val matchingInline = mediaController.inlineLyrics.value?.takeIf { payloadMatchesTrack(it, media) }
        if (mode == LyricSourceMode.MEDIASESSION && hasInlineContent(matchingInline)) {
            handleMediaUpdate(media, matchingInline, mode)
            return
        }
        val trackKey = LrcParser.buildTrackKey(media.artist, media.title)
        currentResolvedKey = trackKey
        currentResolvedMode = mode
        resolveLyricsForTrack(media, matchingInline, mode, bypassCache = true)
    }

    fun release() {
        observerJob?.cancel()
        resolveJob?.cancel()
        tickerJob?.cancel()
        scope.cancel()
    }

    private fun handleMediaUpdate(
        media: MediaState,
        inline: InlineLyricsPayload?,
        mode: LyricSourceMode
    ) {
        if (!media.hasActiveSession || media.title.isBlank()) {
            stopTicker()
            currentResolvedKey = ""
            currentResolvedMode = null
            _lyricsState.value = LyricsState()
            return
        }

        val trackKey = LrcParser.buildTrackKey(media.artist, media.title)
        val matchingInline = inline?.takeIf { payload ->
            payloadMatchesTrack(payload, media)
        }
        val modeChanged = mode != currentResolvedMode

        if (mode == LyricSourceMode.MEDIASESSION && hasInlineContent(matchingInline)) {
            val inlinePayload = matchingInline!!
            val inlineLines = if (inlinePayload.lines.isNotEmpty()) {
                inlinePayload.lines
            } else {
                listOf(
                    LyricLine(
                        timeMs = media.positionMs,
                        text = inlinePayload.currentLineText.orEmpty()
                    )
                )
            }

            if (modeChanged ||
                _lyricsState.value.source != LyricsSource.MEDIA_SESSION ||
                _lyricsState.value.trackKey != trackKey ||
                _lyricsState.value.lines != inlineLines
            ) {
                resolveJob?.cancel()
                currentResolvedKey = trackKey
                currentResolvedMode = mode
                val pos = mediaController.getInterpolatedPositionMs()
                _lyricsState.value = LyricsState(
                    trackKey = trackKey,
                    lines = inlineLines,
                    activeLineIndex = LrcParser.findActiveLineIndex(inlineLines, pos),
                    positionMs = pos,
                    source = LyricsSource.MEDIA_SESSION,
                    isLoading = false
                )

                // Persist raw LRC if provided so future offline plays have it too
                val rawLrc = inlinePayload.rawLrc
                if (!rawLrc.isNullOrBlank()) {
                    scope.launch(Dispatchers.IO) {
                        runCatching {
                            lyricsDao.upsert(
                                LyricsEntity(
                                    trackKey = trackKey,
                                    artist = media.artist,
                                    title = media.title,
                                    rawLrc = rawLrc,
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                        }
                    }
                }
            }
        } else if (trackKey != currentResolvedKey || modeChanged) {
            currentResolvedKey = trackKey
            currentResolvedMode = mode
            resolveLyricsForTrack(media, matchingInline, mode, bypassCache = false)
        }

        if (media.isPlaying) {
            startTickerIfNeeded()
        } else {
            stopTicker()
            val pos = media.positionMs
            val current = _lyricsState.value
            _lyricsState.value = current.copy(
                positionMs = pos,
                activeLineIndex = LrcParser.findActiveLineIndex(current.lines, pos)
            )
        }
    }

    private fun resolveLyricsForTrack(
        media: MediaState,
        inline: InlineLyricsPayload?,
        mode: LyricSourceMode,
        bypassCache: Boolean
    ) {
        val trackKey = LrcParser.buildTrackKey(media.artist, media.title)
        resolveJob?.cancel()
        resolveJob = scope.launch(Dispatchers.IO) {
            _lyricsState.value = _lyricsState.value.copy(
                trackKey = trackKey,
                lines = emptyList(),
                activeLineIndex = -1,
                isLoading = true,
                errorMessage = null
            )

            // Tier 1 re-check (only prioritized when MEDIASESSION mode is active)
            if (mode == LyricSourceMode.MEDIASESSION && inline != null && inline.lines.isNotEmpty()) {
                val pos = mediaController.getInterpolatedPositionMs()
                _lyricsState.value = LyricsState(
                    trackKey = trackKey,
                    lines = inline.lines,
                    activeLineIndex = LrcParser.findActiveLineIndex(inline.lines, pos),
                    positionMs = pos,
                    source = LyricsSource.MEDIA_SESSION,
                    isLoading = false
                )
                return@launch
            }

            // Tier 2: Room offline cache
            if (!bypassCache) {
                val cached = runCatching { lyricsDao.getByKey(trackKey) }.getOrNull()
                if (cached != null) {
                    val parsed = LrcParser.parseSynced(cached.rawLrc)
                    if (parsed.isNotEmpty()) {
                        val pos = mediaController.getInterpolatedPositionMs()
                        _lyricsState.value = LyricsState(
                            trackKey = trackKey,
                            lines = parsed,
                            activeLineIndex = LrcParser.findActiveLineIndex(parsed, pos),
                            positionMs = pos,
                            source = LyricsSource.LOCAL_CACHE,
                            isLoading = false
                        )
                        return@launch
                    }
                }
            }

            // Tier 3: LRCLIB API fallback
            val durationSec = (media.durationMs / 1000L).toInt().takeIf { it > 0 }
            val response = runCatching {
                lrclibApi.getLyrics(
                    artistName = media.artist,
                    trackName = media.title,
                    durationSeconds = durationSec
                )
            }.getOrNull() ?: runCatching {
                val query = listOf(media.artist, media.title)
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                if (query.isBlank()) null
                else lrclibApi.searchLyrics(query).firstOrNull { !it.syncedLyrics.isNullOrBlank() }
            }.getOrNull()

            if (currentResolvedKey != trackKey || currentResolvedMode != mode) return@launch

            val syncedRaw = response?.syncedLyrics?.takeIf { it.isNotBlank() }
            if (syncedRaw != null) {
                val parsed = LrcParser.parseSynced(syncedRaw)
                if (parsed.isNotEmpty()) {
                    runCatching {
                        lyricsDao.upsert(
                            LyricsEntity(
                                trackKey = trackKey,
                                artist = media.artist,
                                title = media.title,
                                rawLrc = syncedRaw,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    }
                    val pos = mediaController.getInterpolatedPositionMs()
                    _lyricsState.value = LyricsState(
                        trackKey = trackKey,
                        lines = parsed,
                        activeLineIndex = LrcParser.findActiveLineIndex(parsed, pos),
                        positionMs = pos,
                        source = LyricsSource.LRCLIB_API,
                        isLoading = false
                    )
                    return@launch
                }
            }

            // No synced lyrics found; check plain lyrics fallback
            val plainRaw = response?.plainLyrics?.takeIf { it.isNotBlank() }
            if (plainRaw != null) {
                val plainLines = plainRaw.lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .mapIndexed { idx, line -> LyricLine(timeMs = idx * 4_000L, text = line) }
                    .toList()
                val pos = mediaController.getInterpolatedPositionMs()
                _lyricsState.value = LyricsState(
                    trackKey = trackKey,
                    lines = plainLines,
                    activeLineIndex = LrcParser.findActiveLineIndex(plainLines, pos),
                    positionMs = pos,
                    source = LyricsSource.LRCLIB_API,
                    isLoading = false
                )
            } else {
                _lyricsState.value = LyricsState(
                    trackKey = trackKey,
                    lines = emptyList(),
                    activeLineIndex = -1,
                    positionMs = mediaController.getInterpolatedPositionMs(),
                    source = LyricsSource.NONE,
                    isLoading = false,
                    errorMessage = "Lirik sinkron belum tersedia"
                )
            }
        }
    }

    private fun hasInlineContent(inline: InlineLyricsPayload?): Boolean {
        return inline != null && (inline.lines.isNotEmpty() || !inline.currentLineText.isNullOrBlank())
    }

    private fun startTickerIfNeeded() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch(Dispatchers.Default) {
            var lastSyncCheckMs = 0L
            var localPosMs = mediaController.getInterpolatedPositionMs()

            while (isActive) {
                val media = mediaController.mediaState.value
                if (!media.isPlaying || !media.hasActiveSession) break

                val reportedPosMs = mediaController.getInterpolatedPositionMs()
                val now = System.currentTimeMillis()
                // Drift correction against PlaybackState position
                if (abs(localPosMs - reportedPosMs) > DRIFT_THRESHOLD_MS ||
                    now - lastSyncCheckMs >= DRIFT_SYNC_INTERVAL_MS
                ) {
                    localPosMs = reportedPosMs
                    lastSyncCheckMs = now
                } else {
                    localPosMs += (TICK_INTERVAL_MS * media.playbackSpeed).toLong()
                    if (media.durationMs > 0L) {
                        localPosMs = localPosMs.coerceAtMost(media.durationMs)
                    }
                }

                val current = _lyricsState.value
                val newIndex = LrcParser.findActiveLineIndex(current.lines, localPosMs)
                if (current.positionMs != localPosMs || current.activeLineIndex != newIndex) {
                    _lyricsState.value = current.copy(
                        positionMs = localPosMs,
                        activeLineIndex = newIndex
                    )
                }

                delay(TICK_INTERVAL_MS)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun payloadMatchesTrack(payload: InlineLyricsPayload, media: MediaState): Boolean {
        if (payload.packageName.isNotBlank() &&
            media.packageName.isNotBlank() &&
            payload.packageName != media.packageName
        ) {
            return false
        }
        if (payload.title.isBlank()) return true
        return payload.title.equals(media.title, ignoreCase = true)
    }

    companion object {
        private const val TICK_INTERVAL_MS = 100L
        private const val DRIFT_THRESHOLD_MS = 350L
        private const val DRIFT_SYNC_INTERVAL_MS = 2_000L
    }
}
