package com.prem.tejas.ui.screens.ocr

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prem.tejas.domain.model.OcrDocumentSummary
import com.prem.tejas.domain.model.OcrPageResult
import com.prem.tejas.domain.model.OcrStatus
import com.prem.tejas.ui.components.PdfPasswordDialog
import com.prem.tejas.ui.theme.TejasSpacing
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun OcrScreen(
    documentId: Long?,
    onBack: () -> Unit,
    onSelectDocument: (Long) -> Unit,
    onScanNewDocument: () -> Unit = {},
    onShowMessage: (String) -> Unit,
    viewModel: OcrViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current

    LaunchedEffect(documentId) {
        viewModel.setDocumentId(documentId)
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is OcrUiEvent.ShowMessage -> onShowMessage(event.message)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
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
                        .background(colors.surfaceVariant.copy(alpha = 0.55f))
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (documentId == null) "OCR Intelligence" else "OCR Results",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (uiState.document != null) {
                        Text(
                            text = uiState.document?.title.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (documentId != null && uiState.pages.any { it.recognizedText.isNotBlank() }) {
                OutlinedButton(
                    onClick = {
                        val combined = viewModel.buildCombinedText(uiState.pages)
                        clipboardManager.setText(AnnotatedString(combined))
                        onShowMessage("All extracted text copied")
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy All")
                }
            } else if (documentId == null) {
                Button(
                    onClick = onScanNewDocument,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Scan New")
                }
            }
        }

        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = colors.primary)
                }
            }

            documentId == null -> {
                OcrHubContent(
                    items = uiState.pdfOverviewItems,
                    onSelectDocument = onSelectDocument,
                    onStartOcr = { id -> viewModel.startOcr(id) }
                )
            }

            else -> {
                OcrDetailContent(
                    summary = uiState.summary,
                    pages = uiState.pages,
                    onStart = { viewModel.startOcr(documentId) },
                    onCancel = { viewModel.cancelOcr(documentId) },
                    onRetry = { viewModel.retryOcr(documentId) },
                    onEnterPassword = viewModel::openPasswordDialog,
                    onCopyPage = { page ->
                        clipboardManager.setText(AnnotatedString(page.recognizedText))
                        onShowMessage("Page ${page.pageNumber} text copied")
                    }
                )
            }
        }
    }

    val errorMsg = uiState.errorMessage
    if (errorMsg != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissError,
            title = { Text("OCR Error") },
            text = { Text(errorMsg) },
            confirmButton = {
                TextButton(onClick = viewModel::dismissError) {
                    Text("OK")
                }
            }
        )
    }

    if (uiState.showPasswordDialog && documentId != null) {
        PdfPasswordDialog(
            documentTitle = uiState.document?.title.orEmpty(),
            isUnlocking = false,
            errorMessage = uiState.passwordError,
            onUnlock = { pwd -> viewModel.unlockAndRunOcr(documentId, pwd) },
            onDismiss = viewModel::dismissPasswordDialog,
            onScanNewDocument = {
                viewModel.dismissPasswordDialog()
                onScanNewDocument()
            }
        )
    }
}

