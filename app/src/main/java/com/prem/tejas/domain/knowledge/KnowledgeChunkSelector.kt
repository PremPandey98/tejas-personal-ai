package com.prem.tejas.domain.knowledge

import com.prem.tejas.domain.conversation.ConservativeTokenEstimator
import com.prem.tejas.domain.conversation.TokenEstimator
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Intermediate candidate passed from [KnowledgeRetrievalService] into [KnowledgeChunkSelector].
 */
data class RawKnowledgeSourceCandidate(
    val sourceType: KnowledgeSourceType,
    val title: String,
    val fullText: String,
    val pageNumber: Int? = null,
    val stableSourceRef: String,
    val baseScore: Double,
    val updatedAtMillis: Long = 0L
)

/**
 * Bounded selection output returned by [KnowledgeChunkSelector].
 */
data class SelectedKnowledgeChunks(
    val chunks: List<KnowledgeChunk>,
    val totalEstimatedTokens: Int
)

/**
 * Pure Kotlin deterministic excerpt selector, deduplicator, source-diversity enforcer,
 * and token-budgeter for local FTS-first RAG.
 *
 * All token counts are conservative approximations via [TokenEstimator], NOT exact BPE counts.
 */
@Singleton
class KnowledgeChunkSelector internal constructor(
    private val tokenEstimator: TokenEstimator
) {
    @Inject
    constructor() : this(ConservativeTokenEstimator())

    fun selectTopChunks(
        candidates: List<RawKnowledgeSourceCandidate>,
        meaningfulTokens: List<String>,
        maxChunks: Int = KnowledgeRetrievalRequest.DEFAULT_MAX_CHUNKS,
        maxTokenBudget: Int = KnowledgeRetrievalRequest.DEFAULT_MAX_TOKEN_BUDGET
    ): SelectedKnowledgeChunks {
        if (candidates.isEmpty() || maxChunks <= 0 || maxTokenBudget <= SECTION_WRAPPER_OVERHEAD_TOKENS) {
            return SelectedKnowledgeChunks(emptyList(), 0)
        }

        val queryTokenSet = meaningfulTokens.map { it.lowercase() }.toSet()
        val queryPhrase = meaningfulTokens.joinToString(" ").lowercase()

        val scored = candidates
            .asSequence()
            .filter { it.title.isNotBlank() && it.fullText.isNotBlank() && it.stableSourceRef.isNotBlank() }
            .mapNotNull { candidate ->
                val excerpt = selectExcerpt(
                    fullText = candidate.fullText,
                    meaningfulTokens = meaningfulTokens,
                    targetMaxChars = TARGET_EXCERPT_MAX_CHARS
                ) ?: return@mapNotNull null

                val score = scoreCandidate(candidate, excerpt, queryTokenSet, queryPhrase)
                ScoredExcerpt(candidate, excerpt, score)
            }
            .sortedWith(
                compareByDescending<ScoredExcerpt> { it.score }
                    .thenByDescending { it.candidate.updatedAtMillis }
                    .thenBy { it.candidate.stableSourceRef }
            )
            .toList()

        if (scored.isEmpty()) {
            return SelectedKnowledgeChunks(emptyList(), 0)
        }

        val selected = ArrayList<KnowledgeChunk>(maxChunks)
        val seenNormalizedExcerpts = HashSet<String>()
        val seenTokenSets = ArrayList<Set<String>>()
        val countBySourceGroup = HashMap<String, Int>()
        var usedTokens = SECTION_WRAPPER_OVERHEAD_TOKENS

        // Pass 1: maximize source diversity (at most 1 chunk per source group).
        // Pass 2: if budget & slots remain, allow up to MAX_CHUNKS_PER_SOURCE (2) per source group.
        for (sourceCap in 1..MAX_CHUNKS_PER_SOURCE) {
            for (item in scored) {
                if (selected.size >= maxChunks) break
                val remainingTokens = maxTokenBudget - usedTokens
                if (remainingTokens < MIN_CHUNK_TOKENS) break

                val sourceGroup = sourceGroupKey(item.candidate.sourceType, item.candidate.stableSourceRef)
                val currentCount = countBySourceGroup[sourceGroup] ?: 0
                if (currentCount >= sourceCap) continue

                val normalizedKey = normalizeForComparison(item.excerpt)
                if (normalizedKey.isEmpty() || normalizedKey in seenNormalizedExcerpts) continue

                val excerptTokens = tokenizeForOverlap(item.excerpt)
                if (seenTokenSets.any { jaccardSimilarity(it, excerptTokens) >= OVERLAP_THRESHOLD }) {
                    continue
                }

                val formattedLine = formatForEstimate(item.candidate.title, item.candidate.pageNumber, item.excerpt)
                val estimatedTokens = tokenEstimator.estimateTextTokens(formattedLine)

                val (finalExcerpt, finalTokens) = if (estimatedTokens <= remainingTokens) {
                    item.excerpt to estimatedTokens
                } else {
                    val truncated = truncateAtWordBoundary(
                        title = item.candidate.title,
                        pageNumber = item.candidate.pageNumber,
                        text = item.excerpt,
                        remainingTokens = remainingTokens
                    ) ?: continue
                    truncated to tokenEstimator.estimateTextTokens(
                        formatForEstimate(item.candidate.title, item.candidate.pageNumber, truncated)
                    )
                }

                if (finalExcerpt.isBlank()) continue

                selected.add(
                    KnowledgeChunk(
                        sourceType = item.candidate.sourceType,
                        title = item.candidate.title.trim(),
                        excerpt = finalExcerpt,
                        pageNumber = item.candidate.pageNumber,
                        relevanceScore = item.score,
                        stableSourceRef = item.candidate.stableSourceRef,
                        estimatedTokens = finalTokens
                    )
                )
                seenNormalizedExcerpts.add(normalizedKey)
                seenTokenSets.add(excerptTokens)
                countBySourceGroup[sourceGroup] = currentCount + 1
                usedTokens += finalTokens
            }
        }

        return if (selected.isEmpty()) {
            SelectedKnowledgeChunks(emptyList(), 0)
        } else {
            SelectedKnowledgeChunks(selected, usedTokens)
        }
    }

    /**
     * Selects a coherent excerpt (~250–450 chars target) centered around matched query terms,
     * preferring paragraph and sentence boundaries without cutting mid-word.
     */
    internal fun selectExcerpt(
        fullText: String,
        meaningfulTokens: List<String>,
        targetMaxChars: Int = TARGET_EXCERPT_MAX_CHARS
    ): String? {
        val cleaned = fullText.replace("\r\n", "\n").replace("\r", "\n").trim()
        if (cleaned.isEmpty()) return null
        if (cleaned.length <= targetMaxChars) {
            return cleaned.replace(MULTI_BLANK_LINE_REGEX, "\n").trim()
        }

        val units = splitIntoUnits(cleaned)
        if (units.isEmpty()) return null

        val lowerTokens = meaningfulTokens.map { it.lowercase() }.filter { it.isNotEmpty() }.distinct()
        val unitScores = units.map { unit ->
            val lowerUnit = unit.lowercase()
            lowerTokens.count { token -> lowerUnit.contains(token) }
        }

        val bestIndex = unitScores.indices.maxByOrNull { unitScores[it] } ?: 0
        var startIdx = bestIndex
        var endIdx = bestIndex
        var length = units[bestIndex].length

        // Expand outward with neighboring sentences/paragraphs while staying within target size.
        while (true) {
            val canExpandLeft = startIdx > 0 && length + 1 + units[startIdx - 1].length <= targetMaxChars
            val canExpandRight = endIdx < units.lastIndex && length + 1 + units[endIdx + 1].length <= targetMaxChars
            if (!canExpandLeft && !canExpandRight) break

            val leftScore = if (canExpandLeft) unitScores[startIdx - 1] else -1
            val rightScore = if (canExpandRight) unitScores[endIdx + 1] else -1

            if (rightScore >= leftScore && canExpandRight) {
                endIdx++
                length += 1 + units[endIdx].length
            } else if (canExpandLeft) {
                startIdx--
                length += 1 + units[startIdx].length
            } else {
                break
            }
        }

        val joined = units.subList(startIdx, endIdx + 1).joinToString(" ").trim()
        if (joined.length <= targetMaxChars) return joined

        // Fallback for a single huge paragraph without sentence breaks: window around first match.
        return windowAroundMatch(joined, lowerTokens, targetMaxChars)
    }

    private fun splitIntoUnits(text: String): List<String> {
        val result = ArrayList<String>()
        for (paragraph in text.split(PARAGRAPH_SPLIT_REGEX)) {
            val trimmedPara = paragraph.trim()
            if (trimmedPara.isEmpty()) continue
            if (trimmedPara.length <= TARGET_EXCERPT_MAX_CHARS) {
                result.add(trimmedPara)
            } else {
                val sentences = trimmedPara.split(SENTENCE_SPLIT_REGEX)
                for (sentence in sentences) {
                    val s = sentence.trim()
                    if (s.isNotEmpty()) result.add(s)
                }
            }
        }
        return result
    }

    private fun windowAroundMatch(
        text: String,
        lowerTokens: List<String>,
        maxChars: Int
    ): String {
        val lower = text.lowercase()
        val firstMatch = lowerTokens.map { lower.indexOf(it) }.filter { it >= 0 }.minOrNull() ?: 0
        val startRaw = (firstMatch - maxChars / 3).coerceAtLeast(0)
        val endRaw = (startRaw + maxChars).coerceAtMost(text.length)

        var start = startRaw
        if (start > 0) {
            val nextSpace = text.indexOf(' ', start)
            if (nextSpace in (start + 1) until endRaw) start = nextSpace + 1
        }
        var end = endRaw
        if (end < text.length) {
            val prevSpace = text.lastIndexOf(' ', end)
            if (prevSpace > start) end = prevSpace
        }

        val slice = text.substring(start, end).trim()
        return buildString {
            if (start > 0) append("…")
            append(slice)
            if (end < text.length) append("…")
        }
    }

    private fun truncateAtWordBoundary(
        title: String,
        pageNumber: Int?,
        text: String,
        remainingTokens: Int
    ): String? {
        val words = text.split(WHITESPACE_REGEX).filter { it.isNotBlank() }
        if (words.isEmpty()) return null

        val sb = StringBuilder()
        var best: String? = null
        for (word in words) {
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(word)
            val candidate = "$sb…"
            if (tokenEstimator.estimateTextTokens(formatForEstimate(title, pageNumber, candidate)) <= remainingTokens) {
                best = candidate
            } else {
                break
            }
        }
        return best
    }

    private fun scoreCandidate(
        candidate: RawKnowledgeSourceCandidate,
        excerpt: String,
        queryTokenSet: Set<String>,
        queryPhrase: String
    ): Double {
        var score = candidate.baseScore
        val lowerTitle = candidate.title.lowercase()
        val lowerExcerpt = excerpt.lowercase()

        if (queryPhrase.isNotEmpty() && lowerTitle.contains(queryPhrase)) score += 10.0
        if (queryPhrase.isNotEmpty() && lowerExcerpt.contains(queryPhrase)) score += 8.0

        var matched = 0
        for (token in queryTokenSet) {
            if (lowerTitle.contains(token)) score += 4.0
            if (lowerExcerpt.contains(token)) {
                score += 2.5
                matched++
            }
        }
        if (queryTokenSet.size > 1 && matched == queryTokenSet.size) {
            score += 5.0
        }
        return score
    }

    private fun sourceGroupKey(type: KnowledgeSourceType, stableRef: String): String =
        when (type) {
            KnowledgeSourceType.OCR_PAGE -> stableRef.substringBefore(":p")
            else -> "${type.name}:$stableRef"
        }

    private fun normalizeForComparison(text: String): String =
        text.lowercase().replace(WHITESPACE_REGEX, " ").trim()

    private fun tokenizeForOverlap(text: String): Set<String> =
        OVERLAP_TOKEN_REGEX.findAll(text.lowercase())
            .map { it.value }
            .filter { it.length >= 2 }
            .toSet()

    private fun jaccardSimilarity(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val intersection = a.count { it in b }
        val union = a.size + b.size - intersection
        return if (union <= 0) 0.0 else intersection.toDouble() / union.toDouble()
    }

    private fun formatForEstimate(title: String, pageNumber: Int?, excerpt: String): String {
        val pageLabel = pageNumber?.let { " (p.$it)" }.orEmpty()
        return "- $title$pageLabel: $excerpt"
    }

    private data class ScoredExcerpt(
        val candidate: RawKnowledgeSourceCandidate,
        val excerpt: String,
        val score: Double
    )

    companion object {
        const val TARGET_EXCERPT_MAX_CHARS = 420
        const val SECTION_WRAPPER_OVERHEAD_TOKENS = 36
        private const val MAX_CHUNKS_PER_SOURCE = 2
        private const val MIN_CHUNK_TOKENS = 10
        private const val OVERLAP_THRESHOLD = 0.75

        private val PARAGRAPH_SPLIT_REGEX = Regex("\\n\\s*\\n+")
        private val SENTENCE_SPLIT_REGEX = Regex("(?<=[.!?])\\s+")
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val MULTI_BLANK_LINE_REGEX = Regex("\\n{2,}")
        private val OVERLAP_TOKEN_REGEX = Regex("""[\p{L}\p{N}]+""")
    }
}

