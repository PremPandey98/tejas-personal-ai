package com.prem.tejas.ui.screens.profile

import android.app.DatePickerDialog
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prem.tejas.domain.model.ProfileField
import com.prem.tejas.domain.model.UserProfile
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.components.TejasSectionHeader
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.util.Locale

@Composable
fun ProfileScreen(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProfileViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colors = TejasTheme.colors

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.onPhotoSelected(uri.toString())
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is ProfileUiEvent.ShowMessage -> onShowMessage(event.message)
            }
        }
    }

    BackHandler(enabled = uiState.isEditing) {
        viewModel.cancelEditing()
    }

    if (uiState.showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissDeleteProfile,
            title = { Text("Delete Profile") },
            text = {
                Text(
                    "Remove all personal information and your profile photo from TEJAS? This cannot be undone."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = viewModel::confirmDeleteProfile,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDeleteProfile) {
                    Text("Cancel")
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TejasSpacing.md, vertical = TejasSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (uiState.isEditing) {
                        viewModel.cancelEditing()
                    } else {
                        onBack()
                    }
                },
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
            Spacer(modifier = Modifier.width(TejasSpacing.xs))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "My Profile",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Local-only personal information",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
            if (!uiState.isLoading && !uiState.isEditing && !uiState.profile.isEmpty) {
                IconButton(
                    onClick = viewModel::startEditing,
                    modifier = Modifier.defaultMinSize(
                        minWidth = TejasSpacing.minTouchTarget,
                        minHeight = TejasSpacing.minTouchTarget
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit Profile",
                        tint = colors.accentPrimary
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = TejasSpacing.screenHorizontal, vertical = TejasSpacing.md),
            verticalArrangement = Arrangement.spacedBy(TejasSpacing.lg)
        ) {
            if (!uiState.errorMessage.isNullOrBlank()) {
                Surface(
                    shape = TejasShapeTokens.CardShape,
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(TejasSpacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = uiState.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = viewModel::clearError) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss error",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            when {
                uiState.isLoading -> {
                    SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.md)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = colors.accentPrimary
                            )
                            Text(
                                text = "Loading profile...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                        }
                    }
                }

                uiState.isEditing -> {
                    ProfilePhotoSection(
                        photoPath = uiState.profile.photoPath,
                        isProcessing = uiState.isPhotoProcessing,
                        onSelectPhoto = { photoPickerLauncher.launch(arrayOf("image/*")) },
                        onRemovePhoto = viewModel::removePhoto
                    )

                    ProfileEditForm(
                        uiState = uiState,
                        onFieldChange = viewModel::updateField,
                        onOpenDatePicker = {
                            val initial = runCatching {
                                LocalDate.parse(uiState.draft.dateOfBirth.trim())
                            }.getOrElse { LocalDate.of(1998, 1, 1) }

                            DatePickerDialog(
                                context,
                                { _, year, monthZeroBased, dayOfMonth ->
                                    val formatted = String.format(
                                        Locale.US,
                                        "%04d-%02d-%02d",
                                        year,
                                        monthZeroBased + 1,
                                        dayOfMonth
                                    )
                                    viewModel.updateField(ProfileField.DATE_OF_BIRTH, formatted)
                                },
                                initial.year,
                                initial.monthValue - 1,
                                initial.dayOfMonth
                            ).apply {
                                datePicker.maxDate = System.currentTimeMillis()
                            }.show()
                        },
                        onSave = viewModel::saveProfile,
                        onCancel = viewModel::cancelEditing
                    )
                }

                uiState.profile.isEmpty -> {
                    ProfileEmptyState(
                        isPhotoProcessing = uiState.isPhotoProcessing,
                        onAddInfo = viewModel::startEditing,
                        onSelectPhoto = { photoPickerLauncher.launch(arrayOf("image/*")) }
                    )
                    AiPersonalizationSection(
                        preferences = uiState.profile.aiPersonalization,
                        onSelectLanguage = viewModel::selectPreferredLanguage,
                        onSelectCommunicationStyle = viewModel::selectCommunicationStyle,
                        onSelectPersonality = viewModel::selectPersonality,
                        onSelectResponseLength = viewModel::selectResponseLength,
                        onSetStepByStepExplanations = viewModel::setPreferStepByStepExplanations,
                        onSelectTechnicalKnowledgeLevel = viewModel::selectTechnicalKnowledgeLevel,
                        onSelectVoiceInteractionMode = viewModel::selectVoiceInteractionMode,
                        onSetVoiceAutoReadResponses = viewModel::setVoiceAutoReadResponses,
                        onSelectVoiceResponsePace = viewModel::selectVoiceResponsePace,
                        onSelectProactivityLevel = viewModel::selectProactivityLevel,
                        onResetAll = viewModel::resetAiPersonalization
                    )
                    ProfileP3Sections(
                        interests = uiState.profile.personalInterests,
                        career = uiState.profile.careerPreferences,
                        learning = uiState.profile.learningPreferences,
                        onAddEntry = viewModel::addProfileEntry,
                        onUpdateEntry = viewModel::updateProfileEntry,
                        onRemoveEntry = viewModel::removeProfileEntry,
                        onSaveCareerOverview = viewModel::updateCareerOverview,
                        onToggleLearningMethod = viewModel::toggleLearningMethod
                    )
                    ProfileMemorySection(
                        memoryState = uiState.profile.memoryState,
                        filteredItems = uiState.filteredMemoryItems,
                        searchQuery = uiState.memorySearchQuery,
                        selectedCategory = uiState.selectedMemoryCategory,
                        showClearAllDialog = uiState.showClearAllMemoriesDialog,
                        onSetMemoryEnabled = viewModel::setMemoryEnabled,
                        onSearchQueryChange = viewModel::updateMemorySearchQuery,
                        onSelectCategory = viewModel::selectMemoryCategory,
                        onAddMemory = viewModel::addMemoryItem,
                        onUpdateMemory = viewModel::updateMemoryItem,
                        onDeleteMemory = viewModel::deleteMemoryItem,
                        onRequestClearAll = viewModel::requestClearAllMemories,
                        onDismissClearAll = viewModel::dismissClearAllMemories,
                        onConfirmClearAll = viewModel::confirmClearAllMemories
                    )
                }

                else -> {
                    ProfileViewContent(
                        profile = uiState.profile,
                        isPhotoProcessing = uiState.isPhotoProcessing,
                        onEdit = viewModel::startEditing,
                        onSelectPhoto = { photoPickerLauncher.launch(arrayOf("image/*")) },
                        onRemovePhoto = viewModel::removePhoto,
                        onClearField = viewModel::clearSingleField,
                        onRequestDelete = viewModel::requestDeleteProfile
                    )
                    AiPersonalizationSection(
                        preferences = uiState.profile.aiPersonalization,
                        onSelectLanguage = viewModel::selectPreferredLanguage,
                        onSelectCommunicationStyle = viewModel::selectCommunicationStyle,
                        onSelectPersonality = viewModel::selectPersonality,
                        onSelectResponseLength = viewModel::selectResponseLength,
                        onSetStepByStepExplanations = viewModel::setPreferStepByStepExplanations,
                        onSelectTechnicalKnowledgeLevel = viewModel::selectTechnicalKnowledgeLevel,
                        onSelectVoiceInteractionMode = viewModel::selectVoiceInteractionMode,
                        onSetVoiceAutoReadResponses = viewModel::setVoiceAutoReadResponses,
                        onSelectVoiceResponsePace = viewModel::selectVoiceResponsePace,
                        onSelectProactivityLevel = viewModel::selectProactivityLevel,
                        onResetAll = viewModel::resetAiPersonalization
                    )
                    ProfileP3Sections(
                        interests = uiState.profile.personalInterests,
                        career = uiState.profile.careerPreferences,
                        learning = uiState.profile.learningPreferences,
                        onAddEntry = viewModel::addProfileEntry,
                        onUpdateEntry = viewModel::updateProfileEntry,
                        onRemoveEntry = viewModel::removeProfileEntry,
                        onSaveCareerOverview = viewModel::updateCareerOverview,
                        onToggleLearningMethod = viewModel::toggleLearningMethod
                    )
                    ProfileMemorySection(
                        memoryState = uiState.profile.memoryState,
                        filteredItems = uiState.filteredMemoryItems,
                        searchQuery = uiState.memorySearchQuery,
                        selectedCategory = uiState.selectedMemoryCategory,
                        showClearAllDialog = uiState.showClearAllMemoriesDialog,
                        onSetMemoryEnabled = viewModel::setMemoryEnabled,
                        onSearchQueryChange = viewModel::updateMemorySearchQuery,
                        onSelectCategory = viewModel::selectMemoryCategory,
                        onAddMemory = viewModel::addMemoryItem,
                        onUpdateMemory = viewModel::updateMemoryItem,
                        onDeleteMemory = viewModel::deleteMemoryItem,
                        onRequestClearAll = viewModel::requestClearAllMemories,
                        onDismissClearAll = viewModel::dismissClearAllMemories,
                        onConfirmClearAll = viewModel::confirmClearAllMemories
                    )
                }
            }

            Spacer(modifier = Modifier.height(TejasSpacing.lg))
        }
    }
}

