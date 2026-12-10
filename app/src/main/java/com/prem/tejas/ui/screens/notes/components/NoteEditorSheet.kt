package com.prem.tejas.ui.screens.notes.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.prem.tejas.domain.model.NoteCategory
import com.prem.tejas.ui.components.TejasPrimaryButton
import com.prem.tejas.ui.components.TejasSecondaryButton
import com.prem.tejas.ui.components.TejasTextField
import com.prem.tejas.ui.screens.notes.NoteEditorState
import com.prem.tejas.ui.screens.notes.formatTimestamp
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditorSheet(
    state: NoteEditorState,
    onTitleChanged: (String) -> Unit,
    onContentChanged: (String) -> Unit,
    onCategoryChanged: (NoteCategory) -> Unit,
    onTagsChanged: (String) -> Unit,
    onPinToggled: () -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    val colors = TejasTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = TejasShapeTokens.SheetShape,
        containerColor = colors.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = TejasSpacing.lg, vertical = TejasSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (state.isEditing) "Edit Note" else "New Note",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!state.isArchived && !state.isTrashed) {
                    IconButton(onClick = onPinToggled) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = if (state.isPinned) "Unpin" else "Pin",
                            tint = if (state.isPinned) colors.accentPrimary else colors.textSecondary
                        )
                    }
                }
            }

            TejasTextField(
                value = state.title,
                onValueChange = onTitleChanged,
                label = "Title",
                placeholder = "Note title"
            )

            TejasTextField(
                value = state.content,
                onValueChange = onContentChanged,
                label = "Content",
                placeholder = "Write your note...",
                singleLine = false,
                isError = state.validationError != null,
                supportingText = state.validationError
            )

            Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)) {
                Text(
                    text = "Category",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
                ) {
                    NoteCategory.entries.forEach { category ->
                        val selected = category == state.category
                        Surface(
                            onClick = { onCategoryChanged(category) },
                            modifier = Modifier.defaultMinSize(minHeight = 32.dp),
                            shape = TejasShapeTokens.ChipShape,
                            color = if (selected) colors.accentSecondary.copy(alpha = 0.22f) else colors.surfaceElevated,
                            border = BorderStroke(
                                1.dp,
                                if (selected) colors.accentSecondary else colors.borderSubtle
                            )
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = TejasSpacing.md, vertical = TejasSpacing.xs)
                            ) {
                                Text(
                                    text = category.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) colors.accentSecondary else colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            TejasTextField(
                value = state.tagsInput,
                onValueChange = onTagsChanged,
                label = "Tags (comma-separated)",
                placeholder = "e.g., kotlin, architecture, ideas"
            )

            if (state.isEditing && state.createdAtMillis != null && state.updatedAtMillis != null) {
                Text(
                    text = "Created ${formatTimestamp(state.createdAtMillis)} · Updated ${formatTimestamp(state.updatedAtMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
            ) {
                TejasSecondaryButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                TejasPrimaryButton(
                    text = if (state.isEditing) "Save" else "Create",
                    onClick = onSave,
                    enabled = !state.isSaving,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(TejasSpacing.lg))
        }
    }
}

