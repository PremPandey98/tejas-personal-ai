package com.prem.tejas.calendar

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.prem.tejas.MainActivity
import com.prem.tejas.R
import com.prem.tejas.domain.model.CalendarEvent
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Singleton
class CalendarNotificationManager @Inject constructor(
    @param:ApplicationContext private val context: Context
) : CalendarNotifier {

    fun ensureChannel() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "TEJAS Calendar",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Upcoming TEJAS calendar event alerts"
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)
        }
    }

    override fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    override fun showCalendarNotification(event: CalendarEvent): Boolean {
        if (!hasNotificationPermission()) return false
        ensureChannel()

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            action = CalendarAlarmScheduler.ACTION_OPEN_CALENDAR_EVENT
            data = Uri.parse("tejas://calendar/event/${event.id}")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_MODULE, CalendarAlarmScheduler.MODULE_CALENDAR)
            putExtra(EXTRA_CALENDAR_EVENT_ID, event.id)
        }

        val notificationId = notificationIdFor(event.id)
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val bodyText = formatBodyText(event)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tejas_notification)
            .setContentTitle(event.title)
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        }.getOrDefault(false)
    }

    override fun cancelNotification(eventId: Long) {
        if (eventId <= 0L) return
        NotificationManagerCompat.from(context).cancel(notificationIdFor(eventId))
    }

    private fun formatBodyText(event: CalendarEvent): String {
        val zoneId = ZoneId.systemDefault()
        val timeText = if (event.isAllDay) {
            "All day"
        } else {
            val start = Instant.ofEpochMilli(event.startTimeMillis).atZone(zoneId)
            DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(start)
        }

        val parts = buildList {
            add(timeText)
            if (event.location.isNotBlank()) add(event.location.trim())
            if (event.description.isNotBlank()) add(event.description.trim())
        }
        return parts.joinToString(" • ")
    }

    companion object {
        const val CHANNEL_ID = "tejas_calendar_channel"
        const val EXTRA_OPEN_MODULE = "extra_open_module"
        const val EXTRA_CALENDAR_EVENT_ID = "extra_calendar_event_id"

        /**
         * Uses strictly negative non-zero IDs so Calendar notification IDs never collide with
         * positive Reminder notification IDs.
         */
        fun notificationIdFor(eventId: Long): Int {
            val raw = (eventId xor (eventId ushr 32)).toInt()
            val positive = if (raw == Int.MIN_VALUE) 1 else abs(raw).let { if (it == 0) 1 else it }
            return -positive
        }
    }
}

