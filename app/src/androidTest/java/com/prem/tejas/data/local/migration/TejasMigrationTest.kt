package com.prem.tejas.data.local.migration

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.prem.tejas.data.local.TejasDatabase
import com.prem.tejas.data.local.entity.CalendarEventEntity
import com.prem.tejas.data.local.entity.GoalEntity
import com.prem.tejas.data.local.entity.GoalMilestoneEntity
import com.prem.tejas.data.local.entity.HabitCompletionEntity
import com.prem.tejas.data.local.entity.HabitEntity
import com.prem.tejas.data.local.entity.HabitScheduleHistoryEntity
import com.prem.tejas.data.local.entity.NoteEntity
import com.prem.tejas.domain.model.CalendarEventCategory
import com.prem.tejas.domain.model.HabitScheduleType
import com.prem.tejas.domain.model.NoteCategory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TejasMigrationTest {

    private val testDbNameV1To2 = "tejas_migration_1_to_2_test.db"
    private val testDbNameV2To3 = "tejas_migration_2_to_3_test.db"
    private val testDbNameV3To4 = "tejas_migration_3_to_4_test.db"

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        TejasDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    private fun assertIsolatedTargetPackage(): android.content.Context {
        val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals(
            "Migration tests must run only against the isolated migrationTest package",
            "com.prem.tejas.migrationtest",
            targetContext.packageName
        )
        return targetContext
    }

    @Test
    fun migrate1To2_preservesExistingDataAndCreatesCalendarEventsTable() = runBlocking {
        val targetContext = assertIsolatedTargetPackage()
        targetContext.deleteDatabase(testDbNameV1To2)

        // 1. Create v1 database and insert representative Task, Reminder, and Timeline records
        helper.createDatabase(testDbNameV1To2, 1).apply {
            execSQL(
                """
                INSERT INTO tasks (id, title, description, priority, is_completed, due_at_millis, created_at_millis, updated_at_millis)
                VALUES (1, 'Verify v1 Task', 'Task description', 'HIGH', 0, 1700000000000, 1699990000000, 1699990000000)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO reminders (id, title, notes, trigger_at_millis, is_completed, repeat_rule, created_at_millis)
                VALUES (1, 'Verify v1 Reminder', 'Reminder note', 1700005000000, 0, 'DAILY', 1699990000000)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO timeline_events (id, title, description, category, occurred_at_millis)
                VALUES (1, 'Verify v1 Timeline', 'Timeline entry', 'SYSTEM', 1699995000000)
                """.trimIndent()
            )
            close()
        }

        // 2. Apply MIGRATION_1_2 and validate v2 schema via MigrationTestHelper
        val migratedSqlDb = helper.runMigrationsAndValidate(
            testDbNameV1To2,
            2,
            true,
            TejasMigrations.MIGRATION_1_2
        )

        migratedSqlDb.query("PRAGMA integrity_check").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("ok", cursor.getString(0))
        }
        migratedSqlDb.close()

        // 3. Open as Room database (v3, migrating 2->3 cleanly) and verify preserved v1 records + calendar_events
        val roomDb = Room.databaseBuilder(
            targetContext,
            TejasDatabase::class.java,
            testDbNameV1To2
        )
            .addMigrations(TejasMigrations.MIGRATION_1_2, TejasMigrations.MIGRATION_2_3, TejasMigrations.MIGRATION_3_4)
            .build()

        try {
            val task = roomDb.taskDao().getById(1L)
            assertNotNull(task)
            assertEquals("Verify v1 Task", task?.title)

            val reminder = roomDb.reminderDao().getById(1L)
            assertNotNull(reminder)
            assertEquals("Verify v1 Reminder", reminder?.title)

            val timelineTitle = roomDb.openHelper.readableDatabase
                .query("SELECT title FROM timeline_events WHERE id = 1")
                .use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    cursor.getString(0)
                }
            assertEquals("Verify v1 Timeline", timelineTitle)

            val insertedCalendarId = roomDb.calendarEventDao().insert(
                CalendarEventEntity(
                    title = "Post-Migration Event",
                    description = "Schema v2 verified",
                    startTimeMillis = 1700010000000L,
                    endTimeMillis = 1700013600000L,
                    isAllDay = false,
                    category = CalendarEventCategory.WORK,
                    location = "HQ",
                    reminderEnabled = true,
                    reminderMinutesBefore = 15,
                    createdAtMillis = 1700000000000L,
                    updatedAtMillis = 1700000000000L
                )
            )
            val savedEvent = roomDb.calendarEventDao().getById(insertedCalendarId)
            assertNotNull(savedEvent)
            assertEquals("Post-Migration Event", savedEvent?.title)
            assertEquals(CalendarEventCategory.WORK, savedEvent?.category)
        } finally {
            roomDb.close()
            targetContext.deleteDatabase(testDbNameV1To2)
        }
    }

    @Test
    fun migrate2To3_preservesExistingDataAndCreatesHabitsAndGoalsTables() = runBlocking {
        val targetContext = assertIsolatedTargetPackage()
        targetContext.deleteDatabase(testDbNameV2To3)

        // 1. Create v2 database and insert representative records in all four v2 tables
        helper.createDatabase(testDbNameV2To3, 2).apply {
            execSQL(
                """
                INSERT INTO tasks (id, title, description, priority, is_completed, due_at_millis, created_at_millis, updated_at_millis)
                VALUES (1, 'v2 Task', 'Preserved task', 'MEDIUM', 0, NULL, 1700000000000, 1700000000000)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO reminders (id, title, notes, trigger_at_millis, is_completed, repeat_rule, created_at_millis)
                VALUES (1, 'v2 Reminder', 'Preserved reminder', 1700005000000, 0, 'NONE', 1700000000000)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO timeline_events (id, title, description, category, occurred_at_millis)
                VALUES (1, 'v2 Timeline', 'Preserved timeline', 'SYSTEM', 1700002000000)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO calendar_events (id, title, description, start_time_millis, end_time_millis, is_all_day, category, location, reminder_enabled, reminder_minutes_before, created_at_millis, updated_at_millis)
                VALUES (1, 'v2 Event', 'Preserved event', 1700010000000, 1700013600000, 0, 'WORK', 'Lab', 1, 10, 1700000000000, 1700000000000)
                """.trimIndent()
            )
            close()
        }

        // 2. Run MIGRATION_2_3 and validate exported v3 schema
        val migratedSqlDb = helper.runMigrationsAndValidate(
            testDbNameV2To3,
            3,
            true,
            TejasMigrations.MIGRATION_2_3
        )
        migratedSqlDb.query("PRAGMA integrity_check").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("ok", cursor.getString(0))
        }
        migratedSqlDb.query("PRAGMA foreign_key_check").use { cursor ->
            assertFalse("Unexpected foreign key violation after v2->v3 migration", cursor.moveToFirst())
        }
        migratedSqlDb.close()

        // 3. Open as Room v3 database and verify preserved v2 records + all 5 new tables, indexes, and cascades
        val roomDb = Room.databaseBuilder(
            targetContext,
            TejasDatabase::class.java,
            testDbNameV2To3
        )
            .addMigrations(TejasMigrations.MIGRATION_1_2, TejasMigrations.MIGRATION_2_3, TejasMigrations.MIGRATION_3_4)
            .build()

        try {
            assertEquals("v2 Task", roomDb.taskDao().getById(1L)?.title)
            assertEquals("v2 Reminder", roomDb.reminderDao().getById(1L)?.title)
            val timelineTitle = roomDb.openHelper.readableDatabase
                .query("SELECT title FROM timeline_events WHERE id = 1")
                .use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    cursor.getString(0)
                }
            assertEquals("v2 Timeline", timelineTitle)
            assertEquals("v2 Event", roomDb.calendarEventDao().getById(1L)?.title)

            // Test habits, habit_completions (unique index + cascade), and habit_schedule_history (cascade)
            val habitId = roomDb.habitDao().insert(
                HabitEntity(
                    title = "Morning Run",
                    createdAtMillis = 1700000000000L,
                    updatedAtMillis = 1700000000000L
                )
            )
            assertTrue(habitId > 0L)

            val historyId = roomDb.habitScheduleHistoryDao().insert(
                HabitScheduleHistoryEntity(
                    habitId = habitId,
                    scheduleType = HabitScheduleType.DAILY,
                    weekdayMask = 127,
                    dailyTarget = 1,
                    effectiveFromEpochDay = 20000L,
                    recordedAtMillis = 1700000000000L
                )
            )
            assertTrue(historyId > 0L)
            assertNotNull(roomDb.habitScheduleHistoryDao().getLatestForHabit(habitId))

            val completionId = roomDb.habitCompletionDao().insert(
                HabitCompletionEntity(
                    habitId = habitId,
                    epochDay = 20000L,
                    completedCount = 1,
                    targetCountSnapshot = 1,
                    completedAtMillis = 1700001000000L
                )
            )
            assertTrue(completionId > 0L)

            // Verify unique index on (habit_id, epoch_day) rejects duplicate insertion
            try {
                roomDb.habitCompletionDao().insert(
                    HabitCompletionEntity(
                        habitId = habitId,
                        epochDay = 20000L,
                        completedCount = 1,
                        targetCountSnapshot = 1,
                        completedAtMillis = 1700002000000L
                    )
                )
                fail("Expected SQLiteConstraintException for duplicate (habit_id, epoch_day)")
            } catch (_: SQLiteConstraintException) {
                // Expected unique constraint enforcement
            }

            // Delete habit -> must cascade delete habit_completions and habit_schedule_history
            roomDb.habitDao().deleteById(habitId)
            assertNull(roomDb.habitCompletionDao().getForHabitAndDay(habitId, 20000L))
            assertNull(roomDb.habitScheduleHistoryDao().getLatestForHabit(habitId))

            // Test goals and goal_milestones (cascade delete)
            val goalId = roomDb.goalDao().insert(
                GoalEntity(
                    title = "Half Marathon",
                    startEpochDay = 20000L,
                    createdAtMillis = 1700000000000L,
                    updatedAtMillis = 1700000000000L
                )
            )
            assertTrue(goalId > 0L)

            val milestoneId = roomDb.goalMilestoneDao().insert(
                GoalMilestoneEntity(
                    goalId = goalId,
                    title = "Run 10K",
                    sortOrder = 0
                )
            )
            assertTrue(milestoneId > 0L)
            assertEquals(1, roomDb.goalMilestoneDao().getForGoal(goalId).size)

            roomDb.goalDao().deleteById(goalId)
            assertTrue(roomDb.goalMilestoneDao().getForGoal(goalId).isEmpty())

            roomDb.openHelper.readableDatabase.query("PRAGMA integrity_check").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("ok", cursor.getString(0))
            }
            roomDb.openHelper.readableDatabase.query("PRAGMA foreign_key_check").use { cursor ->
                assertFalse("Unexpected foreign key violation", cursor.moveToFirst())
            }
        } finally {
            roomDb.close()
            targetContext.deleteDatabase(testDbNameV2To3)
        }
    }

    @Test
    fun migrate3To4_preservesExistingDataAndCreatesNotesWithFts() = runBlocking {
        val targetContext = assertIsolatedTargetPackage()
        targetContext.deleteDatabase(testDbNameV3To4)

        // 1. Create v3 database with existing records
        helper.createDatabase(testDbNameV3To4, 3).apply {
            execSQL(
                """
                INSERT INTO tasks (id, title, description, priority, is_completed, due_at_millis, created_at_millis, updated_at_millis)
                VALUES (1, 'v3 Task', 'Preserved across v3->v4', 'HIGH', 0, NULL, 1700000000000, 1700000000000)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO reminders (id, title, notes, trigger_at_millis, is_completed, repeat_rule, created_at_millis)
                VALUES (2, 'test', '', 1700005000000, 0, 'NONE', 1700000000000)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO goals (id, title, description, category, status, progress_mode, manual_progress, start_epoch_day, target_epoch_day, created_at_millis, updated_at_millis)
                VALUES (1, 'v3 Goal', '', 'PERSONAL', 'ACTIVE', 'MANUAL', 25, 20000, NULL, 1700000000000, 1700000000000)
                """.trimIndent()
            )
            close()
        }

        // 2. Run MIGRATION_3_4 and validate exported v4 schema
        val migratedSqlDb = helper.runMigrationsAndValidate(
            testDbNameV3To4,
            4,
            true,
            TejasMigrations.MIGRATION_3_4
        )
        migratedSqlDb.query("PRAGMA integrity_check").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("ok", cursor.getString(0))
        }
        migratedSqlDb.query("PRAGMA foreign_key_check").use { cursor ->
            assertFalse("Unexpected foreign key violation after v3->v4 migration", cursor.moveToFirst())
        }
        migratedSqlDb.close()

        // 3. Open as Room v4 database and verify preserved records + notes + FTS4 sync
        val roomDb = Room.databaseBuilder(
            targetContext,
            TejasDatabase::class.java,
            testDbNameV3To4
        )
            .addMigrations(
                TejasMigrations.MIGRATION_1_2,
                TejasMigrations.MIGRATION_2_3,
                TejasMigrations.MIGRATION_3_4
            )
            .build()

        try {
            assertEquals("v3 Task", roomDb.taskDao().getById(1L)?.title)
            assertEquals("test", roomDb.reminderDao().getById(2L)?.title)
            val goalTitle = roomDb.openHelper.readableDatabase
                .query("SELECT title FROM goals WHERE id = 1")
                .use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    cursor.getString(0)
                }
            assertEquals("v3 Goal", goalTitle)

            val noteDao = roomDb.noteDao()
            val noteId = noteDao.insert(
                NoteEntity(
                    title = "Kotlin Architecture",
                    content = "Offline-first Room database with FTS4 search",
                    category = NoteCategory.STUDY,
                    tags = "kotlin\u001Froom",
                    isPinned = true,
                    isArchived = false,
                    isTrashed = false,
                    trashedAtMillis = null,
                    createdAtMillis = 1700000000000L,
                    updatedAtMillis = 1700000000000L
                )
            )
            assertTrue(noteId > 0L)

            // Verify FTS4 search finds newly inserted note
            val searchMatches = noteDao.searchActiveNotesFts("FTS4*").first()
            assertEquals(1, searchMatches.size)
            assertEquals(noteId, searchMatches.first().id)

            // Verify FTS4 content sync on update
            noteDao.update(
                searchMatches.first().copy(
                    title = "Jetpack Compose Notes",
                    content = "Updated offline storage guide",
                    updatedAtMillis = 1700001000000L
                )
            )
            assertTrue(noteDao.searchActiveNotesFts("FTS4*").first().isEmpty())
            assertEquals(1, noteDao.searchActiveNotesFts("Jetpack*").first().size)

            // Verify archive & trash queries
            noteDao.setArchived(noteId, true, 1700002000000L)
            assertEquals(1, noteDao.observeArchivedNotes().first().size)
            assertTrue(noteDao.searchActiveNotesFts("Jetpack*").first().isEmpty())

            noteDao.moveToTrash(noteId, 1700003000000L)
            assertEquals(1, noteDao.observeTrashedNotes().first().size)

            noteDao.deleteById(noteId)
            assertNull(noteDao.getById(noteId))
            assertTrue(noteDao.observeTrashedNotes().first().isEmpty())
            assertTrue(noteDao.searchActiveNotesFts("Jetpack*").first().isEmpty())

            roomDb.openHelper.readableDatabase.query("PRAGMA integrity_check").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("ok", cursor.getString(0))
            }
        } finally {
            roomDb.close()
            targetContext.deleteDatabase(testDbNameV3To4)
        }
    }
}
