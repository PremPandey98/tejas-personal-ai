package com.prem.tejas.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.prem.tejas.MainActivity
import com.prem.tejas.domain.model.Reminder
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ReminderScheduleResult {
    data class Exact(val scheduledAtMillis: Long) : ReminderScheduleResult
    data class InexactFallback(val scheduledAtMillis: Long) : ReminderScheduleResult
    data object Cancelled : ReminderScheduleResult
    data object SkippedPast : ReminderScheduleResult
}

@Singleton
class ReminderAlarmScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context
) : ReminderScheduler {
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
        reminder: Reminder,
        nowMillis: Long
    ): ReminderScheduleResult {
        if (reminder.isCompleted) {
            cancel(reminder.id)
            return ReminderScheduleResult.Cancelled
        }

        val targetMillis = ReminderRecurrenceCalculator.resolveScheduleMillis(
            triggerAtMillis = reminder.triggerAtMillis,
            repeatRule = reminder.repeatRule,
            nowMillis = nowMillis
        ) ?: run {
            cancel(reminder.id)
            return ReminderScheduleResult.SkippedPast
        }

        val manager = alarmManager ?: return ReminderScheduleResult.SkippedPast
        val pendingIntent = buildBroadcastPendingIntent(reminder.id)

        return if (canScheduleExactAlarms()) {
            val showIntent = PendingIntent.getActivity(
                context,
                requestCodeFor(reminder.id),
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(ReminderNotificationManager.EXTRA_OPEN_MODULE, "Reminders")
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            manager.setAlarmClock(
                AlarmManager.AlarmClockInfo(targetMillis, showIntent),
                pendingIntent
            )
            ReminderScheduleResult.Exact(targetMillis)
        } else {
            manager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                targetMillis,
                pendingIntent
            )
            ReminderScheduleResult.InexactFallback(targetMillis)
        }
    }

    override fun cancel(reminderId: Long) {
        val manager = alarmManager ?: return
        val intent = buildAlarmIntent(reminderId)
        val existing = PendingIntent.getBroadcast(
            context,
            requestCodeFor(reminderId),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null) {
            manager.cancel(existing)
            existing.cancel()
        }
    }

    private fun buildBroadcastPendingIntent(reminderId: Long): PendingIntent {
        return PendingIntent.getBroadcast(
            context,
            requestCodeFor(reminderId),
            buildAlarmIntent(reminderId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildAlarmIntent(reminderId: Long): Intent {
        return Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ACTION_REMINDER_ALARM
            data = Uri.parse("tejas://reminder/$reminderId")
            putExtra(ReminderNotificationManager.EXTRA_REMINDER_ID, reminderId)
        }
    }

    private fun requestCodeFor(reminderId: Long): Int =
        (reminderId xor (reminderId ushr 32)).toInt()

    companion object {
        const val ACTION_REMINDER_ALARM = "com.prem.tejas.ACTION_REMINDER_ALARM"
    }
}
