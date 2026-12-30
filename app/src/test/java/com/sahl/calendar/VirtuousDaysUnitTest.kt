package com.sahl.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class VirtuousDaysUnitTest {

    @Test
    fun whiteDaysAcrossAllTwelveHijriMonthsExcludeRamadanAnd13DhulHijjah() {
        val hijriYear = 1446
        for (month in 1..12) {
            for (day in 13..15) {
                val greg = HijriCalendarEngine.toGregorian(hijriYear, month, day, offsetDays = 0)
                val info = VirtuousDaysEngine.evaluate(greg, offsetDays = 0)
                assertEquals("Hijri month mismatch", month, info.hijriMonth)
                assertEquals("Hijri day mismatch", day, info.hijriDay)

                when {
                    month == 9 -> {
                        assertTrue("Ramadan 13-15 must be obligatory", info.isObligatoryFasting)
                        assertFalse("Ramadan 13-15 must NOT be tagged as voluntary White Day", info.tags.contains(VirtuousDayKind.WHITE_DAY))
                        assertFalse("Ramadan 13-15 must NOT be Sunnah fasting", info.isSunnahFasting)
                    }
                    month == 12 && day == 13 -> {
                        assertTrue("13 Dhul-Hijjah must be forbidden fasting", info.isForbiddenFasting)
                        assertFalse("13 Dhul-Hijjah must NOT be Sunnah fasting", info.isSunnahFasting)
                        assertFalse("13 Dhul-Hijjah must NOT be White Day", info.tags.contains(VirtuousDayKind.WHITE_DAY))
                        assertTrue("13 Dhul-Hijjah must be Tashreeq", info.tags.contains(VirtuousDayKind.TASHREEQ))
                        assertNull(
                            "HijriCalendarEngine.occasionFor must NOT label 13 Dhul-Hijjah as WHITE_DAY",
                            HijriCalendarEngine.occasionFor(greg, 0),
                        )
                    }
                    else -> {
                        assertTrue("Month $month day $day must be White Day", info.tags.contains(VirtuousDayKind.WHITE_DAY))
                        assertTrue("Month $month day $day must be Sunnah fasting", info.isSunnahFasting)
                        assertFalse("Month $month day $day must not be forbidden", info.isForbiddenFasting)
                    }
                }
            }
        }
    }

    @Test
    fun forbiddenDaysNeverHaveFastingTagsEvenOnMondayOrThursday() {
        // Test across multiple Hijri years to ensure we hit forbidden days falling on Mon & Thu.
        var sawMonOrThuForbidden = false
        for (hijriYear in 1445..1452) {
            val forbiddenPairs = listOf(10 to 1, 12 to 10, 12 to 11, 12 to 12, 12 to 13)
            for ((hm, hd) in forbiddenPairs) {
                val greg = HijriCalendarEngine.toGregorian(hijriYear, hm, hd, offsetDays = 0)
                if (greg.dayOfWeek == DayOfWeek.MONDAY || greg.dayOfWeek == DayOfWeek.THURSDAY) {
                    sawMonOrThuForbidden = true
                }
                val info = VirtuousDaysEngine.evaluate(greg, offsetDays = 0)
                assertTrue("$hijriYear-$hm-$hd must be forbidden", info.isForbiddenFasting)
                assertFalse("$hijriYear-$hm-$hd must not be Sunnah fast", info.isSunnahFasting)
                assertFalse("$hijriYear-$hm-$hd must not be obligatory", info.isObligatoryFasting)
                assertFalse("$hijriYear-$hm-$hd must not have MON/THU tag", info.tags.contains(VirtuousDayKind.MONDAY_THURSDAY))
                assertFalse("$hijriYear-$hm-$hd must not have WHITE_DAY tag", info.tags.contains(VirtuousDayKind.WHITE_DAY))
                assertFalse("$hijriYear-$hm-$hd must not have SHAWWAL_WINDOW tag", info.tags.contains(VirtuousDayKind.SHAWWAL_WINDOW))
                assertEquals(VirtuousBadgeStyle.FORBIDDEN_CELEBRATION, info.badgeStyle)
            }
        }
        assertTrue("Test window should cover at least one forbidden day on Mon/Thu", sawMonOrThuForbidden)
    }

    @Test
    fun ramadanExcludesVoluntaryMonThuAndMarksLastTenNights() {
        val hijriYear = 1446
        val ramadanLen = HijriCalendarEngine.hijriMonthLength(hijriYear, 9)
        var monThuSeen = 0
        for (day in 1..ramadanLen) {
            val greg = HijriCalendarEngine.toGregorian(hijriYear, 9, day, offsetDays = 0)
            val info = VirtuousDaysEngine.evaluate(greg, offsetDays = 0)
            if (greg.dayOfWeek == DayOfWeek.MONDAY || greg.dayOfWeek == DayOfWeek.THURSDAY) {
                monThuSeen++
            }
            assertTrue("Ramadan day $day must be obligatory", info.isObligatoryFasting)
            assertFalse("Ramadan day $day must not be voluntary Sunnah fast", info.isSunnahFasting)
            assertFalse("Ramadan day $day must not include MONDAY_THURSDAY", info.tags.contains(VirtuousDayKind.MONDAY_THURSDAY))
            assertFalse("Ramadan day $day must not include WHITE_DAY", info.tags.contains(VirtuousDayKind.WHITE_DAY))
            assertTrue("Ramadan day $day must include RAMADAN", info.tags.contains(VirtuousDayKind.RAMADAN))
            if (day >= 21) {
                assertTrue("Ramadan day $day must include LAST_TEN_NIGHTS", info.tags.contains(VirtuousDayKind.LAST_TEN_NIGHTS))
            } else {
                assertFalse("Ramadan day $day must not include LAST_TEN_NIGHTS", info.tags.contains(VirtuousDayKind.LAST_TEN_NIGHTS))
            }
        }
        assertTrue("Ramadan should contain Mondays and Thursdays", monThuSeen >= 8)
    }

    @Test
    fun majorDaysAndShawwalWindowDetectedAccurately() {
        val hijriYear = 1446

        // Tasu'a (9 Muharram) & Ashura (10 Muharram)
        val tasua = HijriCalendarEngine.toGregorian(hijriYear, 1, 9, 0)
        assertTrue(VirtuousDaysEngine.evaluate(tasua, 0).tags.contains(VirtuousDayKind.TASUA))
        val ashura = HijriCalendarEngine.toGregorian(hijriYear, 1, 10, 0)
        assertTrue(VirtuousDaysEngine.evaluate(ashura, 0).tags.contains(VirtuousDayKind.ASHURA))

        // First 8 days of Dhul-Hijjah -> DHUL_HIJJAH_TEN
        for (d in 1..8) {
            val greg = HijriCalendarEngine.toGregorian(hijriYear, 12, d, 0)
            val info = VirtuousDaysEngine.evaluate(greg, 0)
            assertTrue("Dhul-Hijjah $d should have DHUL_HIJJAH_TEN", info.tags.contains(VirtuousDayKind.DHUL_HIJJAH_TEN))
            assertTrue("Dhul-Hijjah $d should be Sunnah fasting", info.isSunnahFasting)
        }

        // Day of Arafah (9 Dhul-Hijjah)
        val arafah = HijriCalendarEngine.toGregorian(hijriYear, 12, 9, 0)
        val arafahInfo = VirtuousDaysEngine.evaluate(arafah, 0)
        assertTrue(arafahInfo.tags.contains(VirtuousDayKind.ARAFAH))
        assertTrue(arafahInfo.isSunnahFasting)

        // Eid al-Adha (10 Dhul-Hijjah)
        val eidAdha = HijriCalendarEngine.toGregorian(hijriYear, 12, 10, 0)
        val eidAdhaInfo = VirtuousDaysEngine.evaluate(eidAdha, 0)
        assertTrue(eidAdhaInfo.tags.contains(VirtuousDayKind.EID_ADHA))
        assertTrue(eidAdhaInfo.isForbiddenFasting)

        // Eid al-Fitr (1 Shawwal) vs Shawwal window (2..end)
        val eidFitr = HijriCalendarEngine.toGregorian(hijriYear, 10, 1, 0)
        val eidFitrInfo = VirtuousDaysEngine.evaluate(eidFitr, 0)
        assertTrue(eidFitrInfo.tags.contains(VirtuousDayKind.EID_FITR))
        assertFalse(eidFitrInfo.tags.contains(VirtuousDayKind.SHAWWAL_WINDOW))

        val shawwalLen = HijriCalendarEngine.hijriMonthLength(hijriYear, 10)
        for (d in 2..shawwalLen) {
            val greg = HijriCalendarEngine.toGregorian(hijriYear, 10, d, 0)
            assertTrue(
                "Shawwal $d should be in SHAWWAL_WINDOW",
                VirtuousDaysEngine.evaluate(greg, 0).tags.contains(VirtuousDayKind.SHAWWAL_WINDOW),
            )
        }
    }

    @Test
    fun hijriOffsetShiftsVirtuousTagsProperly() {
        val baseArafah = HijriCalendarEngine.toGregorian(1446, 12, 9, offsetDays = 0)
        assertTrue(VirtuousDaysEngine.evaluate(baseArafah, offsetDays = 0).tags.contains(VirtuousDayKind.ARAFAH))
        // With +1 offset, 9 Dhul-Hijjah falls one Gregorian day earlier
        assertTrue(VirtuousDaysEngine.evaluate(baseArafah.minusDays(1), offsetDays = +1).tags.contains(VirtuousDayKind.ARAFAH))
        assertTrue(VirtuousDaysEngine.evaluate(baseArafah, offsetDays = +1).isForbiddenFasting)
    }

    @Test
    fun nightBeforeReminderCrossesMonthAndYearBoundariesAndRespectsFilters() {
        // 1) Respects hour cutoff and skips to next Mon/Thu across Gregorian year boundary
        // 2026-12-31 is Thursday. If now is 2026-12-30 at 21:00 (past 20:00 reminder hour),
        // it must skip Thu 2026-12-31 and find the next valid target in January 2027.
        val nowLate = LocalDateTime.of(2026, 12, 30, 21, 0)
        val prefMonThu = ReminderPreference(whiteDays = false, monThu = true, majorDays = false, reminderHour = 20)
        val next = VirtuousDaysEngine.nextNightBeforeReminder(nowLate, offsetDays = 0, pref = prefMonThu)
        assertNotNull(next)
        assertEquals(LocalDate.of(2027, 1, 4), next!!.targetDate) // Monday 2027-01-04
        assertEquals(LocalDateTime.of(LocalDate.of(2027, 1, 3), LocalTime.of(20, 0)), next.triggerDateTime)
        assertTrue(next.tags.contains(VirtuousDayKind.MONDAY_THURSDAY))

        // 2) Major days only skips Tashreeq and finds Tasu'a / Ashura across Hijri year boundary
        val dhulHijjah11 = HijriCalendarEngine.toGregorian(1446, 12, 11, 0)
        val prefMajor = ReminderPreference(whiteDays = false, monThu = false, majorDays = true, reminderHour = 19)
        val nextMajor = VirtuousDaysEngine.nextNightBeforeReminder(
            now = LocalDateTime.of(dhulHijjah11, LocalTime.of(10, 0)),
            offsetDays = 0,
            pref = prefMajor,
            maxDaysAhead = 60,
        )
        assertNotNull(nextMajor)
        val expectedTasua = HijriCalendarEngine.toGregorian(1447, 1, 9, 0)
        assertEquals(expectedTasua, nextMajor!!.targetDate)
        assertEquals(LocalDateTime.of(expectedTasua.minusDays(1), LocalTime.of(19, 0)), nextMajor.triggerDateTime)

        // 3) All categories disabled returns null
        val prefNone = ReminderPreference(whiteDays = false, monThu = false, majorDays = false)
        assertNull(VirtuousDaysEngine.nextNightBeforeReminder(nowLate, 0, prefNone))

        // 4) Never returns a forbidden day or Ramadan day even if all categories are ON
        val ramadan10 = HijriCalendarEngine.toGregorian(1446, 9, 10, 0)
        val prefAll = ReminderPreference(whiteDays = true, monThu = true, majorDays = true, reminderHour = 20)
        val afterRamadan = VirtuousDaysEngine.nextNightBeforeReminder(
            now = LocalDateTime.of(ramadan10, LocalTime.of(12, 0)),
            offsetDays = 0,
            pref = prefAll,
            maxDaysAhead = 45,
        )
        assertNotNull(afterRamadan)
        val targetInfo = VirtuousDaysEngine.evaluate(afterRamadan!!.targetDate, 0)
        assertFalse("Reminder must never fire for Ramadan obligatory fast", targetInfo.isObligatoryFasting)
        assertFalse("Reminder must never fire for forbidden fasting day", targetInfo.isForbiddenFasting)
    }
}
