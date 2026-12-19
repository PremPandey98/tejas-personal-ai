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

    val MIGRATION_4_5: Migration = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `documents` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `original_file_name` TEXT NOT NULL,
                    `mime_type` TEXT NOT NULL,
                    `file_extension` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `file_size_bytes` INTEGER NOT NULL,
                    `sha256_hash` TEXT NOT NULL,
                    `local_file_path` TEXT NOT NULL,
                    `source_display_name` TEXT,
                    `imported_at_millis` INTEGER NOT NULL,
                    `updated_at_millis` INTEGER NOT NULL,
                    `is_file_missing` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_documents_sha256_hash` ON `documents` (`sha256_hash`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_documents_category` ON `documents` (`category`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_documents_imported_at_millis` ON `documents` (`imported_at_millis`)"
            )
        }
    }

    val MIGRATION_5_6: Migration = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `document_ocr_status` (
                    `document_id` INTEGER NOT NULL,
                    `status` TEXT NOT NULL,
                    `current_page` INTEGER NOT NULL,
                    `total_pages` INTEGER NOT NULL,
                    `processed_pages` INTEGER NOT NULL,
                    `error_message` TEXT,
                    `updated_at_millis` INTEGER NOT NULL,
                    `engine_version` TEXT NOT NULL,
                    PRIMARY KEY(`document_id`),
                    FOREIGN KEY(`document_id`) REFERENCES `documents`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_document_ocr_status_status` ON `document_ocr_status` (`status`)"
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `document_ocr_pages` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `document_id` INTEGER NOT NULL,
                    `page_number` INTEGER NOT NULL,
                    `recognized_text` TEXT NOT NULL,
                    `processed_at_millis` INTEGER NOT NULL,
                    `engine_version` TEXT NOT NULL,
                    FOREIGN KEY(`document_id`) REFERENCES `documents`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_document_ocr_pages_document_id_page_number` ON `document_ocr_pages` (`document_id`, `page_number`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_document_ocr_pages_document_id` ON `document_ocr_pages` (`document_id`)"
            )
        }
    }

    val MIGRATION_6_7: Migration = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE VIRTUAL TABLE IF NOT EXISTS `document_ocr_pages_fts` USING FTS4(`recognized_text` TEXT NOT NULL, content=`document_ocr_pages`)"
            )
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS `room_fts_content_sync_document_ocr_pages_fts_BEFORE_UPDATE` BEFORE UPDATE ON `document_ocr_pages` BEGIN DELETE FROM `document_ocr_pages_fts` WHERE `docid`=old.`rowid`; END"
            )
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS `room_fts_content_sync_document_ocr_pages_fts_BEFORE_DELETE` BEFORE DELETE ON `document_ocr_pages` BEGIN DELETE FROM `document_ocr_pages_fts` WHERE `docid`=old.`rowid`; END"
            )
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS `room_fts_content_sync_document_ocr_pages_fts_AFTER_UPDATE` AFTER UPDATE ON `document_ocr_pages` BEGIN INSERT INTO `document_ocr_pages_fts`(`docid`, `recognized_text`) VALUES (new.`rowid`, new.`recognized_text`); END"
            )
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS `room_fts_content_sync_document_ocr_pages_fts_AFTER_INSERT` AFTER INSERT ON `document_ocr_pages` BEGIN INSERT INTO `document_ocr_pages_fts`(`docid`, `recognized_text`) VALUES (new.`rowid`, new.`recognized_text`); END"
            )
            // Index all OCR page text already stored in Room v6.
            db.execSQL(
                "INSERT INTO `document_ocr_pages_fts`(`docid`, `recognized_text`) SELECT `id`, `recognized_text` FROM `document_ocr_pages`"
            )
        }
    }

    val MIGRATION_7_8: Migration = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `user_profile` (
                    `id` INTEGER NOT NULL,
                    `full_name` TEXT,
                    `nickname` TEXT,
                    `photo_path` TEXT,
                    `date_of_birth` TEXT,
                    `gender` TEXT,
                    `location` TEXT,
                    `occupation` TEXT,
                    `about_me` TEXT,
                    `email` TEXT,
                    `phone_number` TEXT,
                    `created_at_millis` INTEGER NOT NULL,
                    `updated_at_millis` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT OR IGNORE INTO `user_profile` (
                    `id`,
                    `created_at_millis`,
                    `updated_at_millis`
                ) VALUES (1, 0, 0)
                """.trimIndent()
            )
        }
    }

    val MIGRATION_8_9: Migration = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `preferred_language` TEXT")
            db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `communication_style` TEXT")
            db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `assistant_personality` TEXT")
            db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `response_length` TEXT")
            db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `prefer_step_by_step` INTEGER")
            db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `technical_knowledge_level` TEXT")
            db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `voice_interaction_mode` TEXT")
            db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `voice_auto_read_responses` INTEGER")
            db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `voice_response_pace` TEXT")
            db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `proactivity_level` TEXT")
        }
    }

    val MIGRATION_9_10: Migration = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `career_direction` TEXT")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `profile_entries` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `profile_id` INTEGER NOT NULL,
                    `category` TEXT NOT NULL,
                    `value` TEXT NOT NULL,
                    `normalized_value` TEXT NOT NULL,
                    `created_at_millis` INTEGER NOT NULL,
                    `updated_at_millis` INTEGER NOT NULL,
                    FOREIGN KEY(`profile_id`) REFERENCES `user_profile`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_profile_entries_profile_id_category_normalized_value` ON `profile_entries` (`profile_id`, `category`, `normalized_value`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_profile_entries_profile_id_category` ON `profile_entries` (`profile_id`, `category`)"
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `profile_learning_methods` (
                    `profile_id` INTEGER NOT NULL,
                    `method` TEXT NOT NULL,
                    PRIMARY KEY(`profile_id`, `method`),
                    FOREIGN KEY(`profile_id`) REFERENCES `user_profile`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
        }
    }

    val MIGRATION_10_11: Migration = object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `memory_enabled` INTEGER NOT NULL DEFAULT 1")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `profile_memories` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `profile_id` INTEGER NOT NULL,
                    `category` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `normalized_title` TEXT NOT NULL,
                    `content` TEXT NOT NULL,
                    `created_at_millis` INTEGER NOT NULL,
                    `updated_at_millis` INTEGER NOT NULL,
                    FOREIGN KEY(`profile_id`) REFERENCES `user_profile`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_profile_memories_profile_id_category_normalized_title` ON `profile_memories` (`profile_id`, `category`, `normalized_title`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_profile_memories_profile_id_category` ON `profile_memories` (`profile_id`, `category`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_profile_memories_profile_id_updated_at_millis` ON `profile_memories` (`profile_id`, `updated_at_millis`)"
            )
        }
    }

    val MIGRATION_11_12: Migration = object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ai_models` (
                    `model_id` TEXT NOT NULL,
                    `catalog_id` TEXT,
                    `display_name` TEXT NOT NULL,
                    `family` TEXT NOT NULL,
                    `parameter_size` TEXT NOT NULL,
                    `quantization` TEXT NOT NULL,
                    `model_format` TEXT NOT NULL,
                    `architecture` TEXT NOT NULL,
                    `managed_relative_path` TEXT NOT NULL,
                    `file_size_bytes` INTEGER NOT NULL,
                    `sha256_hash` TEXT NOT NULL,
                    `checksum_provenance` TEXT NOT NULL,
                    `publisher` TEXT NOT NULL,
                    `license_name` TEXT NOT NULL,
                    `license_url` TEXT,
                    `source_type` TEXT NOT NULL,
                    `source_display_name` TEXT,
                    `installed_at_millis` INTEGER NOT NULL,
                    `last_used_at_millis` INTEGER,
                    `last_verified_at_millis` INTEGER NOT NULL,
                    `verification_status` TEXT NOT NULL,
                    `compatibility_status` TEXT NOT NULL,
                    `gguf_version` INTEGER NOT NULL,
                    `recommended_context_length` INTEGER NOT NULL,
                    `recommended_threads` INTEGER NOT NULL,
                    `estimated_peak_ram_bytes` INTEGER NOT NULL,
                    PRIMARY KEY(`model_id`)
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_ai_models_sha256_hash` ON `ai_models` (`sha256_hash`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_ai_models_installed_at_millis` ON `ai_models` (`installed_at_millis`)"
            )
        }
    }
}

