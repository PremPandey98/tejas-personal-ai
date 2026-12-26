package com.prem.tejas.di

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import com.prem.tejas.data.local.DatabaseTransactionRunner
import com.prem.tejas.data.local.TejasDatabase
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
import com.prem.tejas.data.local.migration.TejasMigrations
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideTejasDatabase(
        @ApplicationContext context: Context
    ): TejasDatabase = Room.databaseBuilder(
        context,
        TejasDatabase::class.java,
        TejasDatabase.DATABASE_NAME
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

    @Provides
    @Singleton
    fun provideTransactionRunner(database: TejasDatabase): DatabaseTransactionRunner =
        object : DatabaseTransactionRunner {
            override suspend fun <T> runInTransaction(block: suspend () -> T): T =
                database.withTransaction { block() }
        }

    @Provides
    fun provideTaskDao(database: TejasDatabase): TaskDao = database.taskDao()

    @Provides
    fun provideReminderDao(database: TejasDatabase): ReminderDao = database.reminderDao()

    @Provides
    fun provideTimelineDao(database: TejasDatabase): TimelineDao = database.timelineDao()

    @Provides
    fun provideCalendarEventDao(database: TejasDatabase): CalendarEventDao =
        database.calendarEventDao()

    @Provides
    fun provideHabitDao(database: TejasDatabase): HabitDao = database.habitDao()

    @Provides
    fun provideHabitCompletionDao(database: TejasDatabase): HabitCompletionDao =
        database.habitCompletionDao()

    @Provides
    fun provideHabitScheduleHistoryDao(database: TejasDatabase): HabitScheduleHistoryDao =
        database.habitScheduleHistoryDao()

    @Provides
    fun provideGoalDao(database: TejasDatabase): GoalDao = database.goalDao()

    @Provides
    fun provideGoalMilestoneDao(database: TejasDatabase): GoalMilestoneDao =
        database.goalMilestoneDao()

    @Provides
    fun provideNoteDao(database: TejasDatabase): NoteDao = database.noteDao()

    @Provides
    fun provideDocumentDao(database: TejasDatabase): DocumentDao = database.documentDao()

    @Provides
    fun provideOcrDao(database: TejasDatabase): OcrDao = database.ocrDao()

    @Provides
    fun provideKnowledgeSearchDao(database: TejasDatabase): KnowledgeSearchDao =
        database.knowledgeSearchDao()

    @Provides
    fun provideProfileDao(database: TejasDatabase): ProfileDao = database.profileDao()

    @Provides
    fun provideAiModelDao(database: TejasDatabase): AiModelDao = database.aiModelDao()

    @Provides
    fun provideConversationDao(database: TejasDatabase): ConversationDao =
        database.conversationDao()

    @Provides
    fun provideChatMessageDao(database: TejasDatabase): ChatMessageDao =
        database.chatMessageDao()
}

