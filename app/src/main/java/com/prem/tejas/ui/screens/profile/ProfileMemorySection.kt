package com.prem.tejas.ui.screens.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.MemoryPrivacyState
import com.prem.tejas.domain.model.ProfileMemoryItem
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.components.TejasSectionHeader
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

private sealed interface MemoryDialogState {
    data object Add : MemoryDialogState
    data class Edit(val item: ProfileMemoryItem) : MemoryDialogState
}

@Composable
fun ProfileMemorySection(
    memoryState: MemoryPrivacyState,
    filteredItems: List<ProfileMemoryItem>,
    searchQuery: String,
    selectedCategory: MemoryCategory?,
    showClearAllDialog: Boolean,
    onSetMemoryEnabled: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectCategory: (MemoryCategory?) -> Unit,
    onAddMemory: (MemoryCategory, String, String) -> Unit,
    onUpdateMemory: (Long, MemoryCategory, String, String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onRequestClearAll: () -> Unit,
    onDismissClearAll: () -> Unit,
    onConfirmClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    var memoryDialog by remember { mutableStateOf<MemoryDialogState?>(null) }
    var itemPendingDelete by remember { mutableStateOf<ProfileMemoryItem?>(null) }

    memoryDialog?.let { dialog ->
        when (dialog) {
            is MemoryDialogState.Add -> MemoryItemInputDialog(
                dialogTitle = "Add Personal Memory",
                initialCategory = selectedCategory ?: MemoryCategory.PERSONAL_CONTEXT,
                initialTitle = "",
                initialContent = "",
                confirmLabel = "Save",
                onConfirm = { category, title, content ->
                    onAddMemory(category, title, content)
                    memoryDialog = null
                },
                onDismiss = { memoryDialog = null }
            )

            is MemoryDialogState.Edit -> MemoryItemInputDialog(
                dialogTitle = "Edit Personal Memory",
                initialCategory = dialog.item.category,
                initialTitle = dialog.item.title,
                initialContent = dialog.item.content,
                confirmLabel = "Save",
                onConfirm = { category, title, content ->
                    onUpdateMemory(dialog.item.id, category, title, content)
                    memoryDialog = null
                },
                onDismiss = { memoryDialog = null }
            )
        }
    }

    itemPendingDelete?.let { pending ->
        AlertDialog(
            onDismissRequest = { itemPendingDelete = null },
            title = { Text("Delete Memory") },
            text = {
                Text("Remove \"${pending.title}\" from local TEJAS memory? This cannot be undone.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteMemory(pending.id)
                        itemPendingDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { itemPendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = onDismissClearAll,
            title = { Text("Clear All Memories") },
            text = {
                Text(
                    "Permanently delete all ${memoryState.count} saved memory item(s) from this device? Your Profile identity, AI personalization, interests, career, and learning preferences will remain intact."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmClearAll,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Clear All")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissClearAll) {
                    Text("Cancel")
                }
            }
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)
    ) {
        TejasSectionHeader(title = "Memory Management & Privacy")

        // Privacy & Storage Controls Card
        SpatialGlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(TejasSpacing.lg)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = colors.accentPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Local-Only Storage & Privacy",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Text(
                    text = "Memories you add are stored solely in TEJAS's local on-device database. Nothing is uploaded to the cloud, shared with external AI services, or populated automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )

                HorizontalDivider(color = colors.borderSubtle.copy(alpha = 0.6f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Personal Memory",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(TejasSpacing.xxs))
                        Text(
                            text = if (memoryState.isMemoryEnabled) {
                                "Active — you can add and update local memory items"
                            } else {
                                "Paused — adding or editing memories is disabled; existing items remain under your control"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(TejasSpacing.md))
                    Switch(
                        checked = memoryState.isMemoryEnabled,
                        onCheckedChange = onSetMemoryEnabled
                    )
                }

                HorizontalDivider(color = colors.borderSubtle.copy(alpha = 0.6f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when (memoryState.count) {
                            0 -> "0 memory items stored locally"
                            1 -> "1 memory item stored locally"
                            else -> "${memoryState.count} memory items stored locally"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onRequestClearAll,
                        enabled = !memoryState.isEmpty,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("Clear All")
                    }
                }
            }
        }

        // Saved Memories Management Card
        SpatialGlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(TejasSpacing.lg)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Saved Memories",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!memoryState.isMemoryEnabled) {
                            Text(
                                text = "Enable Personal Memory above to add or edit items",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { memoryDialog = MemoryDialogState.Add },
                        enabled = memoryState.isMemoryEnabled,
                        shape = TejasShapeTokens.ButtonShape,
                        modifier = Modifier.defaultMinSize(minHeight = TejasSpacing.minTouchTarget)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add Memory",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(TejasSpacing.xxs))
                        Text("Add")
                    }
                }

                if (!memoryState.isEmpty || searchQuery.isNotBlank() || selectedCategory != null) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        label = { Text("Search memories") },
                        singleLine = true,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null
                            )
                        },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear memory search"
                                    )
                                }
                            }
                        } else {
                            null
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
                    ) {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { onSelectCategory(null) },
                            label = { Text("All") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.accentPrimary.copy(alpha = 0.16f),
                                selectedLabelColor = colors.accentPrimary
                            )
                        )
                        MemoryCategory.entries.forEach { category ->
                            FilterChip(
                                selected = selectedCategory == category,
                                onClick = {
                                    onSelectCategory(if (selectedCategory == category) null else category)
                                },
                                label = { Text(category.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.accentPrimary.copy(alpha = 0.16f),
                                    selectedLabelColor = colors.accentPrimary
                                )
                            )
                        }
                    }
                }

                when {
                    memoryState.isEmpty -> {
                        Text(
                            text = "No personal memories saved yet. Add items you explicitly want TEJAS to remember locally.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }

                    filteredItems.isEmpty() -> {
                        Text(
                            text = "No memories match your current search or category filter.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }

                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)) {
                            filteredItems.forEach { item ->
                                MemoryItemCard(
                                    item = item,
                                    canEdit = memoryState.isMemoryEnabled,
                                    onEdit = { memoryDialog = MemoryDialogState.Edit(item) },
                                    onDelete = { itemPendingDelete = item }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryItemCard(
    item: ProfileMemoryItem,
    canEdit: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = TejasTheme.colors
    Surface(
        shape = TejasShapeTokens.CardShape,
        color = colors.surfaceElevated.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, colors.borderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TejasSpacing.md),
            verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.category.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accentPrimary
                    )
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (canEdit) {
                    IconButton(onClick = onEdit) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit ${item.title}",
                            tint = colors.accentPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete ${item.title}",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = item.content,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemoryItemInputDialog(
    dialogTitle: String,
    initialCategory: MemoryCategory,
    initialTitle: String,
    initialContent: String,
    confirmLabel: String,
    onConfirm: (MemoryCategory, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = TejasTheme.colors
    var selectedCategory by remember(initialCategory) { mutableStateOf(initialCategory) }
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var content by remember(initialContent) { mutableStateOf(initialContent) }
    var localError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)) {
                Text(
                    text = "Category",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
                ) {
                    MemoryCategory.entries.forEach { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = { selectedCategory = category },
                            label = { Text(category.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.accentPrimary.copy(alpha = 0.16f),
                                selectedLabelColor = colors.accentPrimary
                            )
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        localError = null
                    },
                    label = { Text("Title") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = {
                        content = it
                        localError = null
                    },
                    label = { Text("Memory details") },
                    minLines = 2,
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth()
                )
                if (!localError.isNullOrBlank()) {
                    Text(
                        text = localError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmedTitle = title.trim()
                    val trimmedContent = content.trim()
                    when {
                        trimmedTitle.isEmpty() -> localError = "Memory title cannot be empty"
                        trimmedTitle.length > 80 -> localError = "Memory title must be 80 characters or fewer"
                        trimmedContent.isEmpty() -> localError = "Memory details cannot be empty"
                        trimmedContent.length > 300 -> localError = "Memory details must be 300 characters or fewer"
                        else -> onConfirm(selectedCategory, trimmedTitle, trimmedContent)
                    }
                }
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

