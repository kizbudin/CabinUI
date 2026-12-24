package com.avante.launcher.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeAndVehicleModelTest {

    @Test
    fun `ThemeMode AUTO is dark between 18_00 and 04_59 and light between 05_00 and 17_59`() {
        for (hour in 18..23) {
            assertTrue("Expected AUTO dark at hour $hour", ThemeMode.AUTO.isDarkAt(hour))
        }
        for (hour in 0..4) {
            assertTrue("Expected AUTO dark at hour $hour", ThemeMode.AUTO.isDarkAt(hour))
        }
        for (hour in 5..17) {
            assertFalse("Expected AUTO light at hour $hour", ThemeMode.AUTO.isDarkAt(hour))
        }
    }

    @Test
    fun `ThemeMode LIGHT and DARK ignore hour of day`() {
        for (hour in 0..23) {
            assertFalse("Expected LIGHT always false at hour $hour", ThemeMode.LIGHT.isDarkAt(hour))
            assertTrue("Expected DARK always true at hour $hour", ThemeMode.DARK.isDarkAt(hour))
        }
    }

    @Test
    fun `LightsMode evaluates AUTO ON OFF against dark theme flag`() {
        assertFalse(LightsMode.AUTO.isLightsOn(isDarkTheme = false))
        assertTrue(LightsMode.AUTO.isLightsOn(isDarkTheme = true))

        assertTrue(LightsMode.ON.isLightsOn(isDarkTheme = false))
        assertTrue(LightsMode.ON.isLightsOn(isDarkTheme = true))

        assertFalse(LightsMode.OFF.isLightsOn(isDarkTheme = false))
        assertFalse(LightsMode.OFF.isLightsOn(isDarkTheme = true))
    }

    @Test
    fun `WeatherCondition and WeatherState wet road flags match Indonesian badge contract`() {
        assertFalse(WeatherCondition.SUNNY.isWetRoad)
        assertFalse(WeatherCondition.CLOUDY.isWetRoad)
        assertTrue(WeatherCondition.RAIN.isWetRoad)

        assertNull(WeatherState(isWetRoad = false).wetRoadBadgeLabel)
        assertEquals("Jalan Basah", WeatherState(isWetRoad = true).wetRoadBadgeLabel)
    }
}
