package com.sahl.calendar

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID

/**
 * Pure RFC 5545 (.ics / iCalendar) serializer & parser for event import/export.
 * Zero third-party dependencies, 100% JVM unit-testable.
 */
data class IcsEventData(
    val uid: String = "",
    val title: String,
    val description: String = "",
    val location: String = "",
    val startMillis: Long,
    val endMillis: Long,
    val allDay: Boolean = false,
    val rrule: String? = null,
    val reminderMinutes: List<Int> = emptyList(),
)

object IcsCodec {
    private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val UTC_DT_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
        .withZone(ZoneOffset.UTC)
    private val LOCAL_DT_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

    fun serialize(event: IcsEventData): String {
        val sb = StringBuilder()
        sb.append("BEGIN:VCALENDAR\r\n")
        sb.append("VERSION:2.0\r\n")
        sb.append("PRODID:-//Sahl Suite//Sahl Calendar//EN\r\n")
        sb.append("CALSCALE:GREGORIAN\r\n")
        sb.append("METHOD:PUBLISH\r\n")
        sb.append("BEGIN:VEVENT\r\n")
        val uid = event.uid.ifBlank { "${UUID.randomUUID()}@sahl.calendar" }
        sb.append("UID:").append(escapeText(uid)).append("\r\n")
        sb.append("DTSTAMP:").append(UTC_DT_FMT.format(Instant.now())).append("\r\n")

        if (event.allDay) {
            val startDate = Instant.ofEpochMilli(event.startMillis).atZone(ZoneOffset.UTC).toLocalDate()
            val endDateRaw = Instant.ofEpochMilli(maxOf(event.endMillis, event.startMillis)).atZone(ZoneOffset.UTC).toLocalDate()
            val endDate = if (endDateRaw.isAfter(startDate)) endDateRaw else startDate.plusDays(1)
            sb.append("DTSTART;VALUE=DATE:").append(DATE_FMT.format(startDate)).append("\r\n")
            sb.append("DTEND;VALUE=DATE:").append(DATE_FMT.format(endDate)).append("\r\n")
        } else {
            val start = Instant.ofEpochMilli(event.startMillis)
            val end = Instant.ofEpochMilli(maxOf(event.endMillis, event.startMillis))
            sb.append("DTSTART:").append(UTC_DT_FMT.format(start)).append("\r\n")
            sb.append("DTEND:").append(UTC_DT_FMT.format(end)).append("\r\n")
        }

        sb.append("SUMMARY:").append(escapeText(event.title)).append("\r\n")
        if (event.description.isNotBlank()) {
            sb.append("DESCRIPTION:").append(escapeText(event.description)).append("\r\n")
        }
        if (event.location.isNotBlank()) {
            sb.append("LOCATION:").append(escapeText(event.location)).append("\r\n")
        }
        val cleanRule = event.rrule?.trim()?.removePrefix("RRULE:")?.takeIf { it.isNotEmpty() }
        if (cleanRule != null && RruleCodec.parse(cleanRule) != null) {
            sb.append("RRULE:").append(cleanRule).append("\r\n")
        }

        event.reminderMinutes.distinct().filter { it > 0 }.sorted().forEach { mins ->
            sb.append("BEGIN:VALARM\r\n")
            sb.append("ACTION:DISPLAY\r\n")
            sb.append("DESCRIPTION:").append(escapeText(event.title)).append("\r\n")
            sb.append("TRIGGER:-PT").append(mins).append("M\r\n")
            sb.append("END:VALARM\r\n")
        }

        sb.append("END:VEVENT\r\n")
        sb.append("END:VCALENDAR\r\n")
        return sb.toString()
    }

    fun fromCalendarEvent(ev: CalendarEvent, reminders: List<Int> = emptyList()): IcsEventData =
        IcsEventData(
            uid = "event-${ev.id}@sahl.calendar",
            title = ev.title,
            description = ev.description,
            location = ev.location,
            startMillis = ev.startMillis,
            endMillis = ev.endMillis,
            allDay = ev.allDay,
            rrule = ev.rrule,
            reminderMinutes = reminders,
        )

