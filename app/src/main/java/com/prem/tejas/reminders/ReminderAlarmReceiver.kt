package com.prem.tejas.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.domain.model.ReminderRepeatRule
import com.prem.tejas.domain.repository.ReminderRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class ReminderAlarmReceiver : BroadcastReceiver() {

    @Inject
    lateinit var reminderRepository: ReminderRepository

    @Inject
    lateinit var notificationManager: ReminderNotificationManager

    @Inject
    lateinit var alarmScheduler: ReminderAlarmScheduler

    @Inject
    @IoDispatcher
    lateinit var ioDispatcher: CoroutineDispatcher

    override fun onReceive(context: Context, intent: Intent?) {
        val reminderId = intent?.getLongExtra(ReminderNotificationManager.EXTRA_REMINDER_ID, -1L) ?: -1L
        if (reminderId <= 0L) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + ioDispatcher).launch {
            try {
                val reminder = reminderRepository.getReminderById(reminderId) ?: return@launch
                if (reminder.isCompleted) return@launch

                notificationManager.showReminderNotification(reminder)

                if (reminder.repeatRule != ReminderRepeatRule.NONE) {
                    val now = System.currentTimeMillis()
                    val nextTrigger = ReminderRecurrenceCalculator.nextOccurrenceMillis(
                        triggerAtMillis = reminder.triggerAtMillis,
                        repeatRule = reminder.repeatRule,
                        afterMillis = now
                    )
                    if (nextTrigger != null) {
                        val updated = reminder.copy(triggerAtMillis = nextTrigger)
                        reminderRepository.upsertReminder(updated)
                        alarmScheduler.schedule(updated, nowMillis = now)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

