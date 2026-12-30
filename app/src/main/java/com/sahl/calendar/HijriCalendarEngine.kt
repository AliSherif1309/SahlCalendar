package com.sahl.calendar

import java.time.LocalDate
import java.time.YearMonth
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

/**
 * Umm al-Qura Hijri conversion engine using JDK's built-in [HijrahDate] (matching SahlAdhan convention).
 * Zero third-party dependencies.
 */
object HijriCalendarEngine {
    const val MIN_OFFSET = -2
    const val MAX_OFFSET = 2

    private val MONTHS_EN = arrayOf(
        "Muharram", "Safar", "Rabi' al-Awwal", "Rabi' al-Thani",
        "Jumada al-Ula", "Jumada al-Akhirah", "Rajab", "Sha'ban",
        "Ramadan", "Shawwal", "Dhu al-Qi'dah", "Dhu al-Hijjah",
    )

    private val MONTHS_AR = arrayOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخر",
        "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان",
        "رمضان", "شوال", "ذو القعدة", "ذو الحجة",
    )

    fun clampOffset(offset: Int): Int = offset.coerceIn(MIN_OFFSET, MAX_OFFSET)

    fun toHijri(date: LocalDate, offsetDays: Int = 0): HijrahDate {
        val clamped = clampOffset(offsetDays)
        return HijrahDate.from(date.plusDays(clamped.toLong()))
    }

    /**
     * Converts a Hijri (Umm al-Qura) date back to Gregorian, respecting the ±2 day [offsetDays].
     * Day is clamped to the valid length of that Hijri month (29 or 30).
     */
    fun toGregorian(
        hijriYear: Int,
        hijriMonth: Int,
        hijriDay: Int,
        offsetDays: Int = 0,
    ): LocalDate {
        val clampedOffset = clampOffset(offsetDays)
        val clampedYear = hijriYear.coerceIn(1300, 1600)
        val clampedMonth = hijriMonth.coerceIn(1, 12)
        val maxDay = hijriMonthLength(clampedYear, clampedMonth)
        val clampedDay = hijriDay.coerceIn(1, maxDay)
        val hd = HijrahDate.of(clampedYear, clampedMonth, clampedDay)
        return LocalDate.from(hd).minusDays(clampedOffset.toLong())
    }

    fun hijriMonthLength(hijriYear: Int, hijriMonth: Int): Int = runCatching {
        HijrahDate.of(hijriYear.coerceIn(1300, 1600), hijriMonth.coerceIn(1, 12), 1).lengthOfMonth()
    }.getOrDefault(30)

    fun hijriYear(date: LocalDate, offsetDays: Int = 0): Int =
        toHijri(date, offsetDays).get(ChronoField.YEAR)

    fun hijriMonth(date: LocalDate, offsetDays: Int = 0): Int =
        toHijri(date, offsetDays).get(ChronoField.MONTH_OF_YEAR)

    fun hijriDay(date: LocalDate, offsetDays: Int = 0): Int =
        toHijri(date, offsetDays).get(ChronoField.DAY_OF_MONTH)

    fun monthName(month1To12: Int, arabic: Boolean): String {
        val idx = (month1To12 - 1).coerceIn(0, 11)
        return if (arabic) MONTHS_AR[idx] else MONTHS_EN[idx]
    }

    fun formatFull(
        date: LocalDate,
        offsetDays: Int,
        arabic: Boolean,
        useArabicNumerals: Boolean,
    ): String {
        val hd = toHijri(date, offsetDays)
        val day = hd.get(ChronoField.DAY_OF_MONTH)
        val month = hd.get(ChronoField.MONTH_OF_YEAR)
        val year = hd.get(ChronoField.YEAR)
        val suffix = if (arabic) "هـ" else "AH"
        val raw = "$day ${monthName(month, arabic)} $year $suffix"
        return NumeralFormatter.formatDigits(raw, useArabicNumerals)
    }

    fun formatMonthRange(
        month: YearMonth,
        offsetDays: Int,
        arabic: Boolean,
        useArabicNumerals: Boolean,
    ): String {
        val start = toHijri(month.atDay(1), offsetDays)
        val end = toHijri(month.atEndOfMonth(), offsetDays)
        val sm = start.get(ChronoField.MONTH_OF_YEAR)
        val sy = start.get(ChronoField.YEAR)
        val em = end.get(ChronoField.MONTH_OF_YEAR)
        val ey = end.get(ChronoField.YEAR)
        val suffix = if (arabic) "هـ" else "AH"
        val raw = when {
            sm == em && sy == ey -> "${monthName(sm, arabic)} $sy $suffix"
            sy == ey -> "${monthName(sm, arabic)} – ${monthName(em, arabic)} $ey $suffix"
            else -> "${monthName(sm, arabic)} $sy – ${monthName(em, arabic)} $ey $suffix"
        }
        return NumeralFormatter.formatDigits(raw, useArabicNumerals)
    }

    /**
     * Returns any notable Islamic occasion for the given Gregorian date (after applying [offsetDays]).
     */
    fun occasionFor(date: LocalDate, offsetDays: Int = 0): IslamicOccasion? {
        val hd = toHijri(date, offsetDays)
        val hm = hd.get(ChronoField.MONTH_OF_YEAR)
        val hday = hd.get(ChronoField.DAY_OF_MONTH)
        return when {
            hm == 1 && hday == 1 -> IslamicOccasion.MUHARRAM_NEW_YEAR
            hm == 1 && hday == 10 -> IslamicOccasion.ASHURA
            hm == 9 && hday == 1 -> IslamicOccasion.RAMADAN_START
            hm == 10 && hday == 1 -> IslamicOccasion.EID_FITR
            hm == 12 && hday == 9 -> IslamicOccasion.ARAFAH
            hm == 12 && hday == 10 -> IslamicOccasion.EID_ADHA
            hday in 13..15 && !(hm == 12 && hday == 13) -> IslamicOccasion.WHITE_DAY
            else -> null
        }
    }

    fun occasionLabelRes(occasion: IslamicOccasion): Int = when (occasion) {
        IslamicOccasion.MUHARRAM_NEW_YEAR -> R.string.occ_muharram
        IslamicOccasion.ASHURA -> R.string.occ_ashura
        IslamicOccasion.RAMADAN_START -> R.string.occ_ramadan
        IslamicOccasion.EID_FITR -> R.string.occ_eid_fitr
        IslamicOccasion.ARAFAH -> R.string.occ_arafah
        IslamicOccasion.EID_ADHA -> R.string.occ_eid_adha
        IslamicOccasion.WHITE_DAY -> R.string.occ_white_day
    }
}
