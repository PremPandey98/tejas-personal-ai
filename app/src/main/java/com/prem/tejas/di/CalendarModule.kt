package com.prem.tejas.di

import com.prem.tejas.calendar.CalendarAlarmScheduler
import com.prem.tejas.calendar.CalendarNotificationManager
import com.prem.tejas.calendar.CalendarNotifier
import com.prem.tejas.calendar.CalendarScheduler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class CalendarModule {

    @Binds
    @Singleton
    abstract fun bindCalendarScheduler(impl: CalendarAlarmScheduler): CalendarScheduler

    @Binds
    @Singleton
    abstract fun bindCalendarNotifier(impl: CalendarNotificationManager): CalendarNotifier
}

