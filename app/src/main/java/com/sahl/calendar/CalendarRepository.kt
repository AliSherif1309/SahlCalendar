package com.sahl.calendar

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import java.time.ZoneId
import java.util.TimeZone

/**
 * Direct Android [CalendarContract] sync repository — zero cloud setup.
 * Existing Google, Exchange, Outlook, and local device calendars appear automatically.
 */
object CalendarRepository {
    fun hasReadPermission(ctx: Context): Boolean =
        ctx.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun hasWritePermission(ctx: Context): Boolean =
        ctx.checkSelfPermission(Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun loadCalendars(ctx: Context): List<DeviceCalendar> {
        if (!hasReadPermission(ctx)) return emptyList()
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.CALENDAR_COLOR,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
            CalendarContract.Calendars.IS_PRIMARY,
            CalendarContract.Calendars.VISIBLE,
        )
        val result = mutableListOf<DeviceCalendar>()
        try {
            ctx.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                null,
                null,
                "${CalendarContract.Calendars.IS_PRIMARY} DESC, ${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC",
            )?.use { c ->
                val idIdx = c.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
                val nameIdx = c.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
                val acctIdx = c.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_NAME)
                val colIdx = c.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_COLOR)
                val accIdx = c.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL)
                val priIdx = c.getColumnIndexOrThrow(CalendarContract.Calendars.IS_PRIMARY)
                while (c.moveToNext()) {
                    val access = c.getInt(accIdx)
                    val color = c.getInt(colIdx).let { if (it == 0) SahlUi.GOLD else it }
                    val name = c.getString(nameIdx)?.takeIf { it.isNotBlank() }
                        ?: c.getString(acctIdx)?.takeIf { it.isNotBlank() }
                        ?: "Calendar"
                    result += DeviceCalendar(
                        id = c.getLong(idIdx),
                        displayName = name,
                        accountName = c.getString(acctIdx).orEmpty(),
                        color = color,
                        writable = access >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR,
                        primary = c.getInt(priIdx) == 1,
                    )
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        } catch (_: Exception) {
            return emptyList()
        }
        return result
    }

    fun loadEvents(
        ctx: Context,
        startMillis: Long,
        endMillis: Long,
        calendars: List<DeviceCalendar> = loadCalendars(ctx),
    ): List<CalendarEvent> {
        if (!hasReadPermission(ctx)) return emptyList()
        val calMap = calendars.associateBy { it.id }
        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.DESCRIPTION,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.DISPLAY_COLOR,
            CalendarContract.Instances.RRULE,
        )
        val uriBuilder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(uriBuilder, startMillis)
        ContentUris.appendId(uriBuilder, endMillis)
        val out = mutableListOf<CalendarEvent>()
        try {
            ctx.contentResolver.query(
                uriBuilder.build(),
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { c ->
                val idIdx = c.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_ID)
                val calIdx = c.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_ID)
                val titleIdx = c.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
                val descIdx = c.getColumnIndexOrThrow(CalendarContract.Instances.DESCRIPTION)
                val locIdx = c.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_LOCATION)
                val beginIdx = c.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
                val endIdx = c.getColumnIndexOrThrow(CalendarContract.Instances.END)
                val allDayIdx = c.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
                val colIdx = c.getColumnIndexOrThrow(CalendarContract.Instances.DISPLAY_COLOR)
                val rruleIdx = c.getColumnIndexOrThrow(CalendarContract.Instances.RRULE)
                while (c.moveToNext()) {
                    val calId = c.getLong(calIdx)
                    val cal = calMap[calId]
                    val rawColor = c.getInt(colIdx)
                    val color = when {
                        rawColor != 0 -> rawColor
                        cal != null -> cal.color
                        else -> SahlUi.GOLD
                    }
                    val begin = c.getLong(beginIdx)
                    val end = c.getLong(endIdx).let { if (it < begin) begin else it }
                    out += CalendarEvent(
                        id = c.getLong(idIdx),
                        calendarId = calId,
                        calendarName = cal?.displayName.orEmpty(),
                        title = c.getString(titleIdx)?.takeIf { it.isNotBlank() } ?: "",
                        description = c.getString(descIdx).orEmpty(),
                        location = c.getString(locIdx).orEmpty(),
                        startMillis = begin,
                        endMillis = end,
                        allDay = c.getInt(allDayIdx) == 1,
                        color = color,
                        calendarWritable = cal?.writable ?: false,
                        rrule = c.getString(rruleIdx)?.takeIf { it.isNotBlank() },
                    )
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        } catch (_: Exception) {
            return emptyList()
        }
        return out
    }

    fun insertEvent(
        ctx: Context,
        calendarId: Long,
        title: String,
        description: String,
        location: String,
        startMillis: Long,
        endMillis: Long,
        allDay: Boolean,
        reminderMinutes: List<Int>,
        rrule: String? = null,
        eventColor: Int? = null,
    ): Long? {
        if (!hasWritePermission(ctx)) return null
        val tz = if (allDay) "UTC" else TimeZone.getDefault().id
        val cleanRule = rrule?.trim()?.removePrefix("RRULE:")?.takeIf { it.isNotEmpty() }
        val cleanReminders = reminderMinutes.distinct().filter { it > 0 }.sorted()
        val values = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calendarId)
            put(CalendarContract.Events.TITLE, title.trim())
            put(CalendarContract.Events.DESCRIPTION, description.trim())
            put(CalendarContract.Events.EVENT_LOCATION, location.trim())
            put(CalendarContract.Events.DTSTART, startMillis)
            if (cleanRule != null) {
                // CalendarContract requires DURATION (not DTEND) for recurring events.
                val durationSec = ((maxOf(endMillis, startMillis + 60_000L) - startMillis) / 1000L).coerceAtLeast(60L)
                put(CalendarContract.Events.DURATION, if (allDay) "P1D" else "PT${durationSec}S")
                putNull(CalendarContract.Events.DTEND)
                put(CalendarContract.Events.RRULE, cleanRule)
            } else {
                put(CalendarContract.Events.DTEND, maxOf(endMillis, startMillis))
                putNull(CalendarContract.Events.DURATION)
                putNull(CalendarContract.Events.RRULE)
            }
            put(CalendarContract.Events.ALL_DAY, if (allDay) 1 else 0)
            put(CalendarContract.Events.EVENT_TIMEZONE, tz)
            put(CalendarContract.Events.HAS_ALARM, if (cleanReminders.isNotEmpty()) 1 else 0)
            if (eventColor != null) {
                put(CalendarContract.Events.EVENT_COLOR, eventColor)
            }
        }
        return try {
            val uri = ctx.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values) ?: return null
            val eventId = ContentUris.parseId(uri)
            cleanReminders.forEach { mins ->
                val rValues = ContentValues().apply {
                    put(CalendarContract.Reminders.EVENT_ID, eventId)
                    put(CalendarContract.Reminders.MINUTES, mins)
                    put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
                }
                runCatching { ctx.contentResolver.insert(CalendarContract.Reminders.CONTENT_URI, rValues) }
            }
            eventId
        } catch (_: Exception) {
            null
        }
    }

    fun updateEvent(
        ctx: Context,
        eventId: Long,
        calendarId: Long,
        title: String,
        description: String,
        location: String,
        startMillis: Long,
        endMillis: Long,
        allDay: Boolean,
        reminderMinutes: List<Int>,
        rrule: String? = null,
        eventColor: Int? = null,
    ): Boolean {
        if (!hasWritePermission(ctx)) return false
        val tz = if (allDay) "UTC" else TimeZone.getDefault().id
        val cleanRule = rrule?.trim()?.removePrefix("RRULE:")?.takeIf { it.isNotEmpty() }
        val cleanReminders = reminderMinutes.distinct().filter { it > 0 }.sorted()
        val values = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calendarId)
            put(CalendarContract.Events.TITLE, title.trim())
            put(CalendarContract.Events.DESCRIPTION, description.trim())
            put(CalendarContract.Events.EVENT_LOCATION, location.trim())
            put(CalendarContract.Events.DTSTART, startMillis)
            if (cleanRule != null) {
                val durationSec = ((maxOf(endMillis, startMillis + 60_000L) - startMillis) / 1000L).coerceAtLeast(60L)
                put(CalendarContract.Events.DURATION, if (allDay) "P1D" else "PT${durationSec}S")
                putNull(CalendarContract.Events.DTEND)
                put(CalendarContract.Events.RRULE, cleanRule)
            } else {
                put(CalendarContract.Events.DTEND, maxOf(endMillis, startMillis))
                putNull(CalendarContract.Events.DURATION)
                putNull(CalendarContract.Events.RRULE)
            }
            put(CalendarContract.Events.ALL_DAY, if (allDay) 1 else 0)
            put(CalendarContract.Events.EVENT_TIMEZONE, tz)
            put(CalendarContract.Events.HAS_ALARM, if (cleanReminders.isNotEmpty()) 1 else 0)
            if (eventColor != null) {
                put(CalendarContract.Events.EVENT_COLOR, eventColor)
            }
        }
        return try {
            val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
            val rows = ctx.contentResolver.update(uri, values, null, null)
            if (rows > 0) {
                runCatching {
                    ctx.contentResolver.delete(
                        CalendarContract.Reminders.CONTENT_URI,
                        "${CalendarContract.Reminders.EVENT_ID} = ?",
                        arrayOf(eventId.toString()),
                    )
                }
                cleanReminders.forEach { mins ->
                    val rValues = ContentValues().apply {
                        put(CalendarContract.Reminders.EVENT_ID, eventId)
                        put(CalendarContract.Reminders.MINUTES, mins)
                        put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
                    }
                    runCatching { ctx.contentResolver.insert(CalendarContract.Reminders.CONTENT_URI, rValues) }
                }
            }
            rows > 0
        } catch (_: Exception) {
            false
        }
    }

    fun deleteEvent(ctx: Context, eventId: Long): Boolean {
        if (!hasWritePermission(ctx)) return false
        return try {
            val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
            ctx.contentResolver.delete(uri, null, null) > 0
        } catch (_: Exception) {
            false
        }
    }

    fun queryReminderMinutes(ctx: Context, eventId: Long): List<Int> {
        if (!hasReadPermission(ctx)) return emptyList()
        val list = mutableListOf<Int>()
        try {
            ctx.contentResolver.query(
                CalendarContract.Reminders.CONTENT_URI,
                arrayOf(CalendarContract.Reminders.MINUTES),
                "${CalendarContract.Reminders.EVENT_ID} = ?",
                arrayOf(eventId.toString()),
                "${CalendarContract.Reminders.MINUTES} ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val m = c.getInt(0)
                    if (m > 0) list += m
                }
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return list.distinct().sorted()
    }

    /** Convenience range helper for loading events around a month/week/agenda. */
    fun loadUpcomingEvents(ctx: Context, daysAhead: Long = 30, zone: ZoneId = ZoneId.systemDefault()): List<CalendarEvent> {
        val now = java.time.LocalDate.now(zone)
        val start = now.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = now.plusDays(daysAhead + 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val cals = loadCalendars(ctx)
        val hidden = Prefs(ctx).hiddenCalendarIds
        return CalendarMath.filterEvents(loadEvents(ctx, start, end, cals), hidden)
    }
}
