package com.avante.launcher.data.model

import android.graphics.Bitmap

/**
 * Immutable snapshot of the active media session (prioritizing BitChord).
 */
data class MediaState(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val packageName: String = "",
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val playbackSpeed: Float = 1f,
    val isPlaying: Boolean = false,
    val albumArt: Bitmap? = null,
    val accentColorLight: Int? = null,
    val accentColorDark: Int? = null,
    val hasActiveSession: Boolean = false,
    val isDemo: Boolean = false,
    val lastUpdatedElapsedRealtimeMs: Long = 0L
)

/**
 * Single timestamped lyric line parsed from LRC or received from MediaSession.
 */
data class LyricLine(
    val timeMs: Long,
    val text: String
)

/**
 * Origin of currently displayed lyrics.
 */
enum class LyricsSource(val badgeLabel: String) {
    MEDIA_SESSION("MediaSession"),
    LOCAL_CACHE("Cache Lokal"),
    LRCLIB_API("Fallback LRC"),
    DEMO("Demo"),
    NONE("Tidak ada lirik")
}

/**
 * Immutable lyrics playback state for inline and fullscreen lyrics views.
 */
data class LyricsState(
    val trackKey: String = "",
    val lines: List<LyricLine> = emptyList(),
    val activeLineIndex: Int = -1,
    val positionMs: Long = 0L,
    val source: LyricsSource = LyricsSource.NONE,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)
