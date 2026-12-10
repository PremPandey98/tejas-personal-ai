package com.prem.tejas.data.mapper

import com.prem.tejas.data.local.entity.CalendarEventEntity
import com.prem.tejas.data.local.entity.GoalEntity
import com.prem.tejas.data.local.entity.GoalMilestoneEntity
import com.prem.tejas.data.local.entity.GoalWithMilestonesRelation
import com.prem.tejas.data.local.entity.HabitCompletionEntity
import com.prem.tejas.data.local.entity.HabitEntity
import com.prem.tejas.data.local.entity.HabitScheduleHistoryEntity
import com.prem.tejas.data.local.entity.ReminderEntity
import com.prem.tejas.data.local.entity.TaskEntity
import com.prem.tejas.data.local.entity.TimelineEventEntity
import com.prem.tejas.domain.model.CalendarEvent
import com.prem.tejas.domain.model.Goal
import com.prem.tejas.domain.model.GoalMilestone
import com.prem.tejas.domain.model.GoalWithMilestones
import com.prem.tejas.domain.model.Habit
import com.prem.tejas.domain.model.HabitCompletion
import com.prem.tejas.domain.model.HabitSchedule
import com.prem.tejas.domain.model.HabitScheduleHistory
import com.prem.tejas.domain.model.Reminder
import com.prem.tejas.domain.model.Task
import com.prem.tejas.domain.model.TimelineItem

fun TaskEntity.toDomain(): Task = Task(
    id = id,
    title = title,
    description = description,
    priority = priority,
    isCompleted = isCompleted,
    dueAtMillis = dueAtMillis,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun Task.toEntity(): TaskEntity = TaskEntity(
    id = id,
    title = title,
    description = description,
    priority = priority,
    isCompleted = isCompleted,
    dueAtMillis = dueAtMillis,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun ReminderEntity.toDomain(): Reminder = Reminder(
    id = id,
    title = title,
    notes = notes,
    triggerAtMillis = triggerAtMillis,
    isCompleted = isCompleted,
    repeatRule = repeatRule,
    createdAtMillis = createdAtMillis
)

fun Reminder.toEntity(): ReminderEntity = ReminderEntity(
    id = id,
    title = title,
    notes = notes,
    triggerAtMillis = triggerAtMillis,
    isCompleted = isCompleted,
    repeatRule = repeatRule,
    createdAtMillis = createdAtMillis
)

fun TimelineEventEntity.toDomain(): TimelineItem = TimelineItem(
    id = id,
    title = title,
    description = description,
    category = category,
    occurredAtMillis = occurredAtMillis
)

fun TimelineItem.toEntity(): TimelineEventEntity = TimelineEventEntity(
    id = id,
    title = title,
    description = description,
    category = category,
    occurredAtMillis = occurredAtMillis
)

fun CalendarEventEntity.toDomain(): CalendarEvent = CalendarEvent(
    id = id,
    title = title,
    description = description,
    startTimeMillis = startTimeMillis,
    endTimeMillis = endTimeMillis,
    isAllDay = isAllDay,
    category = category,
    location = location,
    reminderEnabled = reminderEnabled,
    reminderMinutesBefore = reminderMinutesBefore,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun CalendarEvent.toEntity(): CalendarEventEntity = CalendarEventEntity(
    id = id,
    title = title,
    description = description,
    startTimeMillis = startTimeMillis,
    endTimeMillis = endTimeMillis,
    isAllDay = isAllDay,
    category = category,
    location = location,
    reminderEnabled = reminderEnabled,
    reminderMinutesBefore = reminderMinutesBefore,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun HabitEntity.toDomain(): Habit = Habit(
    id = id,
    title = title,
    description = description,
    category = category,
    schedule = HabitSchedule(
        scheduleType = scheduleType,
        weekdayMask = weekdayMask,
        dailyTarget = dailyTarget
    ),
    isArchived = isArchived,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun Habit.toEntity(): HabitEntity = HabitEntity(
    id = id,
    title = title,
    description = description,
    category = category,
    scheduleType = schedule.scheduleType,
    weekdayMask = schedule.weekdayMask,
    dailyTarget = schedule.dailyTarget,
    isArchived = isArchived,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun HabitCompletionEntity.toDomain(): HabitCompletion = HabitCompletion(
    id = id,
    habitId = habitId,
    epochDay = epochDay,
    completedCount = completedCount,
    targetCountSnapshot = targetCountSnapshot,
    completedAtMillis = completedAtMillis
)

fun HabitCompletion.toEntity(): HabitCompletionEntity = HabitCompletionEntity(
    id = id,
    habitId = habitId,
    epochDay = epochDay,
    completedCount = completedCount,
    targetCountSnapshot = targetCountSnapshot,
    completedAtMillis = completedAtMillis
)

fun HabitScheduleHistoryEntity.toDomain(): HabitScheduleHistory = HabitScheduleHistory(
    id = id,
    habitId = habitId,
    schedule = HabitSchedule(
        scheduleType = scheduleType,
        weekdayMask = weekdayMask,
        dailyTarget = dailyTarget
    ),
    effectiveFromEpochDay = effectiveFromEpochDay,
    recordedAtMillis = recordedAtMillis
)

fun HabitScheduleHistory.toEntity(): HabitScheduleHistoryEntity = HabitScheduleHistoryEntity(
    id = id,
    habitId = habitId,
    scheduleType = schedule.scheduleType,
    weekdayMask = schedule.weekdayMask,
    dailyTarget = schedule.dailyTarget,
    effectiveFromEpochDay = effectiveFromEpochDay,
    recordedAtMillis = recordedAtMillis
)

fun GoalEntity.toDomain(): Goal = Goal(
    id = id,
    title = title,
    description = description,
    category = category,
    status = status,
    progressMode = progressMode,
    manualProgress = manualProgress,
    startEpochDay = startEpochDay,
    targetEpochDay = targetEpochDay,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun Goal.toEntity(): GoalEntity = GoalEntity(
    id = id,
    title = title,
    description = description,
    category = category,
    status = status,
    progressMode = progressMode,
    manualProgress = manualProgress,
    startEpochDay = startEpochDay,
    targetEpochDay = targetEpochDay,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun GoalMilestoneEntity.toDomain(): GoalMilestone = GoalMilestone(
    id = id,
    goalId = goalId,
    title = title,
    isCompleted = isCompleted,
    sortOrder = sortOrder,
    completedAtMillis = completedAtMillis
)

fun GoalMilestone.toEntity(): GoalMilestoneEntity = GoalMilestoneEntity(
    id = id,
    goalId = goalId,
    title = title,
    isCompleted = isCompleted,
    sortOrder = sortOrder,
    completedAtMillis = completedAtMillis
)

fun GoalWithMilestonesRelation.toDomain(): GoalWithMilestones = GoalWithMilestones(
    goal = goal.toDomain(),
    milestones = milestones
        .sortedWith(compareBy<GoalMilestoneEntity> { it.sortOrder }.thenBy { it.id })
        .map { it.toDomain() }
)

