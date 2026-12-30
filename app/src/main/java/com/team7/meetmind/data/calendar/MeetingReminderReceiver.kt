package com.team7.meetmind.data.calendar

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.team7.meetmind.MainActivity
import com.team7.meetmind.R
import com.team7.meetmind.domain.repository.MeetingReminderScheduler

class MeetingReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val eventId = intent.getStringExtra(EXTRA_EVENT_ID).orEmpty()
        val eventTitle = intent.getStringExtra(EXTRA_EVENT_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: "Cuộc họp sắp bắt đầu"

        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        ensureChannel(manager)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MeetingReminderScheduler.EXTRA_OPEN_RECORDING, true)
        }
        val requestCode = eventId.hashCode()
        val contentIntent = PendingIntent.getActivity(
            context,
            requestCode,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_meetmind)
            .setContentTitle("Đến giờ họp: $eventTitle")
            .setContentText("Chạm để mở MeetMind và bắt đầu ghi âm biên bản AI")
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .addAction(R.drawable.ic_stat_meetmind, "Ghi âm ngay", contentIntent)
            .build()

        manager.notify(NOTIFICATION_BASE_ID + (requestCode and 0x7FFF), notification)
    }

    private fun ensureChannel(manager: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "Nhắc ghi âm lịch họp",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "Thông báo nhắc bắt đầu ghi âm khi đến giờ cuộc họp"
                    }
                )
            }
        }
    }

    companion object {
        const val EXTRA_EVENT_ID = "extra_event_id"
        const val EXTRA_EVENT_TITLE = "extra_event_title"
        private const val CHANNEL_ID = "meeting_recording_reminders"
        private const val NOTIFICATION_BASE_ID = 4100
    }
}
