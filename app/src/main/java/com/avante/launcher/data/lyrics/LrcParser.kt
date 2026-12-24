package com.avante.launcher.data.lyrics

import com.avante.launcher.data.model.LyricLine
import java.security.MessageDigest

/**
 * Pure Kotlin LRC parser supporting `[mm:ss.xx]`, `[mm:ss.xxx]`, `[mm:ss:xx]`,
 * `[mm:ss]`, multiple timestamps per line, and `[offset:ms]` metadata tags.
 */
object LrcParser {

    private val TIMESTAMP_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val OFFSET_REGEX = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)

    /**
     * Parses synced LRC text into a chronologically sorted list of [LyricLine].
     */
    fun parseSynced(rawLrc: String): List<LyricLine> {
        if (rawLrc.isBlank()) return emptyList()

        val offsetMs = OFFSET_REGEX.find(rawLrc)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
        val result = mutableListOf<LyricLine>()

        rawLrc.lineSequence().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) return@forEach

            val matches = TIMESTAMP_REGEX.findAll(trimmed).toList()
            if (matches.isEmpty()) return@forEach

            val lyricText = TIMESTAMP_REGEX.replace(trimmed, "").trim()
            if (lyricText.isEmpty()) return@forEach

            matches.forEach { match ->
                val minutes = match.groupValues[1].toLongOrNull() ?: return@forEach
                val seconds = match.groupValues[2].toLongOrNull() ?: return@forEach
                val fractionRaw = match.groupValues.getOrNull(3).orEmpty()
                val millis = when (fractionRaw.length) {
                    0 -> 0L
                    1 -> (fractionRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fractionRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fractionRaw.take(3).toLongOrNull() ?: 0L
                }
                val timestampMs = ((minutes * 60_000L) + (seconds * 1_000L) + millis + offsetMs)
                    .coerceAtLeast(0L)
                result.add(LyricLine(timeMs = timestampMs, text = lyricText))
            }
        }

        return result.sortedBy { it.timeMs }
    }

    /**
     * Binary-searches the active lyric line index for [positionMs].
     * Returns -1 if [positionMs] precedes the first timestamp or [lines] is empty.
     */
    fun findActiveLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        if (positionMs < lines.first().timeMs) return -1

        var low = 0
        var high = lines.lastIndex
        var active = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timeMs <= positionMs) {
                active = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return active
    }

    /**
     * Computes deterministic SHA-1 cache key for `"artist|title"`.
     */
    fun buildTrackKey(artist: String, title: String): String {
        val normalized = "${artist.trim().lowercase()}|${title.trim().lowercase()}"
        val digest = MessageDigest.getInstance("SHA-1")
            .digest(normalized.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
