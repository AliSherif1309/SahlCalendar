package com.sahl.calendar

import java.time.DayOfWeek

enum class ViewMode { MONTH, WEEK, AGENDA }

enum class WeekStart(val dayOfWeek: DayOfWeek) {
    SATURDAY(DayOfWeek.SATURDAY),
    SUNDAY(DayOfWeek.SUNDAY),
    MONDAY(DayOfWeek.MONDAY);

    companion object {
        fun fromStored(value: String?): WeekStart =
            values().firstOrNull { it.name == value } ?: SATURDAY
    }
}

enum class IslamicOccasion(val isMajor: Boolean) {
    MUHARRAM_NEW_YEAR(true),
    ASHURA(true),
    RAMADAN_START(true),
    EID_FITR(true),
    ARAFAH(true),
    EID_ADHA(true),
    WHITE_DAY(false),
}

data class DeviceCalendar(
    val id: Long,
    val displayName: String,
    val accountName: String,
    val color: Int,
    val writable: Boolean,
    val primary: Boolean,
)

data class CalendarEvent(
    val id: Long,
    val calendarId: Long,
    val calendarName: String,
    val title: String,
    val description: String,
    val location: String,
    val startMillis: Long,
    val endMillis: Long,
    val allDay: Boolean,
    val color: Int,
    val calendarWritable: Boolean,
    val rrule: String? = null,
)
