package com.avante.launcher.util

import com.avante.launcher.data.model.AppLanguage
import com.avante.launcher.data.model.GreetStyle
import com.avante.launcher.data.model.GreetingIconType
import com.avante.launcher.data.model.WeatherCondition
import com.avante.launcher.data.weather.WeatherRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar

class LocalizationTest {

    private fun calendarAt(year: Int, monthZeroBased: Int, dayOfMonth: Int, hourOfDay: Int = 9): Calendar {
        return GregorianCalendar(year, monthZeroBased, dayOfMonth, hourOfDay, 15, 0)
    }

    @Test
    fun `AppLanguage exposes expected tags and display names`() {
        assertEquals("id", AppLanguage.INDONESIAN.tag)
        assertEquals("Indonesia", AppLanguage.INDONESIAN.displayName)
        assertEquals("en", AppLanguage.ENGLISH.tag)
        assertEquals("English", AppLanguage.ENGLISH.displayName)
    }

    @Test
    fun `GreetingHelper outputs natural English greetings across all styles and periods`() {
        val morning = GreetingHelper.compute("Kizzie", GreetStyle.WARM, calendarAt(2026, Calendar.DECEMBER, 24, 7), AppLanguage.ENGLISH)
        assertEquals("Good morning, Kizzie", morning.greeting)
        assertEquals("Start your morning calm with warm coffee.", morning.subtitle)
        assertEquals(GreetingIconType.SUN, morning.iconType)

        val afternoon = GreetingHelper.compute("Kizzie", GreetStyle.WARM, calendarAt(2026, Calendar.DECEMBER, 24, 12), AppLanguage.ENGLISH)
        assertEquals("Good afternoon, Kizzie", afternoon.greeting)
        assertEquals("Time for a smooth, relaxed midday drive.", afternoon.subtitle)

        val evening = GreetingHelper.compute("Kizzie", GreetStyle.WARM, calendarAt(2026, Calendar.DECEMBER, 24, 16), AppLanguage.ENGLISH)
        assertEquals("Good evening, Kizzie", evening.greeting)
        assertEquals(GreetingIconType.SUNSET, evening.iconType)

        val night = GreetingHelper.compute("Kizzie", GreetStyle.WARM, calendarAt(2026, Calendar.DECEMBER, 24, 21), AppLanguage.ENGLISH)
        assertEquals("Good night, Kizzie", night.greeting)
        assertEquals(GreetingIconType.MOON, night.iconType)

        // SHORT style
        assertEquals("Morning, Kizzie", GreetingHelper.compute("Kizzie", GreetStyle.SHORT, calendarAt(2026, Calendar.DECEMBER, 24, 6), AppLanguage.ENGLISH).greeting)
        assertEquals("Afternoon, Kizzie", GreetingHelper.compute("Kizzie", GreetStyle.SHORT, calendarAt(2026, Calendar.DECEMBER, 24, 13), AppLanguage.ENGLISH).greeting)
        assertEquals("Evening, Kizzie", GreetingHelper.compute("Kizzie", GreetStyle.SHORT, calendarAt(2026, Calendar.DECEMBER, 24, 17), AppLanguage.ENGLISH).greeting)
        assertEquals("Night, Kizzie", GreetingHelper.compute("Kizzie", GreetStyle.SHORT, calendarAt(2026, Calendar.DECEMBER, 24, 23), AppLanguage.ENGLISH).greeting)

        // FORMAL style omits nickname
        val formalMorning = GreetingHelper.compute("Kizzie", GreetStyle.FORMAL, calendarAt(2026, Calendar.DECEMBER, 24, 8), AppLanguage.ENGLISH)
        assertEquals("Good morning", formalMorning.greeting)
        assertFalse(formalMorning.greeting.contains("Kizzie"))
        assertEquals("Good afternoon", GreetingHelper.compute("Kizzie", GreetStyle.FORMAL, calendarAt(2026, Calendar.DECEMBER, 24, 14), AppLanguage.ENGLISH).greeting)
        assertEquals("Good evening", GreetingHelper.compute("Kizzie", GreetStyle.FORMAL, calendarAt(2026, Calendar.DECEMBER, 24, 15), AppLanguage.ENGLISH).greeting)
        assertEquals("Good night", GreetingHelper.compute("Kizzie", GreetStyle.FORMAL, calendarAt(2026, Calendar.DECEMBER, 24, 19), AppLanguage.ENGLISH).greeting)
    }

    @Test
    fun `GreetingHelper retains Indonesian output when INDONESIAN or default`() {
        val defaultResult = GreetingHelper.compute("Kizzie", GreetStyle.WARM, calendarAt(2026, Calendar.DECEMBER, 24, 8))
        val explicitId = GreetingHelper.compute("Kizzie", GreetStyle.WARM, calendarAt(2026, Calendar.DECEMBER, 24, 8), AppLanguage.INDONESIAN)
        assertEquals("Selamat pagi, Kizzie", defaultResult.greeting)
        assertEquals(defaultResult, explicitId)
    }

