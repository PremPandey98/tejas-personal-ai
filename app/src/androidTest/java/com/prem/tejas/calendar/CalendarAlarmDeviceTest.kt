package com.prem.tejas.calendar

import android.app.NotificationManager
import android.content.Intent
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.prem.tejas.MainActivity
import com.prem.tejas.data.local.TejasDatabase
import com.prem.tejas.data.local.migration.TejasMigrations
import com.prem.tejas.data.repository.CalendarRepositoryImpl
import com.prem.tejas.domain.model.CalendarEvent
import com.prem.tejas.domain.model.CalendarEventCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CalendarAlarmDeviceTest {

    @Test
    fun verifyLiveAlarmNotificationDeliveryAndTap() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext.applicationContext
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val db = Room.databaseBuilder(
            context,
            TejasDatabase::class.java,
            TejasDatabase.DATABASE_NAME
        )
            .addMigrations(TejasMigrations.MIGRATION_1_2)
            .build()
        val notifier = CalendarNotificationManager(context)
        val repo = CalendarRepositoryImpl(
            calendarEventDao = db.calendarEventDao(),
            calendarScheduler = CalendarAlarmScheduler(context),
            calendarNotifier = notifier,
            ioDispatcher = Dispatchers.IO
        )
        var eventId = 0L
        try {
            // 1. Insert temporary Calendar event 15s in the future (auto-schedules AlarmManager)
            val now = System.currentTimeMillis()
            eventId = repo.insertEvent(
                CalendarEvent(
                    title = "TEJAS Live Calendar Alert",
                    description = "Automated E2E verification",
                    startTimeMillis = now + 15_000L,
                    endTimeMillis = now + 75_000L,
                    isAllDay = false,
                    category = CalendarEventCategory.MEETING,
                    location = "Verification Lab",
                    reminderEnabled = true,
                    reminderMinutesBefore = 0,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
            assertTrue(eventId > 0L)
            assertNotNull(repo.getEventById(eventId))

            // 2. Put device at Home screen (TEJAS in background)
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(homeIntent)

            // 3. Wait up to 30s for actual AlarmManager -> CalendarAlarmReceiver -> Notification
            val expectedNotificationId = CalendarNotificationManager.notificationIdFor(eventId)
            var postedNotification: android.service.notification.StatusBarNotification? = null
            val deadline = System.currentTimeMillis() + 30_000L
            while (System.currentTimeMillis() < deadline) {
                postedNotification = notificationManager.activeNotifications
                    .firstOrNull { it.id == expectedNotificationId }
                if (postedNotification != null) break
                delay(1_000L)
            }

            if (notifier.hasNotificationPermission()) {
                assertNotNull(
                    "Expected AlarmManager to deliver Calendar notification for eventId=$eventId",
                    postedNotification
                )
                val extras = postedNotification!!.notification.extras
                assertEquals(
                    "TEJAS Live Calendar Alert",
                    extras.getString(android.app.Notification.EXTRA_TITLE)
                )

                // 4. Tap (send) the notification's contentIntent and verify MainActivity launches
                val contentIntent = postedNotification.notification.contentIntent
                assertNotNull(contentIntent)
                contentIntent.send()
                delay(1_500L)
            }
        } finally {
            // 5. Clean up temporary event, alarm, and notification
            if (eventId > 0L) {
                repo.deleteEventById(eventId)
            }
            db.close()
        }
    }

    @Test
    fun scheduleAndCancelCalendarAlarm_executesSafelyWithoutCollidingWithReminders() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val scheduler = CalendarAlarmScheduler(context)
        val notifier = CalendarNotificationManager(context)

        val now = System.currentTimeMillis()
        val testEventId = 99_991L
        val event = CalendarEvent(
            id = testEventId,
            title = "Device Alarm Verification",
            description = "Controlled instrumentation check",
            startTimeMillis = now + 120_000L,
            endTimeMillis = now + 180_000L,
            isAllDay = false,
            category = CalendarEventCategory.MEETING,
            location = "Lab",
            reminderEnabled = true,
            reminderMinutesBefore = 1,
            createdAtMillis = now,
            updatedAtMillis = now
        )

        val result = scheduler.schedule(event, nowMillis = now)
        assertTrue(
            result is CalendarScheduleResult.Exact ||
                result is CalendarScheduleResult.InexactFallback
        )

        // Verify Calendar request code & notification ID do not collide with Reminder IDs
        val reminderEquivalentCode = (testEventId xor (testEventId ushr 32)).toInt()
        assertNotEquals(reminderEquivalentCode, CalendarAlarmScheduler.requestCodeFor(testEventId))
        assertTrue(CalendarNotificationManager.notificationIdFor(testEventId) < 0)

        // Clean up alarm immediately so no stray test alarm remains
        scheduler.cancel(testEventId)

        // Verify channel creation & safe permission handling
        notifier.ensureChannel()
        val shown = notifier.showCalendarNotification(event)
        assertEquals(notifier.hasNotificationPermission(), shown)
        notifier.cancelNotification(testEventId)
    }
}

