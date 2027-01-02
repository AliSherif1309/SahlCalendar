package com.sahl.calendar

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class FardPrayer(
    val labelEn: String,
    val labelAr: String,
) {
    FAJR("Fajr", "الفجر"),
    DHUHR("Dhuhr", "الظهر"),
    ASR("Asr", "العصر"),
    MAGHRIB("Maghrib", "المغرب"),
    ISHA("Isha", "العشاء"),
}

data class PrayerConflict(
    val prayer: PrayerSlot,
    val fard: FardPrayer,
    val isFridayJumuah: Boolean,
    val windowStartMillis: Long,
    val windowEndMillis: Long,
    val blockMinutes: Int,
    val shiftBeforeStartMillis: Long,
    val shiftBeforeEndMillis: Long,
    val shiftAfterStartMillis: Long,
    val shiftAfterEndMillis: Long,
)

/**
 * Pure Kotlin prayer-window conflict guard for SahlCalendar (Sahl Union 2.0 #5).
 * Detects overlaps with the 5 daily fard prayers (default 20m block, 45m for Friday Jumu'ah),
 * explicitly excludes Sunrise/Shuruq, and computes exact non-overlapping shift suggestions.
 */
object PrayerConflictGuard {
    const val DEFAULT_PRAYER_BLOCK_MIN = 20
    const val DEFAULT_JUMUAH_BLOCK_MIN = 45
    const val DEFAULT_BEFORE_BUFFER_MIN = 5

    /**
     * Classifies a prayer name (EN or AR) into one of the 5 fard prayers.
     * Returns null for Sunrise/Shuruq/Ishraq/Midnight/Tahajjud or unknown names.
     */
    fun classifyFard(name: String): FardPrayer? {
        val norm = name.trim().lowercase(Locale.ROOT)
        if (norm.isEmpty()) return null
        if (norm.contains("sunrise") || norm.contains("shuruq") || norm.contains("shurooq") ||
            norm.contains("ishraq") || norm.contains("شروق") || norm.contains("الشروق") ||
            norm.contains("midnight") || norm.contains("tahajjud") || norm.contains("منتصف") ||
            norm.contains("تهجد") || norm.contains("إشراق") || norm.contains("اشراق") ||
            norm.contains("duha") || norm.contains("الضحى") || norm.contains("ضحى")
        ) {
            return null
        }
        return when {
            norm.contains("fajr") || norm.contains("dawn") || norm.contains("فجر") -> FardPrayer.FAJR
            norm.contains("dhuhr") || norm.contains("zuhr") || norm.contains("zohr") ||
                norm.contains("jumuah") || norm.contains("jummah") || norm.contains("jum'ah") ||
                norm.contains("ظهر") || norm.contains("جمعة") || norm.contains("جمعه") -> FardPrayer.DHUHR
            norm.contains("asr") || norm.contains("عصر") -> FardPrayer.ASR
            norm.contains("maghrib") || norm.contains("magrib") || norm.contains("مغرب") -> FardPrayer.MAGHRIB
            norm.contains("isha") || norm.contains("ishaa") || norm.contains("عشاء") -> FardPrayer.ISHA
            else -> null
        }
    }

    /**
     * Filters a prayer list down to the 5 fard prayers sorted chronologically.
     */
    fun filterFardPrayers(prayers: List<PrayerSlot>): List<PrayerSlot> =
        prayers.filter { classifyFard(it.name) != null }.sortedBy { it.timeMillis }

    /**
     * Returns true when [slot] is Dhuhr/Jumu'ah on a Friday in [zone].
     */
    fun isFridayJumuah(slot: PrayerSlot, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        val fard = classifyFard(slot.name) ?: return false
        if (fard != FardPrayer.DHUHR) return false
        val dayOfWeek = Instant.ofEpochMilli(slot.timeMillis).atZone(zone).dayOfWeek
        return dayOfWeek == DayOfWeek.FRIDAY
    }

