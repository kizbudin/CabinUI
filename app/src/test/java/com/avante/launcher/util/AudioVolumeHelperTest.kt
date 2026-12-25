package com.avante.launcher.util

import com.avante.launcher.data.model.VolumeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun `resolveStateAfterWrite updates state only when write succeeds`() {
        val initial = VolumeState(
            percentage = 90,
            isMuted = false,
            lastNonZeroPercentage = 90,
            canWriteSettings = true,
            brightness = 128
        )

        val updated = AudioVolumeHelper.resolveStateAfterWrite(
            current = initial,
            targetPct = 45,
            lastNonZeroPct = 45,
            writeSucceeded = true
        )
        assertEquals(45, updated.percentage)
        assertFalse(updated.isMuted)
        assertEquals(45, updated.lastNonZeroPercentage)
        assertTrue(updated.canWriteSettings)
        assertEquals(128, updated.brightness)

        val muted = AudioVolumeHelper.resolveStateAfterWrite(
            current = updated,
            targetPct = 0,
            lastNonZeroPct = 45,
            writeSucceeded = true
        )
        assertEquals(0, muted.percentage)
        assertTrue(muted.isMuted)
        assertEquals(45, muted.lastNonZeroPercentage)
    }

    @Test
    fun `resolveStateAfterWrite does not optimistically update state when write fails`() {
        val initial = VolumeState(
            percentage = 90,
            isMuted = false,
            lastNonZeroPercentage = 90,
            canWriteSettings = true,
            brightness = 128
        )

        val afterFailedWrite = AudioVolumeHelper.resolveStateAfterWrite(
            current = initial,
            targetPct = 20,
            lastNonZeroPct = 20,
            writeSucceeded = false
        )
        assertEquals(initial, afterFailedWrite)
        assertEquals(90, afterFailedWrite.percentage)
        assertFalse(afterFailedWrite.isMuted)
    }

    @Test
    fun `shouldTriggerMuteTransition detects entering and leaving mute`() {
        assertEquals(
            true,
            AudioVolumeHelper.shouldTriggerMuteTransition(wasMuted = false, isNowMuted = true)
        )
        assertEquals(
            false,
            AudioVolumeHelper.shouldTriggerMuteTransition(wasMuted = true, isNowMuted = false)
        )
    }

    @Test
    fun `shouldTriggerMuteTransition returns null when mute state is unchanged`() {
        assertNull(
            AudioVolumeHelper.shouldTriggerMuteTransition(wasMuted = false, isNowMuted = false)
        )
        assertNull(
            AudioVolumeHelper.shouldTriggerMuteTransition(wasMuted = true, isNowMuted = true)
        )
    }

    @Test
    fun `constants preserve HCN amplifier key and 150ms echo guard`() {
        assertEquals("hcnhw/audio_amp_percentage", AudioVolumeHelper.HCN_AUDIO_AMP_KEY)
        assertEquals(150L, AudioVolumeHelper.LOCAL_WRITE_ECHO_WINDOW_MS)
    }
}
