package com.sahl.calendar

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoField

/**
 * Categories for the opt-in Islamic Virtuous Days & Sunnah Fasting layer.
 * Pure Kotlin / JDK 17 — 100% offline, deterministic, and testable on the JVM.
 */
enum class VirtuousDayKind(
    val isSunnahFast: Boolean,
    val isObligatoryFast: Boolean,
    val isForbiddenFast: Boolean,
    val isMajor: Boolean,
    val titleRes: Int,
    val virtueRes: Int,
    val sourceRes: Int,
) {
    EID_FITR(
        isSunnahFast = false,
        isObligatoryFast = false,
        isForbiddenFast = true,
        isMajor = true,
        titleRes = R.string.virt_eid_fitr_title,
        virtueRes = R.string.virt_eid_fitr_body,
        sourceRes = R.string.virt_eid_fitr_src,
    ),
    EID_ADHA(
        isSunnahFast = false,
        isObligatoryFast = false,
        isForbiddenFast = true,
        isMajor = true,
        titleRes = R.string.virt_eid_adha_title,
        virtueRes = R.string.virt_eid_adha_body,
        sourceRes = R.string.virt_eid_adha_src,
    ),
    TASHREEQ(
        isSunnahFast = false,
        isObligatoryFast = false,
        isForbiddenFast = true,
        isMajor = false,
        titleRes = R.string.virt_tashreeq_title,
        virtueRes = R.string.virt_tashreeq_body,
        sourceRes = R.string.virt_tashreeq_src,
    ),
    ARAFAH(
        isSunnahFast = true,
        isObligatoryFast = false,
        isForbiddenFast = false,
        isMajor = true,
        titleRes = R.string.virt_arafah_title,
        virtueRes = R.string.virt_arafah_body,
        sourceRes = R.string.virt_arafah_src,
    ),
    DHUL_HIJJAH_TEN(
        isSunnahFast = true,
        isObligatoryFast = false,
        isForbiddenFast = false,
        isMajor = false,
        titleRes = R.string.virt_dhul_hijjah_ten_title,
        virtueRes = R.string.virt_dhul_hijjah_ten_body,
        sourceRes = R.string.virt_dhul_hijjah_ten_src,
    ),
    TASUA(
        isSunnahFast = true,
        isObligatoryFast = false,
        isForbiddenFast = false,
        isMajor = true,
        titleRes = R.string.virt_tasua_title,
        virtueRes = R.string.virt_tasua_body,
        sourceRes = R.string.virt_tasua_src,
    ),
    ASHURA(
        isSunnahFast = true,
        isObligatoryFast = false,
        isForbiddenFast = false,
        isMajor = true,
        titleRes = R.string.virt_ashura_title,
        virtueRes = R.string.virt_ashura_body,
        sourceRes = R.string.virt_ashura_src,
    ),
    RAMADAN(
        isSunnahFast = false,
        isObligatoryFast = true,
        isForbiddenFast = false,
        isMajor = false,
        titleRes = R.string.virt_ramadan_title,
        virtueRes = R.string.virt_ramadan_body,
        sourceRes = R.string.virt_ramadan_src,
    ),
    LAST_TEN_NIGHTS(
        isSunnahFast = false,
        isObligatoryFast = true,
        isForbiddenFast = false,
        isMajor = true,
        titleRes = R.string.virt_last_ten_title,
        virtueRes = R.string.virt_last_ten_body,
        sourceRes = R.string.virt_last_ten_src,
    ),
    SHAWWAL_WINDOW(
        isSunnahFast = true,
        isObligatoryFast = false,
        isForbiddenFast = false,
        isMajor = false,
        titleRes = R.string.virt_shawwal_title,
        virtueRes = R.string.virt_shawwal_body,
        sourceRes = R.string.virt_shawwal_src,
    ),
    WHITE_DAY(
        isSunnahFast = true,
        isObligatoryFast = false,
        isForbiddenFast = false,
        isMajor = false,
        titleRes = R.string.virt_white_day_title,
        virtueRes = R.string.virt_white_day_body,
        sourceRes = R.string.virt_white_day_src,
    ),
    MONDAY_THURSDAY(
        isSunnahFast = true,
        isObligatoryFast = false,
        isForbiddenFast = false,
        isMajor = false,
        titleRes = R.string.virt_mon_thu_title,
        virtueRes = R.string.virt_mon_thu_body,
        sourceRes = R.string.virt_mon_thu_src,
    ),
}

