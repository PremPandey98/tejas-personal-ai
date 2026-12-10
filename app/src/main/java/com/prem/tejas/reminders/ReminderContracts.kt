package com.prem.tejas.reminders

import com.prem.tejas.domain.model.Reminder

interface ReminderScheduler {
    fun canScheduleExactAlarms(): Boolean
    fun schedule(reminder: Reminder, nowMillis: Long = System.currentTimeMillis()): ReminderScheduleResult
    fun cancel(reminderId: Long)
}

interface ReminderNotifier {
    fun hasNotificationPermission(): Boolean
    fun showReminderNotification(reminder: Reminder): Boolean
    fun cancelNotification(reminderId: Long)
}

