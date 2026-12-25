package com.sahl.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import javax.xml.parsers.DocumentBuilderFactory

class SahlCalendarUnitTest {

    // ------------------------------------------------------------------ Hijri Umm al-Qura + ±2 offset

    @Test
    fun hijriConversionMatchesKnownUmmAlQuraDates() {
        // 2025-03-01 is 1 Ramadan 1446 in Umm al-Qura
        val d = LocalDate.of(2025, 3, 1)
        assertEquals(1446, HijriCalendarEngine.hijriYear(d, 0))
        assertEquals(9, HijriCalendarEngine.hijriMonth(d, 0))
        assertEquals(1, HijriCalendarEngine.hijriDay(d, 0))
        assertEquals(IslamicOccasion.RAMADAN_START, HijriCalendarEngine.occasionFor(d, 0))
    }

    @Test
    fun hijriOffsetShiftsAndClampsProperly() {
        val base = LocalDate.of(2025, 3, 1) // 1 Ramadan 1446
        assertEquals(2, HijriCalendarEngine.hijriDay(base, +1))
        assertEquals(3, HijriCalendarEngine.hijriDay(base, +2))
        // Clamped to +2 even if +5 passed
        assertEquals(3, HijriCalendarEngine.hijriDay(base, +5))
        // -1 day moves to last day of Sha'ban (month 8)
        assertEquals(8, HijriCalendarEngine.hijriMonth(base, -1))
        // Clamped to -2
        assertEquals(-2, HijriCalendarEngine.clampOffset(-9))
        assertEquals(2, HijriCalendarEngine.clampOffset(9))
    }

    @Test
    fun islamicOccasionsDetected() {
        val eidFitr = LocalDate.of(2025, 3, 30) // 1 Shawwal 1446
        assertEquals(IslamicOccasion.EID_FITR, HijriCalendarEngine.occasionFor(eidFitr, 0))

        // Find White Day 13..15 in Ramadan 1446
        val ramadan13 = LocalDate.of(2025, 3, 13)
        assertEquals(13, HijriCalendarEngine.hijriDay(ramadan13, 0))
        assertEquals(IslamicOccasion.WHITE_DAY, HijriCalendarEngine.occasionFor(ramadan13, 0))
        assertEquals(IslamicOccasion.WHITE_DAY, HijriCalendarEngine.occasionFor(ramadan13.plusDays(1), 0))
        assertEquals(IslamicOccasion.WHITE_DAY, HijriCalendarEngine.occasionFor(ramadan13.plusDays(2), 0))
        assertNull(HijriCalendarEngine.occasionFor(ramadan13.plusDays(3), 0))

        // Month range formatting produces non-empty localized string
        val rangeEn = HijriCalendarEngine.formatMonthRange(YearMonth.of(2025, 3), 0, arabic = false, useArabicNumerals = false)
        assertTrue(rangeEn.contains("Ramadan"))
        val rangeAr = HijriCalendarEngine.formatMonthRange(YearMonth.of(2025, 3), 0, arabic = true, useArabicNumerals = true)
        assertTrue(rangeAr.contains("رمضان"))
        assertTrue(rangeAr.contains("١٤٤٦"))
    }

    // ------------------------------------------------------------------ Week-start grid math

    @Test
    fun weekDaysOrderedRespectsStartDay() {
        assertEquals(DayOfWeek.SATURDAY, CalendarMath.weekDaysOrdered(WeekStart.SATURDAY).first())
        assertEquals(DayOfWeek.FRIDAY, CalendarMath.weekDaysOrdered(WeekStart.SATURDAY).last())
        assertEquals(DayOfWeek.SUNDAY, CalendarMath.weekDaysOrdered(WeekStart.SUNDAY).first())
        assertEquals(DayOfWeek.MONDAY, CalendarMath.weekDaysOrdered(WeekStart.MONDAY).first())
    }

    @Test
    fun monthGridContainsAllDaysAndIsMultipleOfSeven() {
        val month = YearMonth.of(2026, 12)
        for (ws in WeekStart.values()) {
            val grid = CalendarMath.buildMonthGrid(month, ws)
            assertTrue("Grid size must be 35 or 42", grid.size == 35 || grid.size == 42)
            assertEquals(ws.dayOfWeek, grid.first().date.dayOfWeek)
            val inMonthCount = grid.count { it.inCurrentMonth }
            assertEquals(month.lengthOfMonth(), inMonthCount)
        }
    }

    @Test
    fun weekDatesContainingCoversSevenConsecutiveDays() {
        val d = LocalDate.of(2026, 12, 25) // Friday
        val weekSat = CalendarMath.weekDatesContaining(d, WeekStart.SATURDAY)
        assertEquals(7, weekSat.size)
        assertEquals(LocalDate.of(2026, 12, 19), weekSat.first())
        assertEquals(LocalDate.of(2026, 12, 25), weekSat.last())

        val weekMon = CalendarMath.weekDatesContaining(d, WeekStart.MONDAY)
        assertEquals(LocalDate.of(2026, 12, 21), weekMon.first())
        assertEquals(LocalDate.of(2026, 12, 27), weekMon.last())
    }

