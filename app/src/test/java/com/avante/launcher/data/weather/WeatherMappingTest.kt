package com.avante.launcher.data.weather

import com.avante.launcher.data.model.WeatherCondition
import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherMappingTest {

    @Test
    fun `refresh interval is one hour`() {
        assertEquals(60 * 60 * 1000L, WeatherRepository.REFRESH_INTERVAL_MS)
    }

    @Test
    fun `mapMetSymbolToCondition maps clear, fair, and partly cloudy as SUNNY`() {
        val sunnySymbols = listOf(
            "clearsky_day",
            "clearsky_night",
            "clearsky_polartwilight",
            "fair_day",
            "fair_night",
            "partlycloudy_day",
            "partlycloudy_night"
        )
        sunnySymbols.forEach { symbol ->
            assertEquals(
                "Expected SUNNY for $symbol",
                WeatherCondition.SUNNY,
                WeatherRepository.mapMetSymbolToCondition(symbol)
            )
        }
    }

    @Test
    fun `mapMetSymbolToCondition maps cloudy and fog as CLOUDY`() {
        val cloudySymbols = listOf("cloudy", "fog", "CLOUDY", "FOG")
        cloudySymbols.forEach { symbol ->
            assertEquals(
                "Expected CLOUDY for $symbol",
                WeatherCondition.CLOUDY,
                WeatherRepository.mapMetSymbolToCondition(symbol)
            )
        }
    }

    @Test
    fun `mapMetSymbolToCondition maps precipitation and thunder symbols as RAIN`() {
        val rainSymbols = listOf(
            "lightrain",
            "rain",
            "heavyrain",
            "lightrainshowers_day",
            "rainshowers_night",
            "heavyrainshowers_day",
            "lightrainandthunder",
            "rainandthunder",
            "heavyrainshowersandthunder_day",
            "drizzle",
            "lightsleet",
            "sleet",
            "heavysleet",
            "lightsnow",
            "snow",
            "heavysnow"
        )
        rainSymbols.forEach { symbol ->
            assertEquals(
                "Expected RAIN for $symbol",
                WeatherCondition.RAIN,
                WeatherRepository.mapMetSymbolToCondition(symbol)
            )
        }
    }

    @Test
    fun `mapMetSymbolToLabel returns expected Indonesian labels`() {
        assertEquals("Cerah", WeatherRepository.mapMetSymbolToLabel("clearsky_day"))
        assertEquals("Cerah", WeatherRepository.mapMetSymbolToLabel("clearsky_night"))
        assertEquals("Cerah Berawan", WeatherRepository.mapMetSymbolToLabel("fair_day"))
        assertEquals("Cerah Berawan", WeatherRepository.mapMetSymbolToLabel("partlycloudy_day"))
        assertEquals("Berawan Teduh", WeatherRepository.mapMetSymbolToLabel("cloudy"))
        assertEquals("Berkabut", WeatherRepository.mapMetSymbolToLabel("fog"))
        assertEquals("Gerimis", WeatherRepository.mapMetSymbolToLabel("drizzle"))
        assertEquals("Hujan Ringan", WeatherRepository.mapMetSymbolToLabel("lightrain"))
        assertEquals("Hujan Ringan", WeatherRepository.mapMetSymbolToLabel("rainshowers_day"))
        assertEquals("Hujan Deras", WeatherRepository.mapMetSymbolToLabel("heavyrain"))
        assertEquals("Hujan Deras", WeatherRepository.mapMetSymbolToLabel("heavyrainshowers_night"))
        assertEquals("Hujan Petir", WeatherRepository.mapMetSymbolToLabel("rainandthunder"))
        assertEquals("Hujan Petir", WeatherRepository.mapMetSymbolToLabel("heavyrainshowersandthunder_day"))
    }

    @Test
    fun `estimatePrecipProbability prioritizes measured precipitation thresholds`() {
        assertEquals(90, WeatherRepository.estimatePrecipProbability("lightrain", 2.0))
        assertEquals(90, WeatherRepository.estimatePrecipProbability("heavyrain", 5.4))
        assertEquals(75, WeatherRepository.estimatePrecipProbability("lightrain", 0.31))
        assertEquals(75, WeatherRepository.estimatePrecipProbability("rain", 1.99))
        assertEquals(55, WeatherRepository.estimatePrecipProbability("cloudy", 0.05))
        assertEquals(55, WeatherRepository.estimatePrecipProbability("lightrain", 0.3))
    }

    @Test
    fun `estimatePrecipProbability falls back to symbol heuristics when precip is zero or null`() {
        assertEquals(85, WeatherRepository.estimatePrecipProbability("rainandthunder", null))
        assertEquals(85, WeatherRepository.estimatePrecipProbability("heavyrain", 0.0))
        assertEquals(65, WeatherRepository.estimatePrecipProbability("lightrain", null))
        assertEquals(65, WeatherRepository.estimatePrecipProbability("rainshowers_day", 0.0))
        assertEquals(50, WeatherRepository.estimatePrecipProbability("drizzle", null))
        assertEquals(25, WeatherRepository.estimatePrecipProbability("cloudy", 0.0))
        assertEquals(25, WeatherRepository.estimatePrecipProbability("fog", null))
        assertEquals(15, WeatherRepository.estimatePrecipProbability("partlycloudy_day", 0.0))
        assertEquals(10, WeatherRepository.estimatePrecipProbability("clearsky_day", 0.0))
        assertEquals(10, WeatherRepository.estimatePrecipProbability("fair_day", null))
    }
}
