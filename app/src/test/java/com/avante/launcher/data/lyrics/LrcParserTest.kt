package com.avante.launcher.data.lyrics

import com.avante.launcher.data.model.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    @Test
    fun `parseSynced handles centiseconds mm ss xx`() {
        val raw = """
            [00:05.25]First line
            [01:23.45]Second line
        """.trimIndent()

        val result = LrcParser.parseSynced(raw)

        assertEquals(
            listOf(
                LyricLine(5_250L, "First line"),
                LyricLine(83_450L, "Second line")
            ),
            result
        )
    }

    @Test
    fun `parseSynced handles milliseconds mm ss xxx and single tenth`() {
        val raw = """
            [00:02.5]Tenth second
            [00:12.345]Three digit millis
            [02:00]Exact minute
        """.trimIndent()

        val result = LrcParser.parseSynced(raw)

        assertEquals(
            listOf(
                LyricLine(2_500L, "Tenth second"),
                LyricLine(12_345L, "Three digit millis"),
                LyricLine(120_000L, "Exact minute")
            ),
            result
        )
    }

    @Test
    fun `parseSynced expands multi timestamp lines and sorts chronologically`() {
        val raw = """
            [ti:Test Song]
            [ar:Test Artist]
            [00:45.00]Verse two
            [00:10.00][01:20.50]Chorus line
            [00:05.00]
            [00:25.10]Verse one
        """.trimIndent()

        val result = LrcParser.parseSynced(raw)

        assertEquals(
            listOf(
                LyricLine(10_000L, "Chorus line"),
                LyricLine(25_100L, "Verse one"),
                LyricLine(45_000L, "Verse two"),
                LyricLine(80_500L, "Chorus line")
            ),
            result
        )
    }

    @Test
    fun `parseSynced applies offset tag and clamps at zero`() {
        val raw = """
            [offset:-1500]
            [00:01.00]Early line
            [00:03.00]Shifted line
        """.trimIndent()

        val result = LrcParser.parseSynced(raw)

        assertEquals(
            listOf(
                LyricLine(0L, "Early line"),
                LyricLine(1_500L, "Shifted line")
            ),
            result
        )
    }

    @Test
    fun `parseSynced returns empty list for blank or unsynced input`() {
        assertTrue(LrcParser.parseSynced("").isEmpty())
        assertTrue(LrcParser.parseSynced("   \n  ").isEmpty())
        assertTrue(LrcParser.parseSynced("Plain text without timestamps").isEmpty())
    }

    @Test
    fun `findActiveLineIndex binary searches position correctly`() {
        val lines = listOf(
            LyricLine(5_000L, "Line 0"),
            LyricLine(12_000L, "Line 1"),
            LyricLine(20_000L, "Line 2"),
            LyricLine(35_000L, "Line 3")
        )

        assertEquals(-1, LrcParser.findActiveLineIndex(emptyList(), 10_000L))
        assertEquals(-1, LrcParser.findActiveLineIndex(lines, 0L))
        assertEquals(-1, LrcParser.findActiveLineIndex(lines, 4_999L))
        assertEquals(0, LrcParser.findActiveLineIndex(lines, 5_000L))
        assertEquals(0, LrcParser.findActiveLineIndex(lines, 11_999L))
        assertEquals(1, LrcParser.findActiveLineIndex(lines, 12_000L))
        assertEquals(2, LrcParser.findActiveLineIndex(lines, 28_500L))
        assertEquals(3, LrcParser.findActiveLineIndex(lines, 35_000L))
        assertEquals(3, LrcParser.findActiveLineIndex(lines, 99_999L))
    }

    @Test
    fun `buildTrackKey normalizes whitespace and case deterministically`() {
        val keyA = LrcParser.buildTrackKey("  Tulus ", " Hati-Hati di Jalan  ")
        val keyB = LrcParser.buildTrackKey("tulus", "hati-hati di jalan")
        val keyDifferent = LrcParser.buildTrackKey("Hati-Hati di Jalan", "Tulus")

        assertEquals(40, keyA.length)
        assertTrue(keyA.all { it in '0'..'9' || it in 'a'..'f' })
        assertEquals(keyA, keyB)
        assertNotEquals(keyA, keyDifferent)
    }
}
