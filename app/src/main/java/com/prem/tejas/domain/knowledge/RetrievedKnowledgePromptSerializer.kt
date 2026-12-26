package com.prem.tejas.domain.knowledge

import com.prem.tejas.domain.memory.SavedMemoryPromptSerializer

/**
 * Pure Kotlin single-pass serializer for retrieved local knowledge inserted into the
 * `<retrieved_knowledge>` prompt boundary.
 *
 * Reuses [SavedMemoryPromptSerializer.sanitize] so both memory and knowledge enforce the
 * exact same single-pass escaping (`&`, `<`, `>`, CR/LF/tabs/control chars -> space) with
 * zero double escaping and zero duplicate sanitizer logic.
 *
 * Never includes raw filesystem paths, internal database IDs, or `stableSourceRef`.
 */
object RetrievedKnowledgePromptSerializer {

    /**
     * Formats a single [KnowledgeChunk] into safe untrusted evidence lines, or returns `null`
     * if sanitized title or excerpt is empty.
     */
    fun formatChunk(chunk: KnowledgeChunk): Pair<String, String>? {
        val safeTitle = SavedMemoryPromptSerializer.sanitize(chunk.title)
        val safeExcerpt = SavedMemoryPromptSerializer.sanitize(chunk.excerpt)
        if (safeTitle.isEmpty() || safeExcerpt.isEmpty()) return null

        val sourceHeader = when {
            chunk.pageNumber != null ->
                "[Source: ${chunk.sourceType.displayLabel} — $safeTitle, Page ${chunk.pageNumber}]"
            else ->
                "[Source: ${chunk.sourceType.displayLabel} — $safeTitle]"
        }
        return sourceHeader to safeExcerpt
    }
}