    /**
     * Returns the prayer block duration in minutes (45m for Friday Jumu'ah, 20m default otherwise).
     */
    fun blockMinutesFor(
        slot: PrayerSlot,
        zone: ZoneId = ZoneId.systemDefault(),
        prayerBlockMinutes: Int = DEFAULT_PRAYER_BLOCK_MIN,
        jumuahBlockMinutes: Int = DEFAULT_JUMUAH_BLOCK_MIN,
    ): Int {
        val defaultBlock = prayerBlockMinutes.coerceAtLeast(1)
        return if (isFridayJumuah(slot, zone)) {
            jumuahBlockMinutes.coerceAtLeast(defaultBlock)
        } else {
            defaultBlock
        }
    }

    /**
     * Checks whether an event interval `[startEpochMs, endEpochMs]` (or point reminder when
     * `endEpochMs <= startEpochMs`) overlaps any fard prayer window.
     */
    fun findConflict(
        startEpochMs: Long,
        endEpochMs: Long,
        prayers: List<PrayerSlot>,
        zone: ZoneId = ZoneId.systemDefault(),
        prayerBlockMinutes: Int = DEFAULT_PRAYER_BLOCK_MIN,
        jumuahBlockMinutes: Int = DEFAULT_JUMUAH_BLOCK_MIN,
        bufferBeforeMinutes: Int = DEFAULT_BEFORE_BUFFER_MIN,
    ): PrayerConflict? {
        val durationMs = (endEpochMs - startEpochMs).coerceAtLeast(0L)
        val effEnd = if (durationMs == 0L) startEpochMs + 1L else endEpochMs
        val bufferMs = bufferBeforeMinutes.coerceAtLeast(0) * 60_000L

        for (slot in prayers.sortedBy { it.timeMillis }) {
            val fard = classifyFard(slot.name) ?: continue
            val isJumuah = fard == FardPrayer.DHUHR &&
                Instant.ofEpochMilli(slot.timeMillis).atZone(zone).dayOfWeek == DayOfWeek.FRIDAY
            val blockMin = if (isJumuah) {
                jumuahBlockMinutes.coerceAtLeast(prayerBlockMinutes.coerceAtLeast(1))
            } else {
                prayerBlockMinutes.coerceAtLeast(1)
            }
            val pStart = slot.timeMillis
            val pEnd = pStart + blockMin * 60_000L

            if (startEpochMs < pEnd && effEnd > pStart) {
                val beforeEnd = pStart - bufferMs
                val beforeStart = beforeEnd - durationMs
                val afterStart = pEnd
                val afterEnd = afterStart + durationMs
                return PrayerConflict(
                    prayer = slot,
                    fard = fard,
                    isFridayJumuah = isJumuah,
                    windowStartMillis = pStart,
                    windowEndMillis = pEnd,
                    blockMinutes = blockMin,
                    shiftBeforeStartMillis = beforeStart,
                    shiftBeforeEndMillis = beforeEnd,
                    shiftAfterStartMillis = afterStart,
                    shiftAfterEndMillis = afterEnd,
                )
            }
        }
        return null
    }

    fun localizedPrayerName(fard: FardPrayer, isFridayJumuah: Boolean, arabic: Boolean): String = when {
        isFridayJumuah && arabic -> "الجمعة"
        isFridayJumuah -> "Jumu'ah"
        arabic -> fard.labelAr
        else -> fard.labelEn
    }

    /**
     * Formats a concise EN/AR conflict message, e.g.:
     * - EN: "Overlaps Asr prayer window (3:18 PM)"
     * - AR: "يتعارض مع وقت صلاة العصر (3:18 م)"
     */
    fun formatMessage(
        conflict: PrayerConflict,
        arabic: Boolean,
        useArabicNumerals: Boolean,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val zdt = Instant.ofEpochMilli(conflict.prayer.timeMillis).atZone(zone)
        val rawTime = zdt.format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))
        val localizedTime = if (arabic) {
            rawTime.replace("AM", "ص").replace("PM", "م")
        } else {
            rawTime
        }
        val formattedTime = NumeralFormatter.formatDigits(localizedTime, useArabicNumerals)
        val prayerLabel = localizedPrayerName(conflict.fard, conflict.isFridayJumuah, arabic)
        return if (arabic) {
            "يتعارض مع وقت صلاة $prayerLabel ($formattedTime)"
        } else {
            "Overlaps $prayerLabel prayer window ($formattedTime)"
        }
    }
}
