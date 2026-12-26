package com.prem.tejas.domain.memory

import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.ProfileMemoryItem
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Deterministic, offline lexical relevance scorer for approved personal memories.
 *
 * Supports English, Romanized/Hinglish, and non-Latin Unicode scripts without embeddings,
 * vector databases, cloud APIs, or LLM calls.
 *
 * Limitations: Pure lexical matching only; does not perform semantic/synonym inference.
 */
@Singleton
class MemoryRelevanceScorer @Inject constructor() {

    fun score(
        query: String,
        memory: ProfileMemoryItem,
        nowMillis: Long
    ): Double {
        val queryTokens = tokenizeMeaningful(query)
        if (queryTokens.isEmpty()) return 0.0

        val titleTokens = tokenizeMeaningful(memory.title)
        val contentTokens = tokenizeMeaningful(memory.content)
        val tagTokens = memory.tags
            ?.split(",")
            ?.flatMap { tokenizeMeaningful(it) }
            ?.toSet()
            .orEmpty()

        var lexicalScore = 0.0

        val normalizedQuery = normalizeText(query)
        val normalizedTitle = normalizeText(memory.title)
        if (normalizedTitle.isNotEmpty() && normalizedTitle in normalizedQuery) {
            lexicalScore += EXACT_TITLE_PHRASE_BONUS
        }

        for (token in queryTokens) {
            if (token in titleTokens) lexicalScore += TITLE_TOKEN_WEIGHT
            if (token in tagTokens) lexicalScore += TAG_TOKEN_WEIGHT
            if (token in contentTokens) lexicalScore += CONTENT_TOKEN_WEIGHT
        }

        // Category hints and recency are strictly secondary tie-breakers and NEVER rescue an
        // unrelated memory with zero lexical match.
        if (lexicalScore <= 0.0) return 0.0

        if (isCategoryHintMatch(queryTokens, memory.category)) {
            lexicalScore += CATEGORY_HINT_BONUS
        }

        val referenceTime = memory.lastUsedAtMillis ?: memory.updatedAtMillis
        val ageDays = ((nowMillis - referenceTime).coerceAtLeast(0L)).toDouble() / MILLIS_PER_DAY
        val recencyBonus = (MAX_RECENCY_BONUS / (1.0 + ageDays / 30.0))

        return lexicalScore + recencyBonus
    }

    internal fun tokenizeMeaningful(text: String): Set<String> =
        WORD_REGEX.findAll(text.lowercase())
            .map { it.value }
            .filter { it.length >= 2 && it !in STOP_WORDS }
            .toSet()

    private fun normalizeText(text: String): String =
        WORD_REGEX.findAll(text.lowercase())
            .joinToString(" ") { it.value }

    private fun isCategoryHintMatch(queryTokens: Set<String>, category: MemoryCategory): Boolean =
        when (category) {
            MemoryCategory.PREFERENCES -> queryTokens.any { it in PREFERENCE_HINTS }
            MemoryCategory.IMPORTANT_DATES -> queryTokens.any { it in DATE_HINTS }
            MemoryCategory.RELATIONSHIPS -> queryTokens.any { it in RELATIONSHIP_HINTS }
            MemoryCategory.PERSONAL_CONTEXT -> queryTokens.any { it in CONTEXT_HINTS }
            MemoryCategory.CUSTOM -> false
        }

    companion object {
        const val MIN_RELEVANCE_SCORE = 2.0
        private const val EXACT_TITLE_PHRASE_BONUS = 6.0
        private const val TITLE_TOKEN_WEIGHT = 4.0
        private const val TAG_TOKEN_WEIGHT = 3.5
        private const val CONTENT_TOKEN_WEIGHT = 2.0
        private const val CATEGORY_HINT_BONUS = 1.5
        private const val MAX_RECENCY_BONUS = 0.49
        private const val MILLIS_PER_DAY = 86_400_000.0

        private val WORD_REGEX = Regex("""[\p{L}\p{N}]+""")

        private val STOP_WORDS = setOf(
            // Common English stop words & generic conversation terms
            "the", "is", "it", "that", "this", "what", "which", "who", "whom", "whose",
            "when", "where", "why", "how", "are", "was", "were", "be", "been", "being",
            "am", "do", "does", "did", "done", "have", "has", "had", "will", "would",
            "can", "could", "should", "may", "might", "must", "shall", "to", "of", "in",
            "on", "at", "for", "with", "about", "from", "into", "by", "as", "an", "and",
            "or", "but", "not", "no", "yes", "my", "me", "mine", "you", "your", "yours",
            "our", "their", "his", "her", "its", "we", "they", "he", "she", "next",
            "tell", "give", "show", "make", "help", "work", "thing", "things", "something",
            "please", "thanks", "thank", "project", "just", "also", "very", "more", "some",
            "any", "all", "like", "know", "want", "need", "use", "using", "used",
            // Common Romanized Hindi / Hinglish stop words
            "kya", "hai", "hain", "tha", "thi", "mera", "meri", "mere", "tum", "aap",
            "mujhe", "aur", "par", "mein", "bhi", "nahi", "kar", "karo", "kaise", "kab"
        )

        private val PREFERENCE_HINTS = setOf("prefer", "preference", "style", "concise", "brief", "detailed", "tone", "format", "step")
        private val DATE_HINTS = setOf("birthday", "anniversary", "date", "born", "celebrate")
        private val RELATIONSHIP_HINTS = setOf("brother", "sister", "mother", "mom", "father", "dad", "wife", "husband", "friend", "family")
        private val CONTEXT_HINTS = setOf("building", "developing", "learning", "career", "goal", "focus", "app")
    }
}

