package com.prem.tejas.di

import com.prem.tejas.reminders.ReminderAlarmScheduler
import com.prem.tejas.reminders.ReminderNotificationManager
import com.prem.tejas.reminders.ReminderNotifier
import com.prem.tejas.reminders.ReminderScheduler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RemindersModule {

    @Binds
    @Singleton
    abstract fun bindReminderScheduler(impl: ReminderAlarmScheduler): ReminderScheduler

    @Binds
    @Singleton
    abstract fun bindReminderNotifier(impl: ReminderNotificationManager): ReminderNotifier
}

