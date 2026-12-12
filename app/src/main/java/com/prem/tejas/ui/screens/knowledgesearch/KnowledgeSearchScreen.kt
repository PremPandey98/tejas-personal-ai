package com.prem.tejas.ui.screens.knowledgesearch

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prem.tejas.domain.model.KnowledgeSearchFilter
import com.prem.tejas.domain.model.KnowledgeSearchResult
import com.prem.tejas.domain.model.KnowledgeSearchSource
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.components.TejasTextField
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

@Composable
fun KnowledgeSearchScreen(
    onBack: () -> Unit,
    onOpenNote: (Long) -> Unit,
    onOpenDocument: (Long) -> Unit,
    onOpenOcrPage: (documentId: Long, pageNumber: Int) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: KnowledgeSearchViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = TejasTheme.colors
    val materialColors = MaterialTheme.colorScheme

    LaunchedEffect(uiState.errorMessage) {
        val error = uiState.errorMessage
        if (error != null) {
            onShowMessage(error)
            viewModel.dismissError()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = TejasSpacing.md)
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = TejasSpacing.md, bottom = TejasSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(materialColors.surfaceVariant.copy(alpha = 0.55f))
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = materialColors.onSurface
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Knowledge Search",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = materialColors.onSurface
                )
                Text(
                    text = "Offline search across notes, documents & OCR",
                    style = MaterialTheme.typography.bodySmall,
                    color = materialColors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Search Input + Clear button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
        ) {
            TejasTextField(
                value = uiState.query,
                onValueChange = viewModel::onQueryChanged,
                placeholder = "Search notes, documents, or scanned PDF text...",
                modifier = Modifier.weight(1f)
            )
            if (uiState.query.isNotEmpty()) {
                IconButton(
                    onClick = viewModel::onClearQuery,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(materialColors.surfaceVariant.copy(alpha = 0.55f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear search",
                        tint = materialColors.onSurface
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(TejasSpacing.sm))

        // Source Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
        ) {
            FilterChipItem(
                label = "All",
                selected = uiState.selectedFilter == KnowledgeSearchFilter.ALL,
                onClick = { viewModel.onFilterSelected(KnowledgeSearchFilter.ALL) }
            )
            FilterChipItem(
                label = "Notes",
                selected = uiState.selectedFilter == KnowledgeSearchFilter.NOTES,
                onClick = { viewModel.onFilterSelected(KnowledgeSearchFilter.NOTES) }
            )
            FilterChipItem(
                label = "Documents",
                selected = uiState.selectedFilter == KnowledgeSearchFilter.DOCUMENTS,
                onClick = { viewModel.onFilterSelected(KnowledgeSearchFilter.DOCUMENTS) }
            )
            FilterChipItem(
                label = "OCR Text",
                selected = uiState.selectedFilter == KnowledgeSearchFilter.OCR_PAGES,
                onClick = { viewModel.onFilterSelected(KnowledgeSearchFilter.OCR_PAGES) }
            )
        }

        Spacer(modifier = Modifier.height(TejasSpacing.sm))

        when {
            uiState.query.isBlank() -> {
                KnowledgeSearchIdleState(
                    activeNoteCount = uiState.overview.activeNoteCount,
                    documentCount = uiState.overview.documentCount,
                    ocrIndexedPageCount = uiState.overview.ocrIndexedPageCount,
                    ocrCompletedDocumentCount = uiState.overview.ocrCompletedDocumentCount
                )
            }

            uiState.isSearching -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
                    ) {
                        CircularProgressIndicator(color = colors.accentPrimary)
                        Text(
                            text = "Searching offline knowledge base...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = materialColors.onSurfaceVariant
                        )
                    }
                }
            }

            uiState.hasSearched && uiState.results.isEmpty() -> {
                KnowledgeSearchEmptyResults(
                    query = uiState.query,
                    hasDocumentsWithoutOcr = uiState.overview.documentCount > 0 &&
                        uiState.overview.ocrIndexedPageCount == 0,
                    onRetry = viewModel::retrySearch
                )
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = TejasSpacing.xxl),
                    verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
                ) {
                    item(key = "results_summary") {
                        ResultsSummaryRow(
                            totalCount = uiState.totalCount,
                            countBySource = uiState.countBySource
                        )
                    }

                    items(
                        items = uiState.results,
                        key = { it.stableKey }
                    ) { result ->
                        KnowledgeSearchResultCard(
                            result = result,
                            onClick = {
                                when (result) {
                                    is KnowledgeSearchResult.NoteResult -> {
                                        onOpenNote(result.noteId)
                                    }
                                    is KnowledgeSearchResult.DocumentResult -> {
                                        onOpenDocument(result.documentId)
                                    }
                                    is KnowledgeSearchResult.OcrPageResult -> {
                                        if (result.isFileMissing) {
                                            onShowMessage("The PDF file for \"${result.documentTitle}\" is missing.")
                                        } else {
                                            onOpenOcrPage(result.documentId, result.pageNumber)
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChipItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = TejasTheme.colors
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = colors.accentPrimary.copy(alpha = 0.18f),
            selectedLabelColor = colors.accentPrimary
        )
    )
}

@Composable
private fun ResultsSummaryRow(
    totalCount: Int,
    countBySource: Map<KnowledgeSearchSource, Int>
) {
    val materialColors = MaterialTheme.colorScheme
    val noteCount = countBySource[KnowledgeSearchSource.NOTE] ?: 0
    val docCount = countBySource[KnowledgeSearchSource.DOCUMENT] ?: 0
    val ocrCount = countBySource[KnowledgeSearchSource.OCR_PAGE] ?: 0

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = TejasSpacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$totalCount result${if (totalCount == 1) "" else "s"}",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = materialColors.onSurface
        )
        Text(
            text = "$noteCount Notes • $docCount Docs • $ocrCount OCR",
            style = MaterialTheme.typography.labelSmall,
            color = materialColors.onSurfaceVariant
        )
    }
}

@Composable
private fun KnowledgeSearchResultCard(
    result: KnowledgeSearchResult,
    onClick: () -> Unit
) {
    val colors = TejasTheme.colors
    val materialColors = MaterialTheme.colorScheme

    val (badgeLabel, icon) = when (result.source) {
        KnowledgeSearchSource.NOTE -> "Note" to Icons.Rounded.EditNote
        KnowledgeSearchSource.DOCUMENT -> "Document" to Icons.Rounded.Description
        KnowledgeSearchSource.OCR_PAGE -> "OCR Match" to Icons.Rounded.DocumentScanner
    }

    SpatialGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TejasShapeTokens.CardShape)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(TejasSpacing.md),
            verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = badgeLabel,
                        tint = colors.accentPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = result.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = materialColors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = TejasShapeTokens.ChipShape,
                    color = colors.accentPrimary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, colors.accentPrimary.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accentPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            if (result.subtitle.isNotBlank()) {
                Text(
                    text = result.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = materialColors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (result.snippet.isNotBlank()) {
                Text(
                    text = result.snippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = materialColors.onSurface.copy(alpha = 0.88f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun KnowledgeSearchIdleState(
    activeNoteCount: Int,
    documentCount: Int,
    ocrIndexedPageCount: Int,
    ocrCompletedDocumentCount: Int
) {
    val colors = TejasTheme.colors
    val materialColors = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = TejasSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)
    ) {
        SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(TejasSpacing.md),
                verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = colors.accentPrimary
                    )
                    Text(
                        text = "Search your Personal Knowledge Hub",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = materialColors.onSurface
                    )
                }
                Text(
                    text = "Type a keyword or \"exact phrase\" to search across your notes, imported document metadata, and OCR-extracted PDF pages — 100% locally on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = materialColors.onSurfaceVariant
                )
            }
        }

        SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(TejasSpacing.md),
                verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
            ) {
                Text(
                    text = "Local Index Overview",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = materialColors.onSurface
                )
                Text(
                    text = "• Active Notes: $activeNoteCount",
                    style = MaterialTheme.typography.bodySmall,
                    color = materialColors.onSurfaceVariant
                )
                Text(
                    text = "• Imported Documents: $documentCount",
                    style = MaterialTheme.typography.bodySmall,
                    color = materialColors.onSurfaceVariant
                )
                Text(
                    text = "• OCR Indexed Pages: $ocrIndexedPageCount ($ocrCompletedDocumentCount document${if (ocrCompletedDocumentCount == 1) "" else "s"})",
                    style = MaterialTheme.typography.bodySmall,
                    color = materialColors.onSurfaceVariant
                )
                if (documentCount > 0 && ocrIndexedPageCount == 0) {
                    Spacer(modifier = Modifier.height(TejasSpacing.xs))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = colors.accentPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Tip: Run OCR on scanned PDFs in Documents or OCR to make their page text searchable here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.accentPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KnowledgeSearchEmptyResults(
    query: String,
    hasDocumentsWithoutOcr: Boolean,
    onRetry: () -> Unit
) {
    val colors = TejasTheme.colors
    val materialColors = MaterialTheme.colorScheme

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        SpatialGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TejasSpacing.sm)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(TejasSpacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = colors.accentPrimary,
                    modifier = Modifier.size(36.dp)
                )
                Text(
                    text = "No matches for \"$query\"",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = materialColors.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (hasDocumentsWithoutOcr) {
                        "Try another keyword, switch source filters, or run OCR on your PDFs so scanned page text is indexed."
                    } else {
                        "Try fewer words, check spelling, or switch the source filter above."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = materialColors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                TextButton(onClick = onRetry) {
                    Text("Search again")
                }
            }
        }
    }
}

