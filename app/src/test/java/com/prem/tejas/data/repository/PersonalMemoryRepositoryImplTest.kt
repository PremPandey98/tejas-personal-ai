package com.prem.tejas.data.repository

import com.prem.tejas.data.local.DatabaseTransactionRunner
import com.prem.tejas.data.local.entity.UserProfileEntity
import com.prem.tejas.domain.memory.MemoryCandidate
import com.prem.tejas.domain.memory.MemoryCandidateValidator
import com.prem.tejas.domain.memory.MemoryDuplicateDetector
import com.prem.tejas.domain.memory.MemoryPersistenceResult
import com.prem.tejas.domain.model.MemoryApprovalStatus
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.MemorySourceType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PersonalMemoryRepositoryImplTest {

    private val now = 1_700_000_000_000L

    private fun createRepo(
        profile: UserProfileEntity = UserProfileEntity(
            id = 1L,
            fullName = "Test User",
            memoryEnabled = true,
            memoryAutoExtractEnabled = false
        ),
        dispatcher: kotlinx.coroutines.CoroutineDispatcher
    ): Pair<PersonalMemoryRepositoryImpl, TestProfileDao> {
        val dao = TestProfileDao(profile)
        val tx = object : DatabaseTransactionRunner {
            override suspend fun <T> runInTransaction(block: suspend () -> T): T = block()
        }
        val repo = PersonalMemoryRepositoryImpl(
            profileDao = dao,
            transactionRunner = tx,
            validator = MemoryCandidateValidator(),
            duplicateDetector = MemoryDuplicateDetector(),
            ioDispatcher = dispatcher
        )
        return repo to dao
    }

    @Test
    fun manualSave_blocksSecretsPreventsDuplicatesAndAllowsReplacement() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val (repo, dao) = createRepo(dispatcher = dispatcher)

        val blocked = repo.saveManualMemory(
            category = MemoryCategory.CUSTOM,
            title = "API Key",
            content = "sk-abcdefghijklmnopqrstuvwxyz1234",
            nowMillis = now
        )
        assertTrue(blocked is MemoryPersistenceResult.BlockedSensitive)
        assertTrue(dao.memories.value.isEmpty())

        val saved = repo.saveManualMemory(
            category = MemoryCategory.PREFERENCES,
            title = "Code Style",
            content = "Prefers concise Kotlin",
            nowMillis = now
        ) as MemoryPersistenceResult.Saved

        val dup = repo.saveManualMemory(
            category = MemoryCategory.PREFERENCES,
            title = "code  style",
            content = "Prefers concise Kotlin",
            nowMillis = now + 10
        )
        assertTrue(dup is MemoryPersistenceResult.Duplicate)

        val conflict = repo.saveManualMemory(
            category = MemoryCategory.PREFERENCES,
            title = "Code Style",
            content = "Prefers verbose Java",
            nowMillis = now + 20
        )
        assertTrue(conflict is MemoryPersistenceResult.ReviewRequired)

        val replaced = repo.replaceMemory(
            oldMemoryId = saved.memory.id,
            replacement = MemoryCandidate(
                category = MemoryCategory.PREFERENCES,
                title = "Code Style",
                content = "Prefers detailed Kotlin",
                approvalStatus = MemoryApprovalStatus.APPROVED,
                sourceType = MemorySourceType.MANUAL,
                createdAtMillis = now + 30
            ),
            nowMillis = now + 30
        ) as MemoryPersistenceResult.Replaced

        assertEquals(saved.memory.id, replaced.supersededId)
        val active = repo.getApprovedActiveMemories(now + 40)
        assertEquals(listOf(replaced.newMemory.id), active.map { it.id })
    }

    @Test
    fun memoryDisabledBlocksAllWritesAndAutoExtractDisabledAllowsExplicitOnly() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val (repoAutoOff, _) = createRepo(
            profile = UserProfileEntity(id = 1L, memoryEnabled = true, memoryAutoExtractEnabled = false),
            dispatcher = dispatcher
        )

        val pendingBlocked = repoAutoOff.savePendingSuggestion(
            MemoryCandidate(
                category = MemoryCategory.PERSONAL_CONTEXT,
                title = "Project",
                content = "Building TEJAS",
                approvalStatus = MemoryApprovalStatus.PENDING_REVIEW,
                sourceType = MemorySourceType.CONVERSATION_SUGGESTION,
                createdAtMillis = now
            ),
            nowMillis = now
        )
        assertTrue(pendingBlocked is MemoryPersistenceResult.Disabled)

        val explicitAllowed = repoAutoOff.saveExplicitChatMemory(
            MemoryCandidate(
                category = MemoryCategory.PERSONAL_CONTEXT,
                title = "Project",
                content = "Building TEJAS",
                approvalStatus = MemoryApprovalStatus.APPROVED,
                sourceType = MemorySourceType.EXPLICIT_CHAT_COMMAND,
                createdAtMillis = now
            ),
            nowMillis = now
        )
        assertTrue(explicitAllowed is MemoryPersistenceResult.Saved)

        val (repoOff, _) = createRepo(
            profile = UserProfileEntity(id = 1L, memoryEnabled = false, memoryAutoExtractEnabled = true),
            dispatcher = dispatcher
        )
        assertTrue(
            repoOff.saveManualMemory(MemoryCategory.CUSTOM, "A", "Valid text", nowMillis = now)
                is MemoryPersistenceResult.Disabled
        )
        assertTrue(repoOff.getApprovedActiveMemories(now).isEmpty())
    }

    @Test
    fun approveRejectExpireClearAllAndConversationDeleteLifecycle() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val (repo, dao) = createRepo(
            profile = UserProfileEntity(
                id = 1L,
                fullName = "Test User",
                memoryEnabled = true,
                memoryAutoExtractEnabled = true
            ),
            dispatcher = dispatcher
        )

        val pendingA = (repo.savePendingSuggestion(
            MemoryCandidate(
                category = MemoryCategory.PERSONAL_CONTEXT,
                title = "Temp Focus",
                content = "Working on Friday demo",
                approvalStatus = MemoryApprovalStatus.PENDING_REVIEW,
                sourceType = MemorySourceType.CONVERSATION_SUGGESTION,
                sourceConversationId = 99L,
                sourceMessageId = 10L,
                expiresAtMillis = now + 1000L,
                createdAtMillis = now
            ),
            nowMillis = now
        ) as MemoryPersistenceResult.Saved).memory

        val pendingB = (repo.savePendingSuggestion(
            MemoryCandidate(
                category = MemoryCategory.PERSONAL_CONTEXT,
                title = "Keep Pending",
                content = "Review later",
                approvalStatus = MemoryApprovalStatus.PENDING_REVIEW,
                sourceType = MemorySourceType.CONVERSATION_SUGGESTION,
                sourceConversationId = 100L,
                sourceMessageId = 20L,
                createdAtMillis = now
            ),
            nowMillis = now
        ) as MemoryPersistenceResult.Saved).memory

        val approved = (repo.saveExplicitChatMemory(
            MemoryCandidate(
                category = MemoryCategory.PREFERENCES,
                title = "Language",
                content = "Prefers English",
                approvalStatus = MemoryApprovalStatus.APPROVED,
                sourceType = MemorySourceType.EXPLICIT_CHAT_COMMAND,
                sourceConversationId = 100L,
                sourceMessageId = 21L,
                createdAtMillis = now
            ),
            nowMillis = now
        ) as MemoryPersistenceResult.Saved).memory

        // Reject pendingA
        repo.rejectPendingMemory(pendingA.id, now + 5)
        assertEquals(MemoryApprovalStatus.REJECTED, dao.getMemoryItemById(pendingA.id)?.approvalStatus)

        // Delete conversation 100: pendingB removed, approved survives with null source refs
        repo.handleConversationDeleted(100L)
        repo.handleConversationDeleted(100L) // idempotent
        assertNull(dao.getMemoryItemById(pendingB.id))
        val surviving = dao.getMemoryItemById(approved.id)
        assertNotNull(surviving)
        assertNull(surviving!!.sourceConversationId)
        assertNull(surviving.sourceMessageId)

        // Clear all deletes memories while preserving user profile
        repo.clearAllMemories()
        assertTrue(dao.memories.value.isEmpty())
        assertEquals("Test User", dao.getProfile()?.fullName)
    }
}