enum class VirtuousBadgeStyle {
    NONE,
    SUNNAH_FAST,
    OBLIGATORY_FAST,
    FORBIDDEN_CELEBRATION,
    VIRTUOUS_WINDOW,
}

data class VirtuousDayInfo(
    val date: LocalDate,
    val hijriMonth: Int,
    val hijriDay: Int,
    val tags: List<VirtuousDayKind>,
) {
    val isForbiddenFasting: Boolean
        get() = tags.any { it.isForbiddenFast }

    val isObligatoryFasting: Boolean
        get() = !isForbiddenFasting && tags.any { it.isObligatoryFast }

    val isSunnahFasting: Boolean
        get() = !isForbiddenFasting && !isObligatoryFasting && tags.any { it.isSunnahFast }

    val isRecommendedSpecificFast: Boolean
        get() = !isForbiddenFasting && !isObligatoryFasting && tags.any {
            it == VirtuousDayKind.ARAFAH ||
                it == VirtuousDayKind.TASUA ||
                it == VirtuousDayKind.ASHURA ||
                it == VirtuousDayKind.WHITE_DAY ||
                it == VirtuousDayKind.MONDAY_THURSDAY ||
                it == VirtuousDayKind.DHUL_HIJJAH_TEN
        }

    val primaryTag: VirtuousDayKind?
        get() = tags.firstOrNull()

    val badgeStyle: VirtuousBadgeStyle
        get() = when {
            isForbiddenFasting -> VirtuousBadgeStyle.FORBIDDEN_CELEBRATION
            isObligatoryFasting -> VirtuousBadgeStyle.OBLIGATORY_FAST
            isRecommendedSpecificFast -> VirtuousBadgeStyle.SUNNAH_FAST
            tags.contains(VirtuousDayKind.SHAWWAL_WINDOW) -> VirtuousBadgeStyle.VIRTUOUS_WINDOW
            else -> VirtuousBadgeStyle.NONE
        }
}

data class ReminderPreference(
    val whiteDays: Boolean = true,
    val monThu: Boolean = true,
    val majorDays: Boolean = true,
    val reminderHour: Int = 20,
)

data class FastingReminderTarget(
    val targetDate: LocalDate,
    val triggerDateTime: LocalDateTime,
    val tags: List<VirtuousDayKind>,
)

object VirtuousDaysEngine {
    const val DEFAULT_REMINDER_HOUR = 20

    /**
     * Returns true for the five days of the Islamic year on which fasting is forbidden:
     * - 1 Shawwal (Eid al-Fitr)
     * - 10 Dhul-Hijjah (Eid al-Adha)
     * - 11, 12, 13 Dhul-Hijjah (Days of Tashreeq)
     */
    fun isForbiddenFastingDay(hijriMonth: Int, hijriDay: Int): Boolean =
        (hijriMonth == 10 && hijriDay == 1) ||
            (hijriMonth == 12 && hijriDay in 10..13)

    /**
     * Returns true when the given Hijri date is one of the White Days (13, 14, 15)
     * AND is eligible for voluntary Sunnah fasting (excludes Ramadan and 13 Dhul-Hijjah).
     */
    fun isSunnahWhiteDay(hijriMonth: Int, hijriDay: Int): Boolean =
        hijriDay in 13..15 &&
            hijriMonth != 9 &&
            !(hijriMonth == 12 && hijriDay == 13)

    /**
     * Returns true when the given day is Monday or Thursday AND eligible for voluntary
     * Sunnah fasting (excludes Ramadan, Eid al-Fitr, Eid al-Adha, and Days of Tashreeq).
     */
    fun isSunnahMonThu(dayOfWeek: DayOfWeek, hijriMonth: Int, hijriDay: Int): Boolean {
        val isMonOrThu = dayOfWeek == DayOfWeek.MONDAY || dayOfWeek == DayOfWeek.THURSDAY
        if (!isMonOrThu) return false
        if (hijriMonth == 9) return false
        if (isForbiddenFastingDay(hijriMonth, hijriDay)) return false
        return true
    }

