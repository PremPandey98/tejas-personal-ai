package com.prem.tejas.ui.screens.notes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prem.tejas.domain.model.Note
import com.prem.tejas.domain.model.NoteCategory
import com.prem.tejas.domain.model.NoteSortOption
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.components.TejasPrimaryButton
import com.prem.tejas.ui.components.TejasTextField
import com.prem.tejas.ui.screens.notes.components.NoteFullPageEditor
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun NotesScreen(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    initialNoteId: Long? = null,
    onConsumeInitialNoteId: () -> Unit = {},
    viewModel: NotesViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = TejasTheme.colors

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is NotesUiEvent.ShowMessage -> onShowMessage(event.message)
            }
        }
    }

    LaunchedEffect(initialNoteId) {
        if (initialNoteId != null) {
            viewModel.openNoteById(initialNoteId)
            onConsumeInitialNoteId()
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        val error = uiState.errorMessage
        if (error != null) {
            onShowMessage(error)
            viewModel.dismissError()
        }
    }

    val editorState = uiState.editorState

    BackHandler(enabled = editorState != null) {
        viewModel.requestDismissEditor()
    }

    if (editorState != null) {
        NoteFullPageEditor(
            state = editorState,
            onTitleChanged = viewModel::onEditorTitleChanged,
            onContentChanged = viewModel::onEditorContentChanged,
            onCategoryChanged = viewModel::onEditorCategoryChanged,
            onTagsChanged = viewModel::onEditorTagsChanged,
            onPinToggled = viewModel::onEditorPinToggled,
            onBack = viewModel::requestDismissEditor,
            onSave = viewModel::saveNote,
            modifier = modifier
        )
    } else {
        Column(modifier = modifier.fillMaxSize()) {
        NotesTopBar(
            onBack = onBack,
            onCreateClick = viewModel::openCreateNote
        )

        if (uiState.isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = colors.accentPrimary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = TejasSpacing.screenHorizontal,
                    end = TejasSpacing.screenHorizontal,
                    top = TejasSpacing.xs,
                    bottom = TejasSpacing.xxl
                ),
                verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)
            ) {
                item(key = "notes_search_and_controls") {
                    Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)) {
                        TejasTextField(
                            value = uiState.searchQuery,
                            onValueChange = viewModel::onSearchQueryChanged,
                            placeholder = "Search notes..."
                        )

                        NotesSectionAndSortRow(
                            selectedSection = uiState.selectedSection,
                            sortOption = uiState.sortOption,
                            onSectionSelected = viewModel::onSectionSelected,
                            onSortSelected = viewModel::onSortOptionSelected
                        )

                        NotesCategoryFilterRow(
                            selectedCategory = uiState.selectedCategory,
                            onCategorySelected = viewModel::onCategorySelected
                        )
                    }
                }

                when (uiState.selectedSection) {
                    NotesViewSection.ACTIVE -> {
                        if (uiState.pinnedNotes.isEmpty() && uiState.otherNotes.isEmpty()) {
                            item(key = "notes_empty_active") {
                                val hasFilter = uiState.searchQuery.isNotBlank() || uiState.selectedCategory != null
                                NotesEmptyStateCard(
                                    title = if (hasFilter) "No matching notes" else "No notes yet",
                                    subtitle = if (hasFilter) {
                                        "Try adjusting your search query or category filter."
                                    } else {
                                        "Capture ideas, study notes, and quick thoughts offline."
                                    },
                                    showCreateButton = !hasFilter,
                                    onCreateClick = viewModel::openCreateNote
                                )
                            }
                        } else {
                            if (uiState.pinnedNotes.isNotEmpty()) {
                                item(key = "pinned_header") {
                                    Text(
                                        text = "Pinned",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.accentPrimary
                                    )
                                }
                                items(
                                    items = uiState.pinnedNotes,
                                    key = { "pinned_${it.id}" }
                                ) { note ->
                                    NoteCard(
                                        note = note,
                                        section = NotesViewSection.ACTIVE,
                                        onClick = { viewModel.openEditNote(note) },
                                        onTogglePin = { viewModel.onTogglePin(note) },
                                        onArchiveOrRestore = { viewModel.onArchiveNote(note) },
                                        onTrashOrRestore = { viewModel.onMoveToTrash(note) },
                                        onDeleteForever = { viewModel.requestPermanentDelete(note) }
                                    )
                                }
                            }

                            if (uiState.otherNotes.isNotEmpty()) {
                                item(key = "all_notes_header") {
                                    Text(
                                        text = if (uiState.pinnedNotes.isNotEmpty()) "All Notes" else "Notes",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.textSecondary
                                    )
                                }
                                items(
                                    items = uiState.otherNotes,
                                    key = { "note_${it.id}" }
                                ) { note ->
                                    NoteCard(
                                        note = note,
                                        section = NotesViewSection.ACTIVE,
                                        onClick = { viewModel.openEditNote(note) },
                                        onTogglePin = { viewModel.onTogglePin(note) },
                                        onArchiveOrRestore = { viewModel.onArchiveNote(note) },
                                        onTrashOrRestore = { viewModel.onMoveToTrash(note) },
                                        onDeleteForever = { viewModel.requestPermanentDelete(note) }
                                    )
                                }
                            }
                        }
                    }

                    NotesViewSection.ARCHIVED -> {
                        if (uiState.archivedNotes.isEmpty()) {
                            item(key = "notes_empty_archived") {
                                NotesEmptyStateCard(
                                    title = "No archived notes",
                                    subtitle = "Archived notes are stored here out of your main workspace.",
                                    showCreateButton = false,
                                    onCreateClick = {}
                                )
                            }
                        } else {
                            items(
                                items = uiState.archivedNotes,
                                key = { "archived_${it.id}" }
                            ) { note ->
                                NoteCard(
                                    note = note,
                                    section = NotesViewSection.ARCHIVED,
                                    onClick = { viewModel.openEditNote(note) },
                                    onTogglePin = {},
                                    onArchiveOrRestore = { viewModel.onRestoreFromArchive(note) },
                                    onTrashOrRestore = { viewModel.onMoveToTrash(note) },
                                    onDeleteForever = { viewModel.requestPermanentDelete(note) }
                                )
                            }
                        }
                    }

                    NotesViewSection.TRASH -> {
                        if (uiState.trashedNotes.isEmpty()) {
                            item(key = "notes_empty_trash") {
                                NotesEmptyStateCard(
                                    title = "Trash is empty",
                                    subtitle = "Deleted notes appear here before permanent removal.",
                                    showCreateButton = false,
                                    onCreateClick = {}
                                )
                            }
                        } else {
                            items(
                                items = uiState.trashedNotes,
                                key = { "trash_${it.id}" }
                            ) { note ->
                                NoteCard(
                                    note = note,
                                    section = NotesViewSection.TRASH,
                                    onClick = { viewModel.openEditNote(note) },
                                    onTogglePin = {},
                                    onArchiveOrRestore = {},
                                    onTrashOrRestore = { viewModel.onRestoreFromTrash(note) },
                                    onDeleteForever = { viewModel.requestPermanentDelete(note) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    }

    if (uiState.showDiscardChangesDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissDiscardDialog,
            title = { Text("Unsaved changes") },
            text = { Text("You have unsaved edits in this note. Would you like to save them before leaving?") },
            confirmButton = {
                TextButton(onClick = viewModel::saveChangesFromDialog) {
                    Text("Save Changes")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)) {
                    TextButton(onClick = viewModel::confirmDiscardChanges) {
                        Text("Discard Changes", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = viewModel::dismissDiscardDialog) {
                        Text("Continue Editing")
                    }
                }
            }
        )
    }

    val pendingDelete = uiState.notePendingPermanentDelete
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissPermanentDelete,
            title = { Text("Delete permanently?") },
            text = { Text("Permanently remove \"${pendingDelete.title}\"? This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = viewModel::confirmPermanentDelete) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissPermanentDelete) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun NotesTopBar(
    onBack: () -> Unit,
    onCreateClick: () -> Unit
) {
    val colors = TejasTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = TejasSpacing.screenHorizontal, vertical = TejasSpacing.md),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = CircleShape,
                color = colors.surfaceElevated,
                border = BorderStroke(1.dp, colors.borderSubtle)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.defaultMinSize(
                        minWidth = TejasSpacing.minTouchTarget,
                        minHeight = TejasSpacing.minTouchTarget
                    )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
            Spacer(modifier = Modifier.width(TejasSpacing.md))
            Text(
                text = "Notes",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Surface(
            shape = CircleShape,
            color = colors.accentPrimary.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, colors.accentPrimary.copy(alpha = 0.45f))
        ) {
            IconButton(
                onClick = onCreateClick,
                modifier = Modifier.defaultMinSize(
                    minWidth = TejasSpacing.minTouchTarget,
                    minHeight = TejasSpacing.minTouchTarget
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Create Note",
                    tint = colors.accentPrimary
                )
            }
        }
    }
}

@Composable
private fun NotesSectionAndSortRow(
    selectedSection: NotesViewSection,
    sortOption: NoteSortOption,
    onSectionSelected: (NotesViewSection) -> Unit,
    onSortSelected: (NoteSortOption) -> Unit
) {
    val colors = TejasTheme.colors
    var sortMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
        ) {
            NotesViewSection.entries.forEach { section ->
                val selected = section == selectedSection
                Surface(
                    onClick = { onSectionSelected(section) },
                    modifier = Modifier.defaultMinSize(minHeight = 36.dp),
                    shape = CircleShape,
                    color = if (selected) colors.accentPrimary.copy(alpha = 0.18f) else colors.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (selected) colors.accentPrimary else colors.borderSubtle
                    )
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = TejasSpacing.md, vertical = TejasSpacing.xs)
                    ) {
                        Text(
                            text = section.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) colors.accentPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(TejasSpacing.xs))

        Box {
            Surface(
                onClick = { sortMenuExpanded = true },
                modifier = Modifier.defaultMinSize(minHeight = 36.dp),
                shape = CircleShape,
                color = colors.surfaceContainer,
                border = BorderStroke(1.dp, colors.borderSubtle)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = TejasSpacing.md, vertical = TejasSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sort,
                        contentDescription = "Sort notes",
                        tint = colors.accentPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(TejasSpacing.xs))
                    Text(
                        text = when (sortOption) {
                            NoteSortOption.UPDATED_DESC -> "Recent"
                            NoteSortOption.CREATED_DESC -> "Created"
                            NoteSortOption.TITLE_ASC -> "A–Z"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            DropdownMenu(
                expanded = sortMenuExpanded,
                onDismissRequest = { sortMenuExpanded = false }
            ) {
                NoteSortOption.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label) },
                        onClick = {
                            onSortSelected(option)
                            sortMenuExpanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun NotesCategoryFilterRow(
    selectedCategory: NoteCategory?,
    onCategorySelected: (NoteCategory?) -> Unit
) {
    val colors = TejasTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
    ) {
        NoteCategory.entries.forEach { category ->
            val selected = category == selectedCategory
            Surface(
                onClick = { onCategorySelected(category) },
                modifier = Modifier.defaultMinSize(minHeight = 32.dp),
                shape = TejasShapeTokens.ChipShape,
                color = if (selected) colors.accentSecondary.copy(alpha = 0.20f) else colors.surfaceContainer.copy(alpha = 0.7f),
                border = BorderStroke(
                    1.dp,
                    if (selected) colors.accentSecondary else colors.borderSubtle
                )
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = category.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) colors.accentSecondary else colors.textSecondary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteCard(
    note: Note,
    section: NotesViewSection,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onArchiveOrRestore: () -> Unit,
    onTrashOrRestore: () -> Unit,
    onDeleteForever: () -> Unit
) {
    val colors = TejasTheme.colors
    SpatialGlassCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        accentGlowBorder = note.isPinned
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = note.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (note.isPinned) {
                Spacer(modifier = Modifier.width(TejasSpacing.xs))
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = "Pinned",
                    tint = colors.accentPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        if (note.content.isNotBlank()) {
            Spacer(modifier = Modifier.height(TejasSpacing.xs))
            Text(
                text = note.content,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (note.tags.isNotEmpty()) {
            Spacer(modifier = Modifier.height(TejasSpacing.sm))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
            ) {
                note.tags.take(4).forEach { tag ->
                    Surface(
                        shape = TejasShapeTokens.ChipShape,
                        color = colors.surfaceElevated,
                        border = BorderStroke(1.dp, colors.borderSubtle)
                    ) {
                        Text(
                            text = "#$tag",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accentPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(TejasSpacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${note.category.displayName} · ${formatTimestamp(note.updatedAtMillis)}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                when (section) {
                    NotesViewSection.ACTIVE -> {
                        IconButton(onClick = onTogglePin, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = if (note.isPinned) "Unpin note" else "Pin note",
                                tint = if (note.isPinned) colors.accentPrimary else colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onArchiveOrRestore, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Archive,
                                contentDescription = "Archive note",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onTrashOrRestore, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Move to trash",
                                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    NotesViewSection.ARCHIVED -> {
                        IconButton(onClick = onArchiveOrRestore, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Unarchive,
                                contentDescription = "Restore from archive",
                                tint = colors.accentPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onTrashOrRestore, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Move to trash",
                                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    NotesViewSection.TRASH -> {
                        IconButton(onClick = onTrashOrRestore, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Restore,
                                contentDescription = "Restore from trash",
                                tint = colors.accentPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onDeleteForever, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteForever,
                                contentDescription = "Delete permanently",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotesEmptyStateCard(
    title: String,
    subtitle: String,
    showCreateButton: Boolean,
    onCreateClick: () -> Unit
) {
    val colors = TejasTheme.colors
    SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = TejasSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Rounded.EditNote,
                contentDescription = null,
                tint = colors.accentPrimary,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
            if (showCreateButton) {
                Spacer(modifier = Modifier.height(TejasSpacing.xs))
                TejasPrimaryButton(
                    text = "Create Note",
                    onClick = onCreateClick
                )
            }
        }
    }
}

internal fun formatTimestamp(millis: Long): String {
    val formatter = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.getDefault())
    return Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .toLocalDateTime()
        .format(formatter)
}

