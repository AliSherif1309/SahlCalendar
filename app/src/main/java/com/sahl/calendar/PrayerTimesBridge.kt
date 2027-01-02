package com.sahl.calendar

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Silent SahlAdhan integration reading `content://com.sahl.adhan.union/prayers`
 * (`com.sahl.permission.UNION_READ`). Falls back cleanly when SahlAdhan is absent.
 */
data class PrayerSlot(
    val index: Int,
    val name: String,
    val timeMillis: Long,
)

object PrayerTimesBridge {
    const val SAHL_ADHAN_PKG = "com.sahl.adhan"
    private const val PRAYERS_URI_STR = "content://com.sahl.adhan.union/prayers"
    const val PRAYER_WINDOW_MS = 20 * 60_000L

    fun isSahlAdhanInstalled(ctx: Context): Boolean = try {
        ctx.packageManager.getPackageInfo(SAHL_ADHAN_PKG, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    } catch (_: Exception) {
        false
    }

    /**
     * Reads prayer times for today and tomorrow from SahlAdhan's Union provider.
     * Always fails silently with an empty list if unavailable or denied.
     */
    fun loadPrayers(ctx: Context): List<PrayerSlot> {
        if (!Prefs(ctx).effectiveShowPrayerTimes(ctx)) return emptyList()
        if (!isSahlAdhanInstalled(ctx)) return emptyList()
        val out = mutableListOf<PrayerSlot>()
        try {
            ctx.contentResolver.query(
                Uri.parse(PRAYERS_URI_STR),
                arrayOf("index", "name", "time"),
                null,
                null,
                null,
            )?.use { c ->
                val idxCol = c.getColumnIndex("index")
                val nameCol = c.getColumnIndex("name")
                val timeCol = c.getColumnIndex("time")
                if (idxCol < 0 || nameCol < 0 || timeCol < 0) return emptyList()
                while (c.moveToNext()) {
                    val idx = c.getInt(idxCol)
                    val name = c.getString(nameCol)?.takeIf { it.isNotBlank() } ?: continue
                    val timeMs = c.getLong(timeCol)
                    if (timeMs > 0L) {
                        out += PrayerSlot(index = idx, name = name, timeMillis = timeMs)
                    }
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        } catch (_: Exception) {
            return emptyList()
        }
        return out.sortedBy { it.timeMillis }
    }

    fun prayersForDate(
        prayers: List<PrayerSlot>,
        date: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<PrayerSlot> = prayers.filter {
        Instant.ofEpochMilli(it.timeMillis).atZone(zone).toLocalDate() == date
    }.sortedBy { it.timeMillis }

    /**
     * Returns the conflicting fard prayer slot if a timed event overlaps a prayer window
     * (20 min default, 45 min for Friday Jumu'ah). Excludes Sunrise.
     */
    fun findConflict(
        startMillis: Long,
        endMillis: Long,
        prayers: List<PrayerSlot>,
    ): PrayerSlot? = PrayerConflictGuard.findConflict(startMillis, endMillis, prayers)?.prayer

    fun findConflict(
        startMillis: Long,
        endMillis: Long,
        prayers: List<PrayerSlot>,
        zone: ZoneId,
    ): PrayerSlot? = PrayerConflictGuard.findConflict(startMillis, endMillis, prayers, zone)?.prayer
}
