package com.avante.launcher.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar

class GanjilGenapHelperTest {

    private fun calendarOn(year: Int, monthZeroBased: Int, dayOfMonth: Int): Calendar {
        return GregorianCalendar(year, monthZeroBased, dayOfMonth, 9, 0, 0)
    }

    @Test
    fun `parseLastDigit extracts trailing numeric digit from Indonesian plates`() {
        assertEquals(5, GanjilGenapHelper.parseLastDigit("B 1355 UZX"))
        assertEquals(8, GanjilGenapHelper.parseLastDigit("B 2468 ABC"))
        assertEquals(0, GanjilGenapHelper.parseLastDigit("D 10 XY"))
        assertNull(GanjilGenapHelper.parseLastDigit("B ABC"))
    }

    @Test
    fun `evaluate allows odd plate on odd weekday and blocks on even weekday`() {
        // 2026-12-23 is Wednesday (odd date); 2026-12-24 is Thursday (even date)
        val oddDay = calendarOn(2026, Calendar.DECEMBER, 23)
        val evenDay = calendarOn(2026, Calendar.DECEMBER, 24)

        val allowed = GanjilGenapHelper.evaluate("B 1355 UZX", oddDay)
        assertEquals("B 1355 UZX", allowed.plate)
        assertEquals(5, allowed.lastDigit)
        assertTrue(allowed.isPlateOdd)
        assertTrue(allowed.isDateOdd)
        assertFalse(allowed.isWeekend)
        assertTrue(allowed.isAllowedToday)
        assertEquals("Tgl Ganjil • Aman Gage", allowed.summaryLabel)
        assertEquals("Rabu, 23 Des 2026", allowed.formattedDate)

        val restricted = GanjilGenapHelper.evaluate("B 1355 UZX", evenDay)
        assertEquals(5, restricted.lastDigit)
        assertTrue(restricted.isPlateOdd)
        assertFalse(restricted.isDateOdd)
        assertFalse(restricted.isWeekend)
        assertFalse(restricted.isAllowedToday)
        assertEquals("Tgl Genap • Plat Ganjil", restricted.summaryLabel)
        assertEquals("Kamis, 24 Des 2026", restricted.formattedDate)
    }

    @Test
    fun `evaluate allows even plate on even weekday and blocks on odd weekday`() {
        val oddDay = calendarOn(2026, Calendar.DECEMBER, 23)
        val evenDay = calendarOn(2026, Calendar.DECEMBER, 24)

        val allowed = GanjilGenapHelper.evaluate("B 2468 ABC", evenDay)
        assertEquals("B 2468 ABC", allowed.plate)
        assertEquals(8, allowed.lastDigit)
        assertFalse(allowed.isPlateOdd)
        assertFalse(allowed.isDateOdd)
        assertFalse(allowed.isWeekend)
        assertTrue(allowed.isAllowedToday)
        assertEquals("Tgl Genap • Aman Gage", allowed.summaryLabel)

        val restricted = GanjilGenapHelper.evaluate("B 2468 ABC", oddDay)
        assertEquals(8, restricted.lastDigit)
        assertFalse(restricted.isPlateOdd)
        assertTrue(restricted.isDateOdd)
        assertFalse(restricted.isWeekend)
        assertFalse(restricted.isAllowedToday)
        assertEquals("Tgl Ganjil • Plat Genap", restricted.summaryLabel)
    }

    @Test
    fun `evaluate exempts Saturday and Sunday regardless of plate parity`() {
        // 2026-12-26 is Saturday (even), 2026-12-27 is Sunday (odd)
        val saturday = calendarOn(2026, Calendar.DECEMBER, 26)
        val sunday = calendarOn(2026, Calendar.DECEMBER, 27)

        val satStatus = GanjilGenapHelper.evaluate("B 1355 UZX", saturday)
        assertTrue(satStatus.isWeekend)
        assertTrue(satStatus.isAllowedToday)
        assertEquals("Akhir Pekan • Bebas Gage", satStatus.summaryLabel)
        assertEquals("Sabtu, 26 Des 2026", satStatus.formattedDate)

        val sunStatus = GanjilGenapHelper.evaluate("B 2468 ABC", sunday)
        assertTrue(sunStatus.isWeekend)
        assertTrue(sunStatus.isAllowedToday)
        assertEquals("Akhir Pekan • Bebas Gage", sunStatus.summaryLabel)
        assertEquals("Minggu, 27 Des 2026", sunStatus.formattedDate)
    }

    @Test
    fun `hidePlate masks digits while preserving parity evaluation`() {
        val evenDay = calendarOn(2026, Calendar.DECEMBER, 24)

        assertEquals("B 1355 UZX", GanjilGenapHelper.formatDisplayPlate("B 1355 UZX", hidePlate = false))
        assertEquals("B •••• •••", GanjilGenapHelper.formatDisplayPlate("B 1355 UZX", hidePlate = true))
        assertEquals("DB •••• •••", GanjilGenapHelper.formatDisplayPlate("db 2468 abc", hidePlate = true))

        val maskedStatus = GanjilGenapHelper.evaluate("B 1355 UZX", evenDay, hidePlate = true)
        assertEquals("B •••• •••", maskedStatus.plate)
        assertTrue(maskedStatus.detailText.contains("B •••• •••"))
        assertFalse(maskedStatus.detailText.contains("1355"))
        assertTrue(maskedStatus.isPlateOdd)
        assertFalse(maskedStatus.isAllowedToday)
    }
}