@Composable
private fun ProfileEmptyState(
    isPhotoProcessing: Boolean,
    onAddInfo: () -> Unit,
    onSelectPhoto: () -> Unit
) {
    val colors = TejasTheme.colors
    SpatialGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentGlowBorder = true,
        contentPadding = PaddingValues(TejasSpacing.xl)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ProfileAvatar(photoPath = null, size = 84.dp)
            Spacer(modifier = Modifier.height(TejasSpacing.md))
            Text(
                text = "No personal information added",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(TejasSpacing.xs))
            Text(
                text = "Everything you add is stored privately on this device. Nothing is prefilled or synced.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(TejasSpacing.lg))
            Button(
                onClick = onAddInfo,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = TejasSpacing.minTouchTarget),
                shape = TejasShapeTokens.ButtonShape
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(TejasSpacing.xs))
                Text("Add Profile Information")
            }
            Spacer(modifier = Modifier.height(TejasSpacing.sm))
            OutlinedButton(
                onClick = onSelectPhoto,
                enabled = !isPhotoProcessing,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = TejasSpacing.minTouchTarget),
                shape = TejasShapeTokens.ButtonShape
            ) {
                Icon(
                    imageVector = Icons.Rounded.PhotoCamera,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(TejasSpacing.xs))
                Text(if (isPhotoProcessing) "Importing Photo..." else "Select Profile Photo")
            }
        }
    }
}

