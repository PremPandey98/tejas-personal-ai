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
class CalendarBootReceiver : BroadcastReceiver() {

    @Inject
    lateinit var calendarRepository: CalendarRepository

    @Inject
    lateinit var calendarScheduler: CalendarScheduler

    @Inject
    @IoDispatcher
    lateinit var ioDispatcher: CoroutineDispatcher

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + ioDispatcher).launch {
            try {
                restoreUpcomingCalendarAlarms(
                    calendarRepository = calendarRepository,
                    calendarScheduler = calendarScheduler
                )
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to restore calendar alarms on action=$action", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "CalendarBootReceiver"

        val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED
        )

        suspend fun restoreUpcomingCalendarAlarms(
            calendarRepository: CalendarRepository,
            calendarScheduler: CalendarScheduler,
            nowMillis: Long = System.currentTimeMillis()
        ) {
            val upcomingEvents = calendarRepository.getUpcomingNotificationEvents(nowMillis)
            upcomingEvents.forEach { event ->
                calendarScheduler.schedule(event, nowMillis = nowMillis)
            }
        }
    }
}

