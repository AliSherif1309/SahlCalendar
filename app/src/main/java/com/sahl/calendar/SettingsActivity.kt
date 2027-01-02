package com.sahl.calendar

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate

class SettingsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var p: SahlUi.Palette
    private lateinit var content: LinearLayout

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(SahlUi.localize(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        p = SahlUi.palette(this)
        SahlUi.edgeToEdge(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.bg)
        }
        SahlUi.applyInsets(root)

        // Header bar
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(SahlUi.dp(this@SettingsActivity, 10), SahlUi.dp(this@SettingsActivity, 10), SahlUi.dp(this@SettingsActivity, 16), SahlUi.dp(this@SettingsActivity, 10))
        }
        header.addView(SahlUi.iconButton(this, R.drawable.ic_arrow_back, getString(R.string.back), p.ink) {
            finish()
        })
        header.addView(SahlUi.text(this, getString(R.string.settings), 20f, p.ink, true).apply {
            setPadding(SahlUi.dp(this@SettingsActivity, 6), 0, 0, 0)
        })
        root.addView(header)

        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
        }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = SahlUi.dp(this@SettingsActivity, 16)
            setPadding(pad, SahlUi.dp(this@SettingsActivity, 4), pad, pad * 2)
        }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        setContentView(root)
        SahlUi.applySystemBarAppearance(this, p)
        SahlUi.applyFont(window)
        render()
    }

    private fun fmtNum(s: String) = NumeralFormatter.formatDigits(s, prefs.useArabicNumerals(this))

    private fun sectionLabel(title: String) {
        content.addView(SahlUi.text(this, title, 12f, p.green, true).apply {
            setPadding(SahlUi.dp(this@SettingsActivity, 4), SahlUi.dp(this@SettingsActivity, 14), 0, SahlUi.dp(this@SettingsActivity, 6))
        })
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val pad = SahlUi.dp(this@SettingsActivity, 14)
        setPadding(pad, pad, pad, pad)
        background = SahlUi.shape(p.surface, SahlUi.dp(this@SettingsActivity, 18), SahlUi.dp(this@SettingsActivity, 1), p.ring)
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            bottomMargin = SahlUi.dp(this@SettingsActivity, 8)
        }
        content.addView(this)
    }

    private fun divider(container: LinearLayout) {
        container.addView(View(this).apply {
            setBackgroundColor(p.ring)
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, SahlUi.dp(this@SettingsActivity, 1)).apply {
                topMargin = SahlUi.dp(this@SettingsActivity, 12)
                bottomMargin = SahlUi.dp(this@SettingsActivity, 12)
            }
        })
    }

    private fun <T> chipRow(container: LinearLayout, title: String, options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit) {
        container.addView(SahlUi.text(this, title, 14f, p.ink, true))
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                topMargin = SahlUi.dp(this@SettingsActivity, 8)
            }
        }
        options.forEachIndexed { idx, (value, label) ->
            val active = value == selected
            val pill = SahlUi.pill(
                this,
                label,
                if (active) p.green else p.surfaceAlt,
                if (active) Color.WHITE else p.ink,
                if (active) 0 else p.ring,
            ) {
                onPick(value)
            }
            row.addView(pill, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                if (idx > 0) marginStart = SahlUi.dp(this@SettingsActivity, 6)
            })
        }
        container.addView(row)
    }

    private fun render() {
        content.removeAllViews()
        val ar = SahlUi.isArabic(this)

        // General
        sectionLabel(getString(R.string.settings_general))
        val generalCard = card()

        chipRow(
            generalCard,
            getString(R.string.pref_language),
            listOf(
                "system" to getString(R.string.lang_system),
                "en" to getString(R.string.lang_en),
                "ar" to getString(R.string.lang_ar),
            ),
            prefs.lang,
        ) { lang ->
            if (prefs.lang != lang) {
                prefs.lang = lang
                AgendaWidgetProvider.refreshAll(this)
                MonthWidgetProvider.refreshAll(this)
                recreate()
            }
        }

        divider(generalCard)

        chipRow(
            generalCard,
            getString(R.string.pref_theme),
            listOf(
                "dark" to getString(R.string.theme_dark),
                "light" to getString(R.string.theme_light),
                "system" to getString(R.string.theme_system),
            ),
            prefs.theme,
        ) { theme ->
            if (prefs.theme != theme) {
                prefs.theme = theme
                recreate()
            }
        }

        divider(generalCard)

        val currentNumStyle = if (prefs.useArabicNumerals(this)) NumeralFormatter.STYLE_ARABIC else NumeralFormatter.STYLE_WESTERN
        chipRow(
            generalCard,
            getString(R.string.pref_numerals),
            listOf(
                NumeralFormatter.STYLE_ARABIC to getString(R.string.numerals_arabic),
                NumeralFormatter.STYLE_WESTERN to getString(R.string.numerals_western),
            ),
            currentNumStyle,
        ) { style ->
            prefs.numeralStyle = style
            AgendaWidgetProvider.refreshAll(this)
            MonthWidgetProvider.refreshAll(this)
            render()
        }

        // Calendar & Hijri
        sectionLabel(getString(R.string.settings_calendar))
        val calCard = card()

        chipRow(
            calCard,
            getString(R.string.pref_week_start),
            listOf(
                WeekStart.SATURDAY to getString(R.string.week_start_saturday),
                WeekStart.SUNDAY to getString(R.string.week_start_sunday),
                WeekStart.MONDAY to getString(R.string.week_start_monday),
            ),
            prefs.weekStart,
        ) { ws ->
            prefs.weekStart = ws
            MonthWidgetProvider.refreshAll(this)
            render()
        }

        divider(calCard)

        // Hijri offset -2..+2 with live preview
        calCard.addView(SahlUi.text(this, getString(R.string.pref_hijri_offset), 14f, p.ink, true))
        val preview = HijriCalendarEngine.formatFull(LocalDate.now(), prefs.hijriOffset, ar, prefs.useArabicNumerals(this))
        calCard.addView(SahlUi.text(this, getString(R.string.pref_hijri_offset_preview, preview), 12f, p.green).apply {
            setPadding(0, SahlUi.dp(this@SettingsActivity, 3), 0, SahlUi.dp(this@SettingsActivity, 8))
        })
        val offsetRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        (-2..2).forEachIndexed { idx, off ->
            val label = fmtNum(if (off > 0) "+$off" else off.toString())
            val active = prefs.hijriOffset == off
            val pill = SahlUi.pill(
                this,
                label,
                if (active) p.green else p.surfaceAlt,
                if (active) Color.WHITE else p.ink,
                if (active) 0 else p.ring,
            ) {
                prefs.hijriOffset = off
                AgendaWidgetProvider.refreshAll(this)
                MonthWidgetProvider.refreshAll(this)
                ReminderScheduler.scheduleNextFastingReminder(this)
                render()
            }
            offsetRow.addView(pill, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                if (idx > 0) marginStart = SahlUi.dp(this@SettingsActivity, 5)
            })
        }
        calCard.addView(offsetRow)

        divider(calCard)

        // Hijri prominence toggle
        val promRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val promText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(SahlUi.text(this@SettingsActivity, getString(R.string.pref_hijri_prominent), 14f, p.ink, true))
            addView(SahlUi.text(this@SettingsActivity, getString(R.string.pref_hijri_prominent_desc), 12f, p.muted))
        }
        val promSwitch = SahlUi.SahlSwitch(this, p, prefs.hijriProminent).apply {
            onToggle = { checked -> prefs.hijriProminent = checked }
        }
        promRow.addView(promText, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
            marginEnd = SahlUi.dp(this@SettingsActivity, 12)
        })
        promRow.addView(promSwitch)
        calCard.addView(promRow)

        divider(calCard)

        // Prayer Times Overlay toggle (SahlAdhan integration)
        val adhanInstalled = PrayerTimesBridge.isSahlAdhanInstalled(this)
        val prayerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val prayerText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(SahlUi.text(this@SettingsActivity, getString(R.string.pref_show_prayer_times), 14f, p.ink, true))
            val desc = if (adhanInstalled) getString(R.string.pref_show_prayer_times_desc)
            else getString(R.string.pref_prayer_adhan_missing)
            addView(SahlUi.text(this@SettingsActivity, desc, 12f, if (adhanInstalled) p.muted else p.gold))
        }
        val prayerSwitch = SahlUi.SahlSwitch(this, p, prefs.effectiveShowPrayerTimes(this)).apply {
            onToggle = { checked ->
                prefs.showPrayerTimes = checked
                render()
            }
        }
        prayerRow.addView(prayerText, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
            marginEnd = SahlUi.dp(this@SettingsActivity, 12)
        })
        prayerRow.addView(prayerSwitch)
        calCard.addView(prayerRow)

        if (prefs.effectiveShowPrayerTimes(this)) {
            divider(calCard)

            val bandsRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val bandsText = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(SahlUi.text(this@SettingsActivity, getString(R.string.pref_show_prayer_bands), 14f, p.ink, true))
                addView(SahlUi.text(this@SettingsActivity, getString(R.string.pref_show_prayer_bands_desc), 12f, p.muted))
            }
            val bandsSwitch = SahlUi.SahlSwitch(this, p, prefs.effectiveShowPrayerBands(this)).apply {
                onToggle = { checked -> prefs.showPrayerBands = checked }
            }
            bandsRow.addView(bandsText, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                marginEnd = SahlUi.dp(this@SettingsActivity, 12)
            })
            bandsRow.addView(bandsSwitch)
            calCard.addView(bandsRow)
        }

        divider(calCard)

        // Opt-in Islamic Virtuous Days & Sunnah Fasting layer
        val virtRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val virtText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(SahlUi.text(this@SettingsActivity, getString(R.string.pref_virtuous_days), 14f, p.ink, true))
            addView(SahlUi.text(this@SettingsActivity, getString(R.string.pref_virtuous_days_desc), 12f, p.muted))
        }
        val virtSwitch = SahlUi.SahlSwitch(this, p, prefs.virtuousDaysEnabled).apply {
            onToggle = { checked ->
                prefs.virtuousDaysEnabled = checked
                ReminderScheduler.scheduleNextFastingReminder(this@SettingsActivity)
                render()
            }
        }
        virtRow.addView(virtText, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
            marginEnd = SahlUi.dp(this@SettingsActivity, 12)
        })
        virtRow.addView(virtSwitch)
        calCard.addView(virtRow)

        // Notifications
        sectionLabel(getString(R.string.settings_notifications))
        val notifCard = card()

        val remRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val remText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(SahlUi.text(this@SettingsActivity, getString(R.string.pref_reminders_enabled), 14f, p.ink, true))
            addView(SahlUi.text(this@SettingsActivity, getString(R.string.pref_reminders_enabled_desc), 12f, p.muted))
        }
        val remSwitch = SahlUi.SahlSwitch(this, p, prefs.remindersEnabled).apply {
            onToggle = { checked ->
                prefs.remindersEnabled = checked
                if (checked) ReminderScheduler.rescheduleUpcoming(this@SettingsActivity)
            }
        }
        remRow.addView(remText, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
            marginEnd = SahlUi.dp(this@SettingsActivity, 12)
        })
        remRow.addView(remSwitch)
        notifCard.addView(remRow)

        divider(notifCard)

        chipRow(
            notifCard,
            getString(R.string.pref_default_reminder),
            listOf(
                5 to fmtNum("5"),
                10 to fmtNum("10"),
                15 to fmtNum("15"),
                30 to fmtNum("30"),
                60 to fmtNum("60"),
            ),
            prefs.defaultReminderMinutes,
        ) { mins ->
            prefs.defaultReminderMinutes = mins
            ReminderScheduler.rescheduleUpcoming(this)
            render()
        }

        if (prefs.virtuousDaysEnabled) {
            divider(notifCard)

            val fastRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val fastText = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(SahlUi.text(this@SettingsActivity, getString(R.string.pref_fasting_reminder), 14f, p.ink, true))
                addView(SahlUi.text(this@SettingsActivity, getString(R.string.pref_fasting_reminder_desc), 12f, p.muted))
            }
            val fastSwitch = SahlUi.SahlSwitch(this, p, prefs.fastingReminderEnabled).apply {
                onToggle = { checked ->
                    prefs.fastingReminderEnabled = checked
                    if (checked && android.os.Build.VERSION.SDK_INT >= 33 &&
                        checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
                    ) {
                        requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 403)
                    }
                    ReminderScheduler.scheduleNextFastingReminder(this@SettingsActivity)
                    render()
                }
            }
            fastRow.addView(fastText, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                marginEnd = SahlUi.dp(this@SettingsActivity, 12)
            })
            fastRow.addView(fastSwitch)
            notifCard.addView(fastRow)

            if (prefs.fastingReminderEnabled) {
                notifCard.addView(SahlUi.text(this, getString(R.string.pref_fasting_categories), 12f, p.muted, true).apply {
                    setPadding(0, SahlUi.dp(this@SettingsActivity, 10), 0, SahlUi.dp(this@SettingsActivity, 6))
                })
                val catRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                val cats = listOf(
                    Triple(getString(R.string.pref_fast_cat_white), prefs.fastingReminderWhiteDays) {
                        prefs.fastingReminderWhiteDays = !prefs.fastingReminderWhiteDays
                    },
                    Triple(getString(R.string.pref_fast_cat_monthu), prefs.fastingReminderMonThu) {
                        prefs.fastingReminderMonThu = !prefs.fastingReminderMonThu
                    },
                    Triple(getString(R.string.pref_fast_cat_major), prefs.fastingReminderMajor) {
                        prefs.fastingReminderMajor = !prefs.fastingReminderMajor
                    },
                )
                cats.forEachIndexed { idx, (label, active, toggle) ->
                    val pill = SahlUi.pill(
                        this,
                        label,
                        if (active) p.greenSoft else p.surfaceAlt,
                        if (active) p.green else p.ink,
                        if (active) p.green else p.ring,
                    ) {
                        toggle()
                        ReminderScheduler.scheduleNextFastingReminder(this)
                        render()
                    }
                    pill.maxLines = 1
                    pill.ellipsize = android.text.TextUtils.TruncateAt.END
                    pill.setPadding(SahlUi.dp(this, 8), SahlUi.dp(this, 6), SahlUi.dp(this, 8), SahlUi.dp(this, 6))
                    catRow.addView(pill, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                        if (idx > 0) marginStart = SahlUi.dp(this@SettingsActivity, 6)
                    })
                }
                notifCard.addView(catRow)

                val hourRowSpacer = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, SahlUi.dp(this@SettingsActivity, 10), 0, 0)
                }
                chipRow(
                    hourRowSpacer,
                    getString(R.string.pref_fasting_hour),
                    listOf(
                        19 to fmtNum("19:00"),
                        20 to fmtNum("20:00"),
                        21 to fmtNum("21:00"),
                    ),
                    prefs.fastingReminderHour,
                ) { hr ->
                    prefs.fastingReminderHour = hr
                    ReminderScheduler.scheduleNextFastingReminder(this)
                    render()
                }
                notifCard.addView(hourRowSpacer)
            }
        }

        // About & Updates
        sectionLabel(getString(R.string.settings_about))
        val aboutCard = card()
        val versionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val verInfo = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(SahlUi.text(this@SettingsActivity, getString(R.string.app_name), 15f, p.ink, true))
            addView(SahlUi.text(this@SettingsActivity, getString(R.string.pref_version, fmtNum(BuildConfig.VERSION_NAME)), 12f, p.muted))
        }
        val checkBtn = SahlUi.pill(this, getString(R.string.pref_check_updates), p.greenSoft, p.green, p.green) {
            Toast.makeText(this, R.string.update_checking, Toast.LENGTH_SHORT).show()
            Updater.check(this) { res ->
                res.onSuccess { rel ->
                    if (rel == null) {
                        SahlUi.showMessage(this, p, getString(R.string.app_name), getString(R.string.update_up_to_date), listOf(SahlUi.Action(getString(R.string.done), primary = true)))
                    } else {
                        val msg = buildString {
                            append(getString(R.string.update_available, rel.tag))
                            if (rel.notes.isNotBlank()) append("\n\n${rel.notes}")
                        }
                        SahlUi.showMessage(
                            this,
                            p,
                            getString(R.string.update_available, rel.tag),
                            msg,
                            listOf(
                                SahlUi.Action(getString(R.string.cancel)),
                                SahlUi.Action(getString(R.string.update_open_release), primary = true) {
                                    Updater.openPage(this, rel)
                                },
                            ),
                        )
                    }
                }.onFailure {
                    Toast.makeText(this, R.string.update_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
        versionRow.addView(verInfo, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        versionRow.addView(checkBtn)
        aboutCard.addView(versionRow)
    }
}
