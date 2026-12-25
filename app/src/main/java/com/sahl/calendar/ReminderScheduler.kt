package com.sahl.calendar

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Clean SahlNotif event reminder scheduler using pure platform AlarmManager + NotificationManager.
 */
object ReminderScheduler {
    const val CHANNEL_ID = "sahl_calendar_reminders"
    const val ACTION_EVENT_REMINDER = "com.sahl.calendar.ACTION_EVENT_REMINDER"
    const val EXTRA_EVENT_ID = "event_id"
    const val EXTRA_TITLE = "title"
    const val EXTRA_BODY = "body"

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val ch = NotificationChannel(
            CHANNEL_ID,
            ctx.getString(R.string.notif_channel_reminders),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = ctx.getString(R.string.notif_channel_reminders_desc)
            enableVibration(true)
            setShowBadge(true)
        }
        nm.createNotificationChannel(ch)
    }

    /** Schedules reminders for upcoming events within the next 48 hours. */
    fun rescheduleUpcoming(ctx: Context) {
        val prefs = Prefs(ctx)
        if (!prefs.remindersEnabled || !CalendarRepository.hasReadPermission(ctx)) return
        val leadMin = prefs.defaultReminderMinutes
        if (leadMin <= 0) return

        ensureChannel(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val now = System.currentTimeMillis()
        val events = CalendarRepository.loadUpcomingEvents(ctx, daysAhead = 2)
        val useAr = prefs.useArabicNumerals(ctx)
        val leadStr = NumeralFormatter.formatDigits(leadMin.toString(), useAr)

        events.filter { !it.allDay }.take(20).forEach { ev ->
            val triggerAt = ev.startMillis - leadMin * 60_000L
            if (triggerAt <= now + 5_000L) return@forEach
            val intent = Intent(ctx, EventReminderReceiver::class.java).apply {
                action = ACTION_EVENT_REMINDER
                putExtra(EXTRA_EVENT_ID, ev.id)
                putExtra(EXTRA_TITLE, ev.title.ifBlank { ctx.getString(R.string.app_name) })
                val body = buildString {
                    append(ctx.getString(R.string.notif_starting_soon, leadStr))
                    if (ev.location.isNotBlank()) {
                        append(" · ")
                        append(ev.location)
                    }
                }
                putExtra(EXTRA_BODY, body)
            }
            val pi = PendingIntent.getBroadcast(
                ctx,
                (ev.id and 0x7FFFFFFFL).toInt(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } catch (_: SecurityException) {
                // Gracefully skip if alarm scheduling is restricted.
            }
        }
    }

    fun showNotification(ctx: Context, eventId: Long, title: String, body: String) {
        ensureChannel(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        val openIntent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            ctx,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = Notification.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sahl_notif)
            .setColor(SahlUi.GOLD)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .setCategory(Notification.CATEGORY_EVENT)
            .let {
                if (Build.VERSION.SDK_INT >= 31) it.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_DEFAULT)
                else it
            }
            .build()
        try {
            nm.notify((eventId and 0x7FFFFFFFL).toInt(), notif)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS not granted yet.
        }
    }
}

class EventReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ReminderScheduler.ACTION_EVENT_REMINDER -> {
                val id = intent.getLongExtra(ReminderScheduler.EXTRA_EVENT_ID, 0L)
                val title = intent.getStringExtra(ReminderScheduler.EXTRA_TITLE) ?: context.getString(R.string.app_name)
                val body = intent.getStringExtra(ReminderScheduler.EXTRA_BODY).orEmpty()
                if (Prefs(context).remindersEnabled) {
                    ReminderScheduler.showNotification(context, id, title, body)
                }
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                ReminderScheduler.rescheduleUpcoming(context)
                AgendaWidgetProvider.refreshAll(context)
                MonthWidgetProvider.refreshAll(context)
            }
        }
    }
}
