package com.prem.tejas.domain.memory

import com.prem.tejas.domain.model.MemoryApprovalStatus
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.MemorySourceType
import com.prem.tejas.domain.model.ProfileMemoryItem
import com.prem.tejas.domain.model.UserProfile
import com.prem.tejas.domain.repository.PersonalMemoryRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MemoryConfirmationCoordinatorTest {

    private class FakePersonalMemoryRepository : PersonalMemoryRepository {
        var memoryEnabled: Boolean = true
        var autoExtractEnabled: Boolean = true
        var saveExplicitCalls: Int = 0
        val savedItems = mutableListOf<ProfileMemoryItem>()
        private var nextId = 1L

        override fun observeApprovedActiveMemories(nowMillis: Long): Flow<List<ProfileMemoryItem>> =
            MutableStateFlow(savedItems.filter { it.approvalStatus == MemoryApprovalStatus.APPROVED })

        override suspend fun getApprovedActiveMemories(nowMillis: Long): List<ProfileMemoryItem> =
            savedItems.filter { it.approvalStatus == MemoryApprovalStatus.APPROVED }

        override fun observePendingMemories(nowMillis: Long): Flow<List<ProfileMemoryItem>> =
            MutableStateFlow(savedItems.filter { it.approvalStatus == MemoryApprovalStatus.PENDING_REVIEW })

        override suspend fun getPendingMemories(nowMillis: Long): List<ProfileMemoryItem> =
            savedItems.filter { it.approvalStatus == MemoryApprovalStatus.PENDING_REVIEW }

        override suspend fun saveManualMemory(
            category: MemoryCategory,
            title: String,
            content: String,
            tags: List<String>,
            expiresAtMillis: Long?,
            nowMillis: Long
        ): MemoryPersistenceResult = error("Not used")

        override suspend fun saveExplicitChatMemory(
            candidate: MemoryCandidate,
            nowMillis: Long
        ): MemoryPersistenceResult {
            saveExplicitCalls++
            if (!memoryEnabled) {
                return MemoryPersistenceResult.Disabled(
                    reasonCode = "MEMORY_DISABLED",
                    message = "Memory is paused."
                )
            }
            val item = ProfileMemoryItem(
                id = nextId++,
                category = candidate.category,
                title = candidate.title,
                content = candidate.content,
                approvalStatus = MemoryApprovalStatus.APPROVED,
                sourceType = MemorySourceType.EXPLICIT_CHAT_COMMAND,
                sourceConversationId = candidate.sourceConversationId,
                sourceMessageId = candidate.sourceMessageId,
                confidence = candidate.confidence,
                tags = candidate.tags.joinToString(",").takeIf { it.isNotBlank() },
                createdAtMillis = candidate.createdAtMillis,
                updatedAtMillis = nowMillis
            )
            savedItems.add(item)
            return MemoryPersistenceResult.Saved(item)
        }

        override suspend fun savePendingSuggestion(
            candidate: MemoryCandidate,
            nowMillis: Long
        ): MemoryPersistenceResult = error("Not used")

        override suspend fun approvePendingMemory(
            memoryId: Long,
            nowMillis: Long,
            allowReplaceOnConflict: Boolean
        ): MemoryPersistenceResult = error("Not used")

        override suspend fun rejectPendingMemory(
            memoryId: Long,
            nowMillis: Long
        ): MemoryPersistenceResult = error("Not used")

        override suspend fun updateMemory(
            memoryId: Long,
            category: MemoryCategory,
            title: String,
            content: String,
            tags: List<String>,
            expiresAtMillis: Long?,
            nowMillis: Long
        ): MemoryPersistenceResult = error("Not used")

        override suspend fun replaceMemory(
            oldMemoryId: Long,
            replacement: MemoryCandidate,
            nowMillis: Long
        ): MemoryPersistenceResult = error("Not used")

        override suspend fun markMemoryUsed(memoryId: Long, usedAtMillis: Long) = Unit
        override suspend fun deleteMemory(memoryId: Long) = Unit
        override suspend fun clearAllMemories() = Unit
        override suspend fun handleConversationDeleted(conversationId: Long) = Unit
    }

    @Test
    fun textAffirmativeSavesApprovedMemoryOnceAndPreventsReplay() = runTest {
        val repo = FakePersonalMemoryRepository()
        var now = 1_000L
        val coordinator = MemoryConfirmationCoordinator(
            personalMemoryRepository = repo,
            clockMillis = { now },
            idGenerator = { "conf-1" }
        )

        val request = coordinator.requestConfirmation(
            conversationId = 10L,
            sourceMessageId = 100L,
            mode = MemoryConfirmationMode.TEXT,
            statement = "I prefer concise answers"
        )
        assertTrue(request is MemoryConfirmationResult.Awaiting)
        assertEquals(0, repo.saveExplicitCalls)

        val confirm = coordinator.handleReply(
            conversationId = 10L,
            replyText = "Yes",
            confirmationId = "conf-1"
        )
        assertTrue(confirm is MemoryConfirmationResult.ConfirmedSaved)
        assertEquals(1, repo.saveExplicitCalls)
        assertEquals(MemoryApprovalStatus.APPROVED, repo.savedItems.single().approvalStatus)
        assertEquals(MemorySourceType.EXPLICIT_CHAT_COMMAND, repo.savedItems.single().sourceType)

        // Replay must not save a second time.
        val replay = coordinator.handleReply(
            conversationId = 10L,
            replyText = "Yes",
            confirmationId = "conf-1"
        )
        assertEquals(MemoryConfirmationResult.NoPendingConfirmation, replay)
        assertEquals(1, repo.saveExplicitCalls)
    }

    @Test
    fun voiceModeConfirmsViaPortWithoutScreenTouch() = runTest {
        val repo = FakePersonalMemoryRepository()
        val coordinator = MemoryConfirmationCoordinator(
            personalMemoryRepository = repo,
            clockMillis = { 2_000L },
            idGenerator = { "voice-1" }
        )

        val pending = (coordinator.requestConfirmation(
            conversationId = 7L,
            sourceMessageId = 70L,
            mode = MemoryConfirmationMode.VOICE,
            statement = "My project is called TEJAS"
        ) as MemoryConfirmationResult.Awaiting).pending

        val port = object : VoiceConfirmationPort {
            override suspend fun speakPrompt(text: String): Boolean = true
            override suspend fun listenForReply(timeoutMillis: Long): String = "Sure"
        }

        val result = coordinator.confirmViaVoicePort(pending, port)
        assertTrue(result is MemoryConfirmationResult.ConfirmedSaved)
        assertEquals(1, repo.saveExplicitCalls)
    }

    @Test
    fun negativeAndCancelNeverSave() = runTest {
        val repo = FakePersonalMemoryRepository()
        val coordinator = MemoryConfirmationCoordinator(
            personalMemoryRepository = repo,
            clockMillis = { 5_000L },
            idGenerator = { "conf-no" }
        )

        coordinator.requestConfirmation(
            conversationId = 1L,
            sourceMessageId = 10L,
            mode = MemoryConfirmationMode.TEXT,
            statement = "I prefer dark mode"
        )

        val result = coordinator.handleReply(conversationId = 1L, replyText = "No thanks")
        assertTrue(result is MemoryConfirmationResult.Rejected)
        assertEquals(0, repo.saveExplicitCalls)
    }

    @Test
    fun timeoutAfter30SecondsDoesNotSave() = runTest {
        val repo = FakePersonalMemoryRepository()
        var now = 10_000L
        val coordinator = MemoryConfirmationCoordinator(
            personalMemoryRepository = repo,
            timeoutMillis = 30_000L,
            clockMillis = { now },
            idGenerator = { "conf-timeout" }
        )

        coordinator.requestConfirmation(
            conversationId = 2L,
            sourceMessageId = 20L,
            mode = MemoryConfirmationMode.TEXT,
            statement = "I live in Mumbai"
        )

        now += 30_000L
        val reply = coordinator.handleReply(conversationId = 2L, replyText = "Yes")
        assertTrue(reply is MemoryConfirmationResult.TimedOut)
        assertEquals(0, repo.saveExplicitCalls)
    }

    @Test
    fun assistantMessageAndConversationSwitchCannotConfirm() = runTest {
        val repo = FakePersonalMemoryRepository()
        val coordinator = MemoryConfirmationCoordinator(
            personalMemoryRepository = repo,
            clockMillis = { 10_000L },
            idGenerator = { "conf-sec" }
        )

        coordinator.requestConfirmation(
            conversationId = 1L,
            sourceMessageId = 10L,
            mode = MemoryConfirmationMode.TEXT,
            statement = "I prefer Kotlin"
        )

        val fromAssistant = coordinator.handleReply(
            conversationId = 1L,
            replyText = "Yes",
            isAssistantMessage = true
        )
        assertEquals(MemoryConfirmationResult.InvalidConfirmation, fromAssistant)
        assertEquals(0, repo.saveExplicitCalls)

        val wrongConversation = coordinator.handleReply(
            conversationId = 99L,
            replyText = "Yes"
        )
        assertEquals(MemoryConfirmationResult.InvalidSession, wrongConversation)
        assertEquals(0, repo.saveExplicitCalls)
    }

    @Test
    fun unclearReplyKeepsPendingWithoutSaving() = runTest {
        val repo = FakePersonalMemoryRepository()
        val coordinator = MemoryConfirmationCoordinator(
            personalMemoryRepository = repo,
            clockMillis = { 10_000L },
            idGenerator = { "conf-unclear" }
        )

        coordinator.requestConfirmation(
            conversationId = 1L,
            sourceMessageId = 10L,
            mode = MemoryConfirmationMode.TEXT,
            statement = "I prefer Kotlin"
        )

        val unclear = coordinator.handleReply(conversationId = 1L, replyText = "maybe")
        assertTrue(unclear is MemoryConfirmationResult.Unclear)
        assertEquals(0, repo.saveExplicitCalls)
        assertTrue(coordinator.state.value is MemoryConfirmationState.AwaitingConfirmation)
    }

    @Test
    fun sensitiveStatementIsBlockedBeforeConfirmationWithoutEchoingSecret() = runTest {
        val repo = FakePersonalMemoryRepository()
        val coordinator = MemoryConfirmationCoordinator(
            personalMemoryRepository = repo,
            clockMillis = { 10_000L }
        )

        val secret = "SuperSecretPass99"
        val result = coordinator.requestConfirmation(
            conversationId = 1L,
            sourceMessageId = 10L,
            mode = MemoryConfirmationMode.TEXT,
            statement = "My password is $secret"
        )
        assertTrue(result is MemoryConfirmationResult.BlockedSensitive)
        assertTrue(!(result as MemoryConfirmationResult.BlockedSensitive).safeMessage.contains(secret))
        assertEquals(0, repo.saveExplicitCalls)
    }

    @Test
    fun memoryDisabledDuringConfirmationPreventsSave() = runTest {
        val repo = FakePersonalMemoryRepository()
        val coordinator = MemoryConfirmationCoordinator(
            personalMemoryRepository = repo,
            clockMillis = { 10_000L },
            idGenerator = { "conf-off" }
        )

        coordinator.requestConfirmation(
            conversationId = 1L,
            sourceMessageId = 10L,
            mode = MemoryConfirmationMode.TEXT,
            statement = "I prefer Kotlin"
        )

        repo.memoryEnabled = false
        val result = coordinator.handleReply(conversationId = 1L, replyText = "Yes")
        assertTrue(result is MemoryConfirmationResult.Disabled)
        assertEquals(0, repo.savedItems.size)
    }

    @Test
    fun explicitAllowedWhenAutoExtractDisabled() = runTest {
        val repo = FakePersonalMemoryRepository().apply {
            memoryEnabled = true
            autoExtractEnabled = false
        }
        val coordinator = MemoryConfirmationCoordinator(
            personalMemoryRepository = repo,
            clockMillis = { 10_000L },
            idGenerator = { "conf-explicit" }
        )

        coordinator.requestConfirmation(
            conversationId = 1L,
            sourceMessageId = 10L,
            mode = MemoryConfirmationMode.TEXT,
            statement = "I prefer Kotlin"
        )
        val result = coordinator.handleReply(conversationId = 1L, replyText = "Confirm")
        assertTrue(result is MemoryConfirmationResult.ConfirmedSaved)
        assertEquals(1, repo.savedItems.size)
    }

    @Test
    fun automaticTimeoutExpiresWithoutUserReplyAndBlocksLateSave() = runTest {
        val repo = FakePersonalMemoryRepository()
        val coordinator = MemoryConfirmationCoordinator(
            personalMemoryRepository = repo,
            timeoutMillis = 30_000L,
            clockMillis = { testScheduler.currentTime + 1_000L },
            idGenerator = { "auto-timeout-1" },
            timeoutScope = this
        )

        val req = coordinator.requestConfirmation(
            conversationId = 1L,
            sourceMessageId = 10L,
            mode = MemoryConfirmationMode.TEXT,
            statement = "I prefer concise answers"
        )
        assertTrue(req is MemoryConfirmationResult.Awaiting)

        advanceTimeBy(29_999L)
        runCurrent()
        assertTrue(coordinator.state.value is MemoryConfirmationState.AwaitingConfirmation)

        advanceTimeBy(1L)
        runCurrent()
        assertEquals(MemoryConfirmationState.TimedOut("auto-timeout-1"), coordinator.state.value)

        // Late reply must NOT save.
        val late = coordinator.handleReply(conversationId = 1L, replyText = "Yes")
        assertEquals(MemoryConfirmationResult.NoPendingConfirmation, late)
        assertEquals(0, repo.saveExplicitCalls)
    }

    @Test
    fun secondRequestReturnsAlreadyPendingAndOldTimeoutCannotExpireNewRequest() = runTest {
        val repo = FakePersonalMemoryRepository()
        var idSeq = 0
        val coordinator = MemoryConfirmationCoordinator(
            personalMemoryRepository = repo,
            timeoutMillis = 30_000L,
            clockMillis = { testScheduler.currentTime + 1_000L },
            idGenerator = { "conf-${++idSeq}" },
            timeoutScope = this
        )

        val first = coordinator.requestConfirmation(
            conversationId = 1L,
            sourceMessageId = 10L,
            mode = MemoryConfirmationMode.TEXT,
            statement = "I prefer concise answers"
        )
        assertTrue(first is MemoryConfirmationResult.Awaiting)

        // Second request while first is active MUST NOT overwrite it.
        val second = coordinator.requestConfirmation(
            conversationId = 1L,
            sourceMessageId = 11L,
            mode = MemoryConfirmationMode.TEXT,
            statement = "I live in Delhi"
        )
        assertTrue(second is MemoryConfirmationResult.AlreadyPending)
        assertEquals("conf-1", (second as MemoryConfirmationResult.AlreadyPending).activeConfirmationId)

        // Confirm first (cancels timeout for conf-1) at t = 15s.
        advanceTimeBy(15_000L)
        runCurrent()
        val confirmed = coordinator.handleReply(conversationId = 1L, replyText = "Yes")
        assertTrue(confirmed is MemoryConfirmationResult.ConfirmedSaved)

        // Start a new request conf-2 at t = 15s (expires at t = 45s).
        val third = coordinator.requestConfirmation(
            conversationId = 1L,
            sourceMessageId = 12L,
            mode = MemoryConfirmationMode.TEXT,
            statement = "I live in Delhi"
        )
        assertTrue(third is MemoryConfirmationResult.Awaiting)
        assertEquals("conf-2", (third as MemoryConfirmationResult.Awaiting).pending.confirmationId)

        // Advance past conf-1's original 30s mark (t = 31s): conf-2 MUST still be pending!
        advanceTimeBy(16_000L)
        runCurrent()
        assertTrue(coordinator.state.value is MemoryConfirmationState.AwaitingConfirmation)
        assertEquals(
            "conf-2",
            (coordinator.state.value as MemoryConfirmationState.AwaitingConfirmation).pending.confirmationId
        )

        // Advance to t = 45s: conf-2 expires cleanly.
        advanceTimeBy(14_000L)
        runCurrent()
        assertEquals(MemoryConfirmationState.TimedOut("conf-2"), coordinator.state.value)
    }

    @Test
    fun switchAndRejectCancelTimeoutJob() = runTest {
        val repo = FakePersonalMemoryRepository()
        var idSeq = 0
        val coordinator = MemoryConfirmationCoordinator(
            personalMemoryRepository = repo,
            timeoutMillis = 30_000L,
            clockMillis = { testScheduler.currentTime + 1_000L },
            idGenerator = { "cancel-job-${++idSeq}" },
            timeoutScope = this
        )

        coordinator.requestConfirmation(1L, 1L, MemoryConfirmationMode.TEXT, "I prefer Kotlin")
        coordinator.handleReply(1L, "No")
        advanceTimeBy(31_000L)
        runCurrent()
        assertEquals(MemoryConfirmationState.Rejected("cancel-job-1"), coordinator.state.value)

        coordinator.requestConfirmation(1L, 2L, MemoryConfirmationMode.TEXT, "I prefer Java")
        coordinator.onConversationSwitched(2L)
        advanceTimeBy(31_000L)
        runCurrent()
        assertEquals(
            MemoryConfirmationState.Cancelled("cancel-job-2", "CONVERSATION_SWITCHED"),
            coordinator.state.value
        )
    }
}

