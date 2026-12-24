package com.avante.launcher.data.location

import com.avante.launcher.data.model.SpeedState
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.roundToInt

class SpeedMathTest {

    private class SpeedFilterSimulator(
        private val alpha: Float = 0.45f,
        private val deadbandKmh: Float = 2.5f,
        private val maxSpeedKmh: Float = GpsSpeedRepository.MAX_SPEED_KMH
    ) {
        private var initialized = false
        private var filteredKmh = 0f

        fun update(rawMetersPerSecond: Float): Int {
            val rawKmh = (rawMetersPerSecond * 3.6f).coerceIn(0f, maxSpeedKmh)
            filteredKmh = if (!initialized) {
                initialized = true
                rawKmh
            } else {
                (alpha * rawKmh + (1f - alpha) * filteredKmh).coerceIn(0f, maxSpeedKmh)
            }
            val display = if (filteredKmh < deadbandKmh) 0f else filteredKmh.coerceAtMost(maxSpeedKmh)
            return display.roundToInt()
        }

        fun currentFiltered(): Float = filteredKmh
    }

    @Test
    fun `deadband suppresses GPS drift below 2_5 kmh to zero`() {
        val sim = SpeedFilterSimulator()
        // 0.6 m/s = 2.16 km/h (< 2.5 km/h deadband)
        assertEquals(0, sim.update(0.6f))
        // 0.69 m/s = 2.484 km/h (< 2.5 km/h deadband)
        assertEquals(0, sim.update(0.69f))
    }

    @Test
    fun `low pass filter smooths step jump with alpha 0_45`() {
        val sim = SpeedFilterSimulator()
        // First sample seeds filter directly: 10 m/s = 36 km/h
        assertEquals(36, sim.update(10f))
        assertEquals(36f, sim.currentFiltered(), 0.001f)

        // Second sample: 20 m/s = 72 km/h -> 0.45 * 72 + 0.55 * 36 = 52.2 km/h
        assertEquals(52, sim.update(20f))
        assertEquals(52.2f, sim.currentFiltered(), 0.001f)

        // Third sample: 20 m/s = 72 km/h -> 0.45 * 72 + 0.55 * 52.2 = 61.11 km/h
        assertEquals(61, sim.update(20f))
        assertEquals(61.11f, sim.currentFiltered(), 0.001f)
    }

    @Test
    fun `deadband boundary transitions cleanly at 2_5 kmh`() {
        val sim = SpeedFilterSimulator()
        // 2.5 km/h = 2.5 / 3.6 m/s -> not < 2.5 -> rounds to 3
        val atThreshold = sim.update(2.5f / 3.6f)
        assertEquals(3, atThreshold)

        // Drops below 2.5 km/h after filtering
        sim.update(0f) // 0.55 * 2.5 = 1.375 < 2.5 -> 0
        assertEquals(0, sim.update(0f))
    }

    @Test
    fun `bearingToIndonesianCardinal maps all 8 winds and wraparound angles`() {
        assertEquals("Utara", GpsSpeedRepository.bearingToIndonesianCardinal(0f))
        assertEquals("Utara", GpsSpeedRepository.bearingToIndonesianCardinal(22.4f))
        assertEquals("Timur Laut", GpsSpeedRepository.bearingToIndonesianCardinal(22.5f))
        assertEquals("Timur Laut", GpsSpeedRepository.bearingToIndonesianCardinal(45f))
        assertEquals("Timur", GpsSpeedRepository.bearingToIndonesianCardinal(90f))
        assertEquals("Tenggara", GpsSpeedRepository.bearingToIndonesianCardinal(135f))
        assertEquals("Selatan", GpsSpeedRepository.bearingToIndonesianCardinal(180f))
        assertEquals("Barat Daya", GpsSpeedRepository.bearingToIndonesianCardinal(225f))
        assertEquals("Barat", GpsSpeedRepository.bearingToIndonesianCardinal(270f))
        assertEquals("Barat Laut", GpsSpeedRepository.bearingToIndonesianCardinal(315f))
        assertEquals("Utara", GpsSpeedRepository.bearingToIndonesianCardinal(337.5f))
        assertEquals("Utara", GpsSpeedRepository.bearingToIndonesianCardinal(360f))
        assertEquals("Barat", GpsSpeedRepository.bearingToIndonesianCardinal(-90f))
        assertEquals("Timur Laut", GpsSpeedRepository.bearingToIndonesianCardinal(405f))
    }

    @Test
    fun `speedState defaults match headunit initial contract`() {
        val defaults = SpeedState()
        assertEquals(0, defaults.speedKmh)
        assertEquals("Utara", defaults.headingCardinal)
        assertEquals(0f, defaults.tripKm, 0.0001f)
    }

    @Test
    fun `speed constants and filter clamp at 160 kmh ceiling`() {
        assertEquals(160f, GpsSpeedRepository.MAX_SPEED_KMH, 0.001f)
        assertEquals(160, GpsSpeedRepository.MAX_SPEED_KMH_INT)

        val sim = SpeedFilterSimulator()
        // 55 m/s = 198 km/h -> clamped to 160 km/h
        assertEquals(160, sim.update(55f))
        assertEquals(160f, sim.currentFiltered(), 0.001f)
    }
}
