package com.prem.tejas.data.repository

import com.prem.tejas.data.local.dao.ProfileDao
import com.prem.tejas.data.local.entity.ProfileEntryEntity
import com.prem.tejas.data.local.entity.ProfileLearningMethodEntity
import com.prem.tejas.data.local.entity.ProfileMemoryEntity
import com.prem.tejas.data.local.entity.UserProfileEntity
import com.prem.tejas.data.profile.PrivateProfilePhotoStorageManager
import com.prem.tejas.domain.model.AiPersonalizationPreferences
import com.prem.tejas.domain.model.AssistantPersonality
import com.prem.tejas.domain.model.CommunicationStyle
import com.prem.tejas.domain.model.LearningMethod
import com.prem.tejas.domain.model.MemoryApprovalStatus
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.ProactivityLevel
import com.prem.tejas.domain.model.ProfileEntryCategory
import com.prem.tejas.domain.model.ProfileField
import com.prem.tejas.domain.model.ResponseLength
import com.prem.tejas.domain.model.TechnicalKnowledgeLevel
import com.prem.tejas.domain.model.UserProfile
import com.prem.tejas.domain.model.UserProfileDraft
import com.prem.tejas.domain.model.VoiceInteractionMode
import com.prem.tejas.domain.model.VoiceResponsePace
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileRepositoryImplTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class InMemoryProfileDao : ProfileDao {
        private val state = MutableStateFlow<UserProfileEntity?>(
            UserProfileEntity(id = UserProfile.SINGLE_PROFILE_ID)
        )
        private val entriesState = MutableStateFlow<List<ProfileEntryEntity>>(emptyList())
        private val methodsState = MutableStateFlow<List<ProfileLearningMethodEntity>>(emptyList())
        private val memoriesState = MutableStateFlow<List<ProfileMemoryEntity>>(emptyList())
        private var nextEntryId = 1L
        private var nextMemoryId = 1L

        override fun observeProfile(id: Long): Flow<UserProfileEntity?> = state

        override suspend fun getProfile(id: Long): UserProfileEntity? = state.value

        override suspend fun upsert(entity: UserProfileEntity) {
            state.value = entity
        }

        override suspend fun deleteProfile(id: Long) {
            state.value = null
            entriesState.value = emptyList()
            methodsState.value = emptyList()
            memoriesState.value = emptyList()
        }

        override fun observeEntries(profileId: Long): Flow<List<ProfileEntryEntity>> = entriesState

        override suspend fun getEntries(profileId: Long): List<ProfileEntryEntity> =
            entriesState.value

        override suspend fun getEntryById(entryId: Long): ProfileEntryEntity? =
            entriesState.value.firstOrNull { it.id == entryId }

        override suspend fun findEntryByNormalizedValue(
            profileId: Long,
            category: ProfileEntryCategory,
            normalizedValue: String
        ): ProfileEntryEntity? = entriesState.value.firstOrNull {
            it.profileId == profileId &&
                it.category == category &&
                it.normalizedValue == normalizedValue
        }

        override suspend fun insertEntry(entry: ProfileEntryEntity): Long {
            val id = nextEntryId++
            entriesState.value = entriesState.value + entry.copy(id = id)
            return id
        }

        override suspend fun updateEntry(entry: ProfileEntryEntity) {
            entriesState.value = entriesState.value.map { if (it.id == entry.id) entry else it }
        }

        override suspend fun deleteEntryById(entryId: Long) {
            entriesState.value = entriesState.value.filterNot { it.id == entryId }
        }

        override fun observeLearningMethods(
            profileId: Long
        ): Flow<List<ProfileLearningMethodEntity>> = methodsState

        override suspend fun getLearningMethods(
            profileId: Long
        ): List<ProfileLearningMethodEntity> = methodsState.value

        override suspend fun insertLearningMethod(entity: ProfileLearningMethodEntity) {
            if (methodsState.value.none { it.profileId == entity.profileId && it.method == entity.method }) {
                methodsState.value = methodsState.value + entity
            }
        }

        override suspend fun deleteLearningMethod(profileId: Long, method: LearningMethod) {
            methodsState.value = methodsState.value.filterNot {
                it.profileId == profileId && it.method == method
            }
        }

        override fun observeMemoryItems(profileId: Long): Flow<List<ProfileMemoryEntity>> =
            memoriesState

        override suspend fun getMemoryItems(profileId: Long): List<ProfileMemoryEntity> =
            memoriesState.value

        override suspend fun getMemoryItemById(memoryId: Long): ProfileMemoryEntity? =
            memoriesState.value.firstOrNull { it.id == memoryId }

        override suspend fun findMemoryByNormalizedTitle(
            profileId: Long,
            category: MemoryCategory,
            normalizedTitle: String
        ): ProfileMemoryEntity? = memoriesState.value.firstOrNull {
            it.profileId == profileId &&
                it.category == category &&
                it.normalizedTitle == normalizedTitle &&
                it.approvalStatus == MemoryApprovalStatus.APPROVED &&
                it.supersededById == null
        }

        override fun observeApprovedActiveMemories(
            nowMillis: Long,
            profileId: Long
        ): Flow<List<ProfileMemoryEntity>> = kotlinx.coroutines.flow.flowOf(
            memoriesState.value.filter {
                it.profileId == profileId &&
                    it.approvalStatus == MemoryApprovalStatus.APPROVED &&
                    it.supersededById == null &&
                    (it.expiresAtMillis == null || it.expiresAtMillis > nowMillis)
            }
        )

        override suspend fun getApprovedActiveMemories(
            nowMillis: Long,
            profileId: Long
        ): List<ProfileMemoryEntity> = memoriesState.value.filter {
            it.profileId == profileId &&
                it.approvalStatus == MemoryApprovalStatus.APPROVED &&
                it.supersededById == null &&
                (it.expiresAtMillis == null || it.expiresAtMillis > nowMillis)
        }

        override fun observePendingMemories(
            nowMillis: Long,
            profileId: Long
        ): Flow<List<ProfileMemoryEntity>> = kotlinx.coroutines.flow.flowOf(
            memoriesState.value.filter {
                it.profileId == profileId &&
                    it.approvalStatus == MemoryApprovalStatus.PENDING_REVIEW &&
                    it.supersededById == null &&
                    (it.expiresAtMillis == null || it.expiresAtMillis > nowMillis)
            }
        )

        override suspend fun getPendingMemories(
            nowMillis: Long,
            profileId: Long
        ): List<ProfileMemoryEntity> = memoriesState.value.filter {
            it.profileId == profileId &&
                it.approvalStatus == MemoryApprovalStatus.PENDING_REVIEW &&
                it.supersededById == null &&
                (it.expiresAtMillis == null || it.expiresAtMillis > nowMillis)
        }

        override suspend fun updateMemoryApprovalStatus(
            memoryId: Long,
            status: MemoryApprovalStatus,
            updatedAtMillis: Long
        ): Int {
            var count = 0
            memoriesState.value = memoriesState.value.map {
                if (it.id == memoryId) {
                    count++
                    it.copy(approvalStatus = status, updatedAtMillis = updatedAtMillis)
                } else it
            }
            return count
        }

        override suspend fun updateMemoryLastUsedAt(memoryId: Long, usedAtMillis: Long): Int {
            var count = 0
            memoriesState.value = memoriesState.value.map {
                if (it.id == memoryId) {
                    count++
                    it.copy(lastUsedAtMillis = usedAtMillis)
                } else it
            }
            return count
        }

        override suspend fun markMemorySuperseded(
            oldMemoryId: Long,
            replacementId: Long,
            updatedAtMillis: Long
        ): Int {
            var count = 0
            memoriesState.value = memoriesState.value.map {
                if (it.id == oldMemoryId) {
                    count++
                    it.copy(supersededById = replacementId, updatedAtMillis = updatedAtMillis)
                } else it
            }
            return count
        }

        override suspend fun deletePendingMemoriesForConversation(conversationId: Long): Int {
            val before = memoriesState.value.size
            memoriesState.value = memoriesState.value.filterNot {
                it.sourceConversationId == conversationId &&
                    it.approvalStatus == MemoryApprovalStatus.PENDING_REVIEW
            }
            return before - memoriesState.value.size
        }

        override suspend fun clearSourceRefsForConversation(conversationId: Long): Int {
            var count = 0
            memoriesState.value = memoriesState.value.map {
                if (it.sourceConversationId == conversationId &&
                    it.approvalStatus != MemoryApprovalStatus.PENDING_REVIEW
                ) {
                    count++
                    it.copy(sourceConversationId = null, sourceMessageId = null)
                } else it
            }
            return count
        }

        override suspend fun insertMemoryItem(entity: ProfileMemoryEntity): Long {
            val id = nextMemoryId++
            memoriesState.value = listOf(entity.copy(id = id)) + memoriesState.value
            return id
        }

        override suspend fun updateMemoryItem(entity: ProfileMemoryEntity) {
            memoriesState.value = memoriesState.value.map { if (it.id == entity.id) entity else it }
        }

        override suspend fun deleteMemoryItemById(memoryId: Long) {
            memoriesState.value = memoriesState.value.filterNot { it.id == memoryId }
        }

        override suspend fun clearAllMemoryItems(profileId: Long) {
            memoriesState.value = memoriesState.value.filterNot { it.profileId == profileId }
        }
    }

    private fun createStorage(streams: Map<String, ByteArray>): PrivateProfilePhotoStorageManager {
        val dir = tempFolder.newFolder("profile_photos")
        return PrivateProfilePhotoStorageManager(
            profileDir = dir,
            openStream = { uri -> streams[uri]?.let(::ByteArrayInputStream) },
            imageValidator = { file -> file.length() > 0L }
        )
    }

    @Test
    fun `initial profile is completely empty`() = runTest {
        val dao = InMemoryProfileDao()
        val repo = ProfileRepositoryImpl(dao, createStorage(emptyMap()), UnconfinedTestDispatcher(testScheduler))

        val initial = repo.observeProfile().first()
        assertNotNull(initial)
        assertTrue(initial!!.isEmpty)
        assertNull(initial.fullName)
        assertNull(initial.nickname)
        assertNull(initial.photoPath)
    }

    @Test
    fun `save edit persist across repo recreation and keep optional fields empty`() = runTest {
        val dao = InMemoryProfileDao()
        val storage = createStorage(emptyMap())
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val repo1 = ProfileRepositoryImpl(dao, storage, dispatcher)

        val created = repo1.saveProfile(
            UserProfileDraft(
                fullName = "Jordan Lee",
                nickname = "Jord",
                occupation = "Researcher",
                aboutMe = "Loves local-first software."
            )
        ).getOrThrow()

        assertEquals("Jordan Lee", created.fullName)
        assertEquals("Jord", created.nickname)
        assertNull(created.gender)
        assertNull(created.location)
        assertNull(created.email)
        assertNull(created.phoneNumber)

        val edited = repo1.saveProfile(
            UserProfileDraft(
                fullName = "Jordan M. Lee",
                nickname = "Jord",
                occupation = "Architect",
                aboutMe = "Updated bio."
            )
        ).getOrThrow()
        assertEquals("Jordan M. Lee", edited.fullName)

        // Recreate repository with same DAO
        val repo2 = ProfileRepositoryImpl(dao, storage, dispatcher)
        val reloaded = repo2.getProfile()
        assertEquals("Jordan M. Lee", reloaded?.fullName)
        assertEquals("Architect", reloaded?.occupation)
        assertNull(reloaded?.email)
    }

    @Test
    fun `photo save replace remove and profile deletion clean private files safely`() = runTest {
        val dao = InMemoryProfileDao()
        val storage = createStorage(
            mapOf(
                "content://picker/1" to byteArrayOf(1, 2, 3, 4),
                "content://picker/2" to byteArrayOf(5, 6, 7, 8)
            )
        )
        val repo = ProfileRepositoryImpl(dao, storage, UnconfinedTestDispatcher(testScheduler))

        val withPhoto1 = repo.saveProfilePhoto("content://picker/1").getOrThrow()
        val path1 = withPhoto1.photoPath
        assertNotNull(path1)
        assertTrue(File(path1!!).exists())

        val withPhoto2 = repo.saveProfilePhoto("content://picker/2").getOrThrow()
        val path2 = withPhoto2.photoPath
        assertNotNull(path2)
        assertTrue(File(path2!!).exists())
        assertFalse(File(path1).exists())

        // Invalid URI fails gracefully and preserves existing photo
        val badResult = repo.saveProfilePhoto("content://picker/missing")
        assertTrue(badResult.isFailure)
        assertTrue(File(path2).exists())

        // Delete profile clears DB record and removes private photo
        repo.deleteProfile().getOrThrow()
        assertNull(repo.getProfile())
        assertFalse(File(path2).exists())
    }

    @Test
    fun `clearField removes only targeted field`() = runTest {
        val dao = InMemoryProfileDao()
        val repo = ProfileRepositoryImpl(dao, createStorage(emptyMap()), UnconfinedTestDispatcher(testScheduler))
        repo.saveProfile(
            UserProfileDraft(fullName = "Sam", nickname = "Sammy", location = "Pune")
        ).getOrThrow()

        val afterClear = repo.clearField(ProfileField.LOCATION).getOrThrow()
        assertEquals("Sam", afterClear.fullName)
        assertEquals("Sammy", afterClear.nickname)
        assertNull(afterClear.location)
    }

    @Test
    fun `ai personalization defaults to null and persists across repo recreation`() = runTest {
        val dao = InMemoryProfileDao()
        val storage = createStorage(emptyMap())
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val repo1 = ProfileRepositoryImpl(dao, storage, dispatcher)

        val initial = repo1.getProfile()!!
        assertTrue(initial.aiPersonalization.isEmpty)
        assertNull(initial.aiPersonalization.preferredLanguageCode)
        assertNull(initial.aiPersonalization.communicationStyle)

        repo1.saveProfile(UserProfileDraft(fullName = "Aarav")).getOrThrow()
        val updated = repo1.updateAiPersonalization(
            AiPersonalizationPreferences(
                preferredLanguageCode = "hi",
                communicationStyle = CommunicationStyle.FRIENDLY,
                personality = AssistantPersonality.CALM_ADVISOR,
                responseLength = ResponseLength.SHORT,
                preferStepByStepExplanations = true,
                technicalKnowledgeLevel = TechnicalKnowledgeLevel.INTERMEDIATE,
                voiceInteractionMode = VoiceInteractionMode.PUSH_TO_TALK,
                voiceAutoReadResponses = false,
                voiceResponsePace = VoiceResponsePace.NORMAL,
                proactivityLevel = ProactivityLevel.BALANCED
            )
        ).getOrThrow()

        assertEquals("Aarav", updated.fullName)
        assertEquals("hi", updated.aiPersonalization.preferredLanguageCode)
        assertEquals(CommunicationStyle.FRIENDLY, updated.aiPersonalization.communicationStyle)
        assertEquals(true, updated.aiPersonalization.preferStepByStepExplanations)
        assertEquals(false, updated.aiPersonalization.voiceAutoReadResponses)

        // Updating P1 profile must preserve P2 AI personalization
        val afterP1Edit = repo1.saveProfile(UserProfileDraft(fullName = "Aarav Sharma")).getOrThrow()
        assertEquals("Aarav Sharma", afterP1Edit.fullName)
        assertEquals(AssistantPersonality.CALM_ADVISOR, afterP1Edit.aiPersonalization.personality)

        // Recreate repository (simulates app restart)
        val repo2 = ProfileRepositoryImpl(dao, storage, dispatcher)
        val reloaded = repo2.getProfile()!!
        assertEquals("hi", reloaded.aiPersonalization.preferredLanguageCode)
        assertEquals(ProactivityLevel.BALANCED, reloaded.aiPersonalization.proactivityLevel)

        // Clearing AI preferences keeps P1 data intact
        val afterReset = repo2.clearAiPersonalization().getOrThrow()
        assertTrue(afterReset.aiPersonalization.isEmpty)
        assertEquals("Aarav Sharma", afterReset.fullName)
    }

    @Test
    fun `invalid preferred language fails without overwriting stored preferences`() = runTest {
        val dao = InMemoryProfileDao()
        val repo = ProfileRepositoryImpl(dao, createStorage(emptyMap()), UnconfinedTestDispatcher(testScheduler))
        repo.updateAiPersonalization(
            AiPersonalizationPreferences(preferredLanguageCode = "en")
        ).getOrThrow()

        val result = repo.updateAiPersonalization(
            AiPersonalizationPreferences(preferredLanguageCode = "zz-unknown")
        )
        assertTrue(result.isFailure)
        assertEquals("en", repo.getProfile()?.aiPersonalization?.preferredLanguageCode)
    }

    @Test
    fun `p3 entries prevent duplicates support edit remove and persist across restart`() = runTest {
        val dao = InMemoryProfileDao()
        val storage = createStorage(emptyMap())
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val repo1 = ProfileRepositoryImpl(dao, storage, dispatcher)

        // Add interest, skill, subject
        val afterAdd = repo1.addProfileEntry(ProfileEntryCategory.INTEREST_HOBBY, "  Chess  ").getOrThrow()
        assertEquals(1, afterAdd.personalInterests.entriesFor(ProfileEntryCategory.INTEREST_HOBBY).size)
        val chessEntry = afterAdd.personalInterests.entriesFor(ProfileEntryCategory.INTEREST_HOBBY).first()
        assertEquals("Chess", chessEntry.value)

        // Duplicate prevention (case & whitespace insensitive)
        val dupResult = repo1.addProfileEntry(ProfileEntryCategory.INTEREST_HOBBY, "chess")
        assertTrue(dupResult.isFailure)

        // Same value allowed in a different category
        repo1.addProfileEntry(ProfileEntryCategory.FAVORITE_TOPIC, "Chess").getOrThrow()

        // Edit entry
        val afterEdit = repo1.updateProfileEntry(chessEntry.id, "Speed Chess").getOrThrow()
        assertEquals(
            "Speed Chess",
            afterEdit.personalInterests.entriesFor(ProfileEntryCategory.INTEREST_HOBBY).first().value
        )

        // Career overview + learning methods
        repo1.updateCareerOverview("Android Engineer", "Build local-first intelligence").getOrThrow()
        repo1.toggleLearningMethod(LearningMethod.PROJECT_BASED_LEARNING).getOrThrow()
        repo1.toggleLearningMethod(LearningMethod.READING).getOrThrow()
        repo1.toggleLearningMethod(LearningMethod.READING).getOrThrow() // untoggle

        // Recreate repository (simulates app restart)
        val repo2 = ProfileRepositoryImpl(dao, storage, dispatcher)
        val reloaded = repo2.getProfile()!!
        assertEquals("Android Engineer", reloaded.careerPreferences.currentProfession)
        assertEquals("Build local-first intelligence", reloaded.careerPreferences.careerDirection)
        assertEquals(setOf(LearningMethod.PROJECT_BASED_LEARNING), reloaded.learningPreferences.preferredMethods)
        assertEquals(1, reloaded.personalInterests.entriesFor(ProfileEntryCategory.INTEREST_HOBBY).size)

        // Remove entry
        val afterRemove = repo2.removeProfileEntry(chessEntry.id).getOrThrow()
        assertTrue(afterRemove.personalInterests.entriesFor(ProfileEntryCategory.INTEREST_HOBBY).isEmpty())
    }

    @Test
    fun `p4 memory crud duplicate handling pause behavior and clear all preserve p1 p2 p3`() = runTest {
        val dao = InMemoryProfileDao()
        val storage = createStorage(emptyMap())
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val repo1 = ProfileRepositoryImpl(dao, storage, dispatcher)

        // Seed P1, P2, P3
        repo1.saveProfile(UserProfileDraft(fullName = "Prem")).getOrThrow()
        repo1.updateAiPersonalization(AiPersonalizationPreferences(preferredLanguageCode = "en")).getOrThrow()
        repo1.addProfileEntry(ProfileEntryCategory.INTEREST_HOBBY, "Chess").getOrThrow()

        // Create memory items
        val added = repo1.addMemoryItem(
            MemoryCategory.PREFERENCES,
            "Coffee",
            "Prefers black coffee without sugar"
        ).getOrThrow()
        assertTrue(added.memoryState.isMemoryEnabled)
        assertEquals(1, added.memoryState.count)
        val memId = added.memoryState.items.first().id

        // Duplicate prevention in same category
        assertTrue(
            repo1.addMemoryItem(MemoryCategory.PREFERENCES, "  coffee ", "Duplicate").isFailure
        )

        // Update memory
        val edited = repo1.updateMemoryItem(
            memId,
            MemoryCategory.PERSONAL_CONTEXT,
            "Morning Routine",
            "Prefers black coffee at 7 AM"
        ).getOrThrow()
        assertEquals("Morning Routine", edited.memoryState.items.first().title)
        assertEquals(MemoryCategory.PERSONAL_CONTEXT, edited.memoryState.items.first().category)

        // Disable memory -> blocks add & edit, preserves existing items
        val paused = repo1.setMemoryEnabled(false).getOrThrow()
        assertFalse(paused.memoryState.isMemoryEnabled)
        assertEquals(1, paused.memoryState.count)
        assertTrue(repo1.addMemoryItem(MemoryCategory.CUSTOM, "Blocked", "Should fail").isFailure)
        assertTrue(repo1.updateMemoryItem(memId, MemoryCategory.CUSTOM, "Blocked", "Should fail").isFailure)

        // Re-enable memory and add a second item, verify persistence across repo recreation
        repo1.setMemoryEnabled(true).getOrThrow()
        repo1.addMemoryItem(MemoryCategory.IMPORTANT_DATES, "Launch Day", "December 12").getOrThrow()

        val repo2 = ProfileRepositoryImpl(dao, storage, dispatcher)
        val reloaded = repo2.getProfile()!!
        assertEquals(2, reloaded.memoryState.count)

        // Delete single item
        val afterDelete = repo2.deleteMemoryItem(memId).getOrThrow()
        assertEquals(1, afterDelete.memoryState.count)

        // Clear all memories -> removes remaining memories, preserves P1/P2/P3
        val afterClearAll = repo2.clearAllMemories().getOrThrow()
        assertTrue(afterClearAll.memoryState.isEmpty)
        assertEquals("Prem", afterClearAll.fullName)
        assertEquals("en", afterClearAll.aiPersonalization.preferredLanguageCode)
        assertEquals(1, afterClearAll.personalInterests.entries.size)
    }

    @Test
    fun p4ManualMemoryRejectsBlockedAndReviewRequiredVerdicts() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val dao = InMemoryProfileDao()
        val storage = createStorage(emptyMap())
        val repo = ProfileRepositoryImpl(dao, storage, dispatcher)

        val safeAdded = repo.addMemoryItem(
            MemoryCategory.PREFERENCES,
            "Build Target",
            "Target Android API 36 with 2048 context"
        ).getOrThrow()
        val memId = safeAdded.memoryState.items.first().id

        // addMemoryItem rejects BLOCKED_SENSITIVE and REVIEW_REQUIRED without echoing secrets
        val addSecret = repo.addMemoryItem(MemoryCategory.CUSTOM, "UPI", "My UPI PIN 1234")
        assertTrue(addSecret.isFailure)
        assertFalse(addSecret.exceptionOrNull()?.message.orEmpty().contains("1234"))

        val addReview = repo.addMemoryItem(
            MemoryCategory.PERSONAL_CONTEXT,
            "Health",
            "I was diagnosed with asthma"
        )
        assertTrue(addReview.isFailure)

        // updateMemoryItem rejects BLOCKED_SENSITIVE and REVIEW_REQUIRED and leaves existing item intact
        val updateSecret = repo.updateMemoryItem(
            memId,
            MemoryCategory.CUSTOM,
            "Tax",
            "abcde1234f"
        )
        assertTrue(updateSecret.isFailure)
        assertFalse(updateSecret.exceptionOrNull()?.message.orEmpty().contains("abcde1234f"))

        val updateReview = repo.updateMemoryItem(
            memId,
            MemoryCategory.PERSONAL_CONTEXT,
            "Legal",
            "My court hearing is next Tuesday"
        )
        assertTrue(updateReview.isFailure)

        // Safe update still succeeds
        val safeUpdated = repo.updateMemoryItem(
            memId,
            MemoryCategory.PREFERENCES,
            "Build Target",
            "Target Android API 36 with 4096 context"
        ).getOrThrow()
        assertEquals("Target Android API 36 with 4096 context", safeUpdated.memoryState.items.first().content)
        assertEquals(1, safeUpdated.memoryState.count)
    }
}