    /**
     * Parses one or more VEVENT blocks from an RFC 5545 .ics payload.
     */
    fun parseAll(raw: String): List<IcsEventData> {
        val lines = unfoldLines(raw)
        val events = mutableListOf<IcsEventData>()
        var inEvent = false
        var inAlarm = false

        var uid = ""
        var title = ""
        var description = ""
        var location = ""
        var dtStart: Long? = null
        var dtEnd: Long? = null
        var allDay = false
        var rrule: String? = null
        val reminders = mutableListOf<Int>()

        fun resetEvent() {
            uid = ""
            title = ""
            description = ""
            location = ""
            dtStart = null
            dtEnd = null
            allDay = false
            rrule = null
            reminders.clear()
        }

        for (line in lines) {
            val upper = line.uppercase()
            when {
                upper == "BEGIN:VEVENT" -> {
                    inEvent = true
                    inAlarm = false
                    resetEvent()
                }
                upper == "END:VEVENT" -> {
                    if (inEvent && dtStart != null) {
                        val s = dtStart!!
                        val e = dtEnd?.takeIf { it >= s } ?: if (allDay) s + 86_400_000L else s + 3_600_000L
                        events += IcsEventData(
                            uid = uid,
                            title = title.ifBlank { "Event" },
                            description = description,
                            location = location,
                            startMillis = s,
                            endMillis = e,
                            allDay = allDay,
                            rrule = rrule,
                            reminderMinutes = reminders.distinct().sorted(),
                        )
                    }
                    inEvent = false
                    inAlarm = false
                }
                inEvent && upper == "BEGIN:VALARM" -> inAlarm = true
                inEvent && upper == "END:VALARM" -> inAlarm = false
                inEvent -> {
                    val colonIdx = line.indexOf(':')
                    if (colonIdx <= 0) continue
                    val fullProp = line.substring(0, colonIdx).trim()
                    val value = line.substring(colonIdx + 1)
                    val semiIdx = fullProp.indexOf(';')
                    val name = (if (semiIdx > 0) fullProp.substring(0, semiIdx) else fullProp).uppercase()
                    val params = if (semiIdx > 0) fullProp.substring(semiIdx + 1).uppercase() else ""

                    if (inAlarm) {
                        if (name == "TRIGGER") {
                            parseTriggerMinutes(value)?.let { reminders += it }
                        }
                    } else {
                        when (name) {
                            "UID" -> uid = unescapeText(value.trim())
                            "SUMMARY" -> title = unescapeText(value)
                            "DESCRIPTION" -> description = unescapeText(value)
                            "LOCATION" -> location = unescapeText(value)
                            "RRULE" -> rrule = RruleCodec.parse(value)?.let { RruleCodec.build(it) }
                            "DTSTART" -> {
                                val parsed = parseDateTime(value.trim(), params)
                                if (parsed != null) {
                                    dtStart = parsed.first
                                    allDay = parsed.second
                                }
                            }
                            "DTEND" -> {
                                val parsed = parseDateTime(value.trim(), params)
                                if (parsed != null) {
                                    dtEnd = parsed.first
                                }
                            }
                        }
                    }
                }
            }
        }
        return events
    }

    fun parseFirst(raw: String): IcsEventData? = parseAll(raw).firstOrNull()

    fun unfoldLines(raw: String): List<String> {
        val normalized = raw.replace("\r\n", "\n").replace('\r', '\n')
        val result = mutableListOf<String>()
        for (line in normalized.split('\n')) {
            if ((line.startsWith(' ') || line.startsWith('\t')) && result.isNotEmpty()) {
                result[result.lastIndex] = result[result.lastIndex] + line.substring(1)
            } else if (line.isNotEmpty()) {
                result += line
            }
        }
        return result
    }

