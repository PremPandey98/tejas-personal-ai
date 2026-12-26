package com.prem.tejas.domain.knowledge

import com.prem.tejas.data.search.KnowledgeSearchQueryHelper
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Deterministic, pure Kotlin query normalizer and safe SQLite FTS4 query builder for
 * local knowledge retrieval (RAG).
 *
 * Reuses [KnowledgeSearchQueryHelper] tokenization while adding:
 * - English and Romanized Hindi / Hinglish stop-word filtering.
 * - Safe preservation of short valid queries when all tokens would be stripped.
 * - Strict token count bounding so FTS queries remain fast and predictable.
 * - Primary AND-all prefix query + controlled OR fallback query.
 * - Complete neutralization of user-supplied FTS operators (`AND`/`OR`/`NOT`/`NEAR`).
 */
@Singleton
class KnowledgeQueryNormalizer @Inject constructor() {

    data class NormalizedKnowledgeQuery(
        val originalQuery: String,
        val normalizedText: String,
        val rawTokens: List<String>,
        val meaningfulTokens: List<String>,
        val primaryFtsQuery: String?,
        val fallbackOrFtsQuery: String?,
        val isStopWordOnly: Boolean
    )

    fun normalize(rawQuery: String): NormalizedKnowledgeQuery {
        val normalizedText = KnowledgeSearchQueryHelper.normalizeQuery(rawQuery)
        if (normalizedText.isEmpty()) {
            return NormalizedKnowledgeQuery(
                originalQuery = rawQuery,
                normalizedText = "",
                rawTokens = emptyList(),
                meaningfulTokens = emptyList(),
                primaryFtsQuery = null,
                fallbackOrFtsQuery = null,
                isStopWordOnly = false
            )
        }

        // Preserve alphanumeric Unicode terms including versions like "qwen2.5" -> ["qwen2", "5"] or "qwen2_5".
        val allTokens = KnowledgeSearchQueryHelper.extractTokens(normalizedText)
            .filter { it !in FTS_OPERATOR_KEYWORDS }
            .distinct()

        if (allTokens.isEmpty()) {
            return NormalizedKnowledgeQuery(
                originalQuery = rawQuery,
                normalizedText = normalizedText,
                rawTokens = emptyList(),
                meaningfulTokens = emptyList(),
                primaryFtsQuery = null,
                fallbackOrFtsQuery = null,
                isStopWordOnly = true
            )
        }

        val filtered = allTokens.filter { it.length >= MIN_TOKEN_LENGTH && it !in STOP_WORDS }
        val isStopWordOnly = filtered.isEmpty()

        // If all tokens are stop words, do not produce a broad match-everything query.
        val boundedTokens = filtered.take(MAX_QUERY_TOKENS)

        val primaryFts = boundedTokens.takeIf { it.isNotEmpty() }
            ?.joinToString(" ") { "$it*" }

        // Only emit an OR fallback when there are at least 2 meaningful terms (never overly broad single-token OR).
        val fallbackOrFts = boundedTokens
            .take(MAX_FALLBACK_TOKENS)
            .takeIf { it.size >= 2 }
            ?.joinToString(" OR ") { "$it*" }

        return NormalizedKnowledgeQuery(
            originalQuery = rawQuery,
            normalizedText = normalizedText,
            rawTokens = allTokens.take(MAX_QUERY_TOKENS),
            meaningfulTokens = boundedTokens,
            primaryFtsQuery = primaryFts,
            fallbackOrFtsQuery = fallbackOrFts,
            isStopWordOnly = isStopWordOnly
        )
    }

    companion object {
        const val MIN_TOKEN_LENGTH = 2
        const val MAX_QUERY_TOKENS = 10
        const val MAX_FALLBACK_TOKENS = 6

        private val FTS_OPERATOR_KEYWORDS = setOf("and", "or", "not", "near")

        private val STOP_WORDS = setOf(
            // English natural-language filler words
            "the", "is", "it", "that", "this", "what", "which", "who", "whom", "whose",
            "when", "where", "why", "how", "are", "was", "were", "be", "been", "being",
            "am", "do", "does", "did", "done", "have", "has", "had", "will", "would",
            "can", "could", "should", "may", "might", "must", "shall", "to", "of", "in",
            "on", "at", "for", "with", "about", "from", "into", "by", "as", "an", "my",
            "me", "mine", "you", "your", "yours", "our", "their", "his", "her", "its",
            "we", "they", "he", "she", "say", "says", "said", "write", "wrote", "show",
            "find", "search", "look", "tell", "give", "get", "check", "please", "previous",
            "also", "very", "just", "some", "any", "all", "more", "than", "then",
            // Common Romanized Hindi / Hinglish filler words
            "kya", "hai", "hain", "tha", "thi", "mera", "meri", "mere", "tum", "aap",
            "mujhe", "aur", "par", "mein", "me", "ke", "ka", "ki", "ko", "se", "baare",
            "batao", "bata", "dikhao", "dikha", "bhi", "nahi", "kar", "karo", "kaise", "kab"
        )
    }
}

