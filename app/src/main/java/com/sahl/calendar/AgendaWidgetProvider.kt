package com.sahl.calendar

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Canonical classic SahlOS Agenda Home Widget (#0F1715 / #18221F / #1E8A70, restrained #E2C25B accents).
 * Shows today's Hijri + Gregorian date, occasion pill if applicable, and upcoming events.
 */
class AgendaWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val localized = SahlUi.localize(context)
        for (id in appWidgetIds) {
            updateWidget(localized, appWidgetManager, id)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> refreshAll(context)
        }
    }

    companion object {
        fun refreshAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context) ?: return
            val cn = ComponentName(context, AgendaWidgetProvider::class.java)
            val ids = mgr.getAppWidgetIds(cn)
            if (ids.isNotEmpty()) {
                val localized = SahlUi.localize(context)
                for (id in ids) {
                    updateWidget(localized, mgr, id)
                }
                @Suppress("DEPRECATION")
                mgr.notifyAppWidgetViewDataChanged(ids, R.id.widget_events_list)
            }
        }

        private fun updateWidget(ctx: Context, mgr: AppWidgetManager, widgetId: Int) {
            val prefs = Prefs(ctx)
            val ar = SahlUi.isArabic(ctx)
            val useArNums = prefs.useArabicNumerals(ctx)
            val loc = ctx.resources.configuration.locales[0]
            val today = LocalDate.now()

            val hijriStr = HijriCalendarEngine.formatFull(today, prefs.hijriOffset, ar, useArNums)
            val gregStr = NumeralFormatter.formatDigits(
                today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", loc)),
                useArNums,
            )

            val views = RemoteViews(ctx.packageName, R.layout.widget_agenda)
            views.setTextViewText(R.id.widget_hijri_date, hijriStr)
            views.setTextViewText(R.id.widget_greg_date, gregStr)

            val occ = HijriCalendarEngine.occasionFor(today, prefs.hijriOffset)
            if (occ != null) {
                views.setTextViewText(R.id.widget_occasion, ctx.getString(HijriCalendarEngine.occasionLabelRes(occ)))
                views.setViewVisibility(R.id.widget_occasion, View.VISIBLE)
            } else {
                views.setViewVisibility(R.id.widget_occasion, View.GONE)
            }

            val openIntent = Intent(ctx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPi = PendingIntent.getActivity(
                ctx,
                widgetId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPi)

            if (!CalendarRepository.hasReadPermission(ctx)) {
                views.setTextViewText(R.id.widget_empty, ctx.getString(R.string.widget_permission_needed))
                views.setViewVisibility(R.id.widget_events_list, View.GONE)
                views.setViewVisibility(R.id.widget_empty, View.VISIBLE)
            } else {
                val serviceIntent = Intent(ctx, AgendaWidgetService::class.java).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
                }
                @Suppress("DEPRECATION")
                views.setRemoteAdapter(R.id.widget_events_list, serviceIntent)
                views.setEmptyView(R.id.widget_events_list, R.id.widget_empty)
                views.setTextViewText(R.id.widget_empty, ctx.getString(R.string.widget_no_events))
                views.setViewVisibility(R.id.widget_events_list, View.VISIBLE)
                views.setPendingIntentTemplate(R.id.widget_events_list, openPi)
            }

            mgr.updateAppWidget(widgetId, views)
        }
    }
}