    fun escapeText(input: String): String =
        input
            .replace("\\", "\\\\")
            .replace("\r\n", "\\n")
            .replace("\n", "\\n")
            .replace("\r", "\\n")
            .replace(";", "\\;")
            .replace(",", "\\,")

    fun unescapeText(input: String): String {
        val sb = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            if (ch == '\\' && i + 1 < input.length) {
                when (input[i + 1]) {
                    'n', 'N' -> sb.append('\n')
                    ',' -> sb.append(',')
                    ';' -> sb.append(';')
                    '\\' -> sb.append('\\')
                    else -> sb.append(input[i + 1])
                }
                i += 2
            } else {
                sb.append(ch)
                i += 1
            }
        }
        return sb.toString()
    }

    private fun parseDateTime(value: String, params: String): Pair<Long, Boolean>? = try {
        val isDateOnly = params.contains("VALUE=DATE") && !params.contains("VALUE=DATE-TIME") || value.length == 8
        if (isDateOnly && value.length >= 8) {
            val ld = LocalDate.parse(value.substring(0, 8), DATE_FMT)
            ld.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() to true
        } else if (value.endsWith("Z", ignoreCase = true)) {
            val clean = value.dropLast(1)
            val ldt = java.time.LocalDateTime.parse(clean.take(15), LOCAL_DT_FMT)
            ldt.toInstant(ZoneOffset.UTC).toEpochMilli() to false
        } else {
            val ldt = java.time.LocalDateTime.parse(value.take(15), LOCAL_DT_FMT)
            ldt.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() to false
        }
    } catch (_: Exception) {
        null
    }

    /** Parses ISO-8601 duration triggers such as "-PT15M", "-PT1H", "-P1D". */
    internal fun parseTriggerMinutes(raw: String): Int? {
        val s = raw.trim().uppercase()
        if (!s.startsWith("-P") && !s.startsWith("P")) return null
        val p = s.removePrefix("-")
        val regex = Regex("""^P(?:(\d+)W)?(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?)?$""")
        val m = regex.matchEntire(p) ?: return null
        val weeks = m.groupValues[1].toIntOrNull() ?: 0
        val days = m.groupValues[2].toIntOrNull() ?: 0
        val hours = m.groupValues[3].toIntOrNull() ?: 0
        val mins = m.groupValues[4].toIntOrNull() ?: 0
        val total = weeks * 7 * 1440 + days * 1440 + hours * 60 + mins
        return total.takeIf { it > 0 }
    }

    fun writeTempShareFile(ctx: Context, event: IcsEventData): Uri? {
        return try {
            val dir = File(ctx.cacheDir, "ics").apply { mkdirs() }
            val safeName = event.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "event" }
            val file = File(dir, "$safeName.ics")
            file.writeText(serialize(event), Charsets.UTF_8)
            Uri.parse("content://${ctx.packageName}.ics/${file.name}")
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Pure-platform read-only ContentProvider for sharing exported .ics files
 * with zero AndroidX FileProvider dependency.
 */
class IcsShareProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String = "text/calendar"

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        val file = resolveFile(uri) ?: return null
        val cols = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val cursor = MatrixCursor(cols)
        val row = cols.map { col ->
            when (col) {
                OpenableColumns.DISPLAY_NAME -> file.name
                OpenableColumns.SIZE -> file.length()
                else -> null
            }
        }.toTypedArray()
        cursor.addRow(row)
        return cursor
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        if (mode != "r") return null
        val file = resolveFile(uri) ?: return null
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    private fun resolveFile(uri: Uri): File? {
        val ctx = context ?: return null
        val name = uri.lastPathSegment?.takeIf { it.endsWith(".ics") && !it.contains("..") && !it.contains("/") }
            ?: return null
        val dir = File(ctx.cacheDir, "ics")
        val file = File(dir, name)
        return if (file.exists() && file.canonicalPath.startsWith(dir.canonicalPath)) file else null
    }
}
