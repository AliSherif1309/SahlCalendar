package com.sahl.calendar

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Clean 4x4 Dual Hijri/Gregorian Month Home Widget following the classic SahlOS palette
 * (#0F1715 dark bg, #1E8A70 emerald, restrained #E2C25B gold occasion markers).
 * Supports interactive previous/next month arrows right on the home screen.
 */
class MonthWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val localized = SahlUi.localize(context)
        for (id in appWidgetIds) {
            updateWidget(localized, appWidgetManager, id)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_PREV_MONTH, ACTION_NEXT_MONTH -> {
                val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    val delta = if (intent.action == ACTION_NEXT_MONTH) 1 else -1
                    val cur = getMonthOffset(context, widgetId)
                    setMonthOffset(context, widgetId, (cur + delta).coerceIn(-24, 24))
                    val mgr = AppWidgetManager.getInstance(context) ?: return
                    updateWidget(SahlUi.localize(context), mgr, widgetId)
                }
            }
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> refreshAll(context)
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val sp = context.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE).edit()
        appWidgetIds.forEach { sp.remove(keyOffset(it)) }
        sp.apply()
    }

    companion object {
        const val ACTION_PREV_MONTH = "com.sahl.calendar.MONTH_WIDGET_PREV"
        const val ACTION_NEXT_MONTH = "com.sahl.calendar.MONTH_WIDGET_NEXT"
        private const val WIDGET_PREFS = "sahl_month_widget"

        private fun keyOffset(id: Int) = "offset_$id"

        private fun getMonthOffset(ctx: Context, id: Int): Int =
            ctx.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE).getInt(keyOffset(id), 0)

        private fun setMonthOffset(ctx: Context, id: Int, offset: Int) {
            ctx.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE).edit()
                .putInt(keyOffset(id), offset)
                .apply()
        }

        fun refreshAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context) ?: return
            val cn = ComponentName(context, MonthWidgetProvider::class.java)
            val ids = mgr.getAppWidgetIds(cn)
            if (ids.isNotEmpty()) {
                val localized = SahlUi.localize(context)
                for (id in ids) {
                    updateWidget(localized, mgr, id)
                }
            }
        }

        private fun navPendingIntent(ctx: Context, widgetId: Int, action: String, reqCode: Int): PendingIntent {
            val intent = Intent(ctx, MonthWidgetProvider::class.java).apply {
                this.action = action
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            }
            return PendingIntent.getBroadcast(
                ctx,
                widgetId * 10 + reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun updateWidget(ctx: Context, mgr: AppWidgetManager, widgetId: Int) {
            val prefs = Prefs(ctx)
            val ar = SahlUi.isArabic(ctx)
            val useArNums = prefs.useArabicNumerals(ctx)
            val loc = ctx.resources.configuration.locales[0]
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val month = YearMonth.from(today).plusMonths(getMonthOffset(ctx, widgetId).toLong())
            val fmtNum: (String) -> String = { NumeralFormatter.formatDigits(it, useArNums) }

            val views = RemoteViews(ctx.packageName, R.layout.widget_month)
            val gregTitle = month.atDay(1).format(DateTimeFormatter.ofPattern("MMMM yyyy", loc))
            views.setTextViewText(R.id.widget_month_greg, fmtNum(gregTitle))
            views.setTextViewText(
                R.id.widget_month_hijri,
                HijriCalendarEngine.formatMonthRange(month, prefs.hijriOffset, ar, useArNums),
            )

            // Header tap opens MainActivity
            val openIntent = Intent(ctx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPi = PendingIntent.getActivity(
                ctx,
                widgetId + 1000,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_month_header, openPi)

            // Prev / Next arrows (flipped in RTL)
            views.setOnClickPendingIntent(
                R.id.widget_month_prev,
                navPendingIntent(ctx, widgetId, if (ar) ACTION_NEXT_MONTH else ACTION_PREV_MONTH, 1),
            )
            views.setOnClickPendingIntent(
                R.id.widget_month_next,
                navPendingIntent(ctx, widgetId, if (ar) ACTION_PREV_MONTH else ACTION_NEXT_MONTH, 2),
            )

            // Load events for dot indicators
            val events = if (CalendarRepository.hasReadPermission(ctx)) {
                val startMs = month.atDay(1).minusDays(7).atStartOfDay(zone).toInstant().toEpochMilli()
                val endMs = month.atEndOfMonth().plusDays(8).atStartOfDay(zone).toInstant().toEpochMilli()
                CalendarMath.filterEvents(CalendarRepository.loadEvents(ctx, startMs, endMs), prefs.hiddenCalendarIds)
            } else emptyList()

            // Weekday header row
            views.removeAllViews(R.id.widget_month_dow_row)
            CalendarMath.weekDaysOrdered(prefs.weekStart).forEach { dow ->
                val dowView = RemoteViews(ctx.packageName, R.layout.widget_month_dow)
                dowView.setTextViewText(R.id.widget_dow_label, ctx.getString(CalendarMath.shortDowRes(dow)))
                views.addView(R.id.widget_month_dow_row, dowView)
            }

            // Month cells grid
            views.removeAllViews(R.id.widget_month_grid)
            val cells = CalendarMath.buildMonthGrid(month, prefs.weekStart)
            cells.chunked(7).forEach { week ->
                val rowViews = RemoteViews(ctx.packageName, R.layout.widget_month_row)
                week.forEach { cell ->
                    val d = cell.date
                    val isToday = d == today
                    val occ = HijriCalendarEngine.occasionFor(d, prefs.hijriOffset)
                    val hDay = HijriCalendarEngine.hijriDay(d, prefs.hijriOffset)
                    val hasEvent = CalendarMath.eventsForDay(events, d, zone).isNotEmpty()

                    val cellView = RemoteViews(ctx.packageName, R.layout.widget_month_cell)
                    val gregStr = fmtNum(d.dayOfMonth.toString())
                    val hijriStr = fmtNum(hDay.toString())
                    cellView.setTextViewText(R.id.widget_cell_greg, if (prefs.hijriProminent) hijriStr else gregStr)
                    cellView.setTextViewText(R.id.widget_cell_hijri, if (prefs.hijriProminent) gregStr else hijriStr)

                    val bgRes = when {
                        isToday -> R.drawable.widget_month_today_bg
                        occ != null && occ.isMajor -> R.drawable.widget_month_occ_bg
                        else -> 0
                    }
                    cellView.setInt(R.id.widget_cell_root, "setBackgroundResource", bgRes)

                    val gregColor = when {
                        !cell.inCurrentMonth -> Color.argb(95, 0xED, 0xEB, 0xE4)
                        isToday -> Color.WHITE
                        occ != null && occ.isMajor -> SahlUi.GOLD
                        else -> 0xFFEDEBE4.toInt()
                    }
                    val hijriColor = when {
                        !cell.inCurrentMonth -> Color.argb(75, 0x9B, 0xA8, 0xA3)
                        isToday -> 0xFF1E8A70.toInt()
                        occ != null -> SahlUi.GOLD
                        else -> 0xFF9BA8A3.toInt()
                    }
                    cellView.setTextColor(R.id.widget_cell_greg, gregColor)
                    cellView.setTextColor(R.id.widget_cell_hijri, hijriColor)

                    if (hasEvent || (occ != null && occ.isMajor)) {
                        cellView.setViewVisibility(R.id.widget_cell_dot, View.VISIBLE)
                        cellView.setTextColor(
                            R.id.widget_cell_dot,
                            if (occ != null && occ.isMajor) SahlUi.GOLD else SahlUi.EMERALD_LIGHT,
                        )
                    } else {
                        cellView.setViewVisibility(R.id.widget_cell_dot, View.INVISIBLE)
                    }
                    cellView.setOnClickPendingIntent(R.id.widget_cell_root, openDatePendingIntent(ctx, widgetId, d))
                    rowViews.addView(R.id.widget_month_row, cellView)
                }
                views.addView(R.id.widget_month_grid, rowViews)
            }

            mgr.updateAppWidget(widgetId, views)
        }

        private fun openDatePendingIntent(ctx: Context, widgetId: Int, date: LocalDate): PendingIntent {
            val intent = Intent(ctx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_FOCUS_DATE, date.toString())
            }
            val reqCode = widgetId * 10000 + date.year * 400 + date.dayOfYear
            return PendingIntent.getActivity(
                ctx,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
