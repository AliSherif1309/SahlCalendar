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

    /**
     * Prayer Timeline Divider Bands toggle for Day/Week/Agenda views.
     * null = auto (ON when SahlAdhan prayer times are available).
     */
    var showPrayerBands: Boolean?
        get() = if (p.contains("show_prayer_bands")) p.getBoolean("show_prayer_bands", true) else null
        set(v) {
            if (v == null) p.edit().remove("show_prayer_bands").apply()
            else p.edit().putBoolean("show_prayer_bands", v).apply()
        }

    fun effectiveShowPrayerBands(ctx: Context): Boolean =
        (showPrayerBands ?: true) && effectiveShowPrayerTimes(ctx)

    var customCountdowns: List<CustomCountdown>
        get() = CountdownEngine.decodeCustomCountdowns(p.getString("custom_countdowns", null))
        set(v) = p.edit().putString("custom_countdowns", CountdownEngine.encodeCustomCountdowns(v)).apply()

    /** Opt-in Islamic Virtuous Days & Sunnah Fasting layer (default OFF). */
    var virtuousDaysEnabled: Boolean
        get() = p.getBoolean("virtuous_days_enabled", false)
        set(v) = p.edit().putBoolean("virtuous_days_enabled", v).apply()

    /** Opt-in quiet evening reminder the night before an upcoming Sunnah fasting day. */
    var fastingReminderEnabled: Boolean
        get() = p.getBoolean("fasting_reminder_enabled", false)
        set(v) = p.edit().putBoolean("fasting_reminder_enabled", v).apply()

    var fastingReminderWhiteDays: Boolean
        get() = p.getBoolean("fasting_rem_white_days", true)
        set(v) = p.edit().putBoolean("fasting_rem_white_days", v).apply()

    var fastingReminderMonThu: Boolean
        get() = p.getBoolean("fasting_rem_mon_thu", true)
        set(v) = p.edit().putBoolean("fasting_rem_mon_thu", v).apply()

    var fastingReminderMajor: Boolean
        get() = p.getBoolean("fasting_rem_major", true)
        set(v) = p.edit().putBoolean("fasting_rem_major", v).apply()

    var fastingReminderHour: Int
        get() = p.getInt("fasting_rem_hour", VirtuousDaysEngine.DEFAULT_REMINDER_HOUR).coerceIn(17, 23)
        set(v) = p.edit().putInt("fasting_rem_hour", v.coerceIn(17, 23)).apply()

    fun fastingReminderPreference(): ReminderPreference = ReminderPreference(
        whiteDays = fastingReminderWhiteDays,
        monThu = fastingReminderMonThu,
        majorDays = fastingReminderMajor,
        reminderHour = fastingReminderHour,
    )

    fun useArabicNumerals(ctx: Context): Boolean {
        val effectiveLang = ctx.resources.configuration.locales[0].language
        return NumeralFormatter.resolveArabicIndic(numeralStyle, effectiveLang)
    }

    companion object {
        const val PREFS_NAME = "sahl_calendar"
    }
}
