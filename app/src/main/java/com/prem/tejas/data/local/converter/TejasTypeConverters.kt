package com.prem.tejas.data.local.converter

import androidx.room.TypeConverter
import com.prem.tejas.domain.model.AssistantPersonality
import com.prem.tejas.domain.model.CalendarEventCategory
import com.prem.tejas.domain.model.ChatMessageRole
import com.prem.tejas.domain.model.ChatMessageStatus
import com.prem.tejas.domain.model.CommunicationStyle
import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.domain.model.GoalCategory
import com.prem.tejas.domain.model.GoalProgressMode
import com.prem.tejas.domain.model.GoalStatus
import com.prem.tejas.domain.model.HabitCategory
import com.prem.tejas.domain.model.HabitScheduleType
import com.prem.tejas.domain.model.LearningMethod
import com.prem.tejas.domain.model.MemoryApprovalStatus
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.MemorySourceType
import com.prem.tejas.domain.model.NoteCategory
import com.prem.tejas.domain.model.OcrStatus
import com.prem.tejas.domain.model.ProactivityLevel
import com.prem.tejas.domain.model.ProfileEntryCategory
import com.prem.tejas.domain.model.ReminderRepeatRule
import com.prem.tejas.domain.model.ResponseLength
import com.prem.tejas.domain.model.TaskPriority
import com.prem.tejas.domain.model.TechnicalKnowledgeLevel
import com.prem.tejas.domain.model.TimelineCategory
import com.prem.tejas.domain.model.VoiceInteractionMode
import com.prem.tejas.domain.model.VoiceResponsePace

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

    @TypeConverter
    fun fromCommunicationStyle(value: CommunicationStyle?): String? = value?.name

    @TypeConverter
    fun toCommunicationStyle(value: String?): CommunicationStyle? =
        value?.let { runCatching { CommunicationStyle.valueOf(it) }.getOrNull() }

    @TypeConverter
    fun fromAssistantPersonality(value: AssistantPersonality?): String? = value?.name

    @TypeConverter
    fun toAssistantPersonality(value: String?): AssistantPersonality? =
        value?.let { runCatching { AssistantPersonality.valueOf(it) }.getOrNull() }

    @TypeConverter
    fun fromResponseLength(value: ResponseLength?): String? = value?.name

    @TypeConverter
    fun toResponseLength(value: String?): ResponseLength? =
        value?.let { runCatching { ResponseLength.valueOf(it) }.getOrNull() }

    @TypeConverter
    fun fromTechnicalKnowledgeLevel(value: TechnicalKnowledgeLevel?): String? = value?.name

    @TypeConverter
    fun toTechnicalKnowledgeLevel(value: String?): TechnicalKnowledgeLevel? =
        value?.let { runCatching { TechnicalKnowledgeLevel.valueOf(it) }.getOrNull() }

    @TypeConverter
    fun fromVoiceInteractionMode(value: VoiceInteractionMode?): String? = value?.name

    @TypeConverter
    fun toVoiceInteractionMode(value: String?): VoiceInteractionMode? =
        value?.let { runCatching { VoiceInteractionMode.valueOf(it) }.getOrNull() }

    @TypeConverter
    fun fromVoiceResponsePace(value: VoiceResponsePace?): String? = value?.name

    @TypeConverter
    fun toVoiceResponsePace(value: String?): VoiceResponsePace? =
        value?.let { runCatching { VoiceResponsePace.valueOf(it) }.getOrNull() }

    @TypeConverter
    fun fromProactivityLevel(value: ProactivityLevel?): String? = value?.name

    @TypeConverter
    fun toProactivityLevel(value: String?): ProactivityLevel? =
        value?.let { runCatching { ProactivityLevel.valueOf(it) }.getOrNull() }

    @TypeConverter
    fun fromProfileEntryCategory(value: ProfileEntryCategory): String = value.name

    @TypeConverter
    fun toProfileEntryCategory(value: String): ProfileEntryCategory =
        runCatching { ProfileEntryCategory.valueOf(value) }
            .getOrDefault(ProfileEntryCategory.INTEREST_HOBBY)

    @TypeConverter
    fun fromLearningMethod(value: LearningMethod): String = value.name

    @TypeConverter
    fun toLearningMethod(value: String): LearningMethod =
        runCatching { LearningMethod.valueOf(value) }
            .getOrDefault(LearningMethod.READING)

    @TypeConverter
    fun fromMemoryCategory(value: MemoryCategory): String = value.name

    @TypeConverter
    fun toMemoryCategory(value: String): MemoryCategory =
        runCatching { MemoryCategory.valueOf(value) }
            .getOrDefault(MemoryCategory.CUSTOM)

    @TypeConverter
    fun fromMemoryApprovalStatus(value: MemoryApprovalStatus): String = value.name

    /** Falls back to [MemoryApprovalStatus.PENDING_REVIEW] so unknown statuses never auto-approve. */
    @TypeConverter
    fun toMemoryApprovalStatus(value: String): MemoryApprovalStatus =
        runCatching { MemoryApprovalStatus.valueOf(value) }
            .getOrDefault(MemoryApprovalStatus.PENDING_REVIEW)

    @TypeConverter
    fun fromMemorySourceType(value: MemorySourceType): String = value.name

    @TypeConverter
    fun toMemorySourceType(value: String): MemorySourceType =
        runCatching { MemorySourceType.valueOf(value) }
            .getOrDefault(MemorySourceType.MANUAL)

    @TypeConverter
    fun fromChatMessageRole(value: ChatMessageRole): String = value.name

    /** Falls back to [ChatMessageRole.USER] for unknown persisted role values. */
    @TypeConverter
    fun toChatMessageRole(value: String): ChatMessageRole =
        runCatching { ChatMessageRole.valueOf(value) }
            .getOrDefault(ChatMessageRole.USER)

    @TypeConverter
    fun fromChatMessageStatus(value: ChatMessageStatus): String = value.name

    /**
     * Falls back to [ChatMessageStatus.INTERRUPTED] for unknown persisted status values so
     * unrecognized rows never appear permanently stuck in a streaming state.
     */
    @TypeConverter
    fun toChatMessageStatus(value: String): ChatMessageStatus =
        runCatching { ChatMessageStatus.valueOf(value) }
            .getOrDefault(ChatMessageStatus.INTERRUPTED)
}

