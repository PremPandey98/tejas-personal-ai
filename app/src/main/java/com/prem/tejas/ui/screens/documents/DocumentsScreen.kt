package com.prem.tejas.ui.screens.documents

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prem.tejas.domain.model.Document
import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.domain.model.DocumentFormatSupport
import com.prem.tejas.domain.model.DocumentImportProgress
import com.prem.tejas.domain.model.DocumentSortOption
import com.prem.tejas.ui.screens.documents.components.DocumentDetailsSheet
import com.prem.tejas.ui.theme.TejasSpacing
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DocumentsScreen(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    onOpenPdf: (Long) -> Unit = {},
    onOpenTextPreview: (Long) -> Unit = {},
    onOpenOcr: (Long) -> Unit = {},
    onScanNewDocument: () -> Unit = {},
    initialDocumentId: Long? = null,
    onConsumeInitialDocumentId: () -> Unit = {},
    viewModel: DocumentsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        viewModel.onImportUrisSelected(uris)
    }

    LaunchedEffect(initialDocumentId) {
        if (initialDocumentId != null) {
            viewModel.openDocumentById(initialDocumentId)
            onConsumeInitialDocumentId()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is DocumentsUiEvent.ShowMessage -> onShowMessage(event.message)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = TejasSpacing.md)
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = TejasSpacing.md, bottom = TejasSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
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
                Text(
                    text = "Documents",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.onBackground
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)) {
                IconButton(
                    onClick = onScanNewDocument,
                    enabled = !uiState.isImporting,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(colors.primary.copy(alpha = 0.16f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = "Scan new document",
                        tint = colors.primary
                    )
                }

                IconButton(
                    onClick = { viewModel.refreshAvailability(showFeedback = true) },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceVariant.copy(alpha = 0.55f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh documents",
                        tint = colors.onSurface
                    )
                }

                IconButton(
                    onClick = {
                        documentPickerLauncher.launch(DocumentFormatSupport.safPickerMimeTypes)
                    },
                    enabled = !uiState.isImporting,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(colors.primary.copy(alpha = 0.16f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Import documents",
                        tint = colors.primary
                    )
                }
            }
        }

        // Search Bar
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = viewModel::onSearchQueryChanged,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search documents...") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant
                )
            },
            trailingIcon = {
                if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search"
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp)
        )

        Spacer(modifier = Modifier.height(TejasSpacing.sm))

        // Summary + Sort row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${uiState.totalDocumentCount} stored",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )

            Box {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.4f)),
                    modifier = Modifier.clickable { sortMenuExpanded = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = "Sort documents",
                            tint = colors.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = uiState.sortOption.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurface
                        )
                    }
                }

                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false }
                ) {
                    DocumentSortOption.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label) },
                            onClick = {
                                sortMenuExpanded = false
                                viewModel.onSortOptionSelected(option)
                            }
                        )
                    }
                }
            }
        }

        // Category Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = TejasSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
        ) {
            DocumentCategory.entries.forEach { category ->
                val selected = uiState.selectedCategory == category
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.onCategorySelected(category) },
                    label = { Text(category.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.primary.copy(alpha = 0.18f),
                        selectedLabelColor = colors.primary
                    )
                )
            }
        }

        // Import progress banner
        val progress = uiState.importProgress
        if (uiState.isImporting && progress != null) {
            ImportProgressCard(progress = progress)
            Spacer(modifier = Modifier.height(TejasSpacing.sm))
        }

        // Missing file warning banner
        if (uiState.missingFileCount > 0) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.errorContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, colors.error.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = TejasSpacing.sm)
            ) {
                Row(
                    modifier = Modifier.padding(TejasSpacing.sm),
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
                        text = "${uiState.missingFileCount} document(s) missing from private storage.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error
                    )
                }
            }
        }

        // Content Area
        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = colors.primary)
                }
            }

            uiState.documents.isEmpty() -> {
                EmptyDocumentsCard(
                    hasFilters = uiState.searchQuery.isNotBlank() || uiState.selectedCategory != null,
                    onImportClick = {
                        documentPickerLauncher.launch(DocumentFormatSupport.safPickerMimeTypes)
                    }
                )
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = TejasSpacing.xs, bottom = TejasSpacing.xl),
                    verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
                ) {
                    items(
                        items = uiState.documents,
                        key = { it.id }
                    ) { document ->
                        val openMode = DocumentFormatSupport.resolveOpenMode(
                            extension = document.fileExtension,
                            mimeType = document.mimeType
                        )
                        DocumentItemCard(
                            document = document,
                            onClick = {
                                when (openMode) {
                                    DocumentFormatSupport.OpenMode.PDF_VIEWER ->
                                        onOpenPdf(document.id)
                                    DocumentFormatSupport.OpenMode.TEXT_PREVIEW ->
                                        onOpenTextPreview(document.id)
                                    DocumentFormatSupport.OpenMode.EXTERNAL_VIEWER ->
                                        viewModel.openExternalDocument(document)
                                }
                            },
                            onDetailsClick = { viewModel.openDocumentDetails(document) },
                            onRenameClick = { viewModel.requestRename(document) },
                            onDeleteClick = { viewModel.requestDelete(document) }
                        )
                    }
                }
            }
        }
    }

    // Metadata / Details sheet
    val selectedDoc = uiState.selectedDocument
    if (selectedDoc != null) {
        DocumentDetailsSheet(
            document = selectedDoc,
            onDismiss = viewModel::closeDocumentDetails,
            onOpenPdfClick = if (isPdfDocument(selectedDoc)) {
                {
                    viewModel.closeDocumentDetails()
                    onOpenPdf(selectedDoc.id)
                }
            } else {
                null
            },
            onOpenDocumentClick = if (!isPdfDocument(selectedDoc)) {
                {
                    val openMode = DocumentFormatSupport.resolveOpenMode(
                        extension = selectedDoc.fileExtension,
                        mimeType = selectedDoc.mimeType
                    )
                    viewModel.closeDocumentDetails()
                    when (openMode) {
                        DocumentFormatSupport.OpenMode.PDF_VIEWER -> onOpenPdf(selectedDoc.id)
                        DocumentFormatSupport.OpenMode.TEXT_PREVIEW -> onOpenTextPreview(selectedDoc.id)
                        DocumentFormatSupport.OpenMode.EXTERNAL_VIEWER ->
                            viewModel.openExternalDocument(selectedDoc)
                    }
                }
            } else {
                null
            },
            onOpenOcrClick = if (isPdfDocument(selectedDoc)) {
                {
                    viewModel.closeDocumentDetails()
                    onOpenOcr(selectedDoc.id)
                }
            } else {
                null
            },
            onRenameClick = { viewModel.requestRename(selectedDoc) },
            onCategorySelected = { category -> viewModel.onUpdateCategory(selectedDoc, category) },
            onDeleteClick = { viewModel.requestDelete(selectedDoc) }
        )
    }

    // Rename dialog
    val renameTarget = uiState.renameTarget
    if (renameTarget != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissRename,
            title = { Text("Rename Document") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)) {
                    OutlinedTextField(
                        value = uiState.renameInput,
                        onValueChange = viewModel::onRenameInputChanged,
                        label = { Text("Document title") },
                        singleLine = true,
                        isError = uiState.renameError != null,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (uiState.renameError != null) {
                        Text(
                            text = uiState.renameError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmRename) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissRename) {
                    Text("Cancel")
                }
            }
        )
    }

    // Delete confirmation dialog
    val deleteTarget = uiState.deleteTarget
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissDelete,
            title = { Text("Delete document?") },
            text = {
                Text("Remove \"${deleteTarget.title}\" and its private stored file? This cannot be undone.")
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmDelete) {
                    Text("Delete", color = colors.error)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDelete) {
                    Text("Cancel")
                }
            }
        )
    }

    // Duplicate import dialog
    val duplicatePrompt = uiState.duplicatePrompt
    if (duplicatePrompt != null) {
        val first = duplicatePrompt.duplicates.first()
        val extraCount = duplicatePrompt.duplicates.size - 1
        val bodyText = buildString {
            append("\"${first.attemptedFileName}\" matches the SHA-256 content hash of existing document \"${first.existingDocument.title}\".")
            if (extraCount > 0) {
                append(" ($extraCount more duplicate file(s) also skipped.)")
            }
            append("\n\nNo duplicate record or file was created.")
        }
        AlertDialog(
            onDismissRequest = viewModel::dismissDuplicatePrompt,
            title = { Text("Duplicate document detected") },
            text = { Text(bodyText) },
            confirmButton = {
                TextButton(onClick = viewModel::dismissDuplicatePrompt) {
                    Text("Keep Existing")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDuplicatePrompt) {
                    Text("Cancel")
                }
            }
        )
    }

    // Error dialog
    val errorMsg = uiState.errorMessage
    if (errorMsg != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissError,
            title = { Text("Document Error") },
            text = { Text(errorMsg) },
            confirmButton = {
                TextButton(onClick = viewModel::dismissError) {
                    Text("OK")
                }
            }
        )
    }
}

