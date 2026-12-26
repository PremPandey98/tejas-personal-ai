package com.prem.tejas.domain.knowledge

/**
 * Supported local knowledge source types for offline FTS-first RAG.
 */
enum class KnowledgeSourceType(val displayLabel: String) {
    NOTE("Note"),
    DOCUMENT("Document"),
    OCR_PAGE("Scanned Page")
}

/**
 * Validated request parameters for local knowledge retrieval.
 *
 * Enforces strict upper bounds so callers cannot silently bypass context-budget safeguards.
 */
data class KnowledgeRetrievalRequest(
    val originalQuery: String,
    val normalizedQuery: String,
    val maxChunks: Int = DEFAULT_MAX_CHUNKS,
    val maxTokenBudget: Int = DEFAULT_MAX_TOKEN_BUDGET,
    val conversationContextHint: String? = null
) {
    init {
        require(maxChunks in 1..MAX_ALLOWED_CHUNKS) {
            "maxChunks must be between 1 and $MAX_ALLOWED_CHUNKS."
        }
        require(maxTokenBudget in MIN_ALLOWED_TOKEN_BUDGET..MAX_ALLOWED_TOKEN_BUDGET) {
            "maxTokenBudget must be between $MIN_ALLOWED_TOKEN_BUDGET and $MAX_ALLOWED_TOKEN_BUDGET."
        }
    }

    companion object {
        const val DEFAULT_MAX_CHUNKS = 3
        const val MAX_ALLOWED_CHUNKS = 6
        const val DEFAULT_MAX_TOKEN_BUDGET = 280
        const val MIN_ALLOWED_TOKEN_BUDGET = 40
        const val MAX_ALLOWED_TOKEN_BUDGET = 512
    }
}

/**
 * Minimal user-facing citation model (no raw filesystem paths or internal database IDs).
 */
data class KnowledgeCitation(
    val sourceType: KnowledgeSourceType,
    val title: String,
    val pageNumber: Int? = null,
    val stableRef: String
) {
    init {
        require(title.isNotBlank()) { "Citation title must not be blank." }
        require(stableRef.isNotBlank()) { "Citation stableRef must not be blank." }
        require(pageNumber == null || pageNumber >= 1) { "Page number must be >= 1 when present." }
    }
}

/**
 * A bounded, ranked knowledge excerpt ready for prompt serialization in later tasks.
 * Never exposes raw filesystem paths or internal database IDs.
 */
data class KnowledgeChunk(
    val sourceType: KnowledgeSourceType,
    val title: String,
    val excerpt: String,
    val pageNumber: Int? = null,
    val relevanceScore: Double,
    val stableSourceRef: String,
    val estimatedTokens: Int
) {
    init {
        require(title.isNotBlank()) { "Chunk title must not be blank." }
        require(excerpt.isNotBlank()) { "Chunk excerpt must not be blank." }
        require(stableSourceRef.isNotBlank()) { "Chunk stableSourceRef must not be blank." }
        require(estimatedTokens >= 0) { "estimatedTokens must be non-negative." }
        require(pageNumber == null || pageNumber >= 1) { "Page number must be >= 1 when present." }
    }

    fun toCitation(): KnowledgeCitation = KnowledgeCitation(
        sourceType = sourceType,
        title = title,
        pageNumber = pageNumber,
        stableRef = stableSourceRef
    )
}

enum class KnowledgeRetrievalStatus {
    SUCCESS,
    EMPTY,
    DISABLED,
    NOT_APPLICABLE,
    INVALID_QUERY,
    FAILED
}

/**
 * Typed outcome returned by local knowledge retrieval.
 */
data class KnowledgeRetrievalResult(
    val status: KnowledgeRetrievalStatus,
    val chunks: List<KnowledgeChunk> = emptyList(),
    val totalEstimatedTokens: Int = 0,
    val citations: List<KnowledgeCitation> = emptyList(),
    val safeMessage: String? = null
) {
    val isSuccess: Boolean get() = status == KnowledgeRetrievalStatus.SUCCESS && chunks.isNotEmpty()

    companion object {
        val EMPTY = KnowledgeRetrievalResult(status = KnowledgeRetrievalStatus.EMPTY)
        val DISABLED = KnowledgeRetrievalResult(status = KnowledgeRetrievalStatus.DISABLED)
        val NOT_APPLICABLE = KnowledgeRetrievalResult(status = KnowledgeRetrievalStatus.NOT_APPLICABLE)
        val INVALID_QUERY = KnowledgeRetrievalResult(status = KnowledgeRetrievalStatus.INVALID_QUERY)

        fun failed(safeMessage: String = "Knowledge retrieval is temporarily unavailable.") =
            KnowledgeRetrievalResult(
                status = KnowledgeRetrievalStatus.FAILED,
                safeMessage = safeMessage
            )
    }
}

