package com.sahl.calendar

/**
 * Pure RFC 5545 RRULE builder & parser for recurring calendar events.
 * Zero third-party dependencies, 100% JVM unit-testable.
 *
 * Note: Android's CalendarContract.Events.RRULE stores rules without the "RRULE:" prefix
 * (e.g. "FREQ=WEEKLY;INTERVAL=1"), whereas .ics files include "RRULE:".
 * Both forms are accepted by [parse].
 */
enum class RecurrenceFreq(val token: String) {
    NONE(""),
    DAILY("DAILY"),
    WEEKLY("WEEKLY"),
    MONTHLY("MONTHLY"),
    YEARLY("YEARLY");

    companion object {
        fun fromToken(token: String?): RecurrenceFreq =
            values().firstOrNull { it != NONE && it.token.equals(token?.trim(), ignoreCase = true) } ?: NONE
    }
}

data class RruleSpec(
    val freq: RecurrenceFreq,
    val interval: Int = 1,
    val count: Int? = null,
    val until: String? = null,
)

object RruleCodec {
    /**
     * Builds a CalendarContract-ready RRULE value (no "RRULE:" prefix).
     * Returns null when [spec] is [RecurrenceFreq.NONE].
     */
    fun build(spec: RruleSpec): String? {
        if (spec.freq == RecurrenceFreq.NONE) return null
        val safeInterval = spec.interval.coerceAtLeast(1)
        val parts = mutableListOf("FREQ=${spec.freq.token}")
        if (safeInterval > 1) {
            parts += "INTERVAL=$safeInterval"
        }
        val c = spec.count
        if (c != null && c > 0) {
            parts += "COUNT=$c"
        }
        val u = spec.until?.trim()
        if (!u.isNullOrEmpty() && (c == null || c <= 0)) {
            parts += "UNTIL=$u"
        }
        return parts.joinToString(";")
    }

    fun build(freq: RecurrenceFreq, interval: Int = 1, count: Int? = null, until: String? = null): String? =
        build(RruleSpec(freq = freq, interval = interval, count = count, until = until))

    /**
     * Parses either "FREQ=WEEKLY;INTERVAL=2" or "RRULE:FREQ=WEEKLY;INTERVAL=2".
     * Returns null if blank, malformed, or FREQ is missing/unsupported.
     */
    fun parse(raw: String?): RruleSpec? {
        if (raw.isNullOrBlank()) return null
        val body = raw.trim().removePrefix("RRULE:").removePrefix("rrule:").trim()
        if (body.isEmpty()) return null

        val map = mutableMapOf<String, String>()
        body.split(';').forEach { segment ->
            val idx = segment.indexOf('=')
            if (idx > 0 && idx < segment.length - 1) {
                val key = segment.substring(0, idx).trim().uppercase()
                val value = segment.substring(idx + 1).trim()
                if (key.isNotEmpty() && value.isNotEmpty()) {
                    map[key] = value
                }
            }
        }
        val freq = RecurrenceFreq.fromToken(map["FREQ"])
        if (freq == RecurrenceFreq.NONE) return null
        val interval = map["INTERVAL"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val count = map["COUNT"]?.toIntOrNull()?.takeIf { it > 0 }
        val until = map["UNTIL"]?.takeIf { it.isNotBlank() }
        return RruleSpec(freq = freq, interval = interval, count = count, until = until)
    }

    fun freqOf(raw: String?): RecurrenceFreq = parse(raw)?.freq ?: RecurrenceFreq.NONE

    fun labelRes(freq: RecurrenceFreq): Int = when (freq) {
        RecurrenceFreq.NONE -> R.string.repeat_none
        RecurrenceFreq.DAILY -> R.string.repeat_daily
        RecurrenceFreq.WEEKLY -> R.string.repeat_weekly
        RecurrenceFreq.MONTHLY -> R.string.repeat_monthly
        RecurrenceFreq.YEARLY -> R.string.repeat_yearly
    }
}
