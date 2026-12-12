package com.prem.tejas.domain.model

enum class KnowledgeSearchSource {
    NOTE,
    DOCUMENT,
    OCR_PAGE
}

enum class KnowledgeSearchFilter {
    ALL,
    NOTES,
    DOCUMENTS,
    OCR_PAGES
}

sealed interface KnowledgeSearchResult {
    val stableKey: String
    val source: KnowledgeSearchSource
    val title: String
    val subtitle: String
    val snippet: String
    val updatedAtMillis: Long
    val relevanceScore: Int

    data class NoteResult(
        val noteId: Long,
        override val title: String,
        val category: NoteCategory,
        val tags: List<String>,
        val isPinned: Boolean,
        override val snippet: String,
        override val updatedAtMillis: Long,
        override val relevanceScore: Int
    ) : KnowledgeSearchResult {
        override val stableKey: String get() = "note_$noteId"
        override val source: KnowledgeSearchSource get() = KnowledgeSearchSource.NOTE
        override val subtitle: String
            get() = buildString {
                append(category.displayName)
                if (isPinned) append(" • Pinned")
                if (tags.isNotEmpty()) {
                    append(" • ")
                    append(tags.take(3).joinToString(", ") { "#$it" })
                }
            }
    }

    data class DocumentResult(
        val documentId: Long,
        override val title: String,
        val originalFileName: String,
        val category: DocumentCategory,
        val fileExtension: String,
        val isPdf: Boolean,
        val isFileMissing: Boolean,
        override val snippet: String,
        override val updatedAtMillis: Long,
        override val relevanceScore: Int
    ) : KnowledgeSearchResult {
        override val stableKey: String get() = "doc_$documentId"
        override val source: KnowledgeSearchSource get() = KnowledgeSearchSource.DOCUMENT
        override val subtitle: String
            get() = buildString {
                append(category.label)
                if (fileExtension.isNotBlank()) {
                    append(" • ")
                    append(fileExtension.uppercase())
                }
                if (isFileMissing) {
                    append(" • Missing file")
                }
            }
    }

    data class OcrPageResult(
        val ocrPageId: Long,
        val documentId: Long,
        val documentTitle: String,
        val pageNumber: Int,
        val category: DocumentCategory,
        val isFileMissing: Boolean,
        override val snippet: String,
        override val updatedAtMillis: Long,
        override val relevanceScore: Int
    ) : KnowledgeSearchResult {
        override val stableKey: String get() = "ocr_${documentId}_$pageNumber"
        override val source: KnowledgeSearchSource get() = KnowledgeSearchSource.OCR_PAGE
        override val title: String get() = documentTitle
        override val subtitle: String
            get() = buildString {
                append("Page $pageNumber")
                append(" • ")
                append(category.label)
                if (isFileMissing) {
                    append(" • Missing file")
                }
            }
    }
}

data class KnowledgeSearchOverview(
    val activeNoteCount: Int = 0,
    val documentCount: Int = 0,
    val ocrIndexedPageCount: Int = 0,
    val ocrCompletedDocumentCount: Int = 0
)

data class KnowledgeSearchResponse(
    val query: String,
    val results: List<KnowledgeSearchResult>,
    val totalCount: Int,
    val countBySource: Map<KnowledgeSearchSource, Int>
)
