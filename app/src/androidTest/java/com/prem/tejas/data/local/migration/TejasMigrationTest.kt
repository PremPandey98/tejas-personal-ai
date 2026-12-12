package com.prem.tejas.data.local.migration

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.prem.tejas.data.local.TejasDatabase
import com.prem.tejas.data.local.entity.CalendarEventEntity
import com.prem.tejas.data.local.entity.DocumentEntity
import com.prem.tejas.data.local.entity.DocumentOcrPageEntity
import com.prem.tejas.data.local.entity.DocumentOcrStatusEntity
import com.prem.tejas.data.local.entity.GoalEntity
import com.prem.tejas.data.local.entity.GoalMilestoneEntity
import com.prem.tejas.data.local.entity.HabitCompletionEntity
import com.prem.tejas.data.local.entity.HabitEntity
import com.prem.tejas.data.local.entity.HabitScheduleHistoryEntity
import com.prem.tejas.data.local.entity.NoteEntity
import com.prem.tejas.domain.model.CalendarEventCategory
import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.domain.model.HabitScheduleType
import com.prem.tejas.domain.model.NoteCategory
import com.prem.tejas.domain.model.OcrStatus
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
            .addMigrations(TejasMigrations.MIGRATION_1_2, TejasMigrations.MIGRATION_2_3, TejasMigrations.MIGRATION_3_4, TejasMigrations.MIGRATION_4_5, TejasMigrations.MIGRATION_5_6, TejasMigrations.MIGRATION_6_7)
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
            .addMigrations(TejasMigrations.MIGRATION_1_2, TejasMigrations.MIGRATION_2_3, TejasMigrations.MIGRATION_3_4, TejasMigrations.MIGRATION_4_5, TejasMigrations.MIGRATION_5_6, TejasMigrations.MIGRATION_6_7)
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
                TejasMigrations.MIGRATION_6_7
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
                TejasMigrations.MIGRATION_6_7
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
                TejasMigrations.MIGRATION_6_7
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
                TejasMigrations.MIGRATION_6_7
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
}
