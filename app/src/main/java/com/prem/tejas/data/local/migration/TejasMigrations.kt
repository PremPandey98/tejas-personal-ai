package com.prem.tejas.data.local.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object TejasMigrations {

    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `calendar_events` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `description` TEXT NOT NULL,
                    `start_time_millis` INTEGER NOT NULL,
                    `end_time_millis` INTEGER NOT NULL,
                    `is_all_day` INTEGER NOT NULL,
                    `category` TEXT NOT NULL,
                    `location` TEXT NOT NULL,
                    `reminder_enabled` INTEGER NOT NULL,
                    `reminder_minutes_before` INTEGER NOT NULL,
                    `created_at_millis` INTEGER NOT NULL,
                    `updated_at_millis` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE INDEX IF NOT EXISTS `index_calendar_events_start_time_millis_end_time_millis`
                ON `calendar_events` (`start_time_millis`, `end_time_millis`)
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE INDEX IF NOT EXISTS `index_calendar_events_reminder_enabled_start_time_millis`
                ON `calendar_events` (`reminder_enabled`, `start_time_millis`)
                """.trimIndent()
            )
        }
    }

    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `habits` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `description` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `schedule_type` TEXT NOT NULL,
                    `weekday_mask` INTEGER NOT NULL,
                    `daily_target` INTEGER NOT NULL,
                    `is_archived` INTEGER NOT NULL,
                    `created_at_millis` INTEGER NOT NULL,
                    `updated_at_millis` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_habits_is_archived` ON `habits` (`is_archived`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_habits_category` ON `habits` (`category`)"
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `habit_completions` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `habit_id` INTEGER NOT NULL,
                    `epoch_day` INTEGER NOT NULL,
                    `completed_count` INTEGER NOT NULL,
                    `target_count_snapshot` INTEGER NOT NULL,
                    `completed_at_millis` INTEGER NOT NULL,
                    FOREIGN KEY(`habit_id`) REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_habit_completions_habit_id_epoch_day` ON `habit_completions` (`habit_id`, `epoch_day`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_habit_completions_epoch_day` ON `habit_completions` (`epoch_day`)"
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `habit_schedule_history` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `habit_id` INTEGER NOT NULL,
                    `schedule_type` TEXT NOT NULL,
                    `weekday_mask` INTEGER NOT NULL,
                    `daily_target` INTEGER NOT NULL,
                    `effective_from_epoch_day` INTEGER NOT NULL,
                    `recorded_at_millis` INTEGER NOT NULL,
                    FOREIGN KEY(`habit_id`) REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_habit_schedule_history_habit_id_effective_from_epoch_day` ON `habit_schedule_history` (`habit_id`, `effective_from_epoch_day`)"
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `goals` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `description` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `progress_mode` TEXT NOT NULL,
                    `manual_progress` INTEGER NOT NULL,
                    `start_epoch_day` INTEGER NOT NULL,
                    `target_epoch_day` INTEGER,
                    `created_at_millis` INTEGER NOT NULL,
                    `updated_at_millis` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_goals_status` ON `goals` (`status`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_goals_target_epoch_day` ON `goals` (`target_epoch_day`)"
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `goal_milestones` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `goal_id` INTEGER NOT NULL,
                    `title` TEXT NOT NULL,
                    `is_completed` INTEGER NOT NULL,
                    `sort_order` INTEGER NOT NULL,
                    `completed_at_millis` INTEGER,
                    FOREIGN KEY(`goal_id`) REFERENCES `goals`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_goal_milestones_goal_id_sort_order` ON `goal_milestones` (`goal_id`, `sort_order`)"
            )
        }
    }

    val MIGRATION_3_4: Migration = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `notes` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `content` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `tags` TEXT NOT NULL,
                    `is_pinned` INTEGER NOT NULL,
                    `is_archived` INTEGER NOT NULL,
                    `is_trashed` INTEGER NOT NULL,
                    `trashed_at_millis` INTEGER,
                    `created_at_millis` INTEGER NOT NULL,
                    `updated_at_millis` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_notes_is_trashed_is_archived_is_pinned_updated_at_millis` ON `notes` (`is_trashed`, `is_archived`, `is_pinned`, `updated_at_millis`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_notes_category` ON `notes` (`category`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_notes_created_at_millis` ON `notes` (`created_at_millis`)"
            )

            db.execSQL(
                "CREATE VIRTUAL TABLE IF NOT EXISTS `notes_fts` USING FTS4(`title` TEXT NOT NULL, `content` TEXT NOT NULL, content=`notes`)"
            )
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS `room_fts_content_sync_notes_fts_BEFORE_UPDATE` BEFORE UPDATE ON `notes` BEGIN DELETE FROM `notes_fts` WHERE `docid`=old.`rowid`; END"
            )
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS `room_fts_content_sync_notes_fts_BEFORE_DELETE` BEFORE DELETE ON `notes` BEGIN DELETE FROM `notes_fts` WHERE `docid`=old.`rowid`; END"
            )
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS `room_fts_content_sync_notes_fts_AFTER_UPDATE` AFTER UPDATE ON `notes` BEGIN INSERT INTO `notes_fts`(`docid`, `title`, `content`) VALUES (new.`rowid`, new.`title`, new.`content`); END"
            )
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS `room_fts_content_sync_notes_fts_AFTER_INSERT` AFTER INSERT ON `notes` BEGIN INSERT INTO `notes_fts`(`docid`, `title`, `content`) VALUES (new.`rowid`, new.`title`, new.`content`); END"
            )
        }
    }
}