@Composable
private fun OcrHubContent(
    items: List<PdfOcrOverviewItem>,
    onSelectDocument: (Long) -> Unit,
    onStartOcr: (Long) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    if (items.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = colors.surface.copy(alpha = 0.85f),
            border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = TejasSpacing.lg)
        ) {
            Column(
                modifier = Modifier.padding(TejasSpacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DocumentScanner,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(36.dp)
                )
                Text(
                    text = "No PDF documents yet",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Import a scanned or printed PDF in Documents to extract offline text with OCR.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = TejasSpacing.xs, bottom = TejasSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
    ) {
        items(items, key = { it.document.id }) { item ->
            val status = item.summary?.status ?: OcrStatus.NOT_STARTED
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.surface.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { onSelectDocument(item.document.id) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(TejasSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = item.document.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = when {
                            status.isActive && item.summary != null ->
                                "${status.label} · ${item.summary.processedPages}/${item.summary.totalPages} (${item.summary.progressPercent}%)"
                            status == OcrStatus.COMPLETED && item.summary != null ->
                                "Completed · ${item.summary.totalPages} page(s)"
                            else -> status.label
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.primary
                        )
                    }
                    Spacer(modifier = Modifier.width(TejasSpacing.sm))
                    if (status == OcrStatus.NOT_STARTED || status == OcrStatus.FAILED || status == OcrStatus.CANCELLED) {
                        OutlinedButton(
                            onClick = {
                                onStartOcr(item.document.id)
                                onSelectDocument(item.document.id)
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Run OCR")
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onSelectDocument(item.document.id) },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("View")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OcrDetailContent(
    summary: OcrDocumentSummary?,
    pages: List<OcrPageResult>,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onEnterPassword: () -> Unit,
    onCopyPage: (OcrPageResult) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val status = summary?.status ?: OcrStatus.NOT_STARTED

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = TejasSpacing.xs, bottom = TejasSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.surface.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(TejasSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colors.primary.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = status.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                        if (summary != null && summary.updatedAtMillis > 0L) {
                            Text(
                                text = formatOcrTime(summary.updatedAtMillis),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = "OCR-extracted text (local on-device recognition)",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )

                    if (summary != null && summary.totalPages > 0) {
                        Text(
                            text = "Pages processed: ${summary.processedPages} / ${summary.totalPages} (${summary.progressPercent}%)",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurface
                        )
                    }

                    if (status.isActive) {
                        val total = summary?.totalPages ?: 0
                        val current = summary?.currentPage ?: 0
                        if (total > 0) {
                            LinearProgressIndicator(
                                progress = { (summary?.progressPercent ?: 0) / 100f },
                                modifier = Modifier.fillMaxWidth(),
                                color = colors.primary
                            )
                            Text(
                                text = "Recognizing page $current of $total...",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.primary
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = colors.primary
                            )
                            Text(
                                text = "Preparing PDF for OCR...",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.primary
                            )
                        }
                    }

                    if (status == OcrStatus.FAILED && !summary?.errorMessage.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = colors.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = summary?.errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.error
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
                    ) {
                        when {
                            status.isActive -> {
                                OutlinedButton(
                                    onClick = onCancel,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                                        contentColor = colors.error
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Cancel,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Cancel OCR")
                                }
                            }
                            status == OcrStatus.FAILED -> {
                                val isPasswordError = summary?.errorMessage
                                    ?.contains("password", ignoreCase = true) == true
                                if (isPasswordError) {
                                    Button(
                                        onClick = onEnterPassword,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.LockOpen,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Enter Password")
                                    }
                                    OutlinedButton(
                                        onClick = onRetry,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Text("Retry")
                                    }
                                } else {
                                    Button(
                                        onClick = onRetry,
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                        Text("Retry OCR")
                                    }
                                }
                            }
                            status == OcrStatus.COMPLETED -> {
                                OutlinedButton(
                                    onClick = onStart,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Re-run OCR")
                                }
                            }
                            else -> {
                                Button(
                                    onClick = onStart,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Start OCR")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (pages.isEmpty() && !status.isActive) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.surface.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(TejasSpacing.xl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DocumentScanner,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = if (status == OcrStatus.CANCELLED) {
                                "OCR was cancelled"
                            } else {
                                "No OCR text extracted yet"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Tap Start OCR to extract text from each page offline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(pages, key = { it.pageNumber }) { page ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(TejasSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Page ${page.pageNumber}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.primary
                            )
                            if (page.recognizedText.isNotBlank()) {
                                IconButton(
                                    onClick = { onCopyPage(page) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy page ${page.pageNumber}",
                                        modifier = Modifier.size(18.dp),
                                        tint = colors.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Text(
                            text = page.recognizedText.ifBlank { "No text detected on this page." },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (page.recognizedText.isBlank()) {
                                colors.onSurfaceVariant
                            } else {
                                colors.onSurface
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun formatOcrTime(millis: Long): String {
    val sdf = SimpleDateFormat("d MMM, HH:mm", Locale.getDefault())
    return sdf.format(Date(millis))
}

