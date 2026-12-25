package com.sahl.calendar

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

class AgendaWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        AgendaWidgetFactory(applicationContext)
}

private class AgendaWidgetFactory(private val baseCtx: Context) : RemoteViewsService.RemoteViewsFactory {
    private var items: List<CalendarEvent> = emptyList()
    private var ctx: Context = baseCtx

    override fun onCreate() {
        ctx = SahlUi.localize(baseCtx)
    }

    override fun onDataSetChanged() {
        ctx = SahlUi.localize(baseCtx)
        items = CalendarRepository.loadUpcomingEvents(ctx, daysAhead = 14)
            .filter { ev ->
                val end = if (ev.endMillis > ev.startMillis) ev.endMillis else ev.startMillis
                end >= System.currentTimeMillis() - 3_600_000L || ev.allDay
            }
            .take(12)
    }

    override fun onDestroy() {
        items = emptyList()
    }

    override fun getCount(): Int = items.size

    override fun getViewAt(position: Int): RemoteViews {
        val ev = items[position]
        val rv = RemoteViews(ctx.packageName, R.layout.widget_agenda_item)
        val prefs = Prefs(ctx)
        val useArNums = prefs.useArabicNumerals(ctx)
        val loc = ctx.resources.configuration.locales[0]
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)

        rv.setTextViewText(R.id.widget_item_title, ev.title.ifBlank { ctx.getString(R.string.app_name) })
        rv.setInt(R.id.widget_item_bar, "setBackgroundColor", ev.color)

        val dateFmt = DateTimeFormatter.ofPattern("EEE d MMM", loc)
        val timeFmt = DateTimeFormatter.ofPattern("HH:mm", loc)

        val subtitle = if (ev.allDay) {
            val d = Instant.ofEpochMilli(ev.startMillis).atZone(ZoneOffset.UTC).toLocalDate()
            val dayLabel = if (d == today) ctx.getString(R.string.today) else d.format(dateFmt)
            "$dayLabel · ${ctx.getString(R.string.all_day)}"
        } else {
            val zdt = Instant.ofEpochMilli(ev.startMillis).atZone(zone)
            val d = zdt.toLocalDate()
            val dayLabel = if (d == today) ctx.getString(R.string.today) else d.format(dateFmt)
            "$dayLabel · ${zdt.format(timeFmt)}"
        }
        rv.setTextViewText(R.id.widget_item_time, NumeralFormatter.formatDigits(subtitle, useArNums))

        val fillIn = Intent()
        rv.setOnClickFillInIntent(R.id.widget_item_root, fillIn)
        return rv
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = items.getOrNull(position)?.id ?: position.toLong()
    override fun hasStableIds(): Boolean = true
}
