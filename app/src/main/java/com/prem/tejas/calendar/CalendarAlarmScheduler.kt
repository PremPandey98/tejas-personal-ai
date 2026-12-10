package com.prem.tejas.calendar

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.prem.tejas.MainActivity
import com.prem.tejas.domain.model.CalendarEvent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CalendarAlarmScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context
) : CalendarScheduler {

    private val alarmManager: AlarmManager?
        get() = context.getSystemService(AlarmManager::class.java)

    override fun canScheduleExactAlarms(): Boolean {
        val manager = alarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            manager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    override fun schedule(
        event: CalendarEvent,
        nowMillis: Long
    ): CalendarScheduleResult {
        if (!event.reminderEnabled) {
            if (event.id > 0L) cancel(event.id)
            return CalendarScheduleResult.Cancelled
        }

        val targetMillis = CalendarTriggerCalculator.resolveScheduleMillis(
            event = event,
            nowMillis = nowMillis
        ) ?: run {
            if (event.id > 0L) cancel(event.id)
            return CalendarScheduleResult.SkippedPast
        }

        val manager = alarmManager ?: return CalendarScheduleResult.SkippedPast

        // Cancel any prior alarm for this event before scheduling the updated trigger time.
        cancel(event.id)

        val pendingIntent = buildBroadcastPendingIntent(event.id)

        return if (canScheduleExactAlarms()) {
            val showIntent = PendingIntent.getActivity(
                context,
                requestCodeFor(event.id),
                Intent(context, MainActivity::class.java).apply {
                    action = ACTION_OPEN_CALENDAR_EVENT
                    data = Uri.parse("$CALENDAR_EVENT_URI_PREFIX${event.id}")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(CalendarNotificationManager.EXTRA_OPEN_MODULE, MODULE_CALENDAR)
                    putExtra(CalendarNotificationManager.EXTRA_CALENDAR_EVENT_ID, event.id)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            manager.setAlarmClock(
                AlarmManager.AlarmClockInfo(targetMillis, showIntent),
                pendingIntent
            )
            CalendarScheduleResult.Exact(targetMillis)
        } else {
            manager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                targetMillis,
                pendingIntent
            )
            CalendarScheduleResult.InexactFallback(targetMillis)
        }
    }

    override fun cancel(eventId: Long) {
        if (eventId <= 0L) return
        val manager = alarmManager ?: return
        val intent = buildAlarmIntent(eventId)
        val existing = PendingIntent.getBroadcast(
            context,
            requestCodeFor(eventId),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null) {
            manager.cancel(existing)
            existing.cancel()
        }
    }

    private fun buildBroadcastPendingIntent(eventId: Long): PendingIntent {
        return PendingIntent.getBroadcast(
            context,
            requestCodeFor(eventId),
            buildAlarmIntent(eventId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildAlarmIntent(eventId: Long): Intent {
        return Intent(context, CalendarAlarmReceiver::class.java).apply {
            action = ACTION_CALENDAR_ALARM
            data = alarmUriFor(eventId)
            putExtra(CalendarNotificationManager.EXTRA_CALENDAR_EVENT_ID, eventId)
        }
    }

    companion object {
        const val ACTION_CALENDAR_ALARM = "com.prem.tejas.ACTION_CALENDAR_ALARM"
        const val ACTION_OPEN_CALENDAR_EVENT = "com.prem.tejas.ACTION_OPEN_CALENDAR_EVENT"
        const val MODULE_CALENDAR = "Calendar"
        private const val CALENDAR_ALARM_URI_PREFIX = "tejas://calendar/alarm/"
        private const val CALENDAR_EVENT_URI_PREFIX = "tejas://calendar/event/"
        private const val CALENDAR_REQUEST_CODE_SALT = 0x43414C00

        fun alarmUriFor(eventId: Long): Uri = Uri.parse("$CALENDAR_ALARM_URI_PREFIX$eventId")

        fun requestCodeFor(eventId: Long): Int =
            ((eventId xor (eventId ushr 32)).toInt()) xor CALENDAR_REQUEST_CODE_SALT
    }
}

