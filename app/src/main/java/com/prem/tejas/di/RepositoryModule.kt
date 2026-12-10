package com.prem.tejas.di

import com.prem.tejas.data.repository.BatteryRepositoryImpl
import com.prem.tejas.data.repository.CalendarRepositoryImpl
import com.prem.tejas.data.repository.GoalRepositoryImpl
import com.prem.tejas.data.repository.HabitRepositoryImpl
import com.prem.tejas.data.repository.HardwareRepositoryImpl
import com.prem.tejas.data.repository.MemoryRepositoryImpl
import com.prem.tejas.data.repository.NetworkRepositoryImpl
import com.prem.tejas.data.repository.NoteRepositoryImpl
import com.prem.tejas.data.repository.ReminderRepositoryImpl
import com.prem.tejas.data.repository.StorageRepositoryImpl
import com.prem.tejas.data.repository.TaskRepositoryImpl
import com.prem.tejas.data.repository.TimelineRepositoryImpl
import com.prem.tejas.domain.repository.BatteryRepository
import com.prem.tejas.domain.repository.CalendarRepository
import com.prem.tejas.domain.repository.GoalRepository
import com.prem.tejas.domain.repository.HabitRepository
import com.prem.tejas.domain.repository.HardwareRepository
import com.prem.tejas.domain.repository.MemoryRepository
import com.prem.tejas.domain.repository.NetworkRepository
import com.prem.tejas.domain.repository.NoteRepository
import com.prem.tejas.domain.repository.ReminderRepository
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
}

