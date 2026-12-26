package com.prem.tejas.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.prem.tejas.domain.model.AssistantPersonality
import com.prem.tejas.domain.model.CommunicationStyle
import com.prem.tejas.domain.model.ProactivityLevel
import com.prem.tejas.domain.model.ResponseLength
import com.prem.tejas.domain.model.TechnicalKnowledgeLevel
import com.prem.tejas.domain.model.UserProfile
import com.prem.tejas.domain.model.VoiceInteractionMode
import com.prem.tejas.domain.model.VoiceResponsePace

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey
    val id: Long = UserProfile.SINGLE_PROFILE_ID,
    @ColumnInfo(name = "full_name")
    val fullName: String? = null,
    val nickname: String? = null,
    @ColumnInfo(name = "photo_path")
    val photoPath: String? = null,
    @ColumnInfo(name = "date_of_birth")
    val dateOfBirth: String? = null,
    val gender: String? = null,
    val location: String? = null,
    val occupation: String? = null,
    @ColumnInfo(name = "about_me")
    val aboutMe: String? = null,
    val email: String? = null,
    @ColumnInfo(name = "phone_number")
    val phoneNumber: String? = null,
    @ColumnInfo(name = "preferred_language")
    val preferredLanguage: String? = null,
    @ColumnInfo(name = "communication_style")
    val communicationStyle: CommunicationStyle? = null,
    @ColumnInfo(name = "assistant_personality")
    val assistantPersonality: AssistantPersonality? = null,
    @ColumnInfo(name = "response_length")
    val responseLength: ResponseLength? = null,
    @ColumnInfo(name = "prefer_step_by_step")
    val preferStepByStep: Boolean? = null,
    @ColumnInfo(name = "technical_knowledge_level")
    val technicalKnowledgeLevel: TechnicalKnowledgeLevel? = null,
    @ColumnInfo(name = "voice_interaction_mode")
    val voiceInteractionMode: VoiceInteractionMode? = null,
    @ColumnInfo(name = "voice_auto_read_responses")
    val voiceAutoReadResponses: Boolean? = null,
    @ColumnInfo(name = "voice_response_pace")
    val voiceResponsePace: VoiceResponsePace? = null,
    @ColumnInfo(name = "proactivity_level")
    val proactivityLevel: ProactivityLevel? = null,
    @ColumnInfo(name = "career_direction")
    val careerDirection: String? = null,
    @ColumnInfo(name = "memory_enabled")
    val memoryEnabled: Boolean = true,
    @ColumnInfo(name = "memory_auto_extract_enabled", defaultValue = "0")
    val memoryAutoExtractEnabled: Boolean = false,
    @ColumnInfo(name = "created_at_millis")
    val createdAtMillis: Long = 0L,
    @ColumnInfo(name = "updated_at_millis")
    val updatedAtMillis: Long = 0L
)