    @Test
    fun `GanjilGenapHelper outputs English labels, dates, and detail text`() {
        // 2026-12-23 is Wed (odd); 2026-12-24 is Thu (even); 2026-12-26 is Sat (weekend)
        val wedOdd = calendarAt(2026, Calendar.DECEMBER, 23)
        val thuEven = calendarAt(2026, Calendar.DECEMBER, 24)
        val satWeekend = calendarAt(2026, Calendar.DECEMBER, 26)

        val evenAllowed = GanjilGenapHelper.evaluate("B 2468 ABC", thuEven, language = AppLanguage.ENGLISH)
        assertTrue(evenAllowed.isAllowedToday)
        assertEquals("Even Date • Even Plate", evenAllowed.summaryLabel)
        assertEquals("Thu, 24 Dec 2026", evenAllowed.formattedDate)
        assertTrue(evenAllowed.detailText.contains("Free to drive"))

        val evenRestricted = GanjilGenapHelper.evaluate("B 2468 ABC", wedOdd, language = AppLanguage.ENGLISH)
        assertFalse(evenRestricted.isAllowedToday)
        assertEquals("Odd Date • Even Plate", evenRestricted.summaryLabel)
        assertEquals("Wed, 23 Dec 2026", evenRestricted.formattedDate)
        assertTrue(evenRestricted.detailText.contains("Avoid Odd-Even corridors"))

        val weekend = GanjilGenapHelper.evaluate("B 1235 ABC", satWeekend, hidePlate = true, language = AppLanguage.ENGLISH)
        assertTrue(weekend.isWeekend)
        assertTrue(weekend.isAllowedToday)
        assertEquals("Weekend • Odd-Even Free", weekend.summaryLabel)
        assertEquals("Sat, 26 Dec 2026", weekend.formattedDate)
        assertTrue(weekend.detailText.contains("Saturday"))
        assertTrue(weekend.detailText.contains("B •••• •••"))
        assertFalse(weekend.detailText.contains("1235"))
    }

    @Test
    fun `GanjilGenapHelper keeps Indonesian output when INDONESIAN`() {
        val thuEven = calendarAt(2026, Calendar.DECEMBER, 24)
        val status = GanjilGenapHelper.evaluate("B 1235 ABC", thuEven, language = AppLanguage.INDONESIAN)
        assertEquals("Tgl Genap • Plat Ganjil", status.summaryLabel)
        assertEquals("Kamis, 24 Des 2026", status.formattedDate)
    }

    @Test
    fun `WeatherRepository mapMetSymbolToLabel returns English and Indonesian labels`() {
        assertEquals("Clear", WeatherRepository.mapMetSymbolToLabel("clearsky_day", AppLanguage.ENGLISH))
        assertEquals("Partly Cloudy", WeatherRepository.mapMetSymbolToLabel("fair_day", AppLanguage.ENGLISH))
        assertEquals("Partly Cloudy", WeatherRepository.mapMetSymbolToLabel("partlycloudy_night", AppLanguage.ENGLISH))
        assertEquals("Cloudy", WeatherRepository.mapMetSymbolToLabel("cloudy", AppLanguage.ENGLISH))
        assertEquals("Foggy", WeatherRepository.mapMetSymbolToLabel("fog", AppLanguage.ENGLISH))
        assertEquals("Drizzle", WeatherRepository.mapMetSymbolToLabel("drizzle", AppLanguage.ENGLISH))
        assertEquals("Light Rain", WeatherRepository.mapMetSymbolToLabel("lightrain", AppLanguage.ENGLISH))
        assertEquals("Heavy Rain", WeatherRepository.mapMetSymbolToLabel("heavyrain", AppLanguage.ENGLISH))
        assertEquals("Thunderstorm", WeatherRepository.mapMetSymbolToLabel("rainandthunder", AppLanguage.ENGLISH))

        assertEquals("Cerah", WeatherRepository.mapMetSymbolToLabel("clearsky_day", AppLanguage.INDONESIAN))
        assertEquals("Cerah Berawan", WeatherRepository.mapMetSymbolToLabel("fair_day", AppLanguage.INDONESIAN))
        assertEquals("Berawan Teduh", WeatherRepository.mapMetSymbolToLabel("cloudy", AppLanguage.INDONESIAN))
        assertEquals("Berkabut", WeatherRepository.mapMetSymbolToLabel("fog", AppLanguage.INDONESIAN))
        assertEquals("Gerimis", WeatherRepository.mapMetSymbolToLabel("drizzle", AppLanguage.INDONESIAN))
        assertEquals("Hujan Ringan", WeatherRepository.mapMetSymbolToLabel("lightrain", AppLanguage.INDONESIAN))
        assertEquals("Hujan Deras", WeatherRepository.mapMetSymbolToLabel("heavyrain", AppLanguage.INDONESIAN))
        assertEquals("Hujan Petir", WeatherRepository.mapMetSymbolToLabel("rainandthunder", AppLanguage.INDONESIAN))
    }

    @Test
    fun `WeatherRepository forecastSlotLabel and cache localization switch between Indonesian and English`() {
        assertEquals("+1h", WeatherRepository.forecastSlotLabel(1, AppLanguage.ENGLISH))
        assertEquals("+3h", WeatherRepository.forecastSlotLabel(3, AppLanguage.ENGLISH))
        assertEquals("+5h", WeatherRepository.forecastSlotLabel(5, AppLanguage.ENGLISH))
        assertEquals("+1j", WeatherRepository.forecastSlotLabel(1, AppLanguage.INDONESIAN))
        assertEquals("+3j", WeatherRepository.forecastSlotLabel(3, AppLanguage.INDONESIAN))
        assertEquals("+5j", WeatherRepository.forecastSlotLabel(5, AppLanguage.INDONESIAN))

        assertEquals("+3h", WeatherRepository.localizeSlotLabel("+3j", AppLanguage.ENGLISH))
        assertEquals("+5j", WeatherRepository.localizeSlotLabel("+5h", AppLanguage.INDONESIAN))

        assertEquals(
            "Light Rain",
            WeatherRepository.localizeCachedLabel(WeatherCondition.RAIN, "Hujan Ringan", AppLanguage.ENGLISH)
        )
        assertEquals(
            "Cerah Berawan",
            WeatherRepository.localizeCachedLabel(WeatherCondition.SUNNY, "Partly Cloudy", AppLanguage.INDONESIAN)
        )
    }
}
