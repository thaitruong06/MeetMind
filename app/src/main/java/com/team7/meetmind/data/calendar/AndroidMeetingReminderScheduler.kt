package com.team7.meetmind.data.calendar

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.team7.meetmind.domain.model.CalendarEvent
import com.team7.meetmind.domain.repository.MeetingReminderScheduler

class AndroidMeetingReminderScheduler(
    context: Context
) : MeetingReminderScheduler {

    private val appContext = context.applicationContext
    private val alarmManager: AlarmManager? =
        appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    override fun scheduleReminder(event: CalendarEvent, allowImmediateForOngoing: Boolean) {
        val manager = alarmManager ?: return
        val now = System.currentTimeMillis()
        val startMillis = event.startsAt.toEpochMilli()
        val endMillis = event.endsAt.toEpochMilli()

        if (endMillis <= now) return
        if (startMillis <= now && !allowImmediateForOngoing) return

        val triggerAtMillis = if (startMillis > now) startMillis else now + IMMEDIATE_DELAY_MILLIS
        val pendingIntent = buildPendingIntent(
            eventId = event.id,
            eventTitle = event.title,
            flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        ) ?: return

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (manager.canScheduleExactAlarms()) {
                    manager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent
                    )
                } else {
                    manager.setWindow(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        INEXACT_WINDOW_MILLIS,
                        pendingIntent
                    )
                }
            } else {
                manager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        }
    }

    override fun cancelReminder(eventId: String) {
        val manager = alarmManager ?: return
        val existing = buildPendingIntent(
            eventId = eventId,
            eventTitle = "",
            flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        manager.cancel(existing)
        existing.cancel()
    }

    private fun buildPendingIntent(
        eventId: String,
        eventTitle: String,
        flags: Int
    ): PendingIntent? {
        val intent = Intent(appContext, MeetingReminderReceiver::class.java).apply {
            action = ACTION_MEETING_REMINDER
            putExtra(MeetingReminderReceiver.EXTRA_EVENT_ID, eventId)
            putExtra(MeetingReminderReceiver.EXTRA_EVENT_TITLE, eventTitle)
        }
        return PendingIntent.getBroadcast(
            appContext,
            eventId.hashCode(),
            intent,
            flags
        )
    }

    private companion object {
        const val ACTION_MEETING_REMINDER = "com.team7.meetmind.action.MEETING_REMINDER"
        const val IMMEDIATE_DELAY_MILLIS = 2_000L
        const val INEXACT_WINDOW_MILLIS = 60_000L
    }
}
