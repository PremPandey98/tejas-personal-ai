package com.prem.tejas.calendar

import com.prem.tejas.domain.model.CalendarEvent

object CalendarTriggerCalculator {

    private const val MILLIS_PER_MINUTE = 60_000L

    /**
     * Computes the notification trigger timestamp (`startTimeMillis - reminderMinutesBefore * 60_000L`)
     * for an eligible [CalendarEvent], or returns `null` if reminders are disabled or timestamps
     * are invalid / overflow.
     */
    fun computeTriggerAtMillis(event: CalendarEvent): Long? {
        if (!event.reminderEnabled) return null
        if (event.id <= 0L) return null
        if (event.startTimeMillis <= 0L || event.endTimeMillis < event.startTimeMillis) return null
        if (event.reminderMinutesBefore < 0) return null

        val leadMillis = runCatching {
            Math.multiplyExact(event.reminderMinutesBefore.toLong(), MILLIS_PER_MINUTE)
        }.getOrNull() ?: return null

        val triggerAtMillis = runCatching {
            Math.subtractExact(event.startTimeMillis, leadMillis)
        }.getOrNull() ?: return null

        return triggerAtMillis.takeIf { it > 0L }
    }

    /**
     * Returns the trigger timestamp if it is strictly in the future relative to [nowMillis],
     * or `null` if disabled, invalid, or already in the past.
     */
    fun resolveScheduleMillis(
        event: CalendarEvent,
        nowMillis: Long
    ): Long? {
        val triggerAtMillis = computeTriggerAtMillis(event) ?: return null
        return triggerAtMillis.takeIf { it > nowMillis }
    }
}

