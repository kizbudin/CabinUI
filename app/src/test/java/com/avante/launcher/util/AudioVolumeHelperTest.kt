package com.avante.launcher.util

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioVolumeHelperTest {

    @Test
    fun `clampPercentage clamps values to 0 through 100`() {
        assertEquals(0, AudioVolumeHelper.clampPercentage(-25))
        assertEquals(0, AudioVolumeHelper.clampPercentage(0))
        assertEquals(42, AudioVolumeHelper.clampPercentage(42))
        assertEquals(100, AudioVolumeHelper.clampPercentage(100))
        assertEquals(100, AudioVolumeHelper.clampPercentage(140))
    }

    @Test
    fun `computeMuteToggle mutes from non-zero volume and saves current level`() {
        val (target, saved) = AudioVolumeHelper.computeMuteToggle(
            currentPct = 65,
            isMuted = false,
            lastNonZeroPct = 90
        )
        assertEquals(0, target)
        assertEquals(65, saved)
    }

    @Test
    fun `computeMuteToggle restores saved level when muted or at zero`() {
        val (targetFromMuted, savedFromMuted) = AudioVolumeHelper.computeMuteToggle(
            currentPct = 0,
            isMuted = true,
            lastNonZeroPct = 65
        )
        assertEquals(65, targetFromMuted)
        assertEquals(65, savedFromMuted)

        val (targetFromZero, savedFromZero) = AudioVolumeHelper.computeMuteToggle(
            currentPct = 0,
            isMuted = false,
            lastNonZeroPct = 75
        )
        assertEquals(75, targetFromZero)
        assertEquals(75, savedFromZero)
    }

    @Test
    fun `computeMuteToggle clamps out-of-range current and saved percentages`() {
        val (mutedTarget, mutedSaved) = AudioVolumeHelper.computeMuteToggle(
            currentPct = 150,
            isMuted = false,
            lastNonZeroPct = 40
        )
        assertEquals(0, mutedTarget)
        assertEquals(100, mutedSaved)

        val (restoredHigh, savedHigh) = AudioVolumeHelper.computeMuteToggle(
            currentPct = 0,
            isMuted = true,
            lastNonZeroPct = 180
        )
        assertEquals(100, restoredHigh)
        assertEquals(100, savedHigh)

        val (restoredLow, savedLow) = AudioVolumeHelper.computeMuteToggle(
            currentPct = -5,
            isMuted = false,
            lastNonZeroPct = 0
        )
        assertEquals(1, restoredLow)
        assertEquals(1, savedLow)
    }
}
