package com.sahl.calendar

import android.content.Context

class Prefs(context: Context) {
    private val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var lang: String
        get() = p.getString("lang", "system") ?: "system"
        set(v) = p.edit().putString("lang", v).apply()

    /** "dark" (default Sahl Emerald/Gold) | "light" | "system". */
    var theme: String
        get() = p.getString("theme", "dark") ?: "dark"
        set(v) = p.edit().putString("theme", v).apply()

    /** null = follow language, "ar" = Eastern Arabic-Indic (١٢٣), "en" = Western (123). */
    var numeralStyle: String?
        get() = p.getString("numeral_style", null)
        set(v) {
            if (v == null) p.edit().remove("numeral_style").apply()
            else p.edit().putString("numeral_style", v).apply()
        }

    var hijriOffset: Int
        get() = HijriCalendarEngine.clampOffset(p.getInt("hijri_offset", 0))
        set(v) = p.edit().putInt("hijri_offset", HijriCalendarEngine.clampOffset(v)).apply()

    var hijriProminent: Boolean
        get() = p.getBoolean("hijri_prominent", false)
        set(v) = p.edit().putBoolean("hijri_prominent", v).apply()

    var weekStart: WeekStart
        get() = WeekStart.fromStored(p.getString("week_start", WeekStart.SATURDAY.name))
        set(v) = p.edit().putString("week_start", v.name).apply()

    var lastViewMode: ViewMode
        get() = ViewMode.values().firstOrNull { it.name == p.getString("view_mode", ViewMode.MONTH.name) } ?: ViewMode.MONTH
        set(v) = p.edit().putString("view_mode", v.name).apply()

    var hiddenCalendarIds: Set<Long>
        get() = p.getStringSet("hidden_calendars", emptySet())
            .orEmpty()
            .mapNotNull { it.toLongOrNull() }
            .toSet()
        set(v) = p.edit().putStringSet("hidden_calendars", v.map { it.toString() }.toSet()).apply()

    var remindersEnabled: Boolean
        get() = p.getBoolean("reminders_enabled", true)
        set(v) = p.edit().putBoolean("reminders_enabled", v).apply()

    var defaultReminderMinutes: Int
        get() = p.getInt("default_reminder_min", 15).coerceIn(0, 1440)
        set(v) = p.edit().putInt("default_reminder_min", v.coerceIn(0, 1440)).apply()

    /**
     * Optional Prayer-Times Overlay toggle.
     * null = auto (ON when SahlAdhan is installed).
     */
    var showPrayerTimes: Boolean?
        get() = if (p.contains("show_prayer_times")) p.getBoolean("show_prayer_times", true) else null
        set(v) {
            if (v == null) p.edit().remove("show_prayer_times").apply()
            else p.edit().putBoolean("show_prayer_times", v).apply()
        }

    fun effectiveShowPrayerTimes(ctx: Context): Boolean =
        showPrayerTimes ?: PrayerTimesBridge.isSahlAdhanInstalled(ctx)

    var customCountdowns: List<CustomCountdown>
        get() = CountdownEngine.decodeCustomCountdowns(p.getString("custom_countdowns", null))
        set(v) = p.edit().putString("custom_countdowns", CountdownEngine.encodeCustomCountdowns(v)).apply()

    fun useArabicNumerals(ctx: Context): Boolean {
        val effectiveLang = ctx.resources.configuration.locales[0].language
        return NumeralFormatter.resolveArabicIndic(numeralStyle, effectiveLang)
    }

    companion object {
        const val PREFS_NAME = "sahl_calendar"
    }
}