    /**
     * Evaluates all applicable virtuous / fasting tags for a Gregorian [date],
     * respecting the Hijri day [offsetDays] (-2..+2) and strict fiqh exclusions.
     */
    fun evaluate(date: LocalDate, offsetDays: Int = 0): VirtuousDayInfo {
        val hd = HijriCalendarEngine.toHijri(date, offsetDays)
        val hm = hd.get(ChronoField.MONTH_OF_YEAR)
        val hday = hd.get(ChronoField.DAY_OF_MONTH)
        val dow = date.dayOfWeek
        val tags = mutableListOf<VirtuousDayKind>()

        // 1. Forbidden fasting days (strictly separated; no fasting tag may coexist)
        if (hm == 10 && hday == 1) {
            tags += VirtuousDayKind.EID_FITR
            return VirtuousDayInfo(date, hm, hday, tags)
        }
        if (hm == 12 && hday == 10) {
            tags += VirtuousDayKind.EID_ADHA
            return VirtuousDayInfo(date, hm, hday, tags)
        }
        if (hm == 12 && hday in 11..13) {
            tags += VirtuousDayKind.TASHREEQ
            return VirtuousDayInfo(date, hm, hday, tags)
        }

        // 2. Ramadan (obligatory fast — voluntary Mon/Thu & White Days tags are excluded)
        if (hm == 9) {
            if (hday >= 21) {
                tags += VirtuousDayKind.LAST_TEN_NIGHTS
            }
            tags += VirtuousDayKind.RAMADAN
            return VirtuousDayInfo(date, hm, hday, tags)
        }

        // 3. Major Sunnah fasting days
        if (hm == 12 && hday == 9) {
            tags += VirtuousDayKind.ARAFAH
        }
        if (hm == 1 && hday == 10) {
            tags += VirtuousDayKind.ASHURA
        }
        if (hm == 1 && hday == 9) {
            tags += VirtuousDayKind.TASUA
        }

        // 4. First 9 days of Dhul-Hijjah (10th is Eid al-Adha, handled above)
        if (hm == 12 && hday in 1..8) {
            tags += VirtuousDayKind.DHUL_HIJJAH_TEN
        }

        // 5. White Days (13, 14, 15 — excludes Ramadan & 13 Dhul-Hijjah already handled above)
        if (isSunnahWhiteDay(hm, hday)) {
            tags += VirtuousDayKind.WHITE_DAY
        }

        // 6. Mondays & Thursdays (excludes Ramadan, Eids, Tashreeq already handled above)
        if (isSunnahMonThu(dow, hm, hday)) {
            tags += VirtuousDayKind.MONDAY_THURSDAY
        }

        // 7. Shawwal six-day fasting reminder window (2..30 Shawwal — 1 Shawwal already returned)
        if (hm == 10 && hday >= 2) {
            tags += VirtuousDayKind.SHAWWAL_WINDOW
        }

        return VirtuousDayInfo(date, hm, hday, tags)
    }

    /**
     * Filters tags of [info] that qualify for a night-before reminder under [pref].
     * Forbidden days and Ramadan voluntary days never qualify.
     */
    fun reminderTagsFor(info: VirtuousDayInfo, pref: ReminderPreference): List<VirtuousDayKind> {
        if (info.isForbiddenFasting || info.isObligatoryFasting) return emptyList()
        return info.tags.filter { kind ->
            when (kind) {
                VirtuousDayKind.ARAFAH,
                VirtuousDayKind.ASHURA,
                VirtuousDayKind.TASUA,
                VirtuousDayKind.DHUL_HIJJAH_TEN -> pref.majorDays
                VirtuousDayKind.WHITE_DAY -> pref.whiteDays
                VirtuousDayKind.MONDAY_THURSDAY -> pref.monThu
                else -> false
            }
        }
    }

    /**
     * Finds the next upcoming night-before reminder strictly after [now].
     * For a fasting target date `T`, the reminder fires on `T - 1 day` at `pref.reminderHour:00`.
     * Scans across month and year boundaries up to [maxDaysAhead] days.
     */
    fun nextNightBeforeReminder(
        now: LocalDateTime,
        offsetDays: Int,
        pref: ReminderPreference,
        maxDaysAhead: Int = 60,
    ): FastingReminderTarget? {
        if (!pref.whiteDays && !pref.monThu && !pref.majorDays) return null
        val hour = pref.reminderHour.coerceIn(17, 23)
        val reminderTime = LocalTime.of(hour, 0)
        val baseDate = now.toLocalDate()

        for (delta in 1..maxDaysAhead) {
            val targetDate = baseDate.plusDays(delta.toLong())
            val triggerAt = LocalDateTime.of(targetDate.minusDays(1), reminderTime)
            if (!triggerAt.isAfter(now)) continue

            val info = evaluate(targetDate, offsetDays)
            val matching = reminderTagsFor(info, pref)
            if (matching.isNotEmpty()) {
                return FastingReminderTarget(
                    targetDate = targetDate,
                    triggerDateTime = triggerAt,
                    tags = matching,
                )
            }
        }
        return null
    }
}
