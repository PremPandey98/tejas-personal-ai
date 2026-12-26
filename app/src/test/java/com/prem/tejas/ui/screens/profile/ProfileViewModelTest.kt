package com.prem.tejas.ui.screens.profile

import com.prem.tejas.domain.model.AiPersonalizationPreferences
import com.prem.tejas.domain.model.AssistantPersonality
import com.prem.tejas.domain.model.CommunicationStyle
import com.prem.tejas.domain.model.LearningMethod
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.MemoryPrivacyState
import com.prem.tejas.domain.model.ProactivityLevel
import com.prem.tejas.domain.model.ProfileEntry
import com.prem.tejas.domain.model.ProfileEntryCategory
import com.prem.tejas.domain.model.ProfileEntrySection
import com.prem.tejas.domain.model.ProfileField
import com.prem.tejas.domain.model.ProfileMemoryItem
import com.prem.tejas.domain.model.ResponseLength
import com.prem.tejas.domain.model.TechnicalKnowledgeLevel
import com.prem.tejas.domain.model.UserProfile
import com.prem.tejas.domain.model.UserProfileDraft
import com.prem.tejas.domain.model.VoiceInteractionMode
import com.prem.tejas.domain.model.VoiceResponsePace
import com.prem.tejas.domain.repository.ProfileRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private class FakeProfileRepository : ProfileRepository {
        val state = MutableStateFlow<UserProfile?>(UserProfile())
        private val entries = mutableListOf<ProfileEntry>()
        private val learningMethods = mutableSetOf<LearningMethod>()
        private val memories = mutableListOf<ProfileMemoryItem>()
        private var memoryEnabled = true
        private var nextId = 1L
        private var nextMemoryId = 1L

        private fun rebuildProfile(): UserProfile {
            val base = state.value ?: UserProfile()
            return base.copy(
                personalInterests = base.personalInterests.copy(
                    entries = entries.filter { it.category.section == ProfileEntrySection.INTERESTS }
                ),
                careerPreferences = base.careerPreferences.copy(
                    currentProfession = base.occupation,
                    entries = entries.filter { it.category.section == ProfileEntrySection.CAREER }
                ),
                learningPreferences = base.learningPreferences.copy(
                    entries = entries.filter { it.category.section == ProfileEntrySection.LEARNING },
                    preferredMethods = learningMethods.toSet()
                ),
                memoryState = MemoryPrivacyState(
                    isMemoryEnabled = memoryEnabled,
                    items = memories.toList()
                )
            )
        }

        override fun observeProfile(): Flow<UserProfile?> = state

        override suspend fun getProfile(): UserProfile? = state.value

        override suspend fun saveProfile(draft: UserProfileDraft): Result<UserProfile> {
            val saved = (state.value ?: UserProfile()).copy(
                fullName = draft.fullName.trim().ifEmpty { null },
                nickname = draft.nickname.trim().ifEmpty { null },
                dateOfBirth = draft.dateOfBirth.trim().ifEmpty { null },
                gender = draft.gender.trim().ifEmpty { null },
                location = draft.location.trim().ifEmpty { null },
                occupation = draft.occupation.trim().ifEmpty { null },
                aboutMe = draft.aboutMe.trim().ifEmpty { null },
                email = draft.email.trim().ifEmpty { null },
                phoneNumber = draft.phoneNumber.trim().ifEmpty { null }
            )
            state.value = saved
            return Result.success(saved)
        }

        override suspend fun saveProfilePhoto(sourceUriString: String): Result<UserProfile> {
            val updated = (state.value ?: UserProfile()).copy(photoPath = "/private/profile/photo.img")
            state.value = updated
            return Result.success(updated)
        }

        override suspend fun removeProfilePhoto(): Result<UserProfile> {
            val updated = (state.value ?: UserProfile()).copy(photoPath = null)
            state.value = updated
            return Result.success(updated)
        }

        override suspend fun clearField(field: ProfileField): Result<UserProfile> =
            Result.success(state.value ?: UserProfile())

        override suspend fun updateAiPersonalization(
            preferences: AiPersonalizationPreferences
        ): Result<UserProfile> {
            val updated = (state.value ?: UserProfile()).copy(aiPersonalization = preferences)
            state.value = updated
            return Result.success(updated)
        }

        override suspend fun clearAiPersonalization(): Result<UserProfile> {
            val updated = (state.value ?: UserProfile()).copy(
                aiPersonalization = AiPersonalizationPreferences()
            )
            state.value = updated
            return Result.success(updated)
        }

        override suspend fun deleteProfile(): Result<Unit> {
            entries.clear()
            learningMethods.clear()
            state.value = null
            return Result.success(Unit)
        }

        override suspend fun addProfileEntry(
            category: ProfileEntryCategory,
            value: String
        ): Result<UserProfile> {
            val trimmed = value.trim()
            if (entries.any { it.category == category && it.value.equals(trimmed, ignoreCase = true) }) {
                return Result.failure(IllegalArgumentException("Duplicate entry"))
            }
            entries += ProfileEntry(id = nextId++, category = category, value = trimmed)
            val updated = rebuildProfile()
            state.value = updated
            return Result.success(updated)
        }

        override suspend fun updateProfileEntry(entryId: Long, newValue: String): Result<UserProfile> {
            val idx = entries.indexOfFirst { it.id == entryId }
            if (idx < 0) return Result.failure(IllegalArgumentException("Not found"))
            entries[idx] = entries[idx].copy(value = newValue.trim())
            val updated = rebuildProfile()
            state.value = updated
            return Result.success(updated)
        }

        override suspend fun removeProfileEntry(entryId: Long): Result<UserProfile> {
            entries.removeAll { it.id == entryId }
            val updated = rebuildProfile()
            state.value = updated
            return Result.success(updated)
        }

        override suspend fun updateCareerOverview(
            currentProfession: String?,
            careerDirection: String?
        ): Result<UserProfile> {
            val base = state.value ?: UserProfile()
            state.value = base.copy(
                occupation = currentProfession,
                careerPreferences = base.careerPreferences.copy(
                    currentProfession = currentProfession,
                    careerDirection = careerDirection
                )
            )
            val updated = rebuildProfile()
            state.value = updated
            return Result.success(updated)
        }

        override suspend fun toggleLearningMethod(method: LearningMethod): Result<UserProfile> {
            if (!learningMethods.add(method)) learningMethods.remove(method)
            val updated = rebuildProfile()
            state.value = updated
            return Result.success(updated)
        }

        override suspend fun setMemoryAutoExtractEnabled(enabled: Boolean): Result<UserProfile> {
            val base = state.value ?: UserProfile()
            val updated = base.copy(
                memoryState = base.memoryState.copy(isAutoExtractEnabled = enabled)
            )
            state.value = updated
            return Result.success(updated)
        }

        override suspend fun setMemoryEnabled(enabled: Boolean): Result<UserProfile> {
            memoryEnabled = enabled
            val updated = rebuildProfile()
            state.value = updated
            return Result.success(updated)
        }

        override suspend fun addMemoryItem(
            category: MemoryCategory,
            title: String,
            content: String
        ): Result<UserProfile> {
            if (!memoryEnabled) {
                return Result.failure(IllegalStateException("Memory is paused."))
            }
            if (memories.any { it.category == category && it.title.equals(title.trim(), ignoreCase = true) }) {
                return Result.failure(IllegalArgumentException("Duplicate memory"))
            }
            memories.add(
                0,
                ProfileMemoryItem(
                    id = nextMemoryId++,
                    category = category,
                    title = title.trim(),
                    content = content.trim()
                )
            )
            val updated = rebuildProfile()
            state.value = updated
            return Result.success(updated)
        }

        override suspend fun updateMemoryItem(
            memoryId: Long,
            category: MemoryCategory,
            title: String,
            content: String
        ): Result<UserProfile> {
            if (!memoryEnabled) {
                return Result.failure(IllegalStateException("Memory is paused."))
            }
            val idx = memories.indexOfFirst { it.id == memoryId }
            if (idx < 0) return Result.failure(IllegalArgumentException("Not found"))
            memories[idx] = memories[idx].copy(
                category = category,
                title = title.trim(),
                content = content.trim()
            )
            val updated = rebuildProfile()
            state.value = updated
            return Result.success(updated)
        }

        override suspend fun deleteMemoryItem(memoryId: Long): Result<UserProfile> {
            memories.removeAll { it.id == memoryId }
            val updated = rebuildProfile()
            state.value = updated
            return Result.success(updated)
        }

        override suspend fun clearAllMemories(): Result<UserProfile> {
            memories.clear()
            val updated = rebuildProfile()
            state.value = updated
            return Result.success(updated)
        }
    }

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state starts empty and not editing`() = runTest(testDispatcher) {
        val vm = ProfileViewModel(FakeProfileRepository())
        advanceUntilIdle()
        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.isEditing)
        assertTrue(state.profile.isEmpty)
    }

    @Test
    fun `invalid email blocks save and keeps editing mode active`() = runTest(testDispatcher) {
        val vm = ProfileViewModel(FakeProfileRepository())
        advanceUntilIdle()
        vm.startEditing()
        vm.updateField(ProfileField.FULL_NAME, "Taylor")
        vm.updateField(ProfileField.EMAIL, "bad-email")
        vm.saveProfile()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state.isEditing)
        assertTrue(state.fieldErrors.containsKey(ProfileField.EMAIL))
    }

    @Test
    fun `valid save cancel and delete work cleanly`() = runTest(testDispatcher) {
        val vm = ProfileViewModel(FakeProfileRepository())
        advanceUntilIdle()

        vm.startEditing()
        vm.updateField(ProfileField.FULL_NAME, "Taylor")
        vm.cancelEditing()
        assertFalse(vm.uiState.value.isEditing)
        assertTrue(vm.uiState.value.profile.isEmpty)

        vm.startEditing()
        vm.updateField(ProfileField.FULL_NAME, "Taylor")
        vm.saveProfile()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isEditing)
        assertEquals("Taylor", vm.uiState.value.profile.fullName)

        vm.requestDeleteProfile()
        assertTrue(vm.uiState.value.showDeleteConfirmDialog)
        vm.confirmDeleteProfile()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.showDeleteConfirmDialog)
        assertTrue(vm.uiState.value.profile.isEmpty)
    }

    @Test
    fun `ai personalization preferences update and reset cleanly`() = runTest(testDispatcher) {
        val vm = ProfileViewModel(FakeProfileRepository())
        advanceUntilIdle()

        assertTrue(vm.uiState.value.profile.aiPersonalization.isEmpty)

        vm.selectPreferredLanguage("en")
        vm.selectCommunicationStyle(CommunicationStyle.DIRECT)
        vm.selectPersonality(AssistantPersonality.ANALYTICAL_PARTNER)
        vm.selectResponseLength(ResponseLength.DETAILED)
        vm.setPreferStepByStepExplanations(true)
        vm.selectTechnicalKnowledgeLevel(TechnicalKnowledgeLevel.ADVANCED)
        vm.selectVoiceInteractionMode(VoiceInteractionMode.HANDS_FREE)
        vm.setVoiceAutoReadResponses(true)
        vm.selectVoiceResponsePace(VoiceResponsePace.FAST)
        vm.selectProactivityLevel(ProactivityLevel.PROACTIVE)
        advanceUntilIdle()

        val prefs = vm.uiState.value.profile.aiPersonalization
        assertEquals("en", prefs.preferredLanguageCode)
        assertEquals(CommunicationStyle.DIRECT, prefs.communicationStyle)
        assertEquals(AssistantPersonality.ANALYTICAL_PARTNER, prefs.personality)
        assertEquals(ResponseLength.DETAILED, prefs.responseLength)
        assertEquals(true, prefs.preferStepByStepExplanations)
        assertEquals(TechnicalKnowledgeLevel.ADVANCED, prefs.technicalKnowledgeLevel)
        assertEquals(VoiceInteractionMode.HANDS_FREE, prefs.voiceInteractionMode)
        assertEquals(true, prefs.voiceAutoReadResponses)
        assertEquals(VoiceResponsePace.FAST, prefs.voiceResponsePace)
        assertEquals(ProactivityLevel.PROACTIVE, prefs.proactivityLevel)

        vm.resetAiPersonalization()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.profile.aiPersonalization.isEmpty)
    }

    @Test
    fun `p3 interests career and learning preferences update cleanly`() = runTest(testDispatcher) {
        val vm = ProfileViewModel(FakeProfileRepository())
        advanceUntilIdle()

        vm.addProfileEntry(ProfileEntryCategory.INTEREST_HOBBY, "Photography")
        vm.addProfileEntry(ProfileEntryCategory.PROFESSIONAL_SKILL, "Kotlin")
        vm.addProfileEntry(ProfileEntryCategory.LEARNING_SUBJECT, "Local AI")
        vm.updateCareerOverview("Mobile Developer", "Privacy-first assistant")
        vm.toggleLearningMethod(LearningMethod.STEP_BY_STEP_GUIDANCE)
        advanceUntilIdle()

        val profile = vm.uiState.value.profile
        assertEquals(1, profile.personalInterests.entries.size)
        assertEquals(1, profile.careerPreferences.entries.size)
        assertEquals("Mobile Developer", profile.careerPreferences.currentProfession)
        assertEquals("Privacy-first assistant", profile.careerPreferences.careerDirection)
        assertEquals(setOf(LearningMethod.STEP_BY_STEP_GUIDANCE), profile.learningPreferences.preferredMethods)

        // Duplicate surfaces errorMessage
        vm.addProfileEntry(ProfileEntryCategory.INTEREST_HOBBY, "photography")
        advanceUntilIdle()
        assertEquals("Duplicate entry", vm.uiState.value.errorMessage)

        // Edit and remove entry
        val photoId = profile.personalInterests.entries.first().id
        vm.updateProfileEntry(photoId, "Street Photography")
        advanceUntilIdle()
        assertEquals("Street Photography", vm.uiState.value.profile.personalInterests.entries.first().value)

        vm.removeProfileEntry(photoId)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.profile.personalInterests.entries.isEmpty())
    }

    @Test
    fun `p4 memory crud search filter pause and clear all work cleanly`() = runTest(testDispatcher) {
        val vm = ProfileViewModel(FakeProfileRepository())
        advanceUntilIdle()

        assertTrue(vm.uiState.value.profile.memoryState.isMemoryEnabled)
        assertTrue(vm.uiState.value.profile.memoryState.isEmpty)

        vm.addMemoryItem(MemoryCategory.PREFERENCES, "Theme", "Prefers dark mode")
        vm.addMemoryItem(MemoryCategory.RELATIONSHIPS, "Mentor", "Dr. Rao for AI research")
        advanceUntilIdle()

        assertEquals(2, vm.uiState.value.profile.memoryState.count)
        assertEquals(2, vm.uiState.value.filteredMemoryItems.size)

        // Search and category filter
        vm.updateMemorySearchQuery("rao")
        assertEquals(1, vm.uiState.value.filteredMemoryItems.size)
        vm.updateMemorySearchQuery("")
        vm.selectMemoryCategory(MemoryCategory.PREFERENCES)
        assertEquals(1, vm.uiState.value.filteredMemoryItems.size)
        vm.selectMemoryCategory(null)

        // Edit & duplicate error
        val themeId = vm.uiState.value.profile.memoryState.items.first { it.title == "Theme" }.id
        vm.updateMemoryItem(themeId, MemoryCategory.PREFERENCES, "UI Theme", "Midnight Cyan Dark")
        advanceUntilIdle()
        assertTrue(vm.uiState.value.profile.memoryState.items.any { it.title == "UI Theme" })

        vm.addMemoryItem(MemoryCategory.PREFERENCES, "ui theme", "Duplicate")
        advanceUntilIdle()
        assertEquals("Duplicate memory", vm.uiState.value.errorMessage)

        // Pause memory -> blocks add
        vm.setMemoryEnabled(false)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.profile.memoryState.isMemoryEnabled)
        vm.addMemoryItem(MemoryCategory.CUSTOM, "Blocked", "Should fail")
        advanceUntilIdle()
        assertEquals("Memory is paused.", vm.uiState.value.errorMessage)

        // Delete one, then clear all with confirmation
        vm.deleteMemoryItem(themeId)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.profile.memoryState.count)

        vm.requestClearAllMemories()
        assertTrue(vm.uiState.value.showClearAllMemoriesDialog)
        vm.confirmClearAllMemories()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.showClearAllMemoriesDialog)
        assertTrue(vm.uiState.value.profile.memoryState.isEmpty)
    }
}

