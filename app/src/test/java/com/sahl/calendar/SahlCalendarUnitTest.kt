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

    // ------------------------------------------------------------------ Hijri <-> Gregorian round-trip

    @Test
    fun hijriGregorianRoundTripAcrossYearsAndOffsets() {
        val sampleDates = listOf(
            LocalDate.of(2024, 1, 1),
            LocalDate.of(2025, 3, 1),
            LocalDate.of(2025, 3, 30),
            LocalDate.of(2026, 2, 18),
            LocalDate.of(2026, 12, 26),
            LocalDate.of(2027, 8, 15),
        )
        for (offset in -2..2) {
            for (greg in sampleDates) {
                val hy = HijriCalendarEngine.hijriYear(greg, offset)
                val hm = HijriCalendarEngine.hijriMonth(greg, offset)
                val hd = HijriCalendarEngine.hijriDay(greg, offset)
                val back = HijriCalendarEngine.toGregorian(hy, hm, hd, offset)
                assertEquals("Round-trip failed for $greg with offset $offset", greg, back)
            }
        }
        // Day clamping when month has 29 days
        val clamped = HijriCalendarEngine.toGregorian(1446, 1, 35, 0)
        assertTrue(clamped.year >= 2024)
    }

    // ------------------------------------------------------------------ RRULE builder / parser

    @Test
    fun rruleBuilderAndParserRoundTrip() {
        assertNull(RruleCodec.build(RecurrenceFreq.NONE))
        assertNull(RruleCodec.parse(null))
        assertNull(RruleCodec.parse(""))
        assertNull(RruleCodec.parse("INVALID_RULE"))
        assertNull(RruleCodec.parse("FREQ=HOURLY"))

        for (freq in listOf(RecurrenceFreq.DAILY, RecurrenceFreq.WEEKLY, RecurrenceFreq.MONTHLY, RecurrenceFreq.YEARLY)) {
            val built = RruleCodec.build(freq)
            assertEquals("FREQ=${freq.token}", built)
            val parsed = RruleCodec.parse(built)
            assertNotNull(parsed)
            assertEquals(freq, parsed?.freq)
            assertEquals(1, parsed?.interval)
            assertEquals(freq, RruleCodec.freqOf("RRULE:$built"))
        }

        val complex = RruleSpec(freq = RecurrenceFreq.WEEKLY, interval = 2, count = 10)
        val builtComplex = RruleCodec.build(complex)
        assertEquals("FREQ=WEEKLY;INTERVAL=2;COUNT=10", builtComplex)
        val parsedComplex = RruleCodec.parse("RRULE:$builtComplex")
        assertEquals(complex, parsedComplex)
    }

    // ------------------------------------------------------------------ ICS serializer / parser

    @Test
    fun icsSerializerAndParserRoundTripTimedEvent() {
        val start = LocalDate.of(2026, 12, 26).atTime(14, 0).atZone(ZoneOffset.UTC).toInstant().toEpochMilli()
        val end = LocalDate.of(2026, 12, 26).atTime(15, 30).atZone(ZoneOffset.UTC).toInstant().toEpochMilli()
        val original = IcsEventData(
            uid = "test-123@sahl.calendar",
            title = "Team Sync, Q1; Planning",
            description = "Line 1\nLine 2, with; punctuation",
            location = "Riyadh HQ, Floor 5",
            startMillis = start,
            endMillis = end,
            allDay = false,
            rrule = "FREQ=WEEKLY",
            reminderMinutes = listOf(10, 30, 60),
        )
        val ics = IcsCodec.serialize(original)
        assertTrue(ics.contains("BEGIN:VCALENDAR"))
        assertTrue(ics.contains("BEGIN:VEVENT"))
        assertTrue(ics.contains("RRULE:FREQ=WEEKLY"))
        assertTrue(ics.contains("TRIGGER:-PT10M"))
        assertTrue(ics.contains("TRIGGER:-PT30M"))
        assertTrue(ics.contains("TRIGGER:-PT60M"))

        val parsed = IcsCodec.parseFirst(ics)
        assertNotNull(parsed)
        assertEquals(original.uid, parsed?.uid)
        assertEquals(original.title, parsed?.title)
        assertEquals(original.description, parsed?.description)
        assertEquals(original.location, parsed?.location)
        assertEquals(original.startMillis, parsed?.startMillis)
        assertEquals(original.endMillis, parsed?.endMillis)
        assertFalse(parsed?.allDay ?: true)
        assertEquals("FREQ=WEEKLY", parsed?.rrule)
        assertEquals(listOf(10, 30, 60), parsed?.reminderMinutes)
    }

    @Test
    fun icsSerializerAndParserRoundTripAllDayEventAndUnfolding() {
        val d = LocalDate.of(2027, 1, 10)
        val start = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val end = d.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val ev = IcsEventData(
            uid = "allday-1@sahl.calendar",
            title = "Annual Retreat",
            startMillis = start,
            endMillis = end,
            allDay = true,
        )
        val ics = IcsCodec.serialize(ev)
        assertTrue(ics.contains("DTSTART;VALUE=DATE:20270110"))
        assertTrue(ics.contains("DTEND;VALUE=DATE:20270111"))

        val parsed = IcsCodec.parseFirst(ics)
        assertNotNull(parsed)
        assertTrue(parsed?.allDay ?: false)
        assertEquals(start, parsed?.startMillis)
        assertEquals(end, parsed?.endMillis)

        val folded = "BEGIN:VEVENT\r\nSUMMARY:Hello \r\n World\r\nDTSTART:20261226T090000Z\r\nEND:VEVENT"
        val unfoldedEvent = IcsCodec.parseFirst(folded)
        assertEquals("Hello World", unfoldedEvent?.title)

        assertEquals(15, IcsCodec.parseTriggerMinutes("-PT15M"))
        assertEquals(60, IcsCodec.parseTriggerMinutes("-PT1H"))
        assertEquals(1440, IcsCodec.parseTriggerMinutes("-P1D"))
    }

    // ------------------------------------------------------------------ Countdowns math

    @Test
    fun countdownEngineComputesIslamicAndCustomCountdowns() {
        val today = LocalDate.of(2025, 2, 20)
        val ramadan = CountdownEngine.nextIslamicDate(today, 9, 1, offsetDays = 0)
        assertEquals(LocalDate.of(2025, 3, 1), ramadan)
        assertEquals(9L, CountdownEngine.daysUntil(today, ramadan))

        // Respects +1 Hijri offset (arrives 1 Gregorian day earlier)
        val ramadanOffset = CountdownEngine.nextIslamicDate(today, 9, 1, offsetDays = +1)
        assertEquals(LocalDate.of(2025, 2, 28), ramadanOffset)

        val list = CountdownEngine.upcomingIslamicCountdowns(today, 0) { it.name }
        assertEquals(4, list.size)
        assertTrue(list.zipWithNext().all { (a, b) -> a.daysRemaining <= b.daysRemaining })
        assertEquals(IslamicOccasion.RAMADAN_START, list.first().occasion)

        // Custom countdown serialization round-trip
        val customs = listOf(
            CustomCountdown("abc", "Flight to Cairo", LocalDate.of(2027, 3, 15)),
            CustomCountdown("def", "Project Launch | v2", LocalDate.of(2027, 5, 1)),
        )
        val encoded = CountdownEngine.encodeCustomCountdowns(customs)
        val decoded = CountdownEngine.decodeCustomCountdowns(encoded)
        assertEquals(2, decoded.size)
        assertEquals("Flight to Cairo", decoded[0].title)
        assertEquals(LocalDate.of(2027, 3, 15), decoded[0].targetDate)
        assertEquals("Project Launch   v2", decoded[1].title)
    }

    // ------------------------------------------------------------------ Prayer conflict detection

    @Test
    fun prayerConflictDetectionMatchesTwentyMinuteWindow() {
        val d = LocalDate.of(2026, 12, 26)
        val dhuhrMs = d.atTime(12, 0).atZone(ZoneOffset.UTC).toInstant().toEpochMilli()
        val prayers = listOf(PrayerSlot(1, "Dhuhr", dhuhrMs))

        val overlapping = PrayerTimesBridge.findConflict(
            startMillis = d.atTime(11, 30).atZone(ZoneOffset.UTC).toInstant().toEpochMilli(),
            endMillis = d.atTime(12, 10).atZone(ZoneOffset.UTC).toInstant().toEpochMilli(),
            prayers = prayers,
        )
        assertNotNull(overlapping)
        assertEquals("Dhuhr", overlapping?.name)

        val safe = PrayerTimesBridge.findConflict(
            startMillis = d.atTime(10, 0).atZone(ZoneOffset.UTC).toInstant().toEpochMilli(),
            endMillis = d.atTime(11, 0).atZone(ZoneOffset.UTC).toInstant().toEpochMilli(),
            prayers = prayers,
        )
        assertNull(safe)
    }
}
