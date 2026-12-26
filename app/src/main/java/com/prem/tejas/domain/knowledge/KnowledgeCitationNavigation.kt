package com.prem.tejas.domain.knowledge

/**
 * Validated in-app navigation target parsed from a [KnowledgeCitation.stableRef].
 * Never exposes raw filesystem paths.
 */
sealed interface KnowledgeCitationTarget {
    data class Note(val noteId: Long) : KnowledgeCitationTarget
    data class PdfPage(val documentId: Long, val pageNumber: Int) : KnowledgeCitationTarget
    data class Document(val documentId: Long) : KnowledgeCitationTarget
}

/**
 * Pure Kotlin helper for formatting safe, user-facing citation labels and strictly parsing
 * citation navigation targets.
 */
object KnowledgeCitationNavigation {

    private val NOTE_REF_REGEX = Regex("^note:([1-9]\\d*)$")
    private val OCR_PAGE_REF_REGEX = Regex("^ocr:([1-9]\\d*):p([1-9]\\d*)$")
    private val DOCUMENT_REF_REGEX = Regex("^doc:([1-9]\\d*)$")
    private val CONTROL_CHARS_REGEX = Regex("[\\p{Cntrl}]+")
    private val WHITESPACE_REGEX = Regex("\\s+")

    /**
     * Parses and validates [citation] into a typed [KnowledgeCitationTarget], or returns `null`
     * if the reference is malformed, mismatched with [KnowledgeCitation.sourceType], or unsafe.
     */
    fun parseTarget(citation: KnowledgeCitation): KnowledgeCitationTarget? {
        val ref = citation.stableRef.trim()
        return when (citation.sourceType) {
            KnowledgeSourceType.NOTE -> {
                val match = NOTE_REF_REGEX.matchEntire(ref) ?: return null
                val noteId = match.groupValues[1].toLongOrNull()?.takeIf { it > 0L } ?: return null
                KnowledgeCitationTarget.Note(noteId = noteId)
            }
            KnowledgeSourceType.OCR_PAGE -> {
                val match = OCR_PAGE_REF_REGEX.matchEntire(ref) ?: return null
                val documentId = match.groupValues[1].toLongOrNull()?.takeIf { it > 0L } ?: return null
                val pageFromRef = match.groupValues[2].toIntOrNull()?.takeIf { it >= 1 } ?: return null
                // If pageNumber is present on the citation, it must match the reference.
                if (citation.pageNumber != null && citation.pageNumber != pageFromRef) return null
                KnowledgeCitationTarget.PdfPage(documentId = documentId, pageNumber = pageFromRef)
            }
            KnowledgeSourceType.DOCUMENT -> {
                val match = DOCUMENT_REF_REGEX.matchEntire(ref) ?: return null
                val documentId = match.groupValues[1].toLongOrNull()?.takeIf { it > 0L } ?: return null
                KnowledgeCitationTarget.Document(documentId = documentId)
            }
        }
    }

    /**
     * Formats a compact, user-visible citation label with no raw database IDs or file paths:
     * - `Note · Project Plan`
     * - `PDF · Resume · Page 3`
     * - `Document · Interview Preparation`
     */
    fun formatLabel(citation: KnowledgeCitation): String {
        val safeTitle = sanitizeDisplayTitle(citation.title, citation.sourceType)
        return when (citation.sourceType) {
            KnowledgeSourceType.NOTE -> "Note · $safeTitle"
            KnowledgeSourceType.OCR_PAGE -> {
                val page = citation.pageNumber?.takeIf { it >= 1 }
                if (page != null) {
                    "PDF · $safeTitle · Page $page"
                } else {
                    "PDF · $safeTitle"
                }
            }
            KnowledgeSourceType.DOCUMENT -> "Document · $safeTitle"
        }
    }

    private fun sanitizeDisplayTitle(rawTitle: String, sourceType: KnowledgeSourceType): String {
        val cleaned = rawTitle
            .replace(CONTROL_CHARS_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
        if (cleaned.isNotEmpty()) return cleaned
        return when (sourceType) {
            KnowledgeSourceType.NOTE -> "Untitled Note"
            KnowledgeSourceType.OCR_PAGE -> "Scanned Document"
            KnowledgeSourceType.DOCUMENT -> "Document"
        }
    }
}

