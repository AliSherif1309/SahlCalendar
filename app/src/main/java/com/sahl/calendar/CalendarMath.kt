package com.sahl.calendar

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Pure date-grid math and event filtering helpers (100% JVM unit-testable).
 */
object CalendarMath {
    data class GridCell(val date: LocalDate, val inCurrentMonth: Boolean)

    fun weekDaysOrdered(weekStart: WeekStart): List<DayOfWeek> {
        val startVal = weekStart.dayOfWeek.value // 1=Mon .. 7=Sun
        return (0 until 7).map { offset ->
            DayOfWeek.of(((startVal - 1 + offset) % 7) + 1)
        }
    }

    /**
     * Offset (0..6) of [date] relative to the configured [weekStart].
     */
    fun leadingOffset(date: LocalDate, weekStart: WeekStart): Int {
        val dow = date.dayOfWeek.value
        val start = weekStart.dayOfWeek.value
        return (dow - start + 7) % 7
    }

    /**
     * Builds exact 7-column rows covering the entire [month] (35 cells for 5-week months, 42 for 6-week).
     */
    fun buildMonthGrid(month: YearMonth, weekStart: WeekStart): List<GridCell> {
        val firstDay = month.atDay(1)
        val leading = leadingOffset(firstDay, weekStart)
        val totalDays = month.lengthOfMonth()
        val cellCount = if (leading + totalDays <= 35) 35 else 42
        val gridStart = firstDay.minusDays(leading.toLong())
        return (0 until cellCount).map { i ->
            val d = gridStart.plusDays(i.toLong())
            GridCell(date = d, inCurrentMonth = d.month == month.month && d.year == month.year)
        }
    }

    /**
     * Returns the 7 consecutive [LocalDate]s of the week containing [date].
     */
    fun weekDatesContaining(date: LocalDate, weekStart: WeekStart): List<LocalDate> {
        val lead = leadingOffset(date, weekStart)
        val start = date.minusDays(lead.toLong())
        return (0 until 7).map { start.plusDays(it.toLong()) }
    }

    /**
     * Converts a local day to UTC-style epoch bounds matching CalendarContract all-day conventions
     * when [allDay] is true, or local timezone epoch bounds otherwise.
     */
    fun dayBoundsMillis(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Pair<Long, Long> {
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return start to end
    }

    /**
     * Checks whether [event] overlaps the window [[dayStartMillis], [dayEndMillis]).
     * All-day events in CalendarContract are stored as UTC midnight bounds.
     */
    fun eventOverlapsDay(
        event: CalendarEvent,
        date: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Boolean {
        val (dayStart, dayEnd) = if (event.allDay) {
            val utcStart = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            val utcEnd = date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            utcStart to utcEnd
        } else {
            dayBoundsMillis(date, zone)
        }
        val effectiveEnd = if (event.endMillis > event.startMillis) event.endMillis else event.startMillis + 1L
        return event.startMillis < dayEnd && effectiveEnd > dayStart
    }

    fun eventsForDay(
        events: List<CalendarEvent>,
        date: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<CalendarEvent> =
        events
            .filter { eventOverlapsDay(it, date, zone) }
            .sortedWith(compareByDescending<CalendarEvent> { it.allDay }.thenBy { it.startMillis }.thenBy { it.title.lowercase() })

    fun filterEvents(
        events: List<CalendarEvent>,
        hiddenCalendarIds: Set<Long>,
        query: String = "",
    ): List<CalendarEvent> {
        val q = query.trim().lowercase()
        return events.filter { ev ->
            if (ev.calendarId in hiddenCalendarIds) return@filter false
            if (q.isEmpty()) return@filter true
            ev.title.lowercase().contains(q) ||
                ev.description.lowercase().contains(q) ||
                ev.location.lowercase().contains(q) ||
                ev.calendarName.lowercase().contains(q)
        }
    }

    fun shortDowRes(dow: DayOfWeek): Int = when (dow) {
        DayOfWeek.SATURDAY -> R.string.dow_sat_short
        DayOfWeek.SUNDAY -> R.string.dow_sun_short
        DayOfWeek.MONDAY -> R.string.dow_mon_short
        DayOfWeek.TUESDAY -> R.string.dow_tue_short
        DayOfWeek.WEDNESDAY -> R.string.dow_wed_short
        DayOfWeek.THURSDAY -> R.string.dow_thu_short
        DayOfWeek.FRIDAY -> R.string.dow_fri_short
    }
}
