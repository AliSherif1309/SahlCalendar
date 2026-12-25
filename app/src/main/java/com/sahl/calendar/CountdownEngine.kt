package com.sahl.calendar

import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit

/**
 * Computes upcoming Islamic occasion countdowns + serializes custom personal countdowns.
 * Zero third-party dependencies, 100% JVM unit-testable.
 */
data class CustomCountdown(
    val id: String,
    val title: String,
    val targetDate: LocalDate,
)

data class CountdownItem(
    val id: String,
    val title: String,
    val targetDate: LocalDate,
    val daysRemaining: Long,
    val isIslamic: Boolean,
    val occasion: IslamicOccasion? = null,
)

object CountdownEngine {
    private val MAJOR_ISLAMIC_TARGETS = listOf(
        Triple(IslamicOccasion.RAMADAN_START, 9, 1),
        Triple(IslamicOccasion.EID_FITR, 10, 1),
        Triple(IslamicOccasion.ARAFAH, 12, 9),
        Triple(IslamicOccasion.EID_ADHA, 12, 10),
    )

    fun daysUntil(today: LocalDate, target: LocalDate): Long =
        ChronoUnit.DAYS.between(today, target)

    /**
     * Finds the next Gregorian date for the given Hijri month & day on or after [today],
     * respecting the user's ±2 day [offsetDays].
     */
    fun nextIslamicDate(
        today: LocalDate,
        hijriMonth: Int,
        hijriDay: Int,
        offsetDays: Int = 0,
    ): LocalDate {
        val clampedOffset = HijriCalendarEngine.clampOffset(offsetDays).toLong()
        val currentHijri = HijriCalendarEngine.toHijri(today, offsetDays)
        val currentHy = currentHijri.get(ChronoField.YEAR)

        for (hy in currentHy..(currentHy + 2)) {
            val candidate = runCatching {
                val hd = HijrahDate.of(hy, hijriMonth, hijriDay)
                LocalDate.from(hd).minusDays(clampedOffset)
            }.getOrNull() ?: continue
            if (!candidate.isBefore(today)) {
                return candidate
            }
        }
        return today
    }

    fun upcomingIslamicCountdowns(
        today: LocalDate,
        offsetDays: Int = 0,
        titleProvider: (IslamicOccasion) -> String,
    ): List<CountdownItem> = MAJOR_ISLAMIC_TARGETS.map { (occ, hm, hd) ->
        val target = nextIslamicDate(today, hm, hd, offsetDays)
        CountdownItem(
            id = "occ_${occ.name}",
            title = titleProvider(occ),
            targetDate = target,
            daysRemaining = daysUntil(today, target),
            isIslamic = true,
            occasion = occ,
        )
    }.sortedBy { it.daysRemaining }

    fun customCountdownItems(
        today: LocalDate,
        customs: List<CustomCountdown>,
    ): List<CountdownItem> = customs.map { c ->
        CountdownItem(
            id = c.id,
            title = c.title,
            targetDate = c.targetDate,
            daysRemaining = daysUntil(today, c.targetDate),
            isIslamic = false,
            occasion = null,
        )
    }.sortedBy { it.daysRemaining }

    /**
     * Pure Kotlin line-based serialization for SharedPreferences (unit-testable without org.json).
     */
    fun encodeCustomCountdowns(list: List<CustomCountdown>): String =
        list.joinToString("\n") { item ->
            val safeId = item.id.replace("|", "_").replace("\n", " ")
            val safeTitle = item.title.replace("|", " ").replace("\n", " ").trim()
            "$safeId|$safeTitle|${item.targetDate}"
        }

    fun decodeCustomCountdowns(raw: String?): List<CustomCountdown> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val parts = line.split('|')
            if (parts.size < 3) return@mapNotNull null
            val id = parts[0].trim()
            val title = parts[1].trim()
            val date = runCatching { LocalDate.parse(parts[2].trim()) }.getOrNull()
            if (id.isEmpty() || title.isEmpty() || date == null) null
            else CustomCountdown(id = id, title = title, targetDate = date)
        }.toList()
    }
}