@Composable
private fun ProfilePhotoSection(
    photoPath: String?,
    isProcessing: Boolean,
    onSelectPhoto: () -> Unit,
    onRemovePhoto: () -> Unit
) {
    val colors = TejasTheme.colors
    SpatialGlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(TejasSpacing.lg)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.md)
        ) {
            Box(contentAlignment = Alignment.Center) {
                ProfileAvatar(photoPath = photoPath, size = 72.dp)
                if (isProcessing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(26.dp),
                        strokeWidth = 2.5.dp,
                        color = colors.accentPrimary
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Profile Photo",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (photoPath.isNullOrBlank()) "Stored privately inside TEJAS" else "Saved in private app storage",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(TejasSpacing.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)) {
                    OutlinedButton(
                        onClick = onSelectPhoto,
                        enabled = !isProcessing,
                        shape = TejasShapeTokens.ButtonShape
                    ) {
                        Text(if (photoPath.isNullOrBlank()) "Select Photo" else "Replace")
                    }
                    if (!photoPath.isNullOrBlank()) {
                        TextButton(
                            onClick = onRemovePhoto,
                            enabled = !isProcessing,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("Remove")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileViewContent(
    profile: UserProfile,
    isPhotoProcessing: Boolean,
    onEdit: () -> Unit,
    onSelectPhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    onClearField: (ProfileField) -> Unit,
    onRequestDelete: () -> Unit
) {
    val colors = TejasTheme.colors
    val primaryHeading = profile.fullName?.takeIf { it.isNotBlank() }
        ?: profile.nickname?.takeIf { it.isNotBlank() }
        ?: "Personal Profile"
    val secondaryHeading = listOfNotNull(
        profile.nickname?.takeIf { it.isNotBlank() && it != primaryHeading },
        profile.occupation?.takeIf { it.isNotBlank() },
        profile.location?.takeIf { it.isNotBlank() }
    ).joinToString(" · ")

    SpatialGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentGlowBorder = true,
        contentPadding = PaddingValues(TejasSpacing.lg)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.md)
        ) {
            Box(contentAlignment = Alignment.Center) {
                ProfileAvatar(photoPath = profile.photoPath, size = 72.dp)
                if (isPhotoProcessing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                        color = colors.accentPrimary
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = primaryHeading,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (secondaryHeading.isNotBlank()) {
                    Spacer(modifier = Modifier.height(TejasSpacing.xxs))
                    Text(
                        text = secondaryHeading,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Spacer(modifier = Modifier.height(TejasSpacing.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)) {
                    OutlinedButton(
                        onClick = onSelectPhoto,
                        enabled = !isPhotoProcessing,
                        shape = TejasShapeTokens.ButtonShape
                    ) {
                        Text(if (profile.photoPath.isNullOrBlank()) "Add Photo" else "Change Photo")
                    }
                    if (!profile.photoPath.isNullOrBlank()) {
                        TextButton(
                            onClick = onRemovePhoto,
                            enabled = !isPhotoProcessing,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("Remove")
                        }
                    }
                }
            }
        }
    }

    TejasSectionHeader(title = "Personal Identity")
    SpatialGlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(TejasSpacing.lg)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)) {
            ProfileDisplayRow("Full name", profile.fullName) { onClearField(ProfileField.FULL_NAME) }
            ProfileDisplayRow("Nickname", profile.nickname) { onClearField(ProfileField.NICKNAME) }
            ProfileDisplayRow("Date of birth", profile.dateOfBirth) { onClearField(ProfileField.DATE_OF_BIRTH) }
            ProfileDisplayRow("Gender", profile.gender) { onClearField(ProfileField.GENDER) }
            ProfileDisplayRow("Location", profile.location) { onClearField(ProfileField.LOCATION) }
            ProfileDisplayRow("Occupation", profile.occupation) { onClearField(ProfileField.OCCUPATION) }
            ProfileDisplayRow("About me", profile.aboutMe) { onClearField(ProfileField.ABOUT_ME) }
        }
    }

    TejasSectionHeader(title = "Contact Information")
    SpatialGlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(TejasSpacing.lg)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)) {
            ProfileDisplayRow("Email address", profile.email) { onClearField(ProfileField.EMAIL) }
            ProfileDisplayRow("Phone number", profile.phoneNumber) { onClearField(ProfileField.PHONE_NUMBER) }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TejasSpacing.md)
    ) {
        Button(
            onClick = onEdit,
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = TejasSpacing.minTouchTarget),
            shape = TejasShapeTokens.ButtonShape
        ) {
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(TejasSpacing.xs))
            Text("Edit Profile")
        }
        OutlinedButton(
            onClick = onRequestDelete,
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = TejasSpacing.minTouchTarget),
            shape = TejasShapeTokens.ButtonShape,
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.error
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(TejasSpacing.xs))
            Text("Delete Profile")
        }
    }
}

