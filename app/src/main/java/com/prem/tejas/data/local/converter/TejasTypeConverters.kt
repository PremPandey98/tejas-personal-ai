package com.prem.tejas.data.local.converter

import androidx.room.TypeConverter
import com.prem.tejas.domain.model.CalendarEventCategory
import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.domain.model.GoalCategory
import com.prem.tejas.domain.model.GoalProgressMode
import com.prem.tejas.domain.model.GoalStatus
import com.prem.tejas.domain.model.HabitCategory
import com.prem.tejas.domain.model.HabitScheduleType
import com.prem.tejas.domain.model.NoteCategory
import com.prem.tejas.domain.model.OcrStatus
import com.prem.tejas.domain.model.ReminderRepeatRule
import com.prem.tejas.domain.model.TaskPriority
import com.prem.tejas.domain.model.TimelineCategory

class TejasTypeConverters {

    @TypeConverter
    fun fromTaskPriority(priority: TaskPriority): String = priority.name

    @TypeConverter
    fun toTaskPriority(value: String): TaskPriority =
        runCatching { TaskPriority.valueOf(value) }.getOrDefault(TaskPriority.MEDIUM)

    @TypeConverter
    fun fromReminderRepeatRule(rule: ReminderRepeatRule): String = rule.name

    @TypeConverter
    fun toReminderRepeatRule(value: String): ReminderRepeatRule =
        runCatching { ReminderRepeatRule.valueOf(value) }.getOrDefault(ReminderRepeatRule.NONE)

    @TypeConverter
    fun fromTimelineCategory(category: TimelineCategory): String = category.name

    @TypeConverter
    fun toTimelineCategory(value: String): TimelineCategory =
        runCatching { TimelineCategory.valueOf(value) }.getOrDefault(TimelineCategory.SYSTEM)

    @TypeConverter
    fun fromCalendarEventCategory(category: CalendarEventCategory): String = category.name

    @TypeConverter
    fun toCalendarEventCategory(value: String): CalendarEventCategory =
        runCatching { CalendarEventCategory.valueOf(value) }
            .getOrDefault(CalendarEventCategory.PERSONAL)

    @TypeConverter
    fun fromHabitCategory(category: HabitCategory): String = category.name

    @TypeConverter
    fun toHabitCategory(value: String): HabitCategory =
        runCatching { HabitCategory.valueOf(value) }.getOrDefault(HabitCategory.HEALTH)

    @TypeConverter
    fun fromHabitScheduleType(type: HabitScheduleType): String = type.name

    @TypeConverter
    fun toHabitScheduleType(value: String): HabitScheduleType =
        runCatching { HabitScheduleType.valueOf(value) }.getOrDefault(HabitScheduleType.DAILY)

    @TypeConverter
    fun fromGoalCategory(category: GoalCategory): String = category.name

    @TypeConverter
    fun toGoalCategory(value: String): GoalCategory =
        runCatching { GoalCategory.valueOf(value) }.getOrDefault(GoalCategory.PERSONAL)

    @TypeConverter
    fun fromGoalStatus(status: GoalStatus): String = status.name

    @TypeConverter
    fun toGoalStatus(value: String): GoalStatus =
        runCatching { GoalStatus.valueOf(value) }.getOrDefault(GoalStatus.ACTIVE)

    @TypeConverter
    fun fromGoalProgressMode(mode: GoalProgressMode): String = mode.name

    @TypeConverter
    fun toGoalProgressMode(value: String): GoalProgressMode =
        runCatching { GoalProgressMode.valueOf(value) }.getOrDefault(GoalProgressMode.MILESTONE)

    @TypeConverter
    fun fromNoteCategory(category: NoteCategory): String = category.name

    @TypeConverter
    fun toNoteCategory(value: String): NoteCategory =
        runCatching { NoteCategory.valueOf(value) }.getOrDefault(NoteCategory.PERSONAL)

    @TypeConverter
    fun fromDocumentCategory(category: DocumentCategory): String = category.name

    @TypeConverter
    fun toDocumentCategory(value: String): DocumentCategory =
        runCatching { DocumentCategory.valueOf(value) }.getOrDefault(DocumentCategory.OTHER)

    @TypeConverter
    fun fromOcrStatus(status: OcrStatus): String = status.name

    @TypeConverter
    fun toOcrStatus(value: String): OcrStatus =
        runCatching { OcrStatus.valueOf(value) }.getOrDefault(OcrStatus.NOT_STARTED)
}

