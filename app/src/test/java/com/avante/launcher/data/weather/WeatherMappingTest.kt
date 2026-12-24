package com.avante.launcher.data.weather

import com.avante.launcher.data.model.WeatherCondition
import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherMappingTest {

    @Test
    fun `mapWmoToCondition maps 0 to 2 as SUNNY`() {
        for (code in 0..2) {
            assertEquals("Expected SUNNY for WMO $code", WeatherCondition.SUNNY, WeatherRepository.mapWmoToCondition(code))
        }
    }

    @Test
    fun `mapWmoToCondition maps 3 to 48 as CLOUDY`() {
        for (code in 3..48) {
            assertEquals("Expected CLOUDY for WMO $code", WeatherCondition.CLOUDY, WeatherRepository.mapWmoToCondition(code))
        }
    }

    @Test
    fun `mapWmoToCondition maps 51 to 99 as RAIN`() {
        val rainCodes = listOf(51, 53, 55, 57, 61, 63, 65, 67, 71, 75, 80, 81, 82, 95, 96, 99)
        rainCodes.forEach { code ->
            assertEquals("Expected RAIN for WMO $code", WeatherCondition.RAIN, WeatherRepository.mapWmoToCondition(code))
        }
    }

    @Test
    fun `mapWmoToLabel returns expected Indonesian labels`() {
        assertEquals("Cerah", WeatherRepository.mapWmoToLabel(0))
        assertEquals("Cerah Berawan", WeatherRepository.mapWmoToLabel(1))
        assertEquals("Cerah Berawan", WeatherRepository.mapWmoToLabel(2))
        assertEquals("Berawan Teduh", WeatherRepository.mapWmoToLabel(3))
        assertEquals("Berkabut", WeatherRepository.mapWmoToLabel(45))
        assertEquals("Gerimis", WeatherRepository.mapWmoToLabel(53))
        assertEquals("Hujan Ringan", WeatherRepository.mapWmoToLabel(61))
        assertEquals("Hujan Ringan", WeatherRepository.mapWmoToLabel(80))
        assertEquals("Hujan Petir", WeatherRepository.mapWmoToLabel(95))
    }
}
