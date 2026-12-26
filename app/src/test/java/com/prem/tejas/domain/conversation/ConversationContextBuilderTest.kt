package com.prem.tejas.domain.conversation

import com.prem.tejas.ai.runtime.ChatRole as RuntimeChatRole
import com.prem.tejas.domain.model.AiPersonalizationPreferences
import com.prem.tejas.domain.model.ChatMessage
import com.prem.tejas.domain.model.ChatMessageRole
import com.prem.tejas.domain.model.ChatMessageStatus
import com.prem.tejas.domain.model.ResolvedAssistantConfig
import com.prem.tejas.domain.model.UserProfile
import com.prem.tejas.domain.preferences.AppPreferencesProvider
import com.prem.tejas.domain.preferences.AssistantPreferencesResolver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationContextBuilderTest {

    private val estimator = ConservativeTokenEstimator()
    private val builder = ConversationContextBuilder(estimator)

    private fun msg(
        id: Long,
        role: ChatMessageRole,
        content: String,
        status: ChatMessageStatus = ChatMessageStatus.COMPLETED
    ) = ChatMessage(
        id = id,
        conversationId = 1L,
        role = role,
        content = content,
        status = status,
        modelId = if (role == ChatMessageRole.ASSISTANT) "qwen2_5_1_5b" else null,
        errorCode = null,
        errorMessage = null,
        promptTokens = null,
        generatedTokens = null,
        durationMs = null,
        createdAtMillis = id * 1000L
    )

    // --- Token estimator tests ---

    @Test
    fun estimator_handlesMultipleScriptsCodeAndEdgeCases() {
        assertEquals(0, estimator.estimateTextTokens(""))
        assertEquals(0, estimator.estimateMessageTokens(""))

        val shortEn = estimator.estimateTextTokens("Hello world")
        val longEn = estimator.estimateTextTokens("Hello world ".repeat(50))
        assertTrue(shortEn in 2..6)
        assertTrue(longEn > shortEn * 20)

        val hindi = estimator.estimateTextTokens("नमस्ते तेजस, मेरा दिन कैसा है?")
        val hinglish = estimator.estimateTextTokens("Namaste TEJAS, mera din kaisa hai?")
        assertTrue("Hindi should estimate more tokens conservatively than equivalent Hinglish", hindi > hinglish)

        val emoji = estimator.estimateTextTokens("Great job! \uD83D\uDE80\uD83D\uDD25\u2728")
        assertTrue(emoji >= 6)

        val code = estimator.estimateTextTokens("fun sum(a: List<Int>): Int = a.fold(0) { acc, x -> acc + x }")
        val proseSameLen = estimator.estimateTextTokens("a".repeat("fun sum(a: List<Int>): Int = a.fold(0) { acc, x -> acc + x }".length))
        assertTrue("Code punctuation should estimate more tokens than plain ASCII", code > proseSameLen)

        val unbroken = estimator.estimateTextTokens("x".repeat(350))
        assertEquals(100, unbroken)
        assertTrue(estimator.isApproximate)
    }

    // --- Context builder tests ---

    @Test
    fun build_emptyConversationIncludesSystemAndLatestPromptOnly() {
        val result = builder.build(
            systemPrompt = "You are TEJAS.",
            persistedHistory = emptyList(),
            latestUserPrompt = "Summarize my tasks",
            budgetConfig = ContextBudgetConfig.forContextWindow(2048)
        )

        assertTrue(result is ContextBuildResult.Success)
        val ok = result as ContextBuildResult.Success
        assertEquals("You are TEJAS.", ok.systemPrompt)
        assertTrue(ok.history.isEmpty())
        assertEquals("Summarize my tasks", ok.userPrompt)
        assertEquals(512, ok.maxOutputTokens)
        assertEquals(0, ok.metadata.retainedHistoryCount)
        assertEquals(0, ok.metadata.excludedHistoryCount)
        assertFalse(ok.metadata.wasTrimmed)
        assertTrue(ok.metadata.isTokenCountApproximate)
    }

    @Test
    fun build_filtersNonCompletedAndSystemAndDuplicateLatestUserMessage() {
        val history = listOf(
            msg(1, ChatMessageRole.SYSTEM, "Old system"),
            msg(2, ChatMessageRole.USER, "Q1"),
            msg(3, ChatMessageRole.ASSISTANT, "A1"),
            msg(4, ChatMessageRole.USER, "Q2"),
            msg(5, ChatMessageRole.ASSISTANT, "Partial...", status = ChatMessageStatus.STREAMING),
            msg(6, ChatMessageRole.USER, "Q3"),
            msg(7, ChatMessageRole.ASSISTANT, "Cut off", status = ChatMessageStatus.INTERRUPTED),
            msg(8, ChatMessageRole.USER, "Q4"),
            msg(9, ChatMessageRole.ASSISTANT, "Stopped", status = ChatMessageStatus.CANCELLED),
            msg(10, ChatMessageRole.USER, "Q5"),
            msg(11, ChatMessageRole.ASSISTANT, "Failed", status = ChatMessageStatus.ERROR),
            msg(12, ChatMessageRole.USER, "Latest request")
        )

        val result = builder.build(
            systemPrompt = "You are TEJAS.",
            persistedHistory = history,
            latestUserPrompt = "Latest request",
            budgetConfig = ContextBudgetConfig.forContextWindow(2048)
        ) as ContextBuildResult.Success

        // Only completed turn pair (Q1, A1) should survive; orphan Q2-Q5 and trailing duplicate skipped.
        assertEquals(2, result.history.size)
        assertEquals(RuntimeChatRole.USER, result.history[0].role)
        assertEquals("Q1", result.history[0].content)
        assertEquals(RuntimeChatRole.ASSISTANT, result.history[1].role)
        assertEquals("A1", result.history[1].content)

        val request = result.toGenerationRequest(requestId = "req-1")
        assertEquals("req-1", request.requestId)
        assertEquals("Latest request", request.userPrompt)
        assertEquals(1, request.toOrderedMessages().count { it.content == "Latest request" })
    }

    @Test
    fun build_trimsOldestCompletePairsFirstAndRespectsSafetyMargin() {
        val history = (1..10).flatMap { i ->
            listOf(
                msg((i * 2 - 1).toLong(), ChatMessageRole.USER, "Question $i " + "word ".repeat(30)),
                msg((i * 2).toLong(), ChatMessageRole.ASSISTANT, "Answer $i " + "info ".repeat(30))
            )
        }

        val budget = ContextBudgetConfig(
            contextWindowTokens = 512,
            reservedOutputTokens = 128,
            templateOverheadTokens = 48,
            safetyMarginTokens = 64
        )
        // availablePromptBudget = 512 - 128 - 48 - 64 = 272
        val result = builder.build(
            systemPrompt = "You are TEJAS.",
            persistedHistory = history,
            latestUserPrompt = "Final question",
            budgetConfig = budget
        ) as ContextBuildResult.Success

        assertTrue(result.metadata.wasTrimmed)
        assertTrue(result.metadata.retainedHistoryCount >= 2)
        assertTrue(result.metadata.retainedHistoryCount % 2 == 0)
        // Most recent pair (10) must be kept before older pairs
        assertTrue(result.history.last().content.startsWith("Answer 10"))
        assertTrue(
            result.metadata.estimatedPromptTokens + budget.reservedOutputTokens + budget.safetyMarginTokens <=
                budget.contextWindowTokens
        )
    }

    @Test
    fun build_rejectsOversizedSystemAndUserPromptsExplicitly() {
        val tightBudget = ContextBudgetConfig(
            contextWindowTokens = 256,
            reservedOutputTokens = 128,
            templateOverheadTokens = 48,
            safetyMarginTokens = 32
        )
        // available = 48 tokens

        val sysFail = builder.build(
            systemPrompt = "Instruction ".repeat(50),
            persistedHistory = emptyList(),
            latestUserPrompt = "Hi",
            budgetConfig = tightBudget
        )
        assertTrue((sysFail as ContextBuildResult.Failure).error is ContextBuildError.SystemPromptTooLarge)

        val userFail = builder.build(
            systemPrompt = "Short.",
            persistedHistory = emptyList(),
            latestUserPrompt = "Question ".repeat(50),
            budgetConfig = tightBudget
        )
        assertTrue((userFail as ContextBuildResult.Failure).error is ContextBuildError.UserPromptTooLarge)

        val combinedFail = builder.build(
            systemPrompt = "word ".repeat(18),
            persistedHistory = emptyList(),
            latestUserPrompt = "word ".repeat(18),
            budgetConfig = tightBudget
        )
        assertTrue(
            (combinedFail as ContextBuildResult.Failure).error is ContextBuildError.InsufficientBudgetAfterRequiredContent
        )
    }

    @Test
    fun build_rejectsInvalidWindowAndOutputReservation() {
        val badWindow = builder.build("Sys", emptyList(), "Hi", ContextBudgetConfig(contextWindowTokens = 100))
        assertTrue((badWindow as ContextBuildResult.Failure).error is ContextBuildError.InvalidContextWindow)

        val badOutput = builder.build("Sys", emptyList(), "Hi", ContextBudgetConfig(contextWindowTokens = 2048, reservedOutputTokens = 0))
        assertTrue((badOutput as ContextBuildResult.Failure).error is ContextBuildError.InvalidOutputReservation)

        val tooBigOutput = builder.build("Sys", emptyList(), "Hi", ContextBudgetConfig(contextWindowTokens = 2048, reservedOutputTokens = 2048))
        assertTrue((tooBigOutput as ContextBuildResult.Failure).error is ContextBuildError.InvalidOutputReservation)
    }

    @Test
    fun build_supportsQwen4096AndLlama2048Windows() {
        val qwenResult = builder.build(
            systemPrompt = "You are TEJAS.",
            persistedHistory = emptyList(),
            latestUserPrompt = "Compare Kotlin and Java",
            budgetConfig = ContextBudgetConfig.forContextWindow(4096)
        ) as ContextBuildResult.Success
        assertEquals(4096, qwenResult.metadata.contextWindowTokens)

        val llamaResult = builder.build(
            systemPrompt = "You are TEJAS.",
            persistedHistory = emptyList(),
            latestUserPrompt = "Compare Kotlin and Java",
            budgetConfig = ContextBudgetConfig.forContextWindow(2048)
        ) as ContextBuildResult.Success
        assertEquals(2048, llamaResult.metadata.contextWindowTokens)
    }

    @Test
    fun requestPreparer_alwaysReadsFreshPreferencesWithoutRestart() = runTest {
        val state = MutableStateFlow(
            AssistantPreferencesResolver.resolve(
                UserProfile(aiPersonalization = AiPersonalizationPreferences(preferredLanguageCode = "en"))
            )
        )
        val fakePrefs = object : AppPreferencesProvider {
            override fun observeResolvedConfig(): Flow<ResolvedAssistantConfig> = state
            override suspend fun getResolvedConfig(): ResolvedAssistantConfig = state.value
        }

        val preparer = GenerationRequestPreparer(fakePrefs, SystemPromptBuilder())

        val first = preparer.prepare(
            persistedHistory = emptyList(),
            latestUserPrompt = "Hello",
            contextWindowTokens = 2048,
            requestId = "r1"
        ) as PreparedRequestResult.Ready
        assertTrue(first.request.systemPrompt!!.contains("Reply in English"))

        // Update preference dynamically — next request must reflect Hindi immediately
        state.value = AssistantPreferencesResolver.resolve(
            UserProfile(aiPersonalization = AiPersonalizationPreferences(preferredLanguageCode = "hi"))
        )
        val second = preparer.prepare(
            persistedHistory = emptyList(),
            latestUserPrompt = "Hello",
            contextWindowTokens = 2048,
            requestId = "r2"
        ) as PreparedRequestResult.Ready
        assertTrue(second.request.systemPrompt!!.contains("Reply in Hindi"))
    }

    @Test
    fun requestPreparer_preservesHistoryIncludesSystemPromptOnceAndFitsModelBudgets() = runTest {
        val state = MutableStateFlow(
            AssistantPreferencesResolver.resolve(
                UserProfile(aiPersonalization = AiPersonalizationPreferences(preferredLanguageCode = "en"))
            )
        )
        val fakePrefs = object : AppPreferencesProvider {
            override fun observeResolvedConfig(): Flow<ResolvedAssistantConfig> = state
            override suspend fun getResolvedConfig(): ResolvedAssistantConfig = state.value
        }
        val history = listOf(
            msg(1, ChatMessageRole.USER, "Previous question"),
            msg(2, ChatMessageRole.ASSISTANT, "Previous answer")
        )
        val preparer = GenerationRequestPreparer(fakePrefs, SystemPromptBuilder())

        // Qwen 4096 context
        val qwen = preparer.prepare(
            persistedHistory = history,
            latestUserPrompt = "Follow up",
            contextWindowTokens = 4096,
            requestId = "qwen-1"
        ) as PreparedRequestResult.Ready
        assertEquals(1, qwen.request.toOrderedMessages().count { it.role == RuntimeChatRole.SYSTEM })
        assertEquals(2, qwen.request.conversationHistory.size)
        assertEquals("Follow up", qwen.request.userPrompt)
        assertEquals("Previous question", history[0].content)
        assertEquals("Previous answer", history[1].content)

        // Llama 2048 context after switching language preference
        state.value = AssistantPreferencesResolver.resolve(
            UserProfile(aiPersonalization = AiPersonalizationPreferences(preferredLanguageCode = "hi-Latn"))
        )
        val llama = preparer.prepare(
            persistedHistory = history,
            latestUserPrompt = "Follow up",
            contextWindowTokens = 2048,
            requestId = "llama-1"
        ) as PreparedRequestResult.Ready
        assertEquals(1, llama.request.toOrderedMessages().count { it.role == RuntimeChatRole.SYSTEM })
        assertTrue(llama.request.systemPrompt!!.contains("Hinglish"))
        assertEquals(2, llama.request.conversationHistory.size)
        assertEquals("Follow up", llama.request.userPrompt)
        assertTrue(
            llama.metadata.estimatedPromptTokens + llama.metadata.reservedOutputTokens + llama.metadata.safetyMarginTokens <=
                llama.metadata.contextWindowTokens
        )
    }

    @Test
    fun requestPreparer_preservesSingleLanguageDirectiveWhenOlderHistoryIsTrimmed() = runTest {
        val state = MutableStateFlow(
            AssistantPreferencesResolver.resolve(
                UserProfile(aiPersonalization = AiPersonalizationPreferences(preferredLanguageCode = "es"))
            )
        )
        val fakePrefs = object : AppPreferencesProvider {
            override fun observeResolvedConfig(): Flow<ResolvedAssistantConfig> = state
            override suspend fun getResolvedConfig(): ResolvedAssistantConfig = state.value
        }
        val longHistory = (1..20).flatMap { turn ->
            listOf(
                msg(turn * 2L - 1, ChatMessageRole.USER, "Historical question $turn " + "detail ".repeat(30)),
                msg(turn * 2L, ChatMessageRole.ASSISTANT, "Historical answer $turn " + "content ".repeat(30))
            )
        }
        val preparer = GenerationRequestPreparer(fakePrefs, SystemPromptBuilder())

        val prepared = preparer.prepare(
            persistedHistory = longHistory,
            latestUserPrompt = "What is gravity?",
            contextWindowTokens = 2048,
            requestId = "es-trim-1"
        ) as PreparedRequestResult.Ready

        assertTrue(prepared.metadata.wasTrimmed)
        val systemPrompt = prepared.request.systemPrompt!!
        assertEquals(1, systemPrompt.split("Response language:").size - 1)
        assertTrue(systemPrompt.lines().last().startsWith("Response language: Reply in Spanish (Español)."))
        assertEquals("What is gravity?", prepared.request.userPrompt)
    }
}

