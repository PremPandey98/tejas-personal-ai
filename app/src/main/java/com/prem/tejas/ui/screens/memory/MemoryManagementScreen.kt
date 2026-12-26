package com.prem.tejas.ui.screens.memory

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.ProfileMemoryItem
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.components.TejasSectionHeader
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

@Composable
fun MemoryManagementScreen(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: MemoryManagementViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var showEditorDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<ProfileMemoryItem?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<ProfileMemoryItem?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is MemoryManagementEvent.ShowMessage -> onShowMessage(event.message)
            }
        }
    }

    MemoryManagementContent(
        uiState = uiState,
        onBack = onBack,
        onToggleMemoryEnabled = viewModel::setMemoryEnabled,
        onToggleAutoExtract = viewModel::setAutoExtractEnabled,
        onSearchChange = viewModel::updateSearchQuery,
        onSelectCategory = viewModel::selectCategory,
        onApprovePending = { viewModel.approvePendingSuggestion(it.id) },
        onRejectPending = { viewModel.rejectPendingSuggestion(it.id) },
        onAddClick = {
            editingItem = null
            showEditorDialog = true
        },
        onEditClick = { item ->
            editingItem = item
            showEditorDialog = true
        },
        onDeleteClick = { item -> deleteCandidate = item },
        onClearAllClick = { showClearAllDialog = true },
        onDismissError = viewModel::clearError,
        modifier = modifier
    )

    if (showEditorDialog) {
        MemoryEditorDialog(
            initial = editingItem,
            onDismiss = { showEditorDialog = false },
            onSave = { category, title, content, tags ->
                val target = editingItem
                if (target == null) {
                    viewModel.addManualMemory(category, title, content, tags)
                } else {
                    viewModel.editMemory(
                        memoryId = target.id,
                        category = category,
                        title = title,
                        content = content,
                        tagsRaw = tags,
                        expiresAtMillis = target.expiresAtMillis
                    )
                }
                showEditorDialog = false
            }
        )
    }

    if (deleteCandidate != null) {
        val target = deleteCandidate!!
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Delete memory?") },
            text = { Text("\"${target.title}\" will be permanently removed from saved memories.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteMemory(target.id)
                        deleteCandidate = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = { Text("Clear all saved memories?") },
            text = {
                Text(
                    "This deletes all approved and pending personal memories. Your conversations, notes, documents, profile identity, and other settings will remain untouched."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllMemories()
                        showClearAllDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Clear All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemoryManagementContent(
    uiState: MemoryManagementUiState,
    onBack: () -> Unit,
    onToggleMemoryEnabled: (Boolean) -> Unit,
    onToggleAutoExtract: (Boolean) -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (MemoryCategory?) -> Unit,
    onApprovePending: (ProfileMemoryItem) -> Unit,
    onRejectPending: (ProfileMemoryItem) -> Unit,
    onAddClick: () -> Unit,
    onEditClick: (ProfileMemoryItem) -> Unit,
    onDeleteClick: (ProfileMemoryItem) -> Unit,
    onClearAllClick: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = TejasSpacing.screenHorizontal),
        contentPadding = PaddingValues(top = TejasSpacing.sm, bottom = TejasSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Spacer(modifier = Modifier.width(TejasSpacing.xs))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Memory Management",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Offline personal context controls",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                IconButton(
                    onClick = onAddClick,
                    enabled = uiState.isMemoryEnabled
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add memory",
                        tint = if (uiState.isMemoryEnabled) colors.accentPrimary else colors.textSecondary
                    )
                }
            }
        }

        if (uiState.errorMessage != null) {
            item(key = "error_banner") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = TejasSpacing.md, vertical = TejasSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(TejasSpacing.sm))
                        Text(
                            text = uiState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissError, modifier = Modifier.size(32.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss error",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        item(key = "overview") {
            SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(TejasSpacing.md),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    OverviewStat(label = "Approved", value = uiState.approvedCount.toString())
                    OverviewStat(label = "Pending", value = uiState.pendingCount.toString())
                    OverviewStat(
                        label = "Memory",
                        value = if (uiState.isMemoryEnabled) "On" else "Paused"
                    )
                    OverviewStat(
                        label = "Suggestions",
                        value = if (uiState.isAutoExtractEnabled) "On" else "Off"
                    )
                }
            }
        }

        item(key = "privacy_controls") {
            Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)) {
                TejasSectionHeader(title = "Privacy & Controls")
                SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(TejasSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Use Personal Memory",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (uiState.isMemoryEnabled) {
                                        "Approved memories are used when relevant. All data stays on this device."
                                    } else {
                                        "Paused. Saved memories remain stored but are not used or added until re-enabled."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(TejasSpacing.sm))
                            Switch(
                                checked = uiState.isMemoryEnabled,
                                onCheckedChange = onToggleMemoryEnabled
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Automatic Suggestions",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Creates pending suggestions from chats for your review. Does not affect approved memories or explicit \"remember this\" requests.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(TejasSpacing.sm))
                            Switch(
                                checked = uiState.isAutoExtractEnabled,
                                onCheckedChange = onToggleAutoExtract,
                                enabled = uiState.isMemoryEnabled
                            )
                        }
                    }
                }
            }
        }

        if (uiState.pendingSuggestions.isNotEmpty()) {
            item(key = "pending_header") {
                TejasSectionHeader(title = "Pending Suggestions (${uiState.pendingCount})")
            }
            items(
                items = uiState.pendingSuggestions,
                key = { "pending_${it.id}" }
            ) { item ->
                PendingSuggestionCard(
                    item = item,
                    onApprove = { onApprovePending(item) },
                    onReject = { onRejectPending(item) },
                    onEdit = { onEditClick(item) }
                )
            }
        }

        item(key = "approved_header") {
            Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)) {
                TejasSectionHeader(title = "Approved Memories (${uiState.approvedCount})")
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Search saved memories…") },
                    leadingIcon = {
                        Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
                    },
                    shape = RoundedCornerShape(14.dp)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
                ) {
                    FilterChip(
                        selected = uiState.selectedCategory == null,
                        onClick = { onSelectCategory(null) },
                        label = { Text("All") }
                    )
                    MemoryCategory.entries.forEach { category ->
                        FilterChip(
                            selected = uiState.selectedCategory == category,
                            onClick = {
                                onSelectCategory(if (uiState.selectedCategory == category) null else category)
                            },
                            label = { Text(category.label) }
                        )
                    }
                }
            }
        }

        when {
            uiState.isLoading -> {
                item(key = "loading") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = TejasSpacing.lg),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.accentPrimary
                        )
                        Spacer(modifier = Modifier.width(TejasSpacing.sm))
                        Text("Loading memories…", color = colors.textSecondary)
                    }
                }
            }
            uiState.filteredApprovedMemories.isEmpty() -> {
                item(key = "empty_approved") {
                    SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(TejasSpacing.lg),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Psychology,
                                contentDescription = null,
                                tint = colors.accentPrimary,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.height(TejasSpacing.xs))
                            Text(
                                text = if (uiState.searchQuery.isNotBlank() || uiState.selectedCategory != null) {
                                    "No matching memories"
                                } else {
                                    "No approved memories yet"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Add a memory manually or ask TEJAS to remember something in chat.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
            else -> {
                items(
                    items = uiState.filteredApprovedMemories,
                    key = { "approved_${it.id}" }
                ) { item ->
                    ApprovedMemoryCard(
                        item = item,
                        onEdit = { onEditClick(item) },
                        onDelete = { onDeleteClick(item) }
                    )
                }
            }
        }

        if (uiState.approvedCount > 0 || uiState.pendingCount > 0) {
            item(key = "clear_all") {
                Spacer(modifier = Modifier.height(TejasSpacing.xs))
                TextButton(
                    onClick = onClearAllClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Clear All Memories",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun OverviewStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = TejasTheme.colors.accentPrimary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TejasTheme.colors.textSecondary
        )
    }
}

@Composable
private fun PendingSuggestionCard(
    item: ProfileMemoryItem,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onEdit: () -> Unit
) {
    val colors = TejasTheme.colors
    SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TejasSpacing.md),
            verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
        ) {
            Text(
                text = item.category.label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.accentPrimary
            )
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = item.content,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            if (!item.tags.isNullOrBlank()) {
                Text(
                    text = "Tags: ${item.tags}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onEdit) { Text("Edit") }
                TextButton(onClick = onReject) {
                    Text("Reject", color = MaterialTheme.colorScheme.error)
                }
                Button(onClick = onApprove) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Approve")
                }
            }
        }
    }
}

@Composable
private fun ApprovedMemoryCard(
    item: ProfileMemoryItem,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = TejasTheme.colors
    SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TejasSpacing.md),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = item.category.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.accentPrimary
                )
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = item.content,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                if (!item.tags.isNullOrBlank()) {
                    Text(
                        text = "Tags: ${item.tags}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }
            IconButton(onClick = onEdit) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit memory",
                    tint = colors.textSecondary
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete memory",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemoryEditorDialog(
    initial: ProfileMemoryItem?,
    onDismiss: () -> Unit,
    onSave: (MemoryCategory, String, String, String) -> Unit
) {
    var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
    var content by remember(initial) { mutableStateOf(initial?.content.orEmpty()) }
    var tags by remember(initial) { mutableStateOf(initial?.tags.orEmpty()) }
    var category by remember(initial) { mutableStateOf(initial?.category ?: MemoryCategory.PERSONAL_CONTEXT) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Memory" else "Edit Memory") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MemoryCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; validationError = null },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it; validationError = null },
                    label = { Text("Content") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = { Text("Tags (optional, comma-separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isBlank() || content.isBlank()) {
                        validationError = "Title and content cannot be blank."
                    } else {
                        onSave(category, title.trim(), content.trim(), tags.trim())
                    }
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