    // ------------------------------------------------------------------ Event overlap, sorting & filtering

    @Test
    fun eventsForDayHandlesAllDayMultiDayAndTimedEvents() {
        val zone = ZoneId.of("UTC")
        val d1 = LocalDate.of(2026, 12, 25)
        val d2 = LocalDate.of(2026, 12, 26)

        val allDay = CalendarEvent(
            id = 1, calendarId = 10, calendarName = "Personal",
            title = "Holiday", description = "", location = "",
            startMillis = d1.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            endMillis = d2.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            allDay = true, color = 0xFFE5BC54.toInt(), calendarWritable = true,
        )
        val timedLate = CalendarEvent(
            id = 2, calendarId = 10, calendarName = "Personal",
            title = "Dinner", description = "", location = "Riyadh",
            startMillis = d1.atTime(19, 0).atZone(zone).toInstant().toEpochMilli(),
            endMillis = d1.atTime(21, 0).atZone(zone).toInstant().toEpochMilli(),
            allDay = false, color = 0xFF1E8A70.toInt(), calendarWritable = true,
        )
        val timedEarly = CalendarEvent(
            id = 3, calendarId = 20, calendarName = "Work",
            title = "Standup", description = "Daily sync", location = "",
            startMillis = d1.atTime(9, 0).atZone(zone).toInstant().toEpochMilli(),
            endMillis = d1.atTime(9, 30).atZone(zone).toInstant().toEpochMilli(),
            allDay = false, color = 0xFF3A6CB5.toInt(), calendarWritable = true,
            rrule = "FREQ=DAILY",
        )

        val day1List = CalendarMath.eventsForDay(listOf(timedLate, timedEarly, allDay), d1, zone)
        assertEquals(listOf(1L, 3L, 2L), day1List.map { it.id })

        val day2List = CalendarMath.eventsForDay(listOf(timedLate, timedEarly, allDay), d2, zone)
        assertEquals(listOf(1L), day2List.map { it.id })

        // Hidden calendar & search filtering
        val visibleOnlyPersonal = CalendarMath.filterEvents(day1List, hiddenCalendarIds = setOf(20L))
        assertEquals(listOf(1L, 2L), visibleOnlyPersonal.map { it.id })

        val searchRiyadh = CalendarMath.filterEvents(day1List, hiddenCalendarIds = emptySet(), query = "riyadh")
        assertEquals(listOf(2L), searchRiyadh.map { it.id })
    }

    // ------------------------------------------------------------------ Numeral formatting

    @Test
    fun numeralFormatterConvertsBidirectionallyAndIdempotently() {
        assertEquals("٢٠٢٦-١٢-٢٥ ١٤:٣٠", NumeralFormatter.formatDigits("2026-12-25 14:30", true))
        assertEquals("2026-12-25 14:30", NumeralFormatter.formatDigits("٢٠٢٦-١٢-٢٥ ١٤:٣٠", false))
        assertEquals("2026-12-25", NumeralFormatter.toAsciiDigits("٢٠٢٦-١٢-٢٥"))
        assertTrue(NumeralFormatter.resolveArabicIndic(null, "ar"))
        assertFalse(NumeralFormatter.resolveArabicIndic(null, "en"))
        assertFalse(NumeralFormatter.resolveArabicIndic(NumeralFormatter.STYLE_WESTERN, "ar"))
        assertTrue(NumeralFormatter.resolveArabicIndic(NumeralFormatter.STYLE_ARABIC, "en"))
    }

    // ------------------------------------------------------------------ EN/AR string parity

    @Test
    fun englishAndArabicStringsHaveExactKeyParity() {
        fun readKeys(path: String): Set<String> {
            val file = listOf(File(path), File("../$path")).firstOrNull { it.exists() }
            assertNotNull("Missing string resource file: $path", file)
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
            val nodes = doc.getElementsByTagName("string")
            val keys = mutableSetOf<String>()
            for (i in 0 until nodes.length) {
                val name = nodes.item(i).attributes.getNamedItem("name")?.nodeValue
                if (!name.isNullOrBlank()) keys.add(name)
            }
            return keys
        }

        val enKeys = readKeys("app/src/main/res/values/strings.xml")
        val arKeys = readKeys("app/src/main/res/values-ar/strings.xml")

        val missingInAr = enKeys - arKeys
        val extraInAr = arKeys - enKeys
        assertTrue("Missing in values-ar/strings.xml: $missingInAr", missingInAr.isEmpty())
        assertTrue("Extra in values-ar/strings.xml: $extraInAr", extraInAr.isEmpty())
    }
}
