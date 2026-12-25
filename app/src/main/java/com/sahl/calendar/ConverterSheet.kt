package com.sahl.calendar

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoField
import java.util.UUID

/**
 * Hijri (Umm al-Qura) <-> Gregorian instant two-way converter & Smart Countdowns sheet.
 * Pure platform Views following the classic SahlOS design system.
 */
object ConverterSheet {

    fun show(
        activity: Activity,
        p: SahlUi.Palette,
        prefs: Prefs,
        initialDate: LocalDate,
        initialTab: Int = 0,
        onJumpToDate: (LocalDate) -> Unit,
    ) {
        val ar = SahlUi.isArabic(activity)
        val useArNums = prefs.useArabicNumerals(activity)
        val offset = prefs.hijriOffset
        val loc = activity.resources.configuration.locales[0]
        val fmtNum: (String) -> String = { NumeralFormatter.formatDigits(it, useArNums) }

        var activeTab = initialTab.coerceIn(0, 1) // 0 = Converter, 1 = Countdowns
        var selectedDate = initialDate

        val root = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

        // Segmented tab pill
        val tabBar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            val pad = SahlUi.dp(activity, 3)
            setPadding(pad, pad, pad, pad)
            background = SahlUi.shape(p.surfaceAlt, SahlUi.dp(activity, 22), SahlUi.dp(activity, 1), p.ring)
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                bottomMargin = SahlUi.dp(activity, 12)
            }
        }
        val tabContent = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        root.addView(tabBar)
        root.addView(tabContent)

        var dialogRef: Dialog? = null

        fun makeStepper(
            label: String,
            valueText: () -> String,
            onMinus: () -> Unit,
            onPlus: () -> Unit,
        ): LinearLayout {
            lateinit var valTv: TextView
            return LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(SahlUi.dp(activity, 6), SahlUi.dp(activity, 6), SahlUi.dp(activity, 6), SahlUi.dp(activity, 6))
                background = SahlUi.shape(p.surfaceAlt, SahlUi.dp(activity, 12), SahlUi.dp(activity, 1), p.ring)
                addView(SahlUi.text(activity, label, 10f, p.muted, true).apply { gravity = Gravity.CENTER })
                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val minus = SahlUi.pill(activity, "−", Color.TRANSPARENT, p.green) {
                    onMinus()
                    valTv.text = valueText()
                }.apply { setPadding(SahlUi.dp(activity, 8), SahlUi.dp(activity, 4), SahlUi.dp(activity, 8), SahlUi.dp(activity, 4)) }
                valTv = SahlUi.text(activity, valueText(), 13f, p.ink, true).apply {
                    gravity = Gravity.CENTER
                    maxLines = 1
                }
                val plus = SahlUi.pill(activity, "+", Color.TRANSPARENT, p.green) {
                    onPlus()
                    valTv.text = valueText()
                }.apply { setPadding(SahlUi.dp(activity, 8), SahlUi.dp(activity, 4), SahlUi.dp(activity, 8), SahlUi.dp(activity, 4)) }
                row.addView(minus)
                row.addView(valTv, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                row.addView(plus)
                addView(row)
            }
        }

        fun renderConverter() {
            tabContent.removeAllViews()
            val dowFmt = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", loc)

            val summaryCard = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                val pad = SahlUi.dp(activity, 14)
                setPadding(pad, pad, pad, pad)
                background = SahlUi.shape(p.greenSoft, SahlUi.dp(activity, 16), SahlUi.dp(activity, 1), p.green)
                layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                    bottomMargin = SahlUi.dp(activity, 12)
                }
            }
            val gregTv = SahlUi.text(activity, "", 16f, p.ink, true)
            val hijriTv = SahlUi.text(activity, "", 14f, p.green, true).apply {
                setPadding(0, SahlUi.dp(activity, 3), 0, 0)
            }
            val occTv = SahlUi.text(activity, "", 12f, p.gold, true).apply {
                setPadding(0, SahlUi.dp(activity, 4), 0, 0)
            }
            summaryCard.addView(gregTv)
            summaryCard.addView(hijriTv)
            summaryCard.addView(occTv)
            tabContent.addView(summaryCard)

            lateinit var refreshAll: () -> Unit

            // Gregorian section
            tabContent.addView(SahlUi.text(activity, activity.getString(R.string.gregorian_label), 12f, p.muted, true).apply {
                setPadding(0, 0, 0, SahlUi.dp(activity, 6))
            })
            val gRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                    bottomMargin = SahlUi.dp(activity, 12)
                }
            }
            val gYear = makeStepper(
                activity.getString(R.string.field_year),
                { fmtNum(selectedDate.year.toString()) },
                { selectedDate = selectedDate.minusYears(1); refreshAll() },
                { selectedDate = selectedDate.plusYears(1); refreshAll() },
            )
            val gMonth = makeStepper(
                activity.getString(R.string.field_month),
                { fmtNum(selectedDate.monthValue.toString()) },
                { selectedDate = selectedDate.minusMonths(1); refreshAll() },
                { selectedDate = selectedDate.plusMonths(1); refreshAll() },
            )
            val gDay = makeStepper(
                activity.getString(R.string.field_day),
                { fmtNum(selectedDate.dayOfMonth.toString()) },
                { selectedDate = selectedDate.minusDays(1); refreshAll() },
                { selectedDate = selectedDate.plusDays(1); refreshAll() },
            )
            gRow.addView(gYear, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1.1f).apply { marginEnd = SahlUi.dp(activity, 6) })
            gRow.addView(gMonth, LinearLayout.LayoutParams(0, WRAP_CONTENT, 0.95f).apply { marginEnd = SahlUi.dp(activity, 6) })
            gRow.addView(gDay, LinearLayout.LayoutParams(0, WRAP_CONTENT, 0.95f))
            tabContent.addView(gRow)

            // Hijri section
            tabContent.addView(SahlUi.text(activity, activity.getString(R.string.hijri_label), 12f, p.muted, true).apply {
                setPadding(0, 0, 0, SahlUi.dp(activity, 6))
            })
            val hRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                    bottomMargin = SahlUi.dp(activity, 12)
                }
            }
            fun currentHijri() = HijriCalendarEngine.toHijri(selectedDate, offset)
            val hYear = makeStepper(
                activity.getString(R.string.field_year),
                { fmtNum(currentHijri().get(ChronoField.YEAR).toString()) },
                {
                    val h = currentHijri()
                    selectedDate = HijriCalendarEngine.toGregorian(
                        h.get(ChronoField.YEAR) - 1,
                        h.get(ChronoField.MONTH_OF_YEAR),
                        h.get(ChronoField.DAY_OF_MONTH),
                        offset,
                    )
                    refreshAll()
                },
                {
                    val h = currentHijri()
                    selectedDate = HijriCalendarEngine.toGregorian(
                        h.get(ChronoField.YEAR) + 1,
                        h.get(ChronoField.MONTH_OF_YEAR),
                        h.get(ChronoField.DAY_OF_MONTH),
                        offset,
                    )
                    refreshAll()
                },
            )
            val hMonth = makeStepper(
                activity.getString(R.string.field_month),
                { fmtNum(currentHijri().get(ChronoField.MONTH_OF_YEAR).toString()) },
                {
                    val h = currentHijri()
                    var y = h.get(ChronoField.YEAR)
                    var m = h.get(ChronoField.MONTH_OF_YEAR) - 1
                    if (m < 1) { m = 12; y -= 1 }
                    selectedDate = HijriCalendarEngine.toGregorian(y, m, h.get(ChronoField.DAY_OF_MONTH), offset)
                    refreshAll()
                },
                {
                    val h = currentHijri()
                    var y = h.get(ChronoField.YEAR)
                    var m = h.get(ChronoField.MONTH_OF_YEAR) + 1
                    if (m > 12) { m = 1; y += 1 }
                    selectedDate = HijriCalendarEngine.toGregorian(y, m, h.get(ChronoField.DAY_OF_MONTH), offset)
                    refreshAll()
                },
            )
            val hDay = makeStepper(
                activity.getString(R.string.field_day),
                { fmtNum(currentHijri().get(ChronoField.DAY_OF_MONTH).toString()) },
                { selectedDate = selectedDate.minusDays(1); refreshAll() },
                { selectedDate = selectedDate.plusDays(1); refreshAll() },
            )
            hRow.addView(hYear, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1.1f).apply { marginEnd = SahlUi.dp(activity, 6) })
            hRow.addView(hMonth, LinearLayout.LayoutParams(0, WRAP_CONTENT, 0.95f).apply { marginEnd = SahlUi.dp(activity, 6) })
            hRow.addView(hDay, LinearLayout.LayoutParams(0, WRAP_CONTENT, 0.95f))
            tabContent.addView(hRow)

            // Sync helper for stepper readouts when either side changes
            refreshAll = {
                gregTv.text = fmtNum(selectedDate.format(dowFmt))
                hijriTv.text = HijriCalendarEngine.formatFull(selectedDate, offset, ar, useArNums)
                val occ = HijriCalendarEngine.occasionFor(selectedDate, offset)
                if (occ != null) {
                    occTv.text = activity.getString(HijriCalendarEngine.occasionLabelRes(occ))
                    occTv.visibility = View.VISIBLE
                } else {
                    occTv.visibility = View.GONE
                }
                // Update center value labels in both stepper rows
                fun updateLabel(stepper: LinearLayout, text: String) {
                    val inner = stepper.getChildAt(1) as? LinearLayout ?: return
                    (inner.getChildAt(1) as? TextView)?.text = text
                }
                val h = currentHijri()
                updateLabel(gYear, fmtNum(selectedDate.year.toString()))
                updateLabel(gMonth, fmtNum(selectedDate.monthValue.toString()))
                updateLabel(gDay, fmtNum(selectedDate.dayOfMonth.toString()))
                updateLabel(hYear, fmtNum(h.get(ChronoField.YEAR).toString()))
                updateLabel(hMonth, fmtNum(h.get(ChronoField.MONTH_OF_YEAR).toString()))
                updateLabel(hDay, fmtNum(h.get(ChronoField.DAY_OF_MONTH).toString()))
            }
            refreshAll()

            // Quick Today & Jump pills
            val actionRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
            }
            actionRow.addView(
                SahlUi.pill(activity, activity.getString(R.string.today), p.surfaceAlt, p.ink, p.ring) {
                    selectedDate = LocalDate.now()
                    refreshAll()
                },
                LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginEnd = SahlUi.dp(activity, 8) },
            )
            actionRow.addView(
                SahlUi.pill(activity, activity.getString(R.string.jump_to_date), p.green, Color.WHITE) {
                    onJumpToDate(selectedDate)
                    dialogRef?.dismiss()
                },
            )
            tabContent.addView(actionRow)
        }

        fun formatDaysBadge(days: Long): String = when {
            days == 0L -> activity.getString(R.string.countdown_today)
            days == 1L -> activity.getString(R.string.countdown_one_day)
            days > 1L -> activity.getString(R.string.countdown_days_left, fmtNum(days.toString()))
            else -> activity.getString(R.string.countdown_days_ago, fmtNum((-days).toString()))
        }

        fun renderCountdowns() {
            tabContent.removeAllViews()
            val today = LocalDate.now()
            val shortDateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", loc)

            // Automatic Islamic Occasion Countdowns
            tabContent.addView(SahlUi.text(activity, activity.getString(R.string.countdown_islamic), 12f, p.green, true).apply {
                setPadding(0, 0, 0, SahlUi.dp(activity, 6))
            })
            val islamic = CountdownEngine.upcomingIslamicCountdowns(today, offset) { occ ->
                activity.getString(HijriCalendarEngine.occasionLabelRes(occ))
            }
            islamic.forEach { item ->
                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    val pad = SahlUi.dp(activity, 10)
                    setPadding(pad, pad, pad, pad)
                    background = SahlUi.shape(p.surfaceAlt, SahlUi.dp(activity, 14), SahlUi.dp(activity, 1), p.ring)
                    layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                        bottomMargin = SahlUi.dp(activity, 6)
                    }
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        onJumpToDate(item.targetDate)
                        dialogRef?.dismiss()
                    }
                }
                val info = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
                info.addView(SahlUi.text(activity, item.title, 14f, p.ink, true))
                val sub = "${fmtNum(item.targetDate.format(shortDateFmt))} · ${HijriCalendarEngine.formatFull(item.targetDate, offset, ar, useArNums)}"
                info.addView(SahlUi.text(activity, sub, 11f, p.muted))
                row.addView(info, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                    marginEnd = SahlUi.dp(activity, 8)
                })
                row.addView(SahlUi.pill(activity, formatDaysBadge(item.daysRemaining), p.goldSoft, p.gold, p.gold))
                tabContent.addView(row)
            }

            // Personal Custom Countdowns
            val headerRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, SahlUi.dp(activity, 10), 0, SahlUi.dp(activity, 6))
            }
            headerRow.addView(SahlUi.text(activity, activity.getString(R.string.countdown_personal), 12f, p.green, true), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            tabContent.addView(headerRow)

            // Quick add custom countdown row
            val addCard = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                val pad = SahlUi.dp(activity, 10)
                setPadding(pad, pad, pad, pad)
                background = SahlUi.shape(p.surfaceAlt, SahlUi.dp(activity, 14), SahlUi.dp(activity, 1), p.ring)
                layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                    bottomMargin = SahlUi.dp(activity, 8)
                }
            }
            var newTarget = selectedDate.takeIf { !it.isBefore(today) } ?: today.plusDays(7)
            val titleEt = EditText(activity).apply {
                hint = activity.getString(R.string.countdown_title_hint)
                setHintTextColor(p.muted)
                setTextColor(p.ink)
                textSize = 13f
                maxLines = 1
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                background = SahlUi.shape(p.surface, SahlUi.dp(activity, 10), SahlUi.dp(activity, 1), p.ring)
                val pad = SahlUi.dp(activity, 10)
                setPadding(pad, pad, pad, pad)
                layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                    bottomMargin = SahlUi.dp(activity, 8)
                }
            }
            addCard.addView(titleEt)

            val controlsRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val dateStep = makeStepper(
                activity.getString(R.string.field_start),
                { fmtNum(newTarget.format(shortDateFmt)) },
                { newTarget = newTarget.minusDays(1) },
                { newTarget = newTarget.plusDays(1) },
            )
            controlsRow.addView(dateStep, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                marginEnd = SahlUi.dp(activity, 8)
            })
            controlsRow.addView(SahlUi.pill(activity, activity.getString(R.string.add), p.green, Color.WHITE) {
                val t = titleEt.text.toString().trim()
                if (t.isEmpty()) {
                    Toast.makeText(activity, R.string.countdown_title_required, Toast.LENGTH_SHORT).show()
                    return@pill
                }
                val updated = prefs.customCountdowns + CustomCountdown(
                    id = UUID.randomUUID().toString().take(8),
                    title = t,
                    targetDate = newTarget,
                )
                prefs.customCountdowns = updated
                Toast.makeText(activity, R.string.countdown_added, Toast.LENGTH_SHORT).show()
                renderCountdowns()
            })
            addCard.addView(controlsRow)
            tabContent.addView(addCard)

            val customs = CountdownEngine.customCountdownItems(today, prefs.customCountdowns)
            if (customs.isEmpty()) {
                tabContent.addView(SahlUi.text(activity, activity.getString(R.string.countdown_empty_personal), 12f, p.muted).apply {
                    gravity = Gravity.CENTER
                    setPadding(0, SahlUi.dp(activity, 8), 0, SahlUi.dp(activity, 4))
                })
            } else {
                customs.forEach { item ->
                    val row = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        val pad = SahlUi.dp(activity, 10)
                        setPadding(pad, pad, pad, pad)
                        background = SahlUi.shape(p.surfaceAlt, SahlUi.dp(activity, 14), SahlUi.dp(activity, 1), p.ring)
                        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                            bottomMargin = SahlUi.dp(activity, 6)
                        }
                        isClickable = true
                        isFocusable = true
                        setOnClickListener {
                            onJumpToDate(item.targetDate)
                            dialogRef?.dismiss()
                        }
                    }
                    val info = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
                    info.addView(SahlUi.text(activity, item.title, 14f, p.ink, true))
                    info.addView(SahlUi.text(activity, fmtNum(item.targetDate.format(shortDateFmt)), 11f, p.muted))
                    row.addView(info, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                        marginEnd = SahlUi.dp(activity, 8)
                    })
                    row.addView(
                        SahlUi.pill(
                            activity,
                            formatDaysBadge(item.daysRemaining),
                            if (item.daysRemaining >= 0) p.greenSoft else p.dangerSoft,
                            if (item.daysRemaining >= 0) p.green else p.danger,
                        ),
                    )
                    row.addView(
                        SahlUi.iconButton(activity, R.drawable.ic_delete, activity.getString(R.string.delete), p.muted, 32) {
                            prefs.customCountdowns = prefs.customCountdowns.filterNot { it.id == item.id }
                            Toast.makeText(activity, R.string.countdown_deleted, Toast.LENGTH_SHORT).show()
                            renderCountdowns()
                        },
                    )
                    tabContent.addView(row)
                }
            }
        }

        fun renderTabs() {
            tabBar.removeAllViews()
            listOf(
                0 to activity.getString(R.string.tab_converter),
                1 to activity.getString(R.string.tab_countdowns),
            ).forEachIndexed { idx, (tab, label) ->
                val active = tab == activeTab
                val pill = SahlUi.pill(
                    activity,
                    label,
                    if (active) p.green else Color.TRANSPARENT,
                    if (active) Color.WHITE else p.muted,
                ) {
                    if (activeTab != tab) {
                        activeTab = tab
                        renderTabs()
                        if (tab == 0) renderConverter() else renderCountdowns()
                    }
                }
                tabBar.addView(pill, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = SahlUi.dp(activity, 4)
                })
            }
        }

        renderTabs()
        if (activeTab == 0) renderConverter() else renderCountdowns()

        dialogRef = SahlUi.showDialog(
            activity,
            p,
            activity.getString(R.string.converter_title),
            root,
            listOf(SahlUi.Action(activity.getString(R.string.close), primary = true)),
        )
    }
}
