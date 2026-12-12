package com.prem.tejas.ui.screens.documents

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TextSnippet
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prem.tejas.data.documents.TextFormatKind
import com.prem.tejas.domain.model.DocumentFormatSupport
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

@Composable
fun DocumentPreviewScreen(
    documentId: Long,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    viewModel: DocumentPreviewViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = TejasTheme.colors
    val materialColors = MaterialTheme.colorScheme
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current

    LaunchedEffect(documentId) {
        viewModel.loadDocument(documentId)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(horizontal = TejasSpacing.md)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = TejasSpacing.md, bottom = TejasSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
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
                        text = uiState.documentTitle.ifBlank { "Document Preview" },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = materialColors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!uiState.isLoading && uiState.error == null) {
                        val subtitle = buildString {
                            if (uiState.fileExtension.isNotBlank()) {
                                append(uiState.fileExtension)
                            }
                            if (uiState.encodingLabel.isNotBlank()) {
                                if (isNotEmpty()) append(" · ")
                                append(uiState.encodingLabel)
                            }
                            if (uiState.totalBytes > 0L) {
                                if (isNotEmpty()) append(" · ")
                                append(DocumentFormatSupport.formatFileSize(uiState.totalBytes))
                            }
                        }
                        if (subtitle.isNotBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (!uiState.isLoading && uiState.error == null && uiState.rawText.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)) {
                    if (uiState.formatKind == TextFormatKind.CSV && uiState.csvRows.isNotEmpty()) {
                        IconButton(
                            onClick = viewModel::toggleCsvMode,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(colors.accentPrimary.copy(alpha = 0.14f))
                        ) {
                            Icon(
                                imageVector = if (uiState.showCsvAsTable) {
                                    Icons.Rounded.TextSnippet
                                } else {
                                    Icons.Rounded.TableChart
                                },
                                contentDescription = if (uiState.showCsvAsTable) {
                                    "Show raw text"
                                } else {
                                    "Show CSV table"
                                },
                                tint = colors.accentPrimary
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(uiState.rawText))
                            onShowMessage("Document text copied")
                        },
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(materialColors.surfaceVariant.copy(alpha = 0.55f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copy text",
                            tint = materialColors.onSurface
                        )
                    }
                }
            }
        }

        if (uiState.isTruncated && uiState.error == null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.accentPrimary.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, colors.accentPrimary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = TejasSpacing.sm)
            ) {
                Text(
                    text = "Showing first ${DocumentFormatSupport.formatFileSize(uiState.previewBytes.toLong())} of ${DocumentFormatSupport.formatFileSize(uiState.totalBytes)} to preserve memory.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.accentPrimary,
                    modifier = Modifier.padding(TejasSpacing.sm)
                )
            }
        }

        val err = uiState.error
        when {
            uiState.isLoading -> {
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
                            text = "Reading document...",
                            style = MaterialTheme.typography.bodySmall,
                            color = materialColors.onSurfaceVariant
                        )
                    }
                }
            }

            err != null -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    SpatialGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(TejasSpacing.md)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(TejasSpacing.xl),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = materialColors.error,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = err.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = materialColors.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = err.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = materialColors.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(TejasSpacing.xs))
                            Row(horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)) {
                                OutlinedButton(onClick = onBack) {
                                    Text("Back")
                                }
                                Button(onClick = viewModel::retry) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry")
                                }
                            }
                        }
                    }
                }
            }

            uiState.formatKind == TextFormatKind.CSV &&
                uiState.showCsvAsTable &&
                uiState.csvRows.isNotEmpty() -> {
                CsvPreviewTable(
                    rows = uiState.csvRows,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(bottom = TejasSpacing.md)
                )
            }

            else -> {
                SpatialGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(bottom = TejasSpacing.md)
                ) {
                    SelectionContainer {
                        Text(
                            text = uiState.rawText,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = if (uiState.formatKind == TextFormatKind.CSV) {
                                    FontFamily.Monospace
                                } else {
                                    FontFamily.Default
                                }
                            ),
                            color = materialColors.onSurface,
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(TejasSpacing.md)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CsvPreviewTable(
    rows: List<List<String>>,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    val materialColors = MaterialTheme.colorScheme
    val columnCount = rows.maxOfOrNull { it.size } ?: 0
    val hScroll = rememberScrollState()

    Surface(
        shape = TejasShapeTokens.CardShape,
        color = colors.surfaceContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, materialColors.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(hScroll),
            contentPadding = PaddingValues(vertical = TejasSpacing.xs)
        ) {
            itemsIndexed(rows) { rowIndex, row ->
                val isHeader = rowIndex == 0
                Row(
                    modifier = Modifier
                        .background(
                            if (isHeader) {
                                colors.accentPrimary.copy(alpha = 0.14f)
                            } else if (rowIndex % 2 == 1) {
                                materialColors.surfaceVariant.copy(alpha = 0.18f)
                            } else {
                                materialColors.surface.copy(alpha = 0f)
                            }
                        )
                        .padding(horizontal = TejasSpacing.sm, vertical = TejasSpacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
                ) {
                    Text(
                        text = if (isHeader) "#" else "$rowIndex",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        modifier = Modifier.width(34.dp)
                    )
                    for (col in 0 until columnCount) {
                        val value = row.getOrElse(col) { "" }
                        Text(
                            text = value.ifEmpty { "—" },
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = if (isHeader) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = if (isHeader) colors.accentPrimary else materialColors.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(min = 110.dp, max = 240.dp)
                        )
                    }
                }
                if (rowIndex < rows.lastIndex) {
                    HorizontalDivider(
                        color = materialColors.outlineVariant.copy(alpha = 0.25f)
                    )
                }
            }
        }
    }
}