@Composable
private fun ImportProgressCard(progress: DocumentImportProgress) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceVariant.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(TejasSpacing.md),
            verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
        ) {
            Text(
                text = "Importing ${progress.completedFiles + 1} of ${progress.totalFiles}: ${progress.currentFileName.ifEmpty { "Preparing..." }}",
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val totalBytes = progress.totalBytes
            if (totalBytes != null && totalBytes > 0L) {
                val fraction = (progress.bytesCopied.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.primary
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.primary
                )
            }
        }
    }
}

@Composable
private fun DocumentItemCard(
    document: Document,
    onClick: () -> Unit,
    onDetailsClick: (() -> Unit)? = null,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface.copy(alpha = 0.92f),
        border = BorderStroke(
            width = 1.dp,
            color = if (document.isFileMissing) {
                colors.error.copy(alpha = 0.5f)
            } else {
                colors.outlineVariant.copy(alpha = 0.45f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TejasSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (document.isFileMissing) {
                    colors.errorContainer.copy(alpha = 0.55f)
                } else {
                    colors.primary.copy(alpha = 0.14f)
                },
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = document.fileExtension.uppercase().ifEmpty { "DOC" }.take(4),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (document.isFileMissing) colors.error else colors.primary
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = document.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = colors.onSurface
                )
                Text(
                    text = "${document.category.label} · ${DocumentFormatSupport.formatFileSize(document.fileSizeBytes)} · ${formatShortDate(document.importedAtMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (document.isFileMissing) {
                    Text(
                        text = "Missing file in private storage",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.error
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onDetailsClick != null) {
                    IconButton(onClick = onDetailsClick) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "Document details",
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                IconButton(onClick = onRenameClick) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Rename document",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onDeleteClick) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete document",
                        tint = colors.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyDocumentsCard(
    hasFilters: Boolean,
    onImportClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = TejasSpacing.lg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TejasSpacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            Icon(
                imageVector = if (hasFilters) Icons.Rounded.Description else Icons.Rounded.UploadFile,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = if (hasFilters) "No matching documents" else "No documents yet",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface
            )
            Text(
                text = if (hasFilters) {
                    "Try adjusting your search query or category filter."
                } else {
                    "Import PDFs, Word docs, spreadsheets, or text files into TEJAS private storage."
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
            if (!hasFilters) {
                Spacer(modifier = Modifier.height(TejasSpacing.xs))
                Button(
                    onClick = onImportClick,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Import Documents")
                }
            }
        }
    }
}

private fun isPdfDocument(document: Document): Boolean =
    document.fileExtension.equals("pdf", ignoreCase = true) ||
        document.mimeType.equals("application/pdf", ignoreCase = true)

private fun formatShortDate(millis: Long): String {
    val sdf = SimpleDateFormat("d MMM, HH:mm", Locale.getDefault())
    return sdf.format(Date(millis))
}

