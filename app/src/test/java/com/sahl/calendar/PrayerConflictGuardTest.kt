package com.sahl.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class PrayerConflictGuardTest {

    private val utc = ZoneOffset.UTC

    private fun ms(date: LocalDate, hour: Int, minute: Int): Long =
        date.atTime(hour, minute).atZone(utc).toInstant().toEpochMilli()

    @Test
    fun detectsExactOverlapAndComputesBeforeAfterSuggestionsPreservingDuration() {
        val saturday = LocalDate.of(2026, 12, 26)
        val asrMs = ms(saturday, 15, 18)
        val prayers = listOf(PrayerSlot(3, "Asr", asrMs))

        // 60-minute meeting from 3:00 PM to 4:00 PM overlaps Asr (3:18 PM - 3:38 PM)
        val startMs = ms(saturday, 15, 0)
        val endMs = ms(saturday, 16, 0)
        val durationMs = endMs - startMs

        val conflict = PrayerConflictGuard.findConflict(startMs, endMs, prayers, zone = utc)
        assertNotNull(conflict)
        assertEquals(FardPrayer.ASR, conflict!!.fard)
        assertFalse(conflict.isFridayJumuah)
        assertEquals(20, conflict.blockMinutes)
        assertEquals(asrMs, conflict.windowStartMillis)
        assertEquals(asrMs + 20 * 60_000L, conflict.windowEndMillis)

        // Shift Before: ends 5 min before Adhan (3:13 PM), starts 60 min earlier (2:13 PM)
        assertEquals(asrMs - 5 * 60_000L, conflict.shiftBeforeEndMillis)
        assertEquals(asrMs - 5 * 60_000L - durationMs, conflict.shiftBeforeStartMillis)
        assertEquals(durationMs, conflict.shiftBeforeEndMillis - conflict.shiftBeforeStartMillis)
        assertNull(
            PrayerConflictGuard.findConflict(
                conflict.shiftBeforeStartMillis,
                conflict.shiftBeforeEndMillis,
                prayers,
                zone = utc,
            ),
        )

        // Shift After: starts right after prayer window (3:38 PM), ends 60 min later (4:38 PM)
        assertEquals(asrMs + 20 * 60_000L, conflict.shiftAfterStartMillis)
        assertEquals(asrMs + 20 * 60_000L + durationMs, conflict.shiftAfterEndMillis)
        assertEquals(durationMs, conflict.shiftAfterEndMillis - conflict.shiftAfterStartMillis)
        assertNull(
            PrayerConflictGuard.findConflict(
                conflict.shiftAfterStartMillis,
                conflict.shiftAfterEndMillis,
                prayers,
                zone = utc,
            ),
        )
    }

    @Test
    fun nonOverlappingBoundariesReturnNull() {
        val saturday = LocalDate.of(2026, 12, 26)
        val dhuhrMs = ms(saturday, 12, 0)
        val prayers = listOf(PrayerSlot(1, "Dhuhr", dhuhrMs))

        // Ends at exact Adhan start -> safe
        assertNull(
            PrayerConflictGuard.findConflict(ms(saturday, 11, 0), ms(saturday, 12, 0), prayers, zone = utc),
        )
        // Starts at exact end of 20-minute window -> safe
        assertNull(
            PrayerConflictGuard.findConflict(ms(saturday, 12, 20), ms(saturday, 13, 0), prayers, zone = utc),
        )
        // Starts 1 minute before window ends -> conflict
        assertNotNull(
            PrayerConflictGuard.findConflict(ms(saturday, 12, 19), ms(saturday, 13, 0), prayers, zone = utc),
        )
    }

    @Test
    fun fridayJumuahUsesFortyFiveMinuteWindowWhileOtherDaysUseTwenty() {
        val friday = LocalDate.of(2026, 12, 25) // Friday
        val saturday = LocalDate.of(2026, 12, 26) // Saturday

        val fridayDhuhr = listOf(PrayerSlot(1, "Dhuhr", ms(friday, 12, 0)))
        val saturdayDhuhr = listOf(PrayerSlot(1, "Dhuhr", ms(saturday, 12, 0)))

        // Event 12:30 - 13:00 overlaps Friday Jumu'ah (12:00 - 12:45)
        val fridayConflict = PrayerConflictGuard.findConflict(
            ms(friday, 12, 30),
            ms(friday, 13, 0),
            fridayDhuhr,
            zone = utc,
        )
        assertNotNull(fridayConflict)
        assertTrue(fridayConflict!!.isFridayJumuah)
        assertEquals(45, fridayConflict.blockMinutes)
        assertEquals(ms(friday, 12, 45), fridayConflict.shiftAfterStartMillis)
        assertEquals(ms(friday, 13, 15), fridayConflict.shiftAfterEndMillis)

        // Same 12:30 - 13:00 slot on Saturday is safe (Dhuhr block ended at 12:20)
        assertNull(
            PrayerConflictGuard.findConflict(
                ms(saturday, 12, 30),
                ms(saturday, 13, 0),
                saturdayDhuhr,
                zone = utc,
            ),
        )
    }

    @Test
    fun sunriseAndShuruqAreExcludedFromConflictsAndFardFilter() {
        val saturday = LocalDate.of(2026, 12, 26)
        val prayers = listOf(
            PrayerSlot(0, "Fajr", ms(saturday, 5, 10)),
            PrayerSlot(1, "Sunrise", ms(saturday, 6, 35)),
            PrayerSlot(2, "Shuruq", ms(saturday, 6, 35)),
            PrayerSlot(3, "الشروق", ms(saturday, 6, 35)),
            PrayerSlot(4, "Dhuhr", ms(saturday, 12, 0)),
            PrayerSlot(5, "Asr", ms(saturday, 15, 18)),
            PrayerSlot(6, "Maghrib", ms(saturday, 17, 45)),
            PrayerSlot(7, "Isha", ms(saturday, 19, 15)),
        )

        // Event directly on Sunrise/Shuruq must NOT conflict
        assertNull(
            PrayerConflictGuard.findConflict(
                ms(saturday, 6, 30),
                ms(saturday, 7, 0),
                prayers,
                zone = utc,
            ),
        )

        // filterFardPrayers returns exactly the 5 fard prayers
        val fard = PrayerConflictGuard.filterFardPrayers(prayers)
        assertEquals(5, fard.size)
        assertEquals(listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha"), fard.map { it.name })
    }

    @Test
    fun pointReminderDetectsConflictAndPreservesZeroDuration() {
        val saturday = LocalDate.of(2026, 12, 26)
        val maghribMs = ms(saturday, 17, 45)
        val prayers = listOf(PrayerSlot(4, "Maghrib", maghribMs))

        val reminderMs = ms(saturday, 17, 50)
        val conflict = PrayerConflictGuard.findConflict(reminderMs, reminderMs, prayers, zone = utc)
        assertNotNull(conflict)
        assertEquals(conflict!!.shiftBeforeStartMillis, conflict.shiftBeforeEndMillis)
        assertEquals(maghribMs - 5 * 60_000L, conflict.shiftBeforeStartMillis)
        assertEquals(conflict.shiftAfterStartMillis, conflict.shiftAfterEndMillis)
        assertEquals(maghribMs + 20 * 60_000L, conflict.shiftAfterStartMillis)
    }

    @Test
    fun formatsConciseEnglishAndArabicConflictMessages() {
        val saturday = LocalDate.of(2026, 12, 26)
        val friday = LocalDate.of(2026, 12, 25)

        val asrConflict = PrayerConflictGuard.findConflict(
            ms(saturday, 15, 0),
            ms(saturday, 16, 0),
            listOf(PrayerSlot(3, "Asr", ms(saturday, 15, 18))),
            zone = utc,
        )!!
        assertEquals(
            "Overlaps Asr prayer window (3:18 PM)",
            PrayerConflictGuard.formatMessage(asrConflict, arabic = false, useArabicNumerals = false, zone = utc),
        )
        assertEquals(
            "يتعارض مع وقت صلاة العصر (3:18 م)",
            PrayerConflictGuard.formatMessage(asrConflict, arabic = true, useArabicNumerals = false, zone = utc),
        )
        assertEquals(
            "يتعارض مع وقت صلاة العصر (٣:١٨ م)",
            PrayerConflictGuard.formatMessage(asrConflict, arabic = true, useArabicNumerals = true, zone = utc),
        )

        val jumuahConflict = PrayerConflictGuard.findConflict(
            ms(friday, 12, 10),
            ms(friday, 12, 40),
            listOf(PrayerSlot(1, "الظهر", ms(friday, 12, 0))),
            zone = utc,
        )!!
        assertEquals(
            "Overlaps Jumu'ah prayer window (12:00 PM)",
            PrayerConflictGuard.formatMessage(jumuahConflict, arabic = false, useArabicNumerals = false, zone = utc),
        )
        assertEquals(
            "يتعارض مع وقت صلاة الجمعة (12:00 م)",
            PrayerConflictGuard.formatMessage(jumuahConflict, arabic = true, useArabicNumerals = false, zone = utc),
        )
    }
}
