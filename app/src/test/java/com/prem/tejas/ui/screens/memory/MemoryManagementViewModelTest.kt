package com.prem.tejas.ui.screens.memory

import com.prem.tejas.domain.memory.MemoryCandidate
import com.prem.tejas.domain.memory.MemoryCandidateValidator
import com.prem.tejas.domain.memory.MemoryConfirmationCoordinator
import com.prem.tejas.domain.memory.MemoryConfirmationMode
import com.prem.tejas.domain.memory.MemoryConfirmationState
import com.prem.tejas.domain.memory.MemoryPersistenceResult
import com.prem.tejas.domain.memory.MemoryValidationResult
import com.prem.tejas.domain.model.AiPersonalizationPreferences
import com.prem.tejas.domain.model.LearningMethod
import com.prem.tejas.domain.model.MemoryApprovalStatus
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.MemoryPrivacyState
import com.prem.tejas.domain.model.MemorySourceType
import com.prem.tejas.domain.model.ProfileEntryCategory
import com.prem.tejas.domain.model.ProfileField
import com.prem.tejas.domain.model.ProfileMemoryItem
import com.prem.tejas.domain.model.UserProfile
import com.prem.tejas.domain.model.UserProfileDraft
import com.prem.tejas.domain.repository.PersonalMemoryRepository
import com.prem.tejas.domain.repository.ProfileRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MemoryManagementViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val validator = MemoryCandidateValidator()

    private class FakeProfileRepository : ProfileRepository {
        val state = MutableStateFlow(
            UserProfile(
                fullName = "Prem",
                memoryState = MemoryPrivacyState(
                    isMemoryEnabled = true,
                    isAutoExtractEnabled = true
                )
            )
        )
        override fun observeProfile(): Flow<UserProfile?> = state
        override suspend fun getProfile(): UserProfile? = state.value
        override suspend fun saveProfile(draft: UserProfileDraft): Result<UserProfile> = error("Not used")
        override suspend fun saveProfilePhoto(sourceUriString: String): Result<UserProfile> = error("Not used")
        override suspend fun removeProfilePhoto(): Result<UserProfile> = error("Not used")
        override suspend fun clearField(field: ProfileField): Result<UserProfile> = error("Not used")
        override suspend fun updateAiPersonalization(preferences: AiPersonalizationPreferences): Result<UserProfile> = error("Not used")
        override suspend fun clearAiPersonalization(): Result<UserProfile> = error("Not used")
        override suspend fun addProfileEntry(category: ProfileEntryCategory, value: String): Result<UserProfile> = error("Not used")
        override suspend fun updateProfileEntry(entryId: Long, newValue: String): Result<UserProfile> = error("Not used")
        override suspend fun removeProfileEntry(entryId: Long): Result<UserProfile> = error("Not used")
        override suspend fun updateCareerOverview(currentProfession: String?, careerDirection: String?): Result<UserProfile> = error("Not used")
        override suspend fun toggleLearningMethod(method: LearningMethod): Result<UserProfile> = error("Not used")
        override suspend fun setMemoryEnabled(enabled: Boolean): Result<UserProfile> {
            state.value = state.value.copy(
                memoryState = state.value.memoryState.copy(isMemoryEnabled = enabled)
            )
            return Result.success(state.value)
        }
        override suspend fun setMemoryAutoExtractEnabled(enabled: Boolean): Result<UserProfile> {
            state.value = state.value.copy(
                memoryState = state.value.memoryState.copy(isAutoExtractEnabled = enabled)
            )
            return Result.success(state.value)
        }
        override suspend fun addMemoryItem(category: MemoryCategory, title: String, content: String): Result<UserProfile> = error("Not used")
        override suspend fun updateMemoryItem(memoryId: Long, category: MemoryCategory, title: String, content: String): Result<UserProfile> = error("Not used")
        override suspend fun deleteMemoryItem(memoryId: Long): Result<UserProfile> = error("Not used")
        override suspend fun clearAllMemories(): Result<UserProfile> = error("Not used")
        override suspend fun deleteProfile(): Result<Unit> = error("Not used")
    }

    private inner class FakePersonalMemoryRepository(
        private val profileRepo: FakeProfileRepository
    ) : PersonalMemoryRepository {
        val items = MutableStateFlow<List<ProfileMemoryItem>>(emptyList())
        private var nextId = 1L

        override fun observeApprovedActiveMemories(nowMillis: Long): Flow<List<ProfileMemoryItem>> =
            items.map { list -> list.filter { it.approvalStatus == MemoryApprovalStatus.APPROVED && it.supersededById == null } }

        override suspend fun getApprovedActiveMemories(nowMillis: Long): List<ProfileMemoryItem> {
            if (!profileRepo.state.value.memoryState.isMemoryEnabled) return emptyList()
            return items.value.filter { it.approvalStatus == MemoryApprovalStatus.APPROVED && it.supersededById == null }
        }

        override fun observePendingMemories(nowMillis: Long): Flow<List<ProfileMemoryItem>> =
            items.map { list -> list.filter { it.approvalStatus == MemoryApprovalStatus.PENDING_REVIEW } }

        override suspend fun getPendingMemories(nowMillis: Long): List<ProfileMemoryItem> =
            items.value.filter { it.approvalStatus == MemoryApprovalStatus.PENDING_REVIEW }

        override suspend fun saveManualMemory(
            category: MemoryCategory,
            title: String,
            content: String,
            tags: List<String>,
            expiresAtMillis: Long?,
            nowMillis: Long
        ): MemoryPersistenceResult {
            if (!profileRepo.state.value.memoryState.isMemoryEnabled) {
                return MemoryPersistenceResult.Disabled("MEMORY_DISABLED", "Memory is paused.")
            }
            val candidate = MemoryCandidate(
                category = category,
                title = title,
                content = content,
                approvalStatus = MemoryApprovalStatus.APPROVED,
                sourceType = MemorySourceType.MANUAL,
                tags = tags,
                expiresAtMillis = expiresAtMillis,
                createdAtMillis = nowMillis
            )
            when (val v = validator.validate(candidate, nowMillis)) {
                is MemoryValidationResult.BlockedSensitive ->
                    return MemoryPersistenceResult.BlockedSensitive(v.reasonCode, v.message)
                is MemoryValidationResult.ReviewRequired ->
                    return MemoryPersistenceResult.ReviewRequired(v.reasonCode, v.message)
                is MemoryValidationResult.InvalidInput ->
                    return MemoryPersistenceResult.Invalid(v.reasonCode, v.message)
                is MemoryValidationResult.Valid -> Unit
            }
            val dup = items.value.firstOrNull {
                it.approvalStatus == MemoryApprovalStatus.APPROVED &&
                    it.category == category &&
                    it.title.equals(title.trim(), ignoreCase = true)
            }
            if (dup != null) {
                return MemoryPersistenceResult.Duplicate(dup.id, "An identical active memory already exists.")
            }
            val saved = ProfileMemoryItem(
                id = nextId++,
                category = category,
                title = title.trim(),
                content = content.trim(),
                approvalStatus = MemoryApprovalStatus.APPROVED,
                sourceType = MemorySourceType.MANUAL,
                tags = tags.joinToString(",").takeIf { it.isNotBlank() },
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis
            )
            items.value = items.value + saved
            return MemoryPersistenceResult.Saved(saved)
        }

        override suspend fun saveExplicitChatMemory(candidate: MemoryCandidate, nowMillis: Long): MemoryPersistenceResult =
            saveManualMemory(candidate.category, candidate.title, candidate.content, candidate.tags, candidate.expiresAtMillis, nowMillis)

        override suspend fun savePendingSuggestion(candidate: MemoryCandidate, nowMillis: Long): MemoryPersistenceResult {
            val saved = ProfileMemoryItem(
                id = nextId++,
                category = candidate.category,
                title = candidate.title,
                content = candidate.content,
                approvalStatus = MemoryApprovalStatus.PENDING_REVIEW,
                sourceType = MemorySourceType.CONVERSATION_SUGGESTION,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis
            )
            items.value = items.value + saved
            return MemoryPersistenceResult.Saved(saved)
        }

        override suspend fun approvePendingMemory(memoryId: Long, nowMillis: Long, allowReplaceOnConflict: Boolean): MemoryPersistenceResult {
            val existing = items.value.firstOrNull { it.id == memoryId } ?: return MemoryPersistenceResult.NotFound(memoryId)
            val candidate = MemoryCandidate(
                category = existing.category,
                title = existing.title,
                content = existing.content,
                approvalStatus = MemoryApprovalStatus.APPROVED,
                sourceType = MemorySourceType.EXPLICIT_CHAT_COMMAND,
                createdAtMillis = existing.createdAtMillis
            )
            when (val v = validator.validate(candidate, nowMillis)) {
                is MemoryValidationResult.BlockedSensitive ->
                    return MemoryPersistenceResult.BlockedSensitive(v.reasonCode, v.message)
                is MemoryValidationResult.ReviewRequired ->
                    return MemoryPersistenceResult.ReviewRequired(v.reasonCode, v.message)
                is MemoryValidationResult.InvalidInput ->
                    return MemoryPersistenceResult.Invalid(v.reasonCode, v.message)
                is MemoryValidationResult.Valid -> Unit
            }
            val updated = existing.copy(approvalStatus = MemoryApprovalStatus.APPROVED, updatedAtMillis = nowMillis)
            items.value = items.value.map { if (it.id == memoryId) updated else it }
            return MemoryPersistenceResult.Saved(updated)
        }

        override suspend fun rejectPendingMemory(memoryId: Long, nowMillis: Long): MemoryPersistenceResult {
            val existing = items.value.firstOrNull { it.id == memoryId } ?: return MemoryPersistenceResult.NotFound(memoryId)
            val updated = existing.copy(approvalStatus = MemoryApprovalStatus.REJECTED, updatedAtMillis = nowMillis)
            items.value = items.value.map { if (it.id == memoryId) updated else it }
            return MemoryPersistenceResult.Saved(updated)
        }

        override suspend fun updateMemory(memoryId: Long, category: MemoryCategory, title: String, content: String, tags: List<String>, expiresAtMillis: Long?, nowMillis: Long): MemoryPersistenceResult {
            val existing = items.value.firstOrNull { it.id == memoryId } ?: return MemoryPersistenceResult.NotFound(memoryId)
            val updated = existing.copy(
                category = category,
                title = title,
                content = content,
                tags = tags.joinToString(",").takeIf { it.isNotBlank() },
                expiresAtMillis = expiresAtMillis,
                updatedAtMillis = nowMillis
            )
            items.value = items.value.map { if (it.id == memoryId) updated else it }
            return MemoryPersistenceResult.Saved(updated)
        }

        override suspend fun replaceMemory(oldMemoryId: Long, replacement: MemoryCandidate, nowMillis: Long): MemoryPersistenceResult = error("Not used")
        override suspend fun markMemoryUsed(memoryId: Long, usedAtMillis: Long) = Unit
        override suspend fun deleteMemory(memoryId: Long) {
            items.value = items.value.filterNot { it.id == memoryId }
        }
        override suspend fun clearAllMemories() {
            items.value = emptyList()
        }
        override suspend fun handleConversationDeleted(conversationId: Long) = Unit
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
    fun manualAddSearchCategoryFilterEditAndDeleteWork() = runTest(testDispatcher) {
        val profileRepo = FakeProfileRepository()
        val memRepo = FakePersonalMemoryRepository(profileRepo)
        val confirmation = MemoryConfirmationCoordinator(memRepo, timeoutScope = this)
        val vm = MemoryManagementViewModel(memRepo, profileRepo, confirmation, clockMillis = { 10_000L })
        val job = launch { vm.uiState.collect {} }
        runCurrent()

        vm.addManualMemory(MemoryCategory.PREFERENCES, "Code Style", "Prefer concise Kotlin", "kotlin,style")
        vm.addManualMemory(MemoryCategory.PERSONAL_CONTEXT, "Project", "Building TEJAS", "android")
        runCurrent()
        assertEquals(2, vm.uiState.value.approvedCount)

        vm.updateSearchQuery("Kotlin")
        runCurrent()
        assertEquals(1, vm.uiState.value.filteredApprovedMemories.size)

        vm.updateSearchQuery("")
        vm.selectCategory(MemoryCategory.PERSONAL_CONTEXT)
        runCurrent()
        assertEquals(listOf("Project"), vm.uiState.value.filteredApprovedMemories.map { it.title })

        val id = vm.uiState.value.filteredApprovedMemories.single().id
        vm.editMemory(id, MemoryCategory.PERSONAL_CONTEXT, "Project", "Building TEJAS offline", "android")
        runCurrent()
        assertEquals("Building TEJAS offline", vm.uiState.value.filteredApprovedMemories.single().content)

        vm.deleteMemory(id)
        runCurrent()
        assertEquals(1, vm.uiState.value.approvedCount)
        job.cancel()
    }

    @Test
    fun pendingApproveRejectAndSensitiveValidationWork() = runTest(testDispatcher) {
        val profileRepo = FakeProfileRepository()
        val memRepo = FakePersonalMemoryRepository(profileRepo)
        val confirmation = MemoryConfirmationCoordinator(memRepo, timeoutScope = this)
        val vm = MemoryManagementViewModel(memRepo, profileRepo, confirmation, clockMillis = { 10_000L })
        val job = launch { vm.uiState.collect {} }
        runCurrent()

        val p1 = (memRepo.savePendingSuggestion(
            MemoryCandidate(
                category = MemoryCategory.PREFERENCES,
                title = "Concise",
                content = "Prefers concise replies",
                approvalStatus = MemoryApprovalStatus.PENDING_REVIEW,
                sourceType = MemorySourceType.CONVERSATION_SUGGESTION,
                createdAtMillis = 1L
            ),
            10_000L
        ) as MemoryPersistenceResult.Saved).memory
        val p2 = (memRepo.savePendingSuggestion(
            MemoryCandidate(
                category = MemoryCategory.CUSTOM,
                title = "Secret",
                content = "My password is Password123!",
                approvalStatus = MemoryApprovalStatus.PENDING_REVIEW,
                sourceType = MemorySourceType.CONVERSATION_SUGGESTION,
                createdAtMillis = 2L
            ),
            10_000L
        ) as MemoryPersistenceResult.Saved).memory
        runCurrent()
        assertEquals(2, vm.uiState.value.pendingCount)
        assertEquals(0, vm.uiState.value.approvedCount)

        // Sensitive pending suggestion MUST NOT be approved silently.
        vm.approvePendingSuggestion(p2.id)
        runCurrent()
        assertNotNull(vm.uiState.value.errorMessage)
        assertEquals(0, vm.uiState.value.approvedCount)

        // Safe suggestion approves cleanly.
        vm.approvePendingSuggestion(p1.id)
        runCurrent()
        assertEquals(1, vm.uiState.value.approvedCount)

        // Rejecting persists rejected status.
        vm.rejectPendingSuggestion(p2.id)
        runCurrent()
        assertEquals(0, vm.uiState.value.pendingCount)
        assertEquals(MemoryApprovalStatus.REJECTED, memRepo.items.value.first { it.id == p2.id }.approvalStatus)
        job.cancel()
    }

    @Test
    fun togglesRemainIndependentAndClearAllCancelsConfirmationAndPreservesProfile() = runTest(testDispatcher) {
        val profileRepo = FakeProfileRepository()
        val memRepo = FakePersonalMemoryRepository(profileRepo)
        val confirmation = MemoryConfirmationCoordinator(memRepo, timeoutScope = this)
        val vm = MemoryManagementViewModel(memRepo, profileRepo, confirmation, clockMillis = { 10_000L })
        val job = launch { vm.uiState.collect {} }
        runCurrent()

        vm.addManualMemory(MemoryCategory.PREFERENCES, "Language", "Kotlin")
        runCurrent()

        // Disabling auto-extract does NOT disable approved retrieval.
        vm.setAutoExtractEnabled(false)
        runCurrent()
        assertFalse(vm.uiState.value.isAutoExtractEnabled)
        assertTrue(vm.uiState.value.isMemoryEnabled)
        assertEquals(1, memRepo.getApprovedActiveMemories(10_000L).size)

        // Disabling memory keeps items stored but stops retrieval & new writes.
        vm.setMemoryEnabled(false)
        runCurrent()
        assertEquals(0, memRepo.getApprovedActiveMemories(10_000L).size)
        assertEquals(1, vm.uiState.value.approvedCount)
        vm.addManualMemory(MemoryCategory.PREFERENCES, "Tone", "Direct")
        runCurrent()
        assertEquals(1, vm.uiState.value.approvedCount)

        // Clear All cancels active confirmation and clears memories while preserving profile identity.
        vm.setMemoryEnabled(true)
        runCurrent()
        confirmation.requestConfirmation(1L, 1L, MemoryConfirmationMode.TEXT, "I prefer dark mode")
        assertTrue(confirmation.state.value is MemoryConfirmationState.AwaitingConfirmation)

        vm.clearAllMemories()
        runCurrent()
        assertTrue(confirmation.state.value is MemoryConfirmationState.Cancelled)
        assertEquals(0, vm.uiState.value.approvedCount)
        assertEquals("Prem", profileRepo.state.value.fullName)
        job.cancel()
    }

    @Test
    fun editMemoryPreservesExpirationAndPendingApprovalStatus() = runTest(testDispatcher) {
        val profileRepo = FakeProfileRepository()
        val memRepo = FakePersonalMemoryRepository(profileRepo)
        val confirmation = MemoryConfirmationCoordinator(memRepo, timeoutScope = this)
        val vm = MemoryManagementViewModel(memRepo, profileRepo, confirmation, clockMillis = { 10_000L })
        val job = launch { vm.uiState.collect {} }
        runCurrent()

        val expiry = 999_999L
        val expiring = ProfileMemoryItem(
            id = 101L,
            category = MemoryCategory.IMPORTANT_DATES,
            title = "Conference",
            content = "Attend KotlinConf",
            approvalStatus = MemoryApprovalStatus.APPROVED,
            sourceType = MemorySourceType.MANUAL,
            expiresAtMillis = expiry,
            createdAtMillis = 1_000L,
            updatedAtMillis = 1_000L
        )
        val noExpiry = ProfileMemoryItem(
            id = 102L,
            category = MemoryCategory.PREFERENCES,
            title = "Tone",
            content = "Concise",
            approvalStatus = MemoryApprovalStatus.APPROVED,
            sourceType = MemorySourceType.MANUAL,
            expiresAtMillis = null,
            createdAtMillis = 1_000L,
            updatedAtMillis = 1_000L
        )
        val pending = ProfileMemoryItem(
            id = 103L,
            category = MemoryCategory.PERSONAL_CONTEXT,
            title = "Project",
            content = "TEJAS",
            approvalStatus = MemoryApprovalStatus.PENDING_REVIEW,
            sourceType = MemorySourceType.CONVERSATION_SUGGESTION,
            expiresAtMillis = expiry,
            createdAtMillis = 1_000L,
            updatedAtMillis = 1_000L
        )
        memRepo.items.value = listOf(expiring, noExpiry, pending)
        runCurrent()

        // Editing expiring approved memory preserves exact expiresAtMillis.
        vm.editMemory(101L, MemoryCategory.IMPORTANT_DATES, "Conference", "Attend KotlinConf 2027", "kotlin")
        runCurrent()
        assertEquals(expiry, memRepo.items.value.first { it.id == 101L }.expiresAtMillis)

        // Editing non-expiring memory keeps expiresAtMillis null.
        vm.editMemory(102L, MemoryCategory.PREFERENCES, "Tone", "Direct and concise")
        runCurrent()
        assertEquals(null, memRepo.items.value.first { it.id == 102L }.expiresAtMillis)

        // Editing pending suggestion preserves PENDING_REVIEW and expiresAtMillis.
        vm.editMemory(103L, MemoryCategory.PERSONAL_CONTEXT, "Project", "TEJAS offline AI")
        runCurrent()
        val updatedPending = memRepo.items.value.first { it.id == 103L }
        assertEquals(MemoryApprovalStatus.PENDING_REVIEW, updatedPending.approvalStatus)
        assertEquals(expiry, updatedPending.expiresAtMillis)
        job.cancel()
    }
}

