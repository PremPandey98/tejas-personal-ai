package com.prem.tejas.data.local.migration

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.prem.tejas.data.local.TejasDatabase
import com.prem.tejas.data.local.entity.AiModelEntity
import com.prem.tejas.data.local.entity.CalendarEventEntity
import com.prem.tejas.data.local.entity.ChatMessageEntity
import com.prem.tejas.data.local.entity.ConversationEntity
import com.prem.tejas.data.local.entity.DocumentEntity
import com.prem.tejas.data.local.entity.DocumentOcrPageEntity
import com.prem.tejas.data.local.entity.DocumentOcrStatusEntity
import com.prem.tejas.data.local.entity.GoalEntity
import com.prem.tejas.data.local.entity.GoalMilestoneEntity
import com.prem.tejas.data.local.entity.HabitCompletionEntity
import com.prem.tejas.data.local.entity.HabitEntity
import com.prem.tejas.data.local.entity.HabitScheduleHistoryEntity
import com.prem.tejas.data.local.entity.NoteEntity
import com.prem.tejas.data.local.entity.ProfileEntryEntity
import com.prem.tejas.data.local.entity.ProfileLearningMethodEntity
import com.prem.tejas.data.local.entity.ProfileMemoryEntity
import com.prem.tejas.data.local.entity.UserProfileEntity
import com.prem.tejas.domain.model.CalendarEventCategory
import com.prem.tejas.domain.model.ChatMessageRole
import com.prem.tejas.domain.model.ChatMessageStatus
import com.prem.tejas.domain.model.CommunicationStyle
import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.domain.model.HabitScheduleType
import com.prem.tejas.domain.model.LearningMethod
import com.prem.tejas.domain.model.MemoryApprovalStatus
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.MemorySourceType
import com.prem.tejas.domain.model.NoteCategory
import com.prem.tejas.domain.model.OcrStatus
import com.prem.tejas.domain.model.ProfileEntryCategory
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
    private val testDbNameV4To5 = "tejas_migration_4_to_5_test.db"
    private val testDbNameV5To6 = "tejas_migration_5_to_6_test.db"
    private val testDbNameV6To7 = "tejas_migration_6_to_7_test.db"
    private val testDbNameV7To8 = "tejas_migration_7_to_8_test.db"
    private val testDbNameV8To9 = "tejas_migration_8_to_9_test.db"
    private val testDbNameV9To10 = "tejas_migration_9_to_10_test.db"
    private val testDbNameV10To11 = "tejas_migration_10_to_11_test.db"
    private val testDbNameV11To12 = "tejas_migration_11_to_12_test.db"
    private val testDbNameV12To13 = "tejas_migration_12_to_13_test.db"
    private val testDbNameV13To14 = "tejas_migration_13_to_14_test.db"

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
            .addMigrations(TejasMigrations.MIGRATION_1_2, TejasMigrations.MIGRATION_2_3, TejasMigrations.MIGRATION_3_4, TejasMigrations.MIGRATION_4_5, TejasMigrations.MIGRATION_5_6, TejasMigrations.MIGRATION_6_7, TejasMigrations.MIGRATION_7_8, TejasMigrations.MIGRATION_8_9, TejasMigrations.MIGRATION_9_10, TejasMigrations.MIGRATION_10_11, TejasMigrations.MIGRATION_11_12, TejasMigrations.MIGRATION_12_13, TejasMigrations.MIGRATION_13_14)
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
            .addMigrations(TejasMigrations.MIGRATION_1_2, TejasMigrations.MIGRATION_2_3, TejasMigrations.MIGRATION_3_4, TejasMigrations.MIGRATION_4_5, TejasMigrations.MIGRATION_5_6, TejasMigrations.MIGRATION_6_7, TejasMigrations.MIGRATION_7_8, TejasMigrations.MIGRATION_8_9, TejasMigrations.MIGRATION_9_10, TejasMigrations.MIGRATION_10_11, TejasMigrations.MIGRATION_11_12, TejasMigrations.MIGRATION_12_13, TejasMigrations.MIGRATION_13_14)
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
                TejasMigrations.MIGRATION_3_4,
                TejasMigrations.MIGRATION_4_5,
                TejasMigrations.MIGRATION_5_6,
                TejasMigrations.MIGRATION_6_7,
                TejasMigrations.MIGRATION_7_8,
                TejasMigrations.MIGRATION_8_9,
                TejasMigrations.MIGRATION_9_10,
                TejasMigrations.MIGRATION_10_11,
                TejasMigrations.MIGRATION_11_12,
                TejasMigrations.MIGRATION_12_13,
                TejasMigrations.MIGRATION_13_14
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

    @Test
    fun migrate4To5_preservesExistingDataAndCreatesDocumentsTable() = runBlocking {
        val targetContext = assertIsolatedTargetPackage()
        targetContext.deleteDatabase(testDbNameV4To5)

        // 1. Create v4 database with existing records including notes & FTS4
        helper.createDatabase(testDbNameV4To5, 4).apply {
            execSQL(
                """
                INSERT INTO tasks (id, title, description, priority, is_completed, due_at_millis, created_at_millis, updated_at_millis)
                VALUES (1, 'v4 Task', 'Preserved across v4->v5', 'MEDIUM', 0, NULL, 1700000000000, 1700000000000)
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
                INSERT INTO notes (id, title, content, category, tags, is_pinned, is_archived, is_trashed, trashed_at_millis, created_at_millis, updated_at_millis)
                VALUES (1, 'v4 Note', 'Preserved note with FTS4 search', 'PERSONAL', 'v4', 1, 0, 0, NULL, 1700000000000, 1700000000000)
                """.trimIndent()
            )
            close()
        }

        // 2. Run MIGRATION_4_5 and validate exported v5 schema
        val migratedSqlDb = helper.runMigrationsAndValidate(
            testDbNameV4To5,
            5,
            true,
            TejasMigrations.MIGRATION_4_5
        )
        migratedSqlDb.query("PRAGMA integrity_check").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("ok", cursor.getString(0))
        }
        migratedSqlDb.query("PRAGMA foreign_key_check").use { cursor ->
            assertFalse("Unexpected foreign key violation after v4->v5 migration", cursor.moveToFirst())
        }
        migratedSqlDb.close()

        // 3. Open as Room v5 database and verify preserved v4 records + documents CRUD & unique SHA-256
        val roomDb = Room.databaseBuilder(
            targetContext,
            TejasDatabase::class.java,
            testDbNameV4To5
        )
            .addMigrations(
                TejasMigrations.MIGRATION_1_2,
                TejasMigrations.MIGRATION_2_3,
                TejasMigrations.MIGRATION_3_4,
                TejasMigrations.MIGRATION_4_5,
                TejasMigrations.MIGRATION_5_6,
                TejasMigrations.MIGRATION_6_7,
                TejasMigrations.MIGRATION_7_8,
                TejasMigrations.MIGRATION_8_9,
                TejasMigrations.MIGRATION_9_10,
                TejasMigrations.MIGRATION_10_11,
                TejasMigrations.MIGRATION_11_12,
                TejasMigrations.MIGRATION_12_13,
                TejasMigrations.MIGRATION_13_14
            )
            .build()

        try {
            assertEquals("v4 Task", roomDb.taskDao().getById(1L)?.title)
            assertEquals("test", roomDb.reminderDao().getById(2L)?.title)
            assertEquals("v4 Note", roomDb.noteDao().getById(1L)?.title)
            assertEquals(1, roomDb.noteDao().searchActiveNotesFts("FTS4*").first().size)

            val docDao = roomDb.documentDao()
            val sha = "a".repeat(64)
            val docId = docDao.insert(
                DocumentEntity(
                    title = "Syllabus",
                    originalFileName = "syllabus.pdf",
                    mimeType = "application/pdf",
                    fileExtension = "pdf",
                    category = DocumentCategory.EDUCATION,
                    fileSizeBytes = 4096L,
                    sha256Hash = sha,
                    localFilePath = "/data/user/0/com.prem.tejas.migrationtest/files/documents/$sha.pdf",
                    sourceDisplayName = "syllabus.pdf",
                    importedAtMillis = 1700000000000L,
                    updatedAtMillis = 1700000000000L,
                    isFileMissing = false
                )
            )
            assertTrue(docId > 0L)
            assertNotNull(docDao.getBySha256(sha))

            // Verify unique index on sha256_hash rejects duplicate hash
            try {
                docDao.insert(
                    DocumentEntity(
                        title = "Duplicate Syllabus",
                        originalFileName = "copy.pdf",
                        mimeType = "application/pdf",
                        fileExtension = "pdf",
                        category = DocumentCategory.OTHER,
                        fileSizeBytes = 4096L,
                        sha256Hash = sha,
                        localFilePath = "/data/user/0/com.prem.tejas.migrationtest/files/documents/dup.pdf",
                        sourceDisplayName = "copy.pdf",
                        importedAtMillis = 1700001000000L,
                        updatedAtMillis = 1700001000000L,
                        isFileMissing = false
                    )
                )
                fail("Expected SQLiteConstraintException for duplicate sha256_hash")
            } catch (_: SQLiteConstraintException) {
                // Expected unique constraint enforcement
            }

            docDao.rename(docId, "Updated Syllabus", 1700002000000L)
            docDao.updateCategory(docId, DocumentCategory.WORK, 1700003000000L)
            docDao.updateMissingStatus(docId, true)
            val updated = docDao.getById(docId)
            assertEquals("Updated Syllabus", updated?.title)
            assertEquals(DocumentCategory.WORK, updated?.category)
            assertTrue(updated?.isFileMissing == true)

            docDao.deleteById(docId)
            assertNull(docDao.getById(docId))

            roomDb.openHelper.readableDatabase.query("PRAGMA integrity_check").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("ok", cursor.getString(0))
            }
        } finally {
            roomDb.close()
            targetContext.deleteDatabase(testDbNameV4To5)
        }
    }

    @Test
    fun migrate5To6_preservesExistingDataAndCreatesOcrTables() = runBlocking {
        val targetContext = assertIsolatedTargetPackage()
        targetContext.deleteDatabase(testDbNameV5To6)

        // 1. Create v5 database with existing records including documents and notes
        helper.createDatabase(testDbNameV5To6, 5).apply {
            execSQL(
                """
                INSERT INTO reminders (id, title, notes, trigger_at_millis, is_completed, repeat_rule, created_at_millis)
                VALUES (2, 'test', '', 1700005000000, 0, 'NONE', 1700000000000)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO notes (id, title, content, category, tags, is_pinned, is_archived, is_trashed, trashed_at_millis, created_at_millis, updated_at_millis)
                VALUES (1, 'v5 Note', 'Preserved note across v5->v6', 'PERSONAL', 'v5', 1, 0, 0, NULL, 1700000000000, 1700000000000)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO documents (id, title, original_file_name, mime_type, file_extension, category, file_size_bytes, sha256_hash, local_file_path, source_display_name, imported_at_millis, updated_at_millis, is_file_missing)
                VALUES (1, 'v5 Scanned Doc', 'scan.pdf', 'application/pdf', 'pdf', 'EDUCATION', 2048, '${"c".repeat(64)}', '/tmp/scan.pdf', 'scan.pdf', 1700000000000, 1700000000000, 0)
                """.trimIndent()
            )
            close()
        }

        // 2. Run MIGRATION_5_6 and validate exported v6 schema
        val migratedSqlDb = helper.runMigrationsAndValidate(
            testDbNameV5To6,
            6,
            true,
            TejasMigrations.MIGRATION_5_6
        )
        migratedSqlDb.query("PRAGMA integrity_check").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("ok", cursor.getString(0))
        }
        migratedSqlDb.query("PRAGMA foreign_key_check").use { cursor ->
            assertFalse("Unexpected foreign key violation after v5->v6 migration", cursor.moveToFirst())
        }
        migratedSqlDb.close()

        // 3. Open as Room v6 database and verify preserved v5 records + OCR tables + cascade delete
        val roomDb = Room.databaseBuilder(
            targetContext,
            TejasDatabase::class.java,
            testDbNameV5To6
        )
            .addMigrations(
                TejasMigrations.MIGRATION_1_2,
                TejasMigrations.MIGRATION_2_3,
                TejasMigrations.MIGRATION_3_4,
                TejasMigrations.MIGRATION_4_5,
                TejasMigrations.MIGRATION_5_6,
                TejasMigrations.MIGRATION_6_7,
                TejasMigrations.MIGRATION_7_8,
                TejasMigrations.MIGRATION_8_9,
                TejasMigrations.MIGRATION_9_10,
                TejasMigrations.MIGRATION_10_11,
                TejasMigrations.MIGRATION_11_12,
                TejasMigrations.MIGRATION_12_13,
                TejasMigrations.MIGRATION_13_14
            )
            .build()

        try {
            assertEquals("test", roomDb.reminderDao().getById(2L)?.title)
            assertEquals("v5 Note", roomDb.noteDao().getById(1L)?.title)
            assertEquals("v5 Scanned Doc", roomDb.documentDao().getById(1L)?.title)

            val ocrDao = roomDb.ocrDao()
            ocrDao.upsertStatus(
                DocumentOcrStatusEntity(
                    documentId = 1L,
                    status = OcrStatus.COMPLETED,
                    currentPage = 1,
                    totalPages = 1,
                    processedPages = 1,
                    errorMessage = null,
                    updatedAtMillis = 1700001000000L,
                    engineVersion = "mlkit-16.0.1"
                )
            )
            ocrDao.upsertPage(
                DocumentOcrPageEntity(
                    documentId = 1L,
                    pageNumber = 1,
                    recognizedText = "Recognized offline text",
                    processedAtMillis = 1700001000000L,
                    engineVersion = "mlkit-16.0.1"
                )
            )
            assertEquals(OcrStatus.COMPLETED, ocrDao.getStatus(1L)?.status)
            assertEquals(1, ocrDao.getPagesOnce(1L).size)

            // Deleting parent document must cascade delete OCR status & pages
            roomDb.documentDao().deleteById(1L)
            assertNull(ocrDao.getStatus(1L))
            assertTrue(ocrDao.getPagesOnce(1L).isEmpty())

            roomDb.openHelper.readableDatabase.query("PRAGMA integrity_check").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("ok", cursor.getString(0))
            }
        } finally {
            roomDb.close()
            targetContext.deleteDatabase(testDbNameV5To6)
        }
    }

    @Test
    fun migrate6To7_preservesExistingDataAndIndexesOcrPages() = runBlocking {
        val targetContext = assertIsolatedTargetPackage()
        targetContext.deleteDatabase(testDbNameV6To7)

        // 1. Create v6 database with existing note, document, and pre-existing OCR page text
        helper.createDatabase(testDbNameV6To7, 6).apply {
            execSQL(
                """
                INSERT INTO reminders (id, title, notes, trigger_at_millis, is_completed, repeat_rule, created_at_millis)
                VALUES (2, 'test', '', 1700005000000, 0, 'NONE', 1700000000000)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO notes (id, title, content, category, tags, is_pinned, is_archived, is_trashed, trashed_at_millis, created_at_millis, updated_at_millis)
                VALUES (1, 'v6 Note', 'Offline search note content', 'WORK', 'offline', 0, 0, 0, NULL, 1700000000000, 1700000000000)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO documents (id, title, original_file_name, mime_type, file_extension, category, file_size_bytes, sha256_hash, local_file_path, source_display_name, imported_at_millis, updated_at_millis, is_file_missing)
                VALUES (1, 'v6 Scanned Statement', 'statement.pdf', 'application/pdf', 'pdf', 'FINANCE', 2048, 'sha6to7', '/data/user/0/com.prem.tejas/files/documents/statement.pdf', 'statement.pdf', 1700000000000, 1700000000000, 0)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO document_ocr_status (document_id, status, current_page, total_pages, processed_pages, error_message, updated_at_millis, engine_version)
                VALUES (1, 'COMPLETED', 1, 1, 1, NULL, 1700000500000, 'mlkit-16.0.1')
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO document_ocr_pages (id, document_id, page_number, recognized_text, processed_at_millis, engine_version)
                VALUES (1, 1, 1, 'Quarterly reconciliation statement balance 5151', 1700000500000, 'mlkit-16.0.1')
                """.trimIndent()
            )
            close()
        }

        // 2. Run MIGRATION_6_7 and validate exported v7 schema
        val migratedSqlDb = helper.runMigrationsAndValidate(
            testDbNameV6To7,
            7,
            true,
            TejasMigrations.MIGRATION_6_7
        )
        migratedSqlDb.query("PRAGMA integrity_check").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("ok", cursor.getString(0))
        }
        migratedSqlDb.query("PRAGMA foreign_key_check").use { cursor ->
            assertFalse("Unexpected foreign key violation after v6->v7 migration", cursor.moveToFirst())
        }
        migratedSqlDb.close()

        // 3. Open as Room v7 database and verify pre-existing OCR text is searchable + triggers stay synced
        val roomDb = Room.databaseBuilder(
            targetContext,
            TejasDatabase::class.java,
            testDbNameV6To7
        )
            .addMigrations(
                TejasMigrations.MIGRATION_1_2,
                TejasMigrations.MIGRATION_2_3,
                TejasMigrations.MIGRATION_3_4,
                TejasMigrations.MIGRATION_4_5,
                TejasMigrations.MIGRATION_5_6,
                TejasMigrations.MIGRATION_6_7,
                TejasMigrations.MIGRATION_7_8,
                TejasMigrations.MIGRATION_8_9,
                TejasMigrations.MIGRATION_9_10,
                TejasMigrations.MIGRATION_10_11,
                TejasMigrations.MIGRATION_11_12,
                TejasMigrations.MIGRATION_12_13,
                TejasMigrations.MIGRATION_13_14
            )
            .build()

        try {
            val searchDao = roomDb.knowledgeSearchDao()

            // Existing v6 OCR row must be searchable immediately after migration
            val migratedMatches = searchDao.searchOcrPagesFts("reconciliation*")
            assertEquals(1, migratedMatches.size)
            assertEquals(1L, migratedMatches.first().documentId)
            assertEquals(1, migratedMatches.first().pageNumber)

            // Existing Notes FTS still works
            assertEquals(1, searchDao.searchActiveNotesFts("Offline*").size)

            // Insert new OCR page and verify trigger indexes it
            roomDb.ocrDao().upsertPage(
                DocumentOcrPageEntity(
                    documentId = 1L,
                    pageNumber = 2,
                    recognizedText = "Second page warranty certificate",
                    processedAtMillis = 1700000600000L,
                    engineVersion = "mlkit-16.0.1"
                )
            )
            val page2Matches = searchDao.searchOcrPagesFts("warranty*")
            assertEquals(1, page2Matches.size)
            assertEquals(2, page2Matches.first().pageNumber)

            // Deleting parent document cascades to OCR pages and cleans FTS index
            roomDb.documentDao().deleteById(1L)
            assertTrue(searchDao.searchOcrPagesFts("reconciliation*").isEmpty())
            assertTrue(searchDao.searchOcrPagesFts("warranty*").isEmpty())

            roomDb.openHelper.readableDatabase.query("PRAGMA integrity_check").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("ok", cursor.getString(0))
            }
        } finally {
            roomDb.close()
            targetContext.deleteDatabase(testDbNameV6To7)
        }
    }

    @Test
    fun migrate7To8_preservesExistingDataAndCreatesEmptyProfile() = runBlocking {
        val targetContext = assertIsolatedTargetPackage()
        targetContext.deleteDatabase(testDbNameV7To8)

        // 1. Create v7 database with existing data
        helper.createDatabase(testDbNameV7To8, 7).apply {
            execSQL(
                """
                INSERT INTO tasks (id, title, description, priority, is_completed, due_at_millis, created_at_millis, updated_at_millis)
                VALUES (1, 'v7 Task', 'Preserved across v7->v8', 'MEDIUM', 0, NULL, 1700000000000, 1700000000000)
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
                INSERT INTO notes (id, title, content, category, tags, is_pinned, is_archived, is_trashed, trashed_at_millis, created_at_millis, updated_at_millis)
                VALUES (1, 'v7 Note', 'Preserved note content', 'PERSONAL', '', 0, 0, 0, NULL, 1700000000000, 1700000000000)
                """.trimIndent()
            )
            close()
        }

        // 2. Run MIGRATION_7_8 and validate exported v8 schema
        val migratedSqlDb = helper.runMigrationsAndValidate(
            testDbNameV7To8,
            8,
            true,
            TejasMigrations.MIGRATION_7_8
        )
        migratedSqlDb.query("PRAGMA integrity_check").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("ok", cursor.getString(0))
        }
        migratedSqlDb.query("PRAGMA foreign_key_check").use { cursor ->
            assertFalse("Unexpected foreign key violation after v7->v8 migration", cursor.moveToFirst())
        }
        migratedSqlDb.close()

        // 3. Open as Room v8 database and verify existing records + single empty profile row
        val roomDb = Room.databaseBuilder(
            targetContext,
            TejasDatabase::class.java,
            testDbNameV7To8
        )
            .addMigrations(
                TejasMigrations.MIGRATION_1_2,
                TejasMigrations.MIGRATION_2_3,
                TejasMigrations.MIGRATION_3_4,
                TejasMigrations.MIGRATION_4_5,
                TejasMigrations.MIGRATION_5_6,
                TejasMigrations.MIGRATION_6_7,
                TejasMigrations.MIGRATION_7_8,
                TejasMigrations.MIGRATION_8_9,
                TejasMigrations.MIGRATION_9_10,
                TejasMigrations.MIGRATION_10_11,
                TejasMigrations.MIGRATION_11_12,
                TejasMigrations.MIGRATION_12_13,
                TejasMigrations.MIGRATION_13_14
            )
            .build()

        try {
            assertEquals("v7 Task", roomDb.taskDao().getById(1L)?.title)
            assertEquals("test", roomDb.reminderDao().getById(2L)?.title)
            assertEquals("v7 Note", roomDb.noteDao().getById(1L)?.title)

            val initialProfile = roomDb.profileDao().getProfile()
            assertNotNull(initialProfile)
            assertEquals(1L, initialProfile?.id)
            assertNull(initialProfile?.fullName)
            assertNull(initialProfile?.nickname)
            assertNull(initialProfile?.photoPath)
            assertNull(initialProfile?.dateOfBirth)
            assertNull(initialProfile?.gender)
            assertNull(initialProfile?.location)
            assertNull(initialProfile?.occupation)
            assertNull(initialProfile?.aboutMe)
            assertNull(initialProfile?.email)
            assertNull(initialProfile?.phoneNumber)

            roomDb.profileDao().upsert(
                UserProfileEntity(
                    id = 1L,
                    fullName = "Test User",
                    nickname = "Test",
                    createdAtMillis = 1700000000000L,
                    updatedAtMillis = 1700000100000L
                )
            )
            assertEquals("Test User", roomDb.profileDao().getProfile()?.fullName)

            roomDb.openHelper.readableDatabase.query("PRAGMA integrity_check").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("ok", cursor.getString(0))
            }
        } finally {
            roomDb.close()
            targetContext.deleteDatabase(testDbNameV7To8)
        }
    }

    @Test
    fun migrate8To9_preservesProfileAndAddsNullAiPreferences() = runBlocking {
        val targetContext = assertIsolatedTargetPackage()
        targetContext.deleteDatabase(testDbNameV8To9)

        // 1. Create v8 database with existing profile data
        helper.createDatabase(testDbNameV8To9, 8).apply {
            execSQL(
                """
                INSERT OR REPLACE INTO user_profile (id, full_name, nickname, photo_path, date_of_birth, gender, location, occupation, about_me, email, phone_number, created_at_millis, updated_at_millis)
                VALUES (1, 'Prem Pandey', 'Prem', NULL, '1998-05-10', NULL, 'India', 'Developer', 'Offline-first AI', 'prem@example.com', NULL, 1700000000000, 1700000100000)
                """.trimIndent()
            )
            close()
        }

        // 2. Run MIGRATION_8_9 and validate exported v9 schema
        val migratedSqlDb = helper.runMigrationsAndValidate(
            testDbNameV8To9,
            9,
            true,
            TejasMigrations.MIGRATION_8_9
        )
        migratedSqlDb.query("PRAGMA integrity_check").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("ok", cursor.getString(0))
        }
        migratedSqlDb.query("PRAGMA foreign_key_check").use { cursor ->
            assertFalse("Unexpected foreign key violation after v8->v9 migration", cursor.moveToFirst())
        }
        migratedSqlDb.close()

        // 3. Open as Room v9 database and verify preserved profile + null AI personalization fields
        val roomDb = Room.databaseBuilder(
            targetContext,
            TejasDatabase::class.java,
            testDbNameV8To9
        )
            .addMigrations(
                TejasMigrations.MIGRATION_1_2,
                TejasMigrations.MIGRATION_2_3,
                TejasMigrations.MIGRATION_3_4,
                TejasMigrations.MIGRATION_4_5,
                TejasMigrations.MIGRATION_5_6,
                TejasMigrations.MIGRATION_6_7,
                TejasMigrations.MIGRATION_7_8,
                TejasMigrations.MIGRATION_8_9,
                TejasMigrations.MIGRATION_9_10,
                TejasMigrations.MIGRATION_10_11,
                TejasMigrations.MIGRATION_11_12,
                TejasMigrations.MIGRATION_12_13,
                TejasMigrations.MIGRATION_13_14
            )
            .build()

        try {
            val profile = roomDb.profileDao().getProfile()
            assertNotNull(profile)
            assertEquals("Prem Pandey", profile?.fullName)
            assertEquals("Prem", profile?.nickname)
            assertEquals("Developer", profile?.occupation)
            assertNull(profile?.preferredLanguage)
            assertNull(profile?.communicationStyle)
            assertNull(profile?.assistantPersonality)
            assertNull(profile?.responseLength)
            assertNull(profile?.preferStepByStep)
            assertNull(profile?.technicalKnowledgeLevel)
            assertNull(profile?.voiceInteractionMode)
            assertNull(profile?.voiceAutoReadResponses)
            assertNull(profile?.voiceResponsePace)
            assertNull(profile?.proactivityLevel)

            roomDb.profileDao().upsert(
                profile!!.copy(
                    preferredLanguage = "en",
                    communicationStyle = CommunicationStyle.FRIENDLY,
                    updatedAtMillis = 1700000200000L
                )
            )
            val updated = roomDb.profileDao().getProfile()
            assertEquals("en", updated?.preferredLanguage)
            assertEquals(CommunicationStyle.FRIENDLY, updated?.communicationStyle)
            assertEquals("Prem Pandey", updated?.fullName)
        } finally {
            roomDb.close()
            targetContext.deleteDatabase(testDbNameV8To9)
        }
    }

    @Test
    fun migrate9To10_preservesP1P2DataAndAddsP3Tables() = runBlocking {
        val targetContext = assertIsolatedTargetPackage()
        targetContext.deleteDatabase(testDbNameV9To10)

        // 1. Create v9 database with existing P1 & P2 profile data
        helper.createDatabase(testDbNameV9To10, 9).apply {
            execSQL(
                """
                INSERT OR REPLACE INTO user_profile (
                    id, full_name, nickname, occupation, preferred_language, communication_style, created_at_millis, updated_at_millis
                ) VALUES (1, 'Prem Pandey', 'Prem', 'Developer', 'en', 'FRIENDLY', 1700000000000, 1700000100000)
                """.trimIndent()
            )
            close()
        }

        // 2. Run MIGRATION_9_10 and validate exported v10 schema
        val migratedSqlDb = helper.runMigrationsAndValidate(
            testDbNameV9To10,
            10,
            true,
            TejasMigrations.MIGRATION_9_10
        )
        migratedSqlDb.query("PRAGMA integrity_check").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("ok", cursor.getString(0))
        }
        migratedSqlDb.query("PRAGMA foreign_key_check").use { cursor ->
            assertFalse("Unexpected foreign key violation after v9->v10 migration", cursor.moveToFirst())
        }
        migratedSqlDb.close()

        // 3. Open as Room v10 database and verify preserved P1/P2 + new P3 tables & constraints
        val roomDb = Room.databaseBuilder(
            targetContext,
            TejasDatabase::class.java,
            testDbNameV9To10
        )
            .addMigrations(
                TejasMigrations.MIGRATION_1_2,
                TejasMigrations.MIGRATION_2_3,
                TejasMigrations.MIGRATION_3_4,
                TejasMigrations.MIGRATION_4_5,
                TejasMigrations.MIGRATION_5_6,
                TejasMigrations.MIGRATION_6_7,
                TejasMigrations.MIGRATION_7_8,
                TejasMigrations.MIGRATION_8_9,
                TejasMigrations.MIGRATION_9_10,
                TejasMigrations.MIGRATION_10_11,
                TejasMigrations.MIGRATION_11_12,
                TejasMigrations.MIGRATION_12_13,
                TejasMigrations.MIGRATION_13_14
            )
            .build()

        try {
            val profile = roomDb.profileDao().getProfile()
            assertNotNull(profile)
            assertEquals("Prem Pandey", profile?.fullName)
            assertEquals("Developer", profile?.occupation)
            assertEquals("en", profile?.preferredLanguage)
            assertEquals(CommunicationStyle.FRIENDLY, profile?.communicationStyle)
            assertNull(profile?.careerDirection)

            val entryId = roomDb.profileDao().insertEntry(
                ProfileEntryEntity(
                    profileId = 1L,
                    category = ProfileEntryCategory.INTEREST_HOBBY,
                    value = "Photography",
                    normalizedValue = "photography",
                    createdAtMillis = 1700000200000L,
                    updatedAtMillis = 1700000200000L
                )
            )
            assertTrue(entryId > 0L)

            // Duplicate normalized value in same category must fail unique index
            try {
                roomDb.profileDao().insertEntry(
                    ProfileEntryEntity(
                        profileId = 1L,
                        category = ProfileEntryCategory.INTEREST_HOBBY,
                        value = "photography",
                        normalizedValue = "photography",
                        createdAtMillis = 1700000200000L,
                        updatedAtMillis = 1700000200000L
                    )
                )
                fail("Expected SQLiteConstraintException for duplicate (profile_id, category, normalized_value)")
            } catch (_: SQLiteConstraintException) {
                // Expected unique constraint enforcement
            }

            roomDb.profileDao().insertLearningMethod(
                ProfileLearningMethodEntity(
                    profileId = 1L,
                    method = LearningMethod.PROJECT_BASED_LEARNING
                )
            )
            assertEquals(1, roomDb.profileDao().getEntries().size)
            assertEquals(1, roomDb.profileDao().getLearningMethods().size)

            roomDb.openHelper.readableDatabase.query("PRAGMA integrity_check").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("ok", cursor.getString(0))
            }
        } finally {
            roomDb.close()
            targetContext.deleteDatabase(testDbNameV9To10)
        }
    }

    @Test
    fun migrate10To11_preservesP1P2P3DataAndAddsMemoryTables() = runBlocking {
        val targetContext = assertIsolatedTargetPackage()
        targetContext.deleteDatabase(testDbNameV10To11)

        // 1. Create v10 database with existing P1, P2, and P3 data
        helper.createDatabase(testDbNameV10To11, 10).apply {
            execSQL(
                """
                INSERT OR REPLACE INTO user_profile (
                    id, full_name, nickname, occupation, preferred_language, communication_style, career_direction, created_at_millis, updated_at_millis
                ) VALUES (1, 'Prem Pandey', 'Prem', 'Developer', 'en', 'FRIENDLY', 'Offline AI', 1700000000000, 1700000100000)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO profile_entries (profile_id, category, value, normalized_value, created_at_millis, updated_at_millis)
                VALUES (1, 'INTEREST_HOBBY', 'Photography', 'photography', 1700000000000, 1700000000000)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO profile_learning_methods (profile_id, method)
                VALUES (1, 'PROJECT_BASED_LEARNING')
                """.trimIndent()
            )
            close()
        }

        // 2. Run MIGRATION_10_11 and validate exported v11 schema
        val migratedSqlDb = helper.runMigrationsAndValidate(
            testDbNameV10To11,
            11,
            true,
            TejasMigrations.MIGRATION_10_11
        )
        migratedSqlDb.query("PRAGMA integrity_check").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("ok", cursor.getString(0))
        }
        migratedSqlDb.query("PRAGMA foreign_key_check").use { cursor ->
            assertFalse("Unexpected foreign key violation after v10->v11 migration", cursor.moveToFirst())
        }
        migratedSqlDb.close()

        // 3. Open as Room v11 database and verify preserved P1/P2/P3 + new P4 memory table & constraints
        val roomDb = Room.databaseBuilder(
            targetContext,
            TejasDatabase::class.java,
            testDbNameV10To11
        )
            .addMigrations(
                TejasMigrations.MIGRATION_1_2,
                TejasMigrations.MIGRATION_2_3,
                TejasMigrations.MIGRATION_3_4,
                TejasMigrations.MIGRATION_4_5,
                TejasMigrations.MIGRATION_5_6,
                TejasMigrations.MIGRATION_6_7,
                TejasMigrations.MIGRATION_7_8,
                TejasMigrations.MIGRATION_8_9,
                TejasMigrations.MIGRATION_9_10,
                TejasMigrations.MIGRATION_10_11,
                TejasMigrations.MIGRATION_11_12,
                TejasMigrations.MIGRATION_12_13,
                TejasMigrations.MIGRATION_13_14
            )
            .build()

        try {
            val profile = roomDb.profileDao().getProfile()
            assertNotNull(profile)
            assertEquals("Prem Pandey", profile?.fullName)
            assertEquals("en", profile?.preferredLanguage)
            assertEquals("Offline AI", profile?.careerDirection)
            assertTrue(profile?.memoryEnabled == true)
            assertEquals(1, roomDb.profileDao().getEntries().size)
            assertEquals(1, roomDb.profileDao().getLearningMethods().size)

            val memId = roomDb.profileDao().insertMemoryItem(
                ProfileMemoryEntity(
                    profileId = 1L,
                    category = MemoryCategory.PREFERENCES,
                    title = "Workspace",
                    normalizedTitle = "workspace",
                    content = "Prefers local-first tools",
                    createdAtMillis = 1700000200000L,
                    updatedAtMillis = 1700000200000L
                )
            )
            assertTrue(memId > 0L)

            // In v14, uniqueness of active approved memories is enforced at the DAO/repository
            // boundary so rejected/superseded rows never block valid replacements.
            val replacementId = roomDb.profileDao().replaceAndApproveMemory(
                oldMemoryId = memId,
                replacement = ProfileMemoryEntity(
                    profileId = 1L,
                    category = MemoryCategory.PREFERENCES,
                    title = "workspace",
                    normalizedTitle = "workspace",
                    content = "Updated preference",
                    createdAtMillis = 1700000200001L,
                    updatedAtMillis = 1700000200001L
                ),
                updatedAtMillis = 1700000200001L
            )
            assertEquals(
                replacementId,
                roomDb.profileDao().findMemoryByNormalizedTitle(
                    profileId = 1L,
                    category = MemoryCategory.PREFERENCES,
                    normalizedTitle = "workspace"
                )?.id
            )
            assertEquals(2, roomDb.profileDao().getMemoryItems().size)
            assertEquals(1, roomDb.profileDao().getApprovedActiveMemories(1700000200002L).size)
            roomDb.profileDao().clearAllMemoryItems()
            assertTrue(roomDb.profileDao().getMemoryItems().isEmpty())

            // P1/P2/P3 must still be intact after clearAllMemoryItems
            assertEquals(1, roomDb.profileDao().getEntries().size)
            assertEquals("Prem Pandey", roomDb.profileDao().getProfile()?.fullName)

            roomDb.openHelper.readableDatabase.query("PRAGMA integrity_check").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("ok", cursor.getString(0))
            }
        } finally {
            roomDb.close()
            targetContext.deleteDatabase(testDbNameV10To11)
        }
    }

    @Test
    fun migrate11To12_preservesExistingDataAndCreatesAiModelsTable() = runBlocking {
        val targetContext = assertIsolatedTargetPackage()
        targetContext.deleteDatabase(testDbNameV11To12)

        helper.createDatabase(testDbNameV11To12, 11).apply {
            execSQL(
                """
                INSERT INTO notes (id, title, content, category, tags, is_pinned, is_archived, is_trashed, created_at_millis, updated_at_millis)
                VALUES (1, 'Preserve Note v11', 'Important personal note', 'PERSONAL', '', 0, 0, 0, 1700000000000, 1700000000000)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT OR REPLACE INTO user_profile (id, full_name, preferred_language, memory_enabled, created_at_millis, updated_at_millis)
                VALUES (1, 'Prem Pandey', 'en', 1, 1700000000000, 1700000000000)
                """.trimIndent()
            )
            close()
        }

        val migratedSqlDb = helper.runMigrationsAndValidate(
            testDbNameV11To12,
            12,
            true,
            TejasMigrations.MIGRATION_11_12
        )
        migratedSqlDb.query("PRAGMA integrity_check").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("ok", cursor.getString(0))
        }
        migratedSqlDb.query("PRAGMA foreign_key_check").use { cursor ->
            assertFalse("Unexpected foreign key violation after v11->v12 migration", cursor.moveToFirst())
        }
        migratedSqlDb.close()

        val roomDb = Room.databaseBuilder(
            targetContext,
            TejasDatabase::class.java,
            testDbNameV11To12
        )
            .addMigrations(
                TejasMigrations.MIGRATION_1_2,
                TejasMigrations.MIGRATION_2_3,
                TejasMigrations.MIGRATION_3_4,
                TejasMigrations.MIGRATION_4_5,
                TejasMigrations.MIGRATION_5_6,
                TejasMigrations.MIGRATION_6_7,
                TejasMigrations.MIGRATION_7_8,
                TejasMigrations.MIGRATION_8_9,
                TejasMigrations.MIGRATION_9_10,
                TejasMigrations.MIGRATION_10_11,
                TejasMigrations.MIGRATION_11_12,
                TejasMigrations.MIGRATION_12_13,
                TejasMigrations.MIGRATION_13_14
            )
            .build()

        try {
            val preservedNote = roomDb.noteDao().getById(1L)
            assertNotNull(preservedNote)
            assertEquals("Preserve Note v11", preservedNote?.title)
            assertEquals("Prem Pandey", roomDb.profileDao().getProfile()?.fullName)

            val sha = "6a1a2eb6d15622bf3c96857206351ba97e1af16c30d7a74ee38970e434e9407e"
            val entity = AiModelEntity(
                modelId = "qwen2_5_1_5b_instruct_q4_k_m",
                catalogId = "qwen2_5_1_5b_instruct_q4_k_m",
                displayName = "Qwen2.5 1.5B Instruct",
                family = "Qwen2.5",
                parameterSize = "1.54B",
                quantization = "Q4_K_M",
                modelFormat = "GGUF",
                architecture = "qwen2",
                managedRelativePath = "qwen2_5_6a1a2eb6d156.gguf",
                fileSizeBytes = 1_117_320_736L,
                sha256Hash = sha,
                checksumProvenance = "PUBLISHER_VERIFIED",
                publisher = "Qwen",
                licenseName = "Apache-2.0",
                licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
                sourceType = "CATALOG_DOWNLOAD",
                sourceDisplayName = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF",
                installedAtMillis = 1700001000000L,
                lastUsedAtMillis = null,
                lastVerifiedAtMillis = 1700001000000L,
                verificationStatus = "VERIFIED_PUBLISHER",
                compatibilityStatus = "VERIFIED_RECOMMENDED",
                ggufVersion = 3,
                recommendedContextLength = 2048,
                recommendedThreads = 4,
                estimatedPeakRamBytes = 2_233_000_000L
            )
            roomDb.aiModelDao().upsert(entity)
            assertEquals(1, roomDb.aiModelDao().getAll().size)

            try {
                roomDb.aiModelDao().insertStrict(entity.copy(modelId = "duplicate_attempt"))
                fail("Expected SQLiteConstraintException for duplicate sha256_hash")
            } catch (_: SQLiteConstraintException) {
                // Expected unique constraint enforcement on sha256_hash
            }

            assertEquals(1, roomDb.aiModelDao().deleteById("qwen2_5_1_5b_instruct_q4_k_m"))
            assertNotNull("Deleting a model must not affect notes", roomDb.noteDao().getById(1L))
        } finally {
            roomDb.close()
            targetContext.deleteDatabase(testDbNameV11To12)
        }
    }

    @Test
    fun migrate12To13_preservesExistingDataAndCreatesConversationTables() = runBlocking {
        val targetContext = assertIsolatedTargetPackage()
        targetContext.deleteDatabase(testDbNameV12To13)

        helper.createDatabase(testDbNameV12To13, 12).apply {
            execSQL(
                """
                INSERT INTO notes (id, title, content, category, tags, is_pinned, is_archived, is_trashed, created_at_millis, updated_at_millis)
                VALUES (1, 'Preserve Note v12', 'Important note before v13', 'PERSONAL', '', 0, 0, 0, 1700000000000, 1700000000000)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT OR REPLACE INTO user_profile (id, full_name, preferred_language, memory_enabled, created_at_millis, updated_at_millis)
                VALUES (1, 'Prem Pandey', 'en', 1, 1700000000000, 1700000000000)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO ai_models (
                    model_id, catalog_id, display_name, family, parameter_size, quantization,
                    model_format, architecture, managed_relative_path, file_size_bytes, sha256_hash,
                    checksum_provenance, publisher, license_name, license_url, source_type,
                    source_display_name, installed_at_millis, last_used_at_millis, last_verified_at_millis,
                    verification_status, compatibility_status, gguf_version, recommended_context_length,
                    recommended_threads, estimated_peak_ram_bytes
                ) VALUES (
                    'qwen2_5_1_5b', 'qwen2_5_1_5b', 'Qwen2.5 1.5B', 'Qwen2.5', '1.54B', 'Q4_K_M',
                    'GGUF', 'qwen2', 'qwen.gguf', 1117320736, 'abc123def456',
                    'PUBLISHER_VERIFIED', 'Qwen', 'Apache-2.0', NULL, 'CATALOG_DOWNLOAD',
                    NULL, 1700000000000, NULL, 1700000000000,
                    'VERIFIED_PUBLISHER', 'VERIFIED_RECOMMENDED', 3, 2048, 4, 2233000000
                )
                """.trimIndent()
            )
            close()
        }

        val migratedSqlDb = helper.runMigrationsAndValidate(
            testDbNameV12To13,
            13,
            true,
            TejasMigrations.MIGRATION_12_13
        )
        assertEquals(13, migratedSqlDb.version)

        migratedSqlDb.query("PRAGMA integrity_check").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("ok", cursor.getString(0))
        }
        migratedSqlDb.query("PRAGMA foreign_key_check").use { cursor ->
            assertFalse("Unexpected foreign key violation after v12->v13 migration", cursor.moveToFirst())
        }

        val expectedObjects = setOf(
            "conversations",
            "chat_messages",
            "notes_fts",
            "document_ocr_pages_fts",
            "index_conversations_is_pinned_updated_at_millis",
            "index_conversations_updated_at_millis",
            "index_chat_messages_conversation_id_created_at_millis_id",
            "index_chat_messages_status",
            "room_fts_content_sync_notes_fts_AFTER_INSERT",
            "room_fts_content_sync_document_ocr_pages_fts_AFTER_INSERT"
        )
        val existingObjects = mutableSetOf<String>()
        migratedSqlDb.query("SELECT name FROM sqlite_master").use { cursor ->
            while (cursor.moveToNext()) {
                existingObjects.add(cursor.getString(0))
            }
        }
        expectedObjects.forEach { name ->
            assertTrue("Expected SQLite object '$name' to exist after v12->v13", existingObjects.contains(name))
        }
        migratedSqlDb.close()

        val roomDb = Room.databaseBuilder(
            targetContext,
            TejasDatabase::class.java,
            testDbNameV12To13
        )
            .addMigrations(
                TejasMigrations.MIGRATION_1_2,
                TejasMigrations.MIGRATION_2_3,
                TejasMigrations.MIGRATION_3_4,
                TejasMigrations.MIGRATION_4_5,
                TejasMigrations.MIGRATION_5_6,
                TejasMigrations.MIGRATION_6_7,
                TejasMigrations.MIGRATION_7_8,
                TejasMigrations.MIGRATION_8_9,
                TejasMigrations.MIGRATION_9_10,
                TejasMigrations.MIGRATION_10_11,
                TejasMigrations.MIGRATION_11_12,
                TejasMigrations.MIGRATION_12_13,
                TejasMigrations.MIGRATION_13_14
            )
            .build()

        try {
            // 1. Existing records preserved
            assertEquals("Preserve Note v12", roomDb.noteDao().getById(1L)?.title)
            assertEquals("Prem Pandey", roomDb.profileDao().getProfile()?.fullName)
            assertEquals(1, roomDb.aiModelDao().getAll().size)

            val convDao = roomDb.conversationDao()
            val msgDao = roomDb.chatMessageDao()

            // 2. Insert conversations (one populated, one empty, one pinned)
            val convA = convDao.insert(
                ConversationEntity(
                    title = "Chat A",
                    modelId = "qwen2_5_1_5b",
                    modelDisplayName = "Qwen2.5 1.5B",
                    isPinned = false,
                    createdAtMillis = 1000L,
                    updatedAtMillis = 2000L
                )
            )
            val convEmptyPinned = convDao.insert(
                ConversationEntity(
                    title = "Empty Pinned",
                    modelId = null,
                    modelDisplayName = null,
                    isPinned = true,
                    createdAtMillis = 1500L,
                    updatedAtMillis = 1500L
                )
            )

            // 3. Insert messages in convA
            val msgUser = msgDao.insert(
                ChatMessageEntity(
                    conversationId = convA,
                    role = ChatMessageRole.USER,
                    content = "Hello TEJAS",
                    status = ChatMessageStatus.COMPLETED,
                    createdAtMillis = 1100L
                )
            )
            val msgStream = msgDao.insert(
                ChatMessageEntity(
                    conversationId = convA,
                    role = ChatMessageRole.ASSISTANT,
                    content = "Partial...",
                    status = ChatMessageStatus.STREAMING,
                    modelId = "qwen2_5_1_5b",
                    createdAtMillis = 1200L
                )
            )

            // 4. Verify ordering & empty conversation in summaries
            val summaries = convDao.observeSummaries().first()
            assertEquals(2, summaries.size)
            assertEquals(convEmptyPinned, summaries[0].id)
            assertEquals(0, summaries[0].messageCount)
            assertNull(summaries[0].lastMessagePreview)
            assertEquals(convA, summaries[1].id)
            assertEquals(2, summaries[1].messageCount)
            assertEquals("Partial...", summaries[1].lastMessagePreview)
            assertEquals(ChatMessageRole.ASSISTANT, summaries[1].lastMessageRole)

            // 5. Streaming update & stale recovery
            assertEquals(1, msgDao.updateStreamingContent(msgStream, "Partial updated"))
            assertEquals(0, msgDao.updateStreamingContent(msgUser, "Should not overwrite completed"))
            assertEquals(1, msgDao.markStaleStreamingInterrupted("INTERRUPTED", "Recovered on startup"))
            val afterRecover = msgDao.getMessages(convA)
            assertEquals(ChatMessageStatus.COMPLETED, afterRecover[0].status)
            assertEquals(ChatMessageStatus.INTERRUPTED, afterRecover[1].status)
            assertEquals("Partial updated", afterRecover[1].content)

            // 6. Deleting an installed AI model must NOT delete conversations or messages
            assertEquals(1, roomDb.aiModelDao().deleteById("qwen2_5_1_5b"))
            assertNotNull(convDao.getById(convA))
            assertEquals(2, msgDao.getMessages(convA).size)

            // 7. Cascade delete removes only the deleted conversation's messages
            val convB = convDao.insert(
                ConversationEntity(
                    title = "Chat B",
                    createdAtMillis = 3000L,
                    updatedAtMillis = 3000L
                )
            )
            msgDao.insert(
                ChatMessageEntity(
                    conversationId = convB,
                    role = ChatMessageRole.USER,
                    content = "Keep me",
                    status = ChatMessageStatus.COMPLETED,
                    createdAtMillis = 3100L
                )
            )

            assertEquals(1, convDao.deleteById(convA))
            assertNull(convDao.getById(convA))
            assertTrue(msgDao.getMessages(convA).isEmpty())
            assertEquals(1, msgDao.getMessages(convB).size)
            assertEquals("Keep me", msgDao.getMessages(convB).first().content)
        } finally {
            roomDb.close()
            targetContext.deleteDatabase(testDbNameV12To13)
        }
    }

    @Test
    fun migrate13To14_preservesMemoryDataAndAddsLifecycleMetadata() = runBlocking {
        val targetContext = assertIsolatedTargetPackage()
        targetContext.deleteDatabase(testDbNameV13To14)

        // 1. Seed a real v13 database with profile, existing P4 memory, note, conversation, and chat message
        helper.createDatabase(testDbNameV13To14, 13).apply {
            execSQL(
                """
                INSERT INTO user_profile (id, full_name, preferred_language, communication_style, memory_enabled, created_at_millis, updated_at_millis)
                VALUES (1, 'Prem Pandey', 'en', 'FRIENDLY', 1, 1700000000000, 1700000000000)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO profile_memories (id, profile_id, category, title, normalized_title, content, created_at_millis, updated_at_millis)
                VALUES (7, 1, 'PREFERENCES', 'Code Style', 'code style', 'Prefers concise Kotlin examples', 1700000001000, 1700000002000)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO notes (id, title, content, category, tags, is_pinned, is_archived, is_trashed, trashed_at_millis, created_at_millis, updated_at_millis)
                VALUES (1, 'Preserve Note v13', 'FTS searchable body', 'PERSONAL', 'v13', 0, 0, 0, NULL, 1700000000000, 1700000000000)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO conversations (id, title, model_id, model_display_name, is_pinned, created_at_millis, updated_at_millis)
                VALUES (100, 'Source Chat', 'qwen2_5_1_5b', 'Qwen2.5 1.5B', 0, 1700000000000, 1700000000000)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO chat_messages (id, conversation_id, role, content, status, model_id, created_at_millis)
                VALUES (200, 100, 'USER', 'Remember I prefer concise Kotlin', 'COMPLETED', 'qwen2_5_1_5b', 1700000001000)
                """.trimIndent()
            )
            close()
        }

        // 2. Migrate v13 -> v14 and validate exported schema, integrity, and foreign keys
        val migratedSqlDb = helper.runMigrationsAndValidate(
            testDbNameV13To14,
            14,
            true,
            TejasMigrations.MIGRATION_13_14
        )
        migratedSqlDb.query("PRAGMA integrity_check").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("ok", cursor.getString(0))
        }
        migratedSqlDb.query("PRAGMA foreign_key_check").use { cursor ->
            assertFalse("Unexpected FK violation after v13->v14", cursor.moveToFirst())
        }
        migratedSqlDb.close()

        val roomDb = Room.databaseBuilder(
            targetContext,
            TejasDatabase::class.java,
            testDbNameV13To14
        )
            .addMigrations(
                TejasMigrations.MIGRATION_1_2,
                TejasMigrations.MIGRATION_2_3,
                TejasMigrations.MIGRATION_3_4,
                TejasMigrations.MIGRATION_4_5,
                TejasMigrations.MIGRATION_5_6,
                TejasMigrations.MIGRATION_6_7,
                TejasMigrations.MIGRATION_7_8,
                TejasMigrations.MIGRATION_8_9,
                TejasMigrations.MIGRATION_9_10,
                TejasMigrations.MIGRATION_10_11,
                TejasMigrations.MIGRATION_11_12,
                TejasMigrations.MIGRATION_12_13,
                TejasMigrations.MIGRATION_13_14
            )
            .build()

        try {
            val profileDao = roomDb.profileDao()
            val convDao = roomDb.conversationDao()

            // Existing profile & personalization preserved; auto-extract defaults to false
            val profile = profileDao.getProfile()
            assertNotNull(profile)
            assertEquals("Prem Pandey", profile!!.fullName)
            assertEquals("en", profile.preferredLanguage)
            assertEquals(CommunicationStyle.FRIENDLY, profile.communicationStyle)
            assertTrue(profile.memoryEnabled)
            assertFalse(profile.memoryAutoExtractEnabled)

            // New profile entity default is also false
            assertFalse(UserProfileEntity().memoryAutoExtractEnabled)

            // Existing P4 memory preserved with APPROVED + MANUAL + confidence 1.0 + nullable optional fields
            val migratedMem = profileDao.getMemoryItemById(7L)
            assertNotNull(migratedMem)
            assertEquals("Code Style", migratedMem!!.title)
            assertEquals("Prefers concise Kotlin examples", migratedMem.content)
            assertEquals(MemoryApprovalStatus.APPROVED, migratedMem.approvalStatus)
            assertEquals(MemorySourceType.MANUAL, migratedMem.sourceType)
            assertEquals(1.0f, migratedMem.confidence, 0.0001f)
            assertNull(migratedMem.sourceConversationId)
            assertNull(migratedMem.sourceMessageId)
            assertNull(migratedMem.tags)
            assertNull(migratedMem.expiresAtMillis)
            assertNull(migratedMem.supersededById)
            assertNull(migratedMem.lastUsedAtMillis)

            // Existing Note / FTS preserved
            assertEquals("Preserve Note v13", roomDb.noteDao().getById(1L)?.title)
            assertEquals(1, roomDb.noteDao().searchActiveNotesFts("FTS*").first().size)

            val now = 2_000_000_000_000L

            // Insert pending, expired, rejected, and source-linked approved memories
            val pendingId = profileDao.insertMemoryItem(
                ProfileMemoryEntity(
                    category = MemoryCategory.PERSONAL_CONTEXT,
                    title = "Pending Project",
                    normalizedTitle = "pending project",
                    content = "Working on TEJAS",
                    approvalStatus = MemoryApprovalStatus.PENDING_REVIEW,
                    sourceType = MemorySourceType.CONVERSATION_SUGGESTION,
                    sourceConversationId = 100L,
                    sourceMessageId = 200L,
                    confidence = 0.72f,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
            val expiredId = profileDao.insertMemoryItem(
                ProfileMemoryEntity(
                    category = MemoryCategory.PERSONAL_CONTEXT,
                    title = "Expired Context",
                    normalizedTitle = "expired context",
                    content = "Old temporary fact",
                    approvalStatus = MemoryApprovalStatus.APPROVED,
                    expiresAtMillis = now - 1000L,
                    createdAtMillis = now - 2000L,
                    updatedAtMillis = now - 2000L
                )
            )
            val rejectedId = profileDao.insertMemoryItem(
                ProfileMemoryEntity(
                    category = MemoryCategory.PREFERENCES,
                    title = "Old Pref",
                    normalizedTitle = "old pref",
                    content = "Rejected preference",
                    approvalStatus = MemoryApprovalStatus.REJECTED,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
            val linkedApprovedId = profileDao.insertMemoryItem(
                ProfileMemoryEntity(
                    category = MemoryCategory.PREFERENCES,
                    title = "Chat Pref",
                    normalizedTitle = "chat pref",
                    content = "Saved from chat",
                    approvalStatus = MemoryApprovalStatus.APPROVED,
                    sourceType = MemorySourceType.EXPLICIT_CHAT_COMMAND,
                    sourceConversationId = 100L,
                    sourceMessageId = 200L,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )

            // Rejected row must NOT block inserting a valid replacement with the same normalized_title
            val replacementForRejectedId = profileDao.insertMemoryItem(
                ProfileMemoryEntity(
                    category = MemoryCategory.PREFERENCES,
                    title = "Old Pref",
                    normalizedTitle = "old pref",
                    content = "New valid preference",
                    approvalStatus = MemoryApprovalStatus.APPROVED,
                    createdAtMillis = now + 10L,
                    updatedAtMillis = now + 10L
                )
            )
            assertTrue(replacementForRejectedId > rejectedId)

            // Active approved query excludes pending, rejected, and expired
            val active = profileDao.getApprovedActiveMemories(nowMillis = now)
            assertTrue(active.any { it.id == 7L })
            assertTrue(active.any { it.id == linkedApprovedId })
            assertTrue(active.any { it.id == replacementForRejectedId })
            assertFalse(active.any { it.id == pendingId })
            assertFalse(active.any { it.id == expiredId })
            assertFalse(active.any { it.id == rejectedId })

            // Pending query returns only active pending suggestions
            val pending = profileDao.getPendingMemories(nowMillis = now)
            assertEquals(listOf(pendingId), pending.map { it.id })

            // Transactional supersession preserves old row and excludes it from active queries
            val supersededNewId = profileDao.replaceAndApproveMemory(
                oldMemoryId = 7L,
                replacement = ProfileMemoryEntity(
                    category = MemoryCategory.PREFERENCES,
                    title = "Code Style",
                    normalizedTitle = "code style",
                    content = "Prefers detailed Kotlin examples",
                    createdAtMillis = now + 20L,
                    updatedAtMillis = now + 20L
                ),
                updatedAtMillis = now + 20L
            )
            assertEquals(supersededNewId, profileDao.getMemoryItemById(7L)?.supersededById)
            val afterSupersede = profileDao.getApprovedActiveMemories(nowMillis = now)
            assertFalse(afterSupersede.any { it.id == 7L })
            assertTrue(afterSupersede.any { it.id == supersededNewId })
            assertEquals(
                supersededNewId,
                profileDao.findMemoryByNormalizedTitle(
                    category = MemoryCategory.PREFERENCES,
                    normalizedTitle = "code style"
                )?.id
            )

            // last_used_at_millis & approval status updates
            assertEquals(1, profileDao.updateMemoryLastUsedAt(supersededNewId, now + 50L))
            assertEquals(now + 50L, profileDao.getMemoryItemById(supersededNewId)?.lastUsedAtMillis)

            // Conversation deletion: deletes pending suggestions, clears source refs on approved, keeps approved
            profileDao.handleConversationDeleted(100L)
            assertEquals(1, convDao.deleteById(100L))
            assertNull(profileDao.getMemoryItemById(pendingId))
            val survivingApproved = profileDao.getMemoryItemById(linkedApprovedId)
            assertNotNull(survivingApproved)
            assertEquals(MemoryApprovalStatus.APPROVED, survivingApproved!!.approvalStatus)
            assertNull(survivingApproved.sourceConversationId)
            assertNull(survivingApproved.sourceMessageId)
        } finally {
            roomDb.close()
            targetContext.deleteDatabase(testDbNameV13To14)
        }
    }
}
