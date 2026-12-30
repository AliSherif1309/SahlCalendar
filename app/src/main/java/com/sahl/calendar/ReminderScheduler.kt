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
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Clean SahlNotif event & optional night-before Sunnah fasting reminder scheduler
 * using pure platform AlarmManager + NotificationManager.
 */
object ReminderScheduler {
    const val CHANNEL_ID = "sahl_calendar_reminders"
    const val FASTING_CHANNEL_ID = "sahl_calendar_fasting"
    const val ACTION_EVENT_REMINDER = "com.sahl.calendar.ACTION_EVENT_REMINDER"
    const val ACTION_FASTING_REMINDER = "com.sahl.calendar.ACTION_FASTING_REMINDER"
    const val EXTRA_EVENT_ID = "event_id"
    const val EXTRA_TITLE = "title"
    const val EXTRA_BODY = "body"
    private const val FASTING_REQ_CODE = 770_001
    private const val FASTING_NOTIF_ID = 770_001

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

    fun ensureFastingChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(FASTING_CHANNEL_ID) != null) return
        val ch = NotificationChannel(
            FASTING_CHANNEL_ID,
            ctx.getString(R.string.notif_channel_fasting),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = ctx.getString(R.string.notif_channel_fasting_desc)
            enableVibration(false)
            setSound(null, null)
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)
    }

    /** Schedules the single next quiet evening reminder before a Sunnah fasting / virtuous day. */
    fun scheduleNextFastingReminder(ctx: Context) {
        val prefs = Prefs(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        if (!prefs.virtuousDaysEnabled || !prefs.fastingReminderEnabled) {
            cancelFastingReminder(ctx)
            return
        }

        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)
        val target = VirtuousDaysEngine.nextNightBeforeReminder(
            now = now,
            offsetDays = prefs.hijriOffset,
            pref = prefs.fastingReminderPreference(),
        ) ?: run {
            cancelFastingReminder(ctx)
            return
        }

        ensureFastingChannel(ctx)
        val localized = SahlUi.localize(ctx)
        val labels = target.tags.distinct().map { localized.getString(it.titleRes) }
        val title = localized.getString(R.string.notif_fasting_title)
        val body = localized.getString(R.string.notif_fasting_body, labels.joinToString(" · "))

        val intent = Intent(ctx, EventReminderReceiver::class.java).apply {
            action = ACTION_FASTING_REMINDER
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
        }
        val pi = PendingIntent.getBroadcast(
            ctx,
            FASTING_REQ_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val triggerMillis = target.triggerDateTime.atZone(zone).toInstant().toEpochMilli()
        try {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
        } catch (_: SecurityException) {
            // Gracefully skip if alarm scheduling is restricted.
        }
    }

    fun cancelFastingReminder(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(ctx, EventReminderReceiver::class.java).apply {
            action = ACTION_FASTING_REMINDER
        }
        val pi = PendingIntent.getBroadcast(
            ctx,
            FASTING_REQ_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        am.cancel(pi)
        pi.cancel()
    }

    fun showFastingNotification(ctx: Context, title: String, body: String) {
        ensureFastingChannel(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        val openIntent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            ctx,
            FASTING_REQ_CODE,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = Notification.Builder(ctx, FASTING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sahl_notif)
            .setColor(SahlUi.EMERALD_LIGHT)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .setCategory(Notification.CATEGORY_REMINDER)
            .build()
        try {
            nm.notify(FASTING_NOTIF_ID, notif)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS not granted yet.
        }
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
            ReminderScheduler.ACTION_FASTING_REMINDER -> {
                val prefs = Prefs(context)
                if (prefs.virtuousDaysEnabled && prefs.fastingReminderEnabled) {
                    val localized = SahlUi.localize(context)
                    val title = intent.getStringExtra(ReminderScheduler.EXTRA_TITLE)
                        ?: localized.getString(R.string.notif_fasting_title)
                    val body = intent.getStringExtra(ReminderScheduler.EXTRA_BODY).orEmpty()
                    if (body.isNotBlank()) {
                        ReminderScheduler.showFastingNotification(context, title, body)
                    }
                    ReminderScheduler.scheduleNextFastingReminder(context)
                }
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                ReminderScheduler.rescheduleUpcoming(context)
                ReminderScheduler.scheduleNextFastingReminder(context)
                AgendaWidgetProvider.refreshAll(context)
                MonthWidgetProvider.refreshAll(context)
            }
        }
    }
}
