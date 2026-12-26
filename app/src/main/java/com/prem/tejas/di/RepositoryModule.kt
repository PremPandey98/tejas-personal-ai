package com.prem.tejas.di

import com.prem.tejas.ai.modelmanager.data.local.ModelMetadataLocalDataSource
import com.prem.tejas.data.documents.DocumentExternalLauncher
import com.prem.tejas.data.documents.ExternalDocumentOpener
import com.prem.tejas.data.preferences.AndroidThemePreferencesStorage
import com.prem.tejas.data.preferences.ThemePreferencesStorage
import com.prem.tejas.data.profile.PrivateProfilePhotoStorageManager
import com.prem.tejas.data.profile.ProfilePhotoStorage
import com.prem.tejas.data.ocr.AndroidOcrPdfOpener
import com.prem.tejas.data.ocr.MlKitLatinOcrEngine
import com.prem.tejas.data.ocr.OcrEngine
import com.prem.tejas.data.ocr.OcrPdfOpener
import com.prem.tejas.data.pdf.AndroidPdfRendererEngine
import com.prem.tejas.data.pdf.PdfRendererEngine
import com.prem.tejas.data.repository.BatteryRepositoryImpl
import com.prem.tejas.data.repository.CalendarRepositoryImpl
import com.prem.tejas.data.repository.ConversationRepositoryImpl
import com.prem.tejas.data.repository.DocumentRepositoryImpl
import com.prem.tejas.data.repository.GoalRepositoryImpl
import com.prem.tejas.data.repository.HabitRepositoryImpl
import com.prem.tejas.data.repository.HardwareRepositoryImpl
import com.prem.tejas.data.repository.KnowledgeSearchRepositoryImpl
import com.prem.tejas.data.repository.MemoryRepositoryImpl
import com.prem.tejas.data.repository.NetworkRepositoryImpl
import com.prem.tejas.data.repository.NoteRepositoryImpl
import com.prem.tejas.data.repository.OcrRepositoryImpl
import com.prem.tejas.data.repository.PersonalMemoryRepositoryImpl
import com.prem.tejas.data.repository.ProfileRepositoryImpl
import com.prem.tejas.data.repository.ReminderRepositoryImpl
import com.prem.tejas.data.repository.RoomModelMetadataLocalDataSource
import com.prem.tejas.data.repository.SettingsRepositoryImpl
import com.prem.tejas.data.repository.StorageRepositoryImpl
import com.prem.tejas.data.repository.TaskRepositoryImpl
import com.prem.tejas.data.repository.TimelineRepositoryImpl
import com.prem.tejas.domain.conversation.ConversationGenerationController
import com.prem.tejas.domain.conversation.ConversationStreamingCoordinator
import com.prem.tejas.domain.preferences.AppPreferencesProvider
import com.prem.tejas.domain.preferences.ProfileAppPreferencesProvider
import com.prem.tejas.domain.repository.BatteryRepository
import com.prem.tejas.domain.repository.CalendarRepository
import com.prem.tejas.domain.repository.ConversationRepository
import com.prem.tejas.domain.repository.DocumentRepository
import com.prem.tejas.domain.repository.GoalRepository
import com.prem.tejas.domain.repository.HabitRepository
import com.prem.tejas.domain.repository.HardwareRepository
import com.prem.tejas.domain.repository.KnowledgeSearchRepository
import com.prem.tejas.domain.repository.MemoryRepository
import com.prem.tejas.domain.repository.NetworkRepository
import com.prem.tejas.domain.repository.NoteRepository
import com.prem.tejas.domain.repository.OcrRepository
import com.prem.tejas.domain.repository.PersonalMemoryRepository
import com.prem.tejas.domain.repository.ProfileRepository
import com.prem.tejas.domain.repository.ReminderRepository
import com.prem.tejas.domain.repository.SettingsRepository
import com.prem.tejas.domain.repository.StorageRepository
import com.prem.tejas.domain.repository.TaskRepository
import com.prem.tejas.domain.repository.TimelineRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindTaskRepository(impl: TaskRepositoryImpl): TaskRepository

    @Binds
    @Singleton
    abstract fun bindReminderRepository(impl: ReminderRepositoryImpl): ReminderRepository

    @Binds
    @Singleton
    abstract fun bindTimelineRepository(impl: TimelineRepositoryImpl): TimelineRepository

    @Binds
    @Singleton
    abstract fun bindCalendarRepository(impl: CalendarRepositoryImpl): CalendarRepository

    @Binds
    @Singleton
    abstract fun bindHabitRepository(impl: HabitRepositoryImpl): HabitRepository

    @Binds
    @Singleton
    abstract fun bindGoalRepository(impl: GoalRepositoryImpl): GoalRepository

    @Binds
    @Singleton
    abstract fun bindBatteryRepository(impl: BatteryRepositoryImpl): BatteryRepository

    @Binds
    @Singleton
    abstract fun bindMemoryRepository(impl: MemoryRepositoryImpl): MemoryRepository

    @Binds
    @Singleton
    abstract fun bindStorageRepository(impl: StorageRepositoryImpl): StorageRepository

    @Binds
    @Singleton
    abstract fun bindNetworkRepository(impl: NetworkRepositoryImpl): NetworkRepository

    @Binds
    @Singleton
    abstract fun bindHardwareRepository(impl: HardwareRepositoryImpl): HardwareRepository

    @Binds
    @Singleton
    abstract fun bindNoteRepository(impl: NoteRepositoryImpl): NoteRepository

    @Binds
    @Singleton
    abstract fun bindDocumentRepository(impl: DocumentRepositoryImpl): DocumentRepository

    @Binds
    @Singleton
    abstract fun bindPdfRendererEngine(impl: AndroidPdfRendererEngine): PdfRendererEngine

    @Binds
    @Singleton
    abstract fun bindOcrEngine(impl: MlKitLatinOcrEngine): OcrEngine

    @Binds
    @Singleton
    abstract fun bindOcrPdfOpener(impl: AndroidOcrPdfOpener): OcrPdfOpener

    @Binds
    @Singleton
    abstract fun bindOcrRepository(impl: OcrRepositoryImpl): OcrRepository

    @Binds
    @Singleton
    abstract fun bindKnowledgeSearchRepository(
        impl: KnowledgeSearchRepositoryImpl
    ): KnowledgeSearchRepository

    @Binds
    @Singleton
    abstract fun bindDocumentExternalLauncher(
        impl: ExternalDocumentOpener
    ): DocumentExternalLauncher

    @Binds
    @Singleton
    abstract fun bindThemePreferencesStorage(
        impl: AndroidThemePreferencesStorage
    ): ThemePreferencesStorage

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(
        impl: SettingsRepositoryImpl
    ): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindProfilePhotoStorage(
        impl: PrivateProfilePhotoStorageManager
    ): ProfilePhotoStorage

    @Binds
    @Singleton
    abstract fun bindProfileRepository(
        impl: ProfileRepositoryImpl
    ): ProfileRepository

    @Binds
    @Singleton
    abstract fun bindPersonalMemoryRepository(
        impl: PersonalMemoryRepositoryImpl
    ): PersonalMemoryRepository

    @Binds
    @Singleton
    abstract fun bindAppPreferencesProvider(
        impl: ProfileAppPreferencesProvider
    ): AppPreferencesProvider

    @Binds
    @Singleton
    abstract fun bindModelMetadataLocalDataSource(
        impl: RoomModelMetadataLocalDataSource
    ): ModelMetadataLocalDataSource

    @Binds
    @Singleton
    abstract fun bindConversationRepository(
        impl: ConversationRepositoryImpl
    ): ConversationRepository

    @Binds
    @Singleton
    abstract fun bindConversationGenerationController(
        impl: ConversationStreamingCoordinator
    ): ConversationGenerationController
}

