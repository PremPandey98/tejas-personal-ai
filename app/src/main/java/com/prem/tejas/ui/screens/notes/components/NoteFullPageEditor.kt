package com.prem.tejas.ui.screens.notes.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prem.tejas.domain.model.NoteCategory
import com.prem.tejas.ui.screens.notes.NoteEditorState
import com.prem.tejas.ui.screens.notes.formatTimestamp
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

@Composable
fun NoteFullPageEditor(
    state: NoteEditorState,
    onTitleChanged: (String) -> Unit,
    onContentChanged: (String) -> Unit,
    onCategoryChanged: (NoteCategory) -> Unit,
    onTagsChanged: (String) -> Unit,
    onPinToggled: () -> Unit,
    onBack: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    val materialColors = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = TejasSpacing.screenHorizontal)
    ) {
        // Editor Top Bar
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
                    enabled = !state.isSaving,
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
                        text = if (state.isEditing) "Edit Note" else "New Note",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = materialColors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (state.isEditing && state.updatedAtMillis != null) {
                        Text(
                            text = "Updated ${formatTimestamp(state.updatedAtMillis)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
            ) {
                if (!state.isArchived && !state.isTrashed) {
                    IconButton(
                        onClick = onPinToggled,
                        enabled = !state.isSaving
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = if (state.isPinned) "Unpin note" else "Pin note",
                            tint = if (state.isPinned) colors.accentPrimary else colors.textSecondary
                        )
                    }
                }

                Button(
                    onClick = onSave,
                    enabled = !state.isSaving,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (state.isSaving) {
                        CircularProgressIndicator(
                            color = materialColors.onPrimary,
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (state.isEditing) "Update" else "Save")
                    }
                }
            }
        }

        // Category Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
        ) {
            NoteCategory.entries.forEach { category ->
                val selected = state.category == category
                FilterChip(
                    selected = selected,
                    onClick = { onCategoryChanged(category) },
                    enabled = !state.isSaving,
                    label = {
                        Text(
                            text = category.displayName,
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
        }

        Spacer(modifier = Modifier.height(TejasSpacing.xs))

        // Tags Input
        OutlinedTextField(
            value = state.tagsInput,
            onValueChange = onTagsChanged,
            enabled = !state.isSaving,
            singleLine = true,
            label = { Text("Tags (comma-separated)") },
            placeholder = { Text("e.g. architecture, offline, checklist") },
            shape = TejasShapeTokens.InputShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.accentPrimary,
                unfocusedBorderColor = materialColors.outlineVariant.copy(alpha = 0.55f),
                focusedContainerColor = colors.surfaceContainer.copy(alpha = 0.55f),
                unfocusedContainerColor = colors.surfaceContainer.copy(alpha = 0.35f)
            ),
            modifier = Modifier.fillMaxWidth()
        )

        if (state.validationError != null) {
            Spacer(modifier = Modifier.height(TejasSpacing.xs))
            Text(
                text = state.validationError,
                style = MaterialTheme.typography.bodySmall,
                color = materialColors.error
            )
        }

        Spacer(modifier = Modifier.height(TejasSpacing.sm))

        // Note Title Input
        OutlinedTextField(
            value = state.title,
            onValueChange = onTitleChanged,
            enabled = !state.isSaving,
            singleLine = false,
            maxLines = 3,
            placeholder = {
                Text(
                    text = "Note title",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textSecondary.copy(alpha = 0.7f)
                )
            },
            textStyle = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.SemiBold,
                color = materialColors.onSurface
            ),
            shape = TejasShapeTokens.InputShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.accentPrimary,
                unfocusedBorderColor = materialColors.outlineVariant.copy(alpha = 0.45f),
                focusedContainerColor = colors.surfaceContainer.copy(alpha = 0.55f),
                unfocusedContainerColor = colors.surfaceContainer.copy(alpha = 0.35f)
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(TejasSpacing.sm))

        // Full-Height Multiline Writing Area
        Surface(
            shape = TejasShapeTokens.CardShape,
            color = colors.surfaceContainer.copy(alpha = 0.5f),
            border = BorderStroke(1.dp, materialColors.outlineVariant.copy(alpha = 0.4f)),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(bottom = TejasSpacing.md)
        ) {
            OutlinedTextField(
                value = state.content,
                onValueChange = onContentChanged,
                enabled = !state.isSaving,
                singleLine = false,
                placeholder = {
                    Text(
                        text = "Start writing your note...",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textSecondary.copy(alpha = 0.65f)
                    )
                },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = materialColors.onSurface
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    disabledBorderColor = Color.Transparent,
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent
                ),
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

