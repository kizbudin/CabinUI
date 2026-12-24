package com.avante.launcher.util

import com.avante.launcher.data.model.GreetStyle
import com.avante.launcher.data.model.GreetingIconType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar

class GreetingHelperTest {

    private fun calendarAtHour(hourOfDay: Int): Calendar {
        return GregorianCalendar(2026, Calendar.DECEMBER, 24, hourOfDay, 15, 0)
    }

    @Test
    fun `compute formats WARM style across all four time periods with custom nickname`() {
        val morning = GreetingHelper.compute("Raka", GreetStyle.WARM, calendarAtHour(7))
        assertEquals("Selamat pagi, Raka", morning.greeting)
        assertEquals(GreetingIconType.SUN, morning.iconType)
        assertTrue(morning.subtitle.isNotBlank())

        val afternoon = GreetingHelper.compute("Raka", GreetStyle.WARM, calendarAtHour(12))
        assertEquals("Selamat siang, Raka", afternoon.greeting)
        assertEquals(GreetingIconType.SUN, afternoon.iconType)

        val evening = GreetingHelper.compute("Raka", GreetStyle.WARM, calendarAtHour(16))
        assertEquals("Selamat sore, Raka", evening.greeting)
        assertEquals(GreetingIconType.SUNSET, evening.iconType)

        val night = GreetingHelper.compute("Raka", GreetStyle.WARM, calendarAtHour(21))
        assertEquals("Selamat malam, Raka", night.greeting)
        assertEquals(GreetingIconType.MOON, night.iconType)
    }

    @Test
    fun `compute formats SHORT style across all four time periods with custom nickname`() {
        assertEquals("Pagi, Nadia", GreetingHelper.compute("Nadia", GreetStyle.SHORT, calendarAtHour(5)).greeting)
        assertEquals("Siang, Nadia", GreetingHelper.compute("Nadia", GreetStyle.SHORT, calendarAtHour(11)).greeting)
        assertEquals("Sore, Nadia", GreetingHelper.compute("Nadia", GreetStyle.SHORT, calendarAtHour(15)).greeting)
        assertEquals("Malam, Nadia", GreetingHelper.compute("Nadia", GreetStyle.SHORT, calendarAtHour(0)).greeting)
    }

    @Test
    fun `compute formats FORMAL style without nickname across all four time periods`() {
        val morning = GreetingHelper.compute("Kizzie", GreetStyle.FORMAL, calendarAtHour(10))
        assertEquals("Selamat pagi", morning.greeting)
        assertFalse(morning.greeting.contains("Kizzie"))

        assertEquals("Selamat siang", GreetingHelper.compute("Kizzie", GreetStyle.FORMAL, calendarAtHour(14)).greeting)
        assertEquals("Selamat sore", GreetingHelper.compute("Kizzie", GreetStyle.FORMAL, calendarAtHour(17)).greeting)
        assertEquals("Selamat malam", GreetingHelper.compute("Kizzie", GreetStyle.FORMAL, calendarAtHour(18)).greeting)
    }

    @Test
    fun `compute handles hour boundaries and blank nickname fallback`() {
        // 04:xx is still night; 05:xx starts morning; 17:xx is sore; 18:xx starts malam
        val hour4 = GreetingHelper.compute("   ", GreetStyle.WARM, calendarAtHour(4))
        assertEquals("Selamat malam, ${GreetingHelper.DEFAULT_NICKNAME}", hour4.greeting)
        assertEquals(GreetingIconType.MOON, hour4.iconType)

        val hour5 = GreetingHelper.compute("", GreetStyle.WARM, calendarAtHour(5))
        assertEquals("Selamat pagi, ${GreetingHelper.DEFAULT_NICKNAME}", hour5.greeting)
        assertEquals(GreetingIconType.SUN, hour5.iconType)

        val hour17 = GreetingHelper.compute("Kizzie", GreetStyle.SHORT, calendarAtHour(17))
        assertEquals("Sore, Kizzie", hour17.greeting)
        assertEquals(GreetingIconType.SUNSET, hour17.iconType)

        val hour18 = GreetingHelper.compute("Kizzie", GreetStyle.SHORT, calendarAtHour(18))
        assertEquals("Malam, Kizzie", hour18.greeting)
        assertEquals(GreetingIconType.MOON, hour18.iconType)
    }
}
