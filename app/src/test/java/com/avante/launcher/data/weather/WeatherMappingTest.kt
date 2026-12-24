package com.avante.launcher.data.weather

import com.avante.launcher.data.model.AppLanguage
import com.avante.launcher.data.model.WeatherCondition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherMappingTest {

    @Test
    fun `refresh interval is one hour`() {
        assertEquals(60 * 60 * 1000L, WeatherRepository.REFRESH_INTERVAL_MS)
    }

    @Test
    fun `BmkgRegionResolver resolves Indonesian regions and returns null internationally`() {
        assertTrue(BmkgRegionResolver.isInIndonesia(-6.3450, 106.5650))
        assertTrue(BmkgRegionResolver.isInIndonesia(-6.1754, 106.8272))
        assertFalse(BmkgRegionResolver.isInIndonesia(35.6762, 139.6503)) // Tokyo
        assertFalse(BmkgRegionResolver.isInIndonesia(51.5074, -0.1278)) // London

        assertEquals("32.01.20.2006", BmkgRegionResolver.resolveAdm4(-6.3450, 106.5650))
        assertEquals("Parung Panjang", BmkgRegionResolver.resolveEntry(-6.3450, 106.5650)?.name)

        assertEquals("31.71.01.1001", BmkgRegionResolver.resolveAdm4(-6.1754, 106.8272))
        assertEquals("Jakarta Pusat", BmkgRegionResolver.resolveEntry(-6.1754, 106.8272)?.name)

        assertEquals("32.73.02.1005", BmkgRegionResolver.resolveAdm4(-6.9175, 107.6191))
        assertEquals("51.71.01.1001", BmkgRegionResolver.resolveAdm4(-8.6705, 115.2126))

        assertNull(BmkgRegionResolver.resolveAdm4(35.6762, 139.6503)) // Tokyo
        assertNull(BmkgRegionResolver.resolveEntry(35.6762, 139.6503))
        assertNull(BmkgRegionResolver.resolveAdm4(51.5074, -0.1278)) // London
        assertNull(BmkgRegionResolver.resolveEntry(51.5074, -0.1278))
    }

    @Test
    fun `mapBmkgCodeToCondition maps BMKG codes and description fallbacks accurately`() {
        listOf(0, 1, 2).forEach { code ->
            assertEquals(WeatherCondition.SUNNY, WeatherRepository.mapBmkgCodeToCondition(code))
        }
        listOf(3, 4, 5, 10, 45).forEach { code ->
            assertEquals(WeatherCondition.CLOUDY, WeatherRepository.mapBmkgCodeToCondition(code))
        }
        listOf(60, 61, 63, 80, 95, 97).forEach { code ->
            assertEquals(WeatherCondition.RAIN, WeatherRepository.mapBmkgCodeToCondition(code))
        }

        // Unknown code falls back to description text
        assertEquals(WeatherCondition.RAIN, WeatherRepository.mapBmkgCodeToCondition(999, "Hujan Ringan"))
        assertEquals(WeatherCondition.SUNNY, WeatherRepository.mapBmkgCodeToCondition(999, "Cerah"))
        assertEquals(WeatherCondition.CLOUDY, WeatherRepository.mapBmkgCodeToCondition(999, "Berawan"))
    }

    @Test
    fun `mapBmkgCodeToLabel returns expected Indonesian and English labels`() {
        assertEquals("Cerah", WeatherRepository.mapBmkgCodeToLabel(0, AppLanguage.INDONESIAN))
        assertEquals("Cerah Berawan", WeatherRepository.mapBmkgCodeToLabel(1, AppLanguage.INDONESIAN))
        assertEquals("Berawan", WeatherRepository.mapBmkgCodeToLabel(3, AppLanguage.INDONESIAN))
        assertEquals("Berawan Tebal", WeatherRepository.mapBmkgCodeToLabel(4, AppLanguage.INDONESIAN))
        assertEquals("Berkabut", WeatherRepository.mapBmkgCodeToLabel(45, AppLanguage.INDONESIAN))
        assertEquals("Hujan Ringan", WeatherRepository.mapBmkgCodeToLabel(60, AppLanguage.INDONESIAN))
        assertEquals("Hujan Sedang", WeatherRepository.mapBmkgCodeToLabel(61, AppLanguage.INDONESIAN))
        assertEquals("Hujan Lebat", WeatherRepository.mapBmkgCodeToLabel(63, AppLanguage.INDONESIAN))
        assertEquals("Hujan Petir", WeatherRepository.mapBmkgCodeToLabel(95, AppLanguage.INDONESIAN))

        assertEquals("Clear", WeatherRepository.mapBmkgCodeToLabel(0, AppLanguage.ENGLISH))
        assertEquals("Partly Cloudy", WeatherRepository.mapBmkgCodeToLabel(1, AppLanguage.ENGLISH))
        assertEquals("Mostly Cloudy", WeatherRepository.mapBmkgCodeToLabel(3, AppLanguage.ENGLISH))
        assertEquals("Overcast", WeatherRepository.mapBmkgCodeToLabel(4, AppLanguage.ENGLISH))
        assertEquals("Foggy", WeatherRepository.mapBmkgCodeToLabel(45, AppLanguage.ENGLISH))
        assertEquals("Light Rain", WeatherRepository.mapBmkgCodeToLabel(60, AppLanguage.ENGLISH))
        assertEquals("Moderate Rain", WeatherRepository.mapBmkgCodeToLabel(61, AppLanguage.ENGLISH))
        assertEquals("Heavy Rain", WeatherRepository.mapBmkgCodeToLabel(63, AppLanguage.ENGLISH))
        assertEquals("Thunderstorm", WeatherRepository.mapBmkgCodeToLabel(95, AppLanguage.ENGLISH))
    }

    @Test
    fun `estimateBmkgPrecipProbability maps BMKG codes and cloud cover cleanly`() {
        assertEquals(90, WeatherRepository.estimateBmkgPrecipProbability(95, 100))
        assertEquals(85, WeatherRepository.estimateBmkgPrecipProbability(63, null))
        assertEquals(75, WeatherRepository.estimateBmkgPrecipProbability(61, 80))
        assertEquals(65, WeatherRepository.estimateBmkgPrecipProbability(60, 70))
        assertEquals(35, WeatherRepository.estimateBmkgPrecipProbability(4, null))
        assertEquals(40, WeatherRepository.estimateBmkgPrecipProbability(4, 100))
        assertEquals(25, WeatherRepository.estimateBmkgPrecipProbability(3, null))
        assertEquals(28, WeatherRepository.estimateBmkgPrecipProbability(3, 80))
        assertEquals(15, WeatherRepository.estimateBmkgPrecipProbability(1, null))
        assertEquals(5, WeatherRepository.estimateBmkgPrecipProbability(0, null))
    }

    @Test
    fun `formatBmkgLocationName strips administrative prefixes cleanly`() {
        assertEquals(
            "Jakarta Pusat / Gambir",
            WeatherRepository.formatBmkgLocationName(
                BmkgLocationDto(kotkab = "Kota Adm. Jakarta Pusat", kecamatan = "Gambir")
            )
        )
        assertEquals(
            "Bogor / Parung Panjang",
            WeatherRepository.formatBmkgLocationName(
                BmkgLocationDto(kotkab = "Kabupaten Bogor", kecamatan = "Parung Panjang")
            )
        )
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
