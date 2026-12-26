package com.prem.tejas.domain.memory

import com.prem.tejas.domain.model.ChatMessageRole
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Deterministic, rule-based passive memory candidate extractor operating exclusively on
 * completed user-authored messages.
 *
 * Guarantees:
 * - Zero LLM calls and zero network calls.
 * - Never extracts from assistant or system messages.
 * - Ignores greetings, questions, transient requests, uncertain/hedged statements,
 *   and explicit remember commands (handled via [ExplicitMemoryIntentDetector]).
 * - Never logs raw user text.
 */
@Singleton
class MemoryCandidateExtractor @Inject constructor(
    private val intentDetector: ExplicitMemoryIntentDetector,
    private val classifier: MemoryCandidateClassifier,
    private val sensitiveDataGuard: SensitiveDataGuard
) {
    constructor() : this(
        intentDetector = ExplicitMemoryIntentDetector(),
        classifier = MemoryCandidateClassifier(),
        sensitiveDataGuard = SensitiveDataGuard()
    )
    /**
     * Extracts at most one durable passive memory candidate from a user message.
     * Returns null when the message is non-durable, ineligible, or non-SAFE.
     */
    fun extract(
        messageText: String,
        role: ChatMessageRole
    ): ClassifiedMemoryCandidate? {
        if (role != ChatMessageRole.USER) return null

        val trimmed = messageText.trim()
        if (trimmed.length < MIN_LENGTH || trimmed.length > MAX_INPUT_LENGTH) return null

        // Explicit remember/recall/delete intents are handled separately by the confirmation flow.
        if (intentDetector.detect(trimmed) !is ExplicitMemoryIntent.None) return null

        // Reject questions.
        if (trimmed.endsWith("?")) return null

        val normalized = trimmed.lowercase().replace(WHITESPACE_REGEX, " ")

        if (GREETING_ONLY_REGEX.matches(normalized)) return null
        if (QUESTION_START_REGEX.containsMatchIn(normalized)) return null
        if (TRANSIENT_OR_COMMAND_REGEX.containsMatchIn(normalized)) return null
        if (UNCERTAIN_OR_HYPOTHETICAL_REGEX.containsMatchIn(normalized)) return null

        // Must match a recognized durable personal pattern.
        val matchesDurablePattern = DURABLE_PATTERNS.any { it.containsMatchIn(normalized) }
        if (!matchesDurablePattern) return null

        val candidate = classifier.classify(trimmed, explicitRequest = false)

        // Never surface non-SAFE content as a passive suggestion.
        val guardResult = sensitiveDataGuard.inspect(candidate.title, candidate.content)
        if (guardResult.verdict != SensitiveDataVerdict.SAFE) return null

        return candidate
    }

    companion object {
        private const val MIN_LENGTH = 8
        private const val MAX_INPUT_LENGTH = 400
        private val WHITESPACE_REGEX = Regex("\\s+")

        private val GREETING_ONLY_REGEX = Regex(
            """^(?:hi|hello|hey|good\s+(?:morning|afternoon|evening)|thanks|thank\s+you|ok|okay|bye|goodbye)[!. ]*$"""
        )

        private val QUESTION_START_REGEX = Regex(
            """^(?:what|who|where|when|why|how|can|could|would|should|is|are|do|does|did|will)\b"""
        )

        private val TRANSIENT_OR_COMMAND_REGEX = Regex(
            """\b(?:right\s+now|for\s+this\s+chat|today\s+only|temporarily|summarize|explain|translate|rewrite|write\s+me|tell\s+me|help\s+me\s+with|remind\s+me)\b"""
        )

        private val UNCERTAIN_OR_HYPOTHETICAL_REGEX = Regex(
            """\b(?:maybe|perhaps|might|possibly|probably|just\s+kidding|joking|pretend|suppose|hypothetically|if\s+i\s+were|not\s+sure)\b"""
        )

        private val DURABLE_PATTERNS = listOf(
            Regex("""\bi\s+(?:prefer|always\s+prefer|usually|always\s+use|dislike|don'?t\s+like)\b"""),
            Regex("""\bi\s+work\s+as\s+(?:a|an)\s+\w+"""),
            Regex("""\bi(?:'m|\s+am)\s+(?:a|an)\s+(?:software|android|ios|web|data|ml|ai|product|mechanical|civil|electrical|medical|finance|design|student|developer|engineer|designer|teacher|doctor|writer|founder|manager)\b"""),
            Regex("""\bmy\s+project\s+(?:is|is\s+called|name\s+is)\s+\w+"""),
            Regex("""\bi(?:'m|\s+am)\s+(?:currently\s+)?(?:working\s+on|building|developing|learning|preparing\s+for)\s+\w+"""),
            Regex("""\bmy\s+goal\s+is\s+\w+"""),
            Regex("""\bi\s+(?:live\s+in|am\s+based\s+in|'?m\s+based\s+in)\s+\w+"""),
            Regex("""\bmy\s+native\s+language\s+is\s+\w+"""),
            Regex("""\bmy\s+(?:birthday|anniversary)\s+is\s+\w+"""),
            Regex("""\bmy\s+(?:brother|sister|wife|husband|partner|mother|father)\s+(?:is|works\s+as|lives\s+in)\s+\w+""")
        )
    }
}

