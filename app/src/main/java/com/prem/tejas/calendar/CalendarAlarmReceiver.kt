package com.prem.tejas.calendar

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.domain.repository.CalendarRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class CalendarAlarmReceiver : BroadcastReceiver() {

    @Inject
    lateinit var calendarRepository: CalendarRepository

    @Inject
    lateinit var calendarNotifier: CalendarNotifier

    @Inject
    @IoDispatcher
    lateinit var ioDispatcher: CoroutineDispatcher

    override fun onReceive(context: Context, intent: Intent?) {
        val eventId = intent?.getLongExtra(
            CalendarNotificationManager.EXTRA_CALENDAR_EVENT_ID,
            -1L
        ) ?: -1L
        if (eventId <= 0L) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + ioDispatcher).launch {
            try {
                val event = calendarRepository.getEventById(eventId)
                if (event == null || !event.reminderEnabled) {
                    return@launch
                }
                calendarNotifier.showCalendarNotification(event)
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to process calendar alarm for eventId=$eventId", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        const val TAG = "CalendarAlarmReceiver"
    }
}

