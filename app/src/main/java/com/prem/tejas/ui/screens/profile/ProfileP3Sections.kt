package com.prem.tejas.ui.screens.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import com.prem.tejas.domain.model.CareerProfilePreferences
import com.prem.tejas.domain.model.LearningMethod
import com.prem.tejas.domain.model.LearningProfilePreferences
import com.prem.tejas.domain.model.PersonalInterestsProfile
import com.prem.tejas.domain.model.ProfileEntry
import com.prem.tejas.domain.model.ProfileEntryCategory
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.components.TejasSectionHeader
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

private sealed interface EntryDialogState {
    data class Add(val category: ProfileEntryCategory) : EntryDialogState
    data class Edit(val entry: ProfileEntry) : EntryDialogState
}

@Composable
fun ProfileP3Sections(
    interests: PersonalInterestsProfile,
    career: CareerProfilePreferences,
    learning: LearningProfilePreferences,
    onAddEntry: (ProfileEntryCategory, String) -> Unit,
    onUpdateEntry: (Long, String) -> Unit,
    onRemoveEntry: (Long) -> Unit,
    onSaveCareerOverview: (String?, String?) -> Unit,
    onToggleLearningMethod: (LearningMethod) -> Unit,
    modifier: Modifier = Modifier
) {
    var entryDialogState by remember { mutableStateOf<EntryDialogState?>(null) }
    var showCareerOverviewDialog by remember { mutableStateOf(false) }

    entryDialogState?.let { dialog ->
        when (dialog) {
            is EntryDialogState.Add -> ProfileEntryInputDialog(
                title = "Add ${dialog.category.singularLabel}",
                label = dialog.category.singularLabel,
                initialValue = "",
                confirmLabel = "Add",
                onConfirm = { value ->
                    onAddEntry(dialog.category, value)
                    entryDialogState = null
                },
                onDismiss = { entryDialogState = null }
            )

            is EntryDialogState.Edit -> ProfileEntryInputDialog(
                title = "Edit ${dialog.entry.category.singularLabel}",
                label = dialog.entry.category.singularLabel,
                initialValue = dialog.entry.value,
                confirmLabel = "Save",
                onConfirm = { value ->
                    onUpdateEntry(dialog.entry.id, value)
                    entryDialogState = null
                },
                onDismiss = { entryDialogState = null }
            )
        }
    }

    if (showCareerOverviewDialog) {
        CareerOverviewDialog(
            initialProfession = career.currentProfession.orEmpty(),
            initialDirection = career.careerDirection.orEmpty(),
            onSave = { profession, direction ->
                onSaveCareerOverview(profession, direction)
                showCareerOverviewDialog = false
            },
            onDismiss = { showCareerOverviewDialog = false }
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(TejasSpacing.lg)
    ) {
        // 1. Personal Interests & Hobbies
        PersonalInterestsSection(
            interests = interests,
            onRequestAdd = { category -> entryDialogState = EntryDialogState.Add(category) },
            onRequestEdit = { entry -> entryDialogState = EntryDialogState.Edit(entry) },
            onRemoveEntry = onRemoveEntry
        )

        // 2. Career & Professional Preferences
        CareerPreferencesSection(
            career = career,
            onEditOverview = { showCareerOverviewDialog = true },
            onRequestAdd = { category -> entryDialogState = EntryDialogState.Add(category) },
            onRequestEdit = { entry -> entryDialogState = EntryDialogState.Edit(entry) },
            onRemoveEntry = onRemoveEntry
        )

        // 3. Learning Preferences
        LearningPreferencesSection(
            learning = learning,
            onToggleMethod = onToggleLearningMethod,
            onRequestAdd = { category -> entryDialogState = EntryDialogState.Add(category) },
            onRequestEdit = { entry -> entryDialogState = EntryDialogState.Edit(entry) },
            onRemoveEntry = onRemoveEntry
        )
    }
}

@Composable
private fun PersonalInterestsSection(
    interests: PersonalInterestsProfile,
    onRequestAdd: (ProfileEntryCategory) -> Unit,
    onRequestEdit: (ProfileEntry) -> Unit,
    onRemoveEntry: (Long) -> Unit
) {
    val colors = TejasTheme.colors
    val categories = listOf(
        ProfileEntryCategory.INTEREST_HOBBY,
        ProfileEntryCategory.FAVORITE_TOPIC,
        ProfileEntryCategory.ENJOYED_ACTIVITY,
        ProfileEntryCategory.ADDITIONAL_INTEREST
    )
    Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)) {
        TejasSectionHeader(title = "Personal Interests & Hobbies")
        SpatialGlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(TejasSpacing.lg)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.lg)) {
                categories.forEachIndexed { index, category ->
                    if (index > 0) {
                        HorizontalDivider(color = colors.borderSubtle.copy(alpha = 0.6f))
                    }
                    EntryCategoryGroup(
                        category = category,
                        entries = interests.entriesFor(category),
                        onAdd = { onRequestAdd(category) },
                        onEdit = onRequestEdit,
                        onRemove = { entry -> onRemoveEntry(entry.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CareerPreferencesSection(
    career: CareerProfilePreferences,
    onEditOverview: () -> Unit,
    onRequestAdd: (ProfileEntryCategory) -> Unit,
    onRequestEdit: (ProfileEntry) -> Unit,
    onRemoveEntry: (Long) -> Unit
) {
    val colors = TejasTheme.colors
    val categories = listOf(
        ProfileEntryCategory.PROFESSIONAL_SKILL,
        ProfileEntryCategory.EXPERTISE_AREA,
        ProfileEntryCategory.CAREER_INTEREST,
        ProfileEntryCategory.DESIRED_ROLE,
        ProfileEntryCategory.PREFERRED_INDUSTRY
    )
    Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)) {
        TejasSectionHeader(title = "Career & Professional Preferences")
        SpatialGlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(TejasSpacing.lg)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.lg)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Career Overview",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(TejasSpacing.xs))
                        Text(
                            text = "Profession: ${career.currentProfession?.takeIf { it.isNotBlank() } ?: "Not added"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (career.currentProfession.isNullOrBlank()) colors.textSecondary else MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(TejasSpacing.xxs))
                        Text(
                            text = "Career direction: ${career.careerDirection?.takeIf { it.isNotBlank() } ?: "Not added"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (career.careerDirection.isNullOrBlank()) colors.textSecondary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = onEditOverview) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit Career Overview",
                            tint = colors.accentPrimary
                        )
                    }
                }

                categories.forEach { category ->
                    HorizontalDivider(color = colors.borderSubtle.copy(alpha = 0.6f))
                    EntryCategoryGroup(
                        category = category,
                        entries = career.entriesFor(category),
                        onAdd = { onRequestAdd(category) },
                        onEdit = onRequestEdit,
                        onRemove = { entry -> onRemoveEntry(entry.id) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LearningPreferencesSection(
    learning: LearningProfilePreferences,
    onToggleMethod: (LearningMethod) -> Unit,
    onRequestAdd: (ProfileEntryCategory) -> Unit,
    onRequestEdit: (ProfileEntry) -> Unit,
    onRemoveEntry: (Long) -> Unit
) {
    val colors = TejasTheme.colors
    val categories = listOf(
        ProfileEntryCategory.LEARNING_SUBJECT,
        ProfileEntryCategory.CURRENT_STUDY_TOPIC,
        ProfileEntryCategory.ADDITIONAL_LEARNING_INTEREST
    )
    Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)) {
        TejasSectionHeader(title = "Learning Preferences")
        SpatialGlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(TejasSpacing.lg)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.lg)) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Preferred Learning Methods",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(TejasSpacing.xxs))
                    Text(
                        text = if (learning.preferredMethods.isEmpty()) {
                            "Select one or more learning styles"
                        } else {
                            learning.preferredMethods.joinToString(" · ") { it.label }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(TejasSpacing.sm))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
                    ) {
                        LearningMethod.entries.forEach { method ->
                            val selected = method in learning.preferredMethods
                            FilterChip(
                                selected = selected,
                                onClick = { onToggleMethod(method) },
                                label = { Text(method.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.accentPrimary.copy(alpha = 0.16f),
                                    selectedLabelColor = colors.accentPrimary
                                )
                            )
                        }
                    }
                }

                categories.forEach { category ->
                    HorizontalDivider(color = colors.borderSubtle.copy(alpha = 0.6f))
                    EntryCategoryGroup(
                        category = category,
                        entries = learning.entriesFor(category),
                        onAdd = { onRequestAdd(category) },
                        onEdit = onRequestEdit,
                        onRemove = { entry -> onRemoveEntry(entry.id) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryCategoryGroup(
    category: ProfileEntryCategory,
    entries: List<ProfileEntry>,
    onAdd: () -> Unit,
    onEdit: (ProfileEntry) -> Unit,
    onRemove: (ProfileEntry) -> Unit
) {
    val colors = TejasTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = category.label,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onAdd,
                modifier = Modifier.defaultMinSize(minHeight = TejasSpacing.minTouchTarget)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add ${category.singularLabel}",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(TejasSpacing.xxs))
                Text("Add")
            }
        }

        if (entries.isEmpty()) {
            Text(
                text = "None added yet",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary.copy(alpha = 0.75f)
            )
        } else {
            Spacer(modifier = Modifier.height(TejasSpacing.xs))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
            ) {
                entries.forEach { entry ->
                    ProfileEntryChip(
                        entry = entry,
                        onEdit = { onEdit(entry) },
                        onRemove = { onRemove(entry) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileEntryChip(
    entry: ProfileEntry,
    onEdit: () -> Unit,
    onRemove: () -> Unit
) {
    val colors = TejasTheme.colors
    Surface(
        shape = TejasShapeTokens.ButtonShape,
        color = colors.surfaceElevated.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, colors.borderSubtle),
        modifier = Modifier.clickable(onClick = onEdit)
    ) {
        Row(
            modifier = Modifier.padding(start = TejasSpacing.md, end = TejasSpacing.xs, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = entry.value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.width(TejasSpacing.xs))
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Remove ${entry.value}",
                tint = colors.textSecondary,
                modifier = Modifier
                    .size(18.dp)
                    .clickable(onClick = onRemove)
            )
        }
    }
}

@Composable
private fun ProfileEntryInputDialog(
    title: String,
    label: String,
    initialValue: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember(initialValue) { mutableStateOf(initialValue) }
    var localError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    localError = null
                },
                label = { Text(label) },
                singleLine = true,
                isError = localError != null,
                supportingText = localError?.let { msg -> { Text(msg) } },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = text.trim()
                    if (trimmed.isEmpty()) {
                        localError = "$label cannot be empty"
                    } else if (trimmed.length > 80) {
                        localError = "$label must be 80 characters or fewer"
                    } else {
                        onConfirm(trimmed)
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

@Composable
private fun CareerOverviewDialog(
    initialProfession: String,
    initialDirection: String,
    onSave: (String?, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var profession by remember(initialProfession) { mutableStateOf(initialProfession) }
    var direction by remember(initialDirection) { mutableStateOf(initialDirection) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Career Overview") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)) {
                OutlinedTextField(
                    value = profession,
                    onValueChange = { profession = it },
                    label = { Text("Current profession / occupation") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = direction,
                    onValueChange = { direction = it },
                    label = { Text("Career direction / professional goals") },
                    minLines = 2,
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        profession.trim().ifEmpty { null },
                        direction.trim().ifEmpty { null }
                    )
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