@Composable
private fun ProfileDisplayRow(
    label: String,
    value: String?,
    onClear: () -> Unit
) {
    val colors = TejasTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(TejasSpacing.xxs))
            Text(
                text = value?.takeIf { it.isNotBlank() } ?: "Not added",
                style = MaterialTheme.typography.bodyMedium,
                color = if (value.isNullOrBlank()) colors.textSecondary.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurface
            )
        }
        if (!value.isNullOrBlank()) {
            IconButton(
                onClick = onClear,
                modifier = Modifier.defaultMinSize(
                    minWidth = TejasSpacing.minTouchTarget,
                    minHeight = TejasSpacing.minTouchTarget
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear $label",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ProfileEditForm(
    uiState: ProfileUiState,
    onFieldChange: (ProfileField, String) -> Unit,
    onOpenDatePicker: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit
) {
    val draft = uiState.draft
    val errors = uiState.fieldErrors

    TejasSectionHeader(title = "Personal Identity")
    SpatialGlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(TejasSpacing.lg)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)) {
            ProfileTextField(
                label = "Full name",
                value = draft.fullName,
                error = errors[ProfileField.FULL_NAME],
                onValueChange = { onFieldChange(ProfileField.FULL_NAME, it) },
                capitalization = KeyboardCapitalization.Words
            )
            ProfileTextField(
                label = "Nickname",
                value = draft.nickname,
                error = errors[ProfileField.NICKNAME],
                onValueChange = { onFieldChange(ProfileField.NICKNAME, it) },
                capitalization = KeyboardCapitalization.Words
            )
            ProfileTextField(
                label = "Date of birth (YYYY-MM-DD)",
                value = draft.dateOfBirth,
                error = errors[ProfileField.DATE_OF_BIRTH],
                onValueChange = { onFieldChange(ProfileField.DATE_OF_BIRTH, it) },
                keyboardType = KeyboardType.Number,
                leadingIcon = {
                    IconButton(onClick = onOpenDatePicker) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = "Pick date of birth"
                        )
                    }
                }
            )
            ProfileTextField(
                label = "Gender (optional)",
                value = draft.gender,
                error = errors[ProfileField.GENDER],
                onValueChange = { onFieldChange(ProfileField.GENDER, it) },
                capitalization = KeyboardCapitalization.Words
            )
            ProfileTextField(
                label = "Location (optional)",
                value = draft.location,
                error = errors[ProfileField.LOCATION],
                onValueChange = { onFieldChange(ProfileField.LOCATION, it) },
                capitalization = KeyboardCapitalization.Words
            )
            ProfileTextField(
                label = "Occupation",
                value = draft.occupation,
                error = errors[ProfileField.OCCUPATION],
                onValueChange = { onFieldChange(ProfileField.OCCUPATION, it) },
                capitalization = KeyboardCapitalization.Words
            )
            ProfileTextField(
                label = "About me",
                value = draft.aboutMe,
                error = errors[ProfileField.ABOUT_ME],
                onValueChange = { onFieldChange(ProfileField.ABOUT_ME, it) },
                singleLine = false,
                minLines = 3,
                maxLines = 6,
                capitalization = KeyboardCapitalization.Sentences
            )
        }
    }

    TejasSectionHeader(title = "Contact Information")
    SpatialGlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(TejasSpacing.lg)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)) {
            ProfileTextField(
                label = "Email address (optional)",
                value = draft.email,
                error = errors[ProfileField.EMAIL],
                onValueChange = { onFieldChange(ProfileField.EMAIL, it) },
                keyboardType = KeyboardType.Email
            )
            ProfileTextField(
                label = "Phone number (optional)",
                value = draft.phoneNumber,
                error = errors[ProfileField.PHONE_NUMBER],
                onValueChange = { onFieldChange(ProfileField.PHONE_NUMBER, it) },
                keyboardType = KeyboardType.Phone
            )
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TejasSpacing.md)
    ) {
        OutlinedButton(
            onClick = onCancel,
            enabled = !uiState.isSaving,
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = TejasSpacing.minTouchTarget),
            shape = TejasShapeTokens.ButtonShape
        ) {
            Text("Cancel")
        }
        Button(
            onClick = onSave,
            enabled = !uiState.isSaving,
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = TejasSpacing.minTouchTarget),
            shape = TejasShapeTokens.ButtonShape
        ) {
            if (uiState.isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(modifier = Modifier.width(TejasSpacing.xs))
            }
            Text(if (uiState.isSaving) "Saving..." else "Save Changes")
        }
    }
}

