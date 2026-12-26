package com.prem.tejas.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.prem.tejas.data.local.converter.TejasTypeConverters
import com.prem.tejas.data.local.dao.AiModelDao
import com.prem.tejas.data.local.dao.CalendarEventDao
import com.prem.tejas.data.local.dao.ChatMessageDao
import com.prem.tejas.data.local.dao.ConversationDao
import com.prem.tejas.data.local.dao.DocumentDao
import com.prem.tejas.data.local.dao.GoalDao
import com.prem.tejas.data.local.dao.GoalMilestoneDao
import com.prem.tejas.data.local.dao.HabitCompletionDao
import com.prem.tejas.data.local.dao.HabitDao
import com.prem.tejas.data.local.dao.HabitScheduleHistoryDao
import com.prem.tejas.data.local.dao.KnowledgeSearchDao
import com.prem.tejas.data.local.dao.NoteDao
import com.prem.tejas.data.local.dao.OcrDao
import com.prem.tejas.data.local.dao.ProfileDao
import com.prem.tejas.data.local.dao.ReminderDao
import com.prem.tejas.data.local.dao.TaskDao
import com.prem.tejas.data.local.dao.TimelineDao
import com.prem.tejas.data.local.entity.AiModelEntity
import com.prem.tejas.data.local.entity.CalendarEventEntity
import com.prem.tejas.data.local.entity.ChatMessageEntity
import com.prem.tejas.data.local.entity.ConversationEntity
import com.prem.tejas.data.local.entity.DocumentEntity
import com.prem.tejas.data.local.entity.DocumentOcrPageEntity
import com.prem.tejas.data.local.entity.DocumentOcrPageFtsEntity
import com.prem.tejas.data.local.entity.DocumentOcrStatusEntity
import com.prem.tejas.data.local.entity.GoalEntity
import com.prem.tejas.data.local.entity.GoalMilestoneEntity
import com.prem.tejas.data.local.entity.HabitCompletionEntity
import com.prem.tejas.data.local.entity.HabitEntity
import com.prem.tejas.data.local.entity.HabitScheduleHistoryEntity
import com.prem.tejas.data.local.entity.NoteEntity
import com.prem.tejas.data.local.entity.NoteFtsEntity
import com.prem.tejas.data.local.entity.ProfileEntryEntity
import com.prem.tejas.data.local.entity.ProfileLearningMethodEntity
import com.prem.tejas.data.local.entity.ProfileMemoryEntity
import com.prem.tejas.data.local.entity.ReminderEntity
import com.prem.tejas.data.local.entity.TaskEntity
import com.prem.tejas.data.local.entity.TimelineEventEntity
import com.prem.tejas.data.local.entity.UserProfileEntity

@Database(
    entities = [
        TaskEntity::class,
        ReminderEntity::class,
        TimelineEventEntity::class,
        CalendarEventEntity::class,
        HabitEntity::class,
        HabitCompletionEntity::class,
        HabitScheduleHistoryEntity::class,
        GoalEntity::class,
        GoalMilestoneEntity::class,
        NoteEntity::class,
        NoteFtsEntity::class,
        DocumentEntity::class,
        DocumentOcrStatusEntity::class,
        DocumentOcrPageEntity::class,
        DocumentOcrPageFtsEntity::class,
        UserProfileEntity::class,
        ProfileEntryEntity::class,
        ProfileLearningMethodEntity::class,
        ProfileMemoryEntity::class,
        AiModelEntity::class,
        ConversationEntity::class,
        ChatMessageEntity::class
    ],
    version = 14,
    exportSchema = true
)
@TypeConverters(TejasTypeConverters::class)
abstract class TejasDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun reminderDao(): ReminderDao
    abstract fun timelineDao(): TimelineDao
    abstract fun calendarEventDao(): CalendarEventDao
    abstract fun habitDao(): HabitDao
    abstract fun habitCompletionDao(): HabitCompletionDao
    abstract fun habitScheduleHistoryDao(): HabitScheduleHistoryDao
    abstract fun goalDao(): GoalDao
    abstract fun goalMilestoneDao(): GoalMilestoneDao
    abstract fun noteDao(): NoteDao
    abstract fun documentDao(): DocumentDao
    abstract fun ocrDao(): OcrDao
    abstract fun knowledgeSearchDao(): KnowledgeSearchDao
    abstract fun profileDao(): ProfileDao
    abstract fun aiModelDao(): AiModelDao
    abstract fun conversationDao(): ConversationDao
    abstract fun chatMessageDao(): ChatMessageDao

    companion object {
        const val DATABASE_NAME = "tejas_database.db"
    }
}