@Composable
private fun ProfileTextField(
    label: String,
    value: String,
    error: String?,
    onValueChange: (String) -> Unit,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = 1,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        isError = !error.isNullOrBlank(),
        supportingText = if (!error.isNullOrBlank()) {
            { Text(error) }
        } else {
            null
        },
        leadingIcon = leadingIcon,
        trailingIcon = if (value.isNotEmpty()) {
            {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear $label"
                    )
                }
            }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            capitalization = capitalization
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun ProfileAvatar(
    photoPath: String?,
    size: Dp
) {
    val colors = TejasTheme.colors
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = photoPath) {
        value = if (photoPath.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                decodeSampledBitmap(photoPath, 256)?.asImageBitmap()
            }
        }
    }

    Surface(
        modifier = Modifier
            .size(size)
            .clip(CircleShape),
        shape = CircleShape,
        color = colors.surfaceElevated,
        border = BorderStroke(1.5.dp, colors.accentPrimary.copy(alpha = 0.55f))
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap!!,
                contentDescription = "Profile photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Transparent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = "No profile photo",
                    tint = colors.accentPrimary,
                    modifier = Modifier.size(size * 0.5f)
                )
            }
        }
    }
}

private fun decodeSampledBitmap(path: String, reqSizePx: Int): Bitmap? {
    val file = File(path)
    if (!file.exists() || !file.isFile) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = 1
    while ((bounds.outWidth / sampleSize) > reqSizePx * 2 ||
        (bounds.outHeight / sampleSize) > reqSizePx * 2
    ) {
        sampleSize *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    return BitmapFactory.decodeFile(path, decodeOpts)
}

