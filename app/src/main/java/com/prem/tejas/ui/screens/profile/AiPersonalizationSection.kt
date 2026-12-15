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
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.unit.dp
import com.prem.tejas.domain.model.AiPersonalizationPreferences
import com.prem.tejas.domain.model.AssistantPersonality
import com.prem.tejas.domain.model.CommunicationStyle
import com.prem.tejas.domain.model.PreferredLanguageCatalog
import com.prem.tejas.domain.model.ProactivityLevel
import com.prem.tejas.domain.model.ResponseLength
import com.prem.tejas.domain.model.TechnicalKnowledgeLevel
import com.prem.tejas.domain.model.VoiceInteractionMode
import com.prem.tejas.domain.model.VoiceResponsePace
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.components.TejasSectionHeader
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

@Composable
fun AiPersonalizationSection(
    preferences: AiPersonalizationPreferences,
    onSelectLanguage: (String?) -> Unit,
    onSelectCommunicationStyle: (CommunicationStyle?) -> Unit,
    onSelectPersonality: (AssistantPersonality?) -> Unit,
    onSelectResponseLength: (ResponseLength?) -> Unit,
    onSetStepByStepExplanations: (Boolean?) -> Unit,
    onSelectTechnicalKnowledgeLevel: (TechnicalKnowledgeLevel?) -> Unit,
    onSelectVoiceInteractionMode: (VoiceInteractionMode?) -> Unit,
    onSetVoiceAutoReadResponses: (Boolean?) -> Unit,
    onSelectVoiceResponsePace: (VoiceResponsePace?) -> Unit,
    onSelectProactivityLevel: (ProactivityLevel?) -> Unit,
    onResetAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    var showLanguageDialog by remember { mutableStateOf(false) }

    if (showLanguageDialog) {
        LanguagePickerDialog(
            selectedCode = preferences.preferredLanguageCode,
            onSelect = { code ->
                onSelectLanguage(code)
                showLanguageDialog = false
            },
            onDismiss = { showLanguageDialog = false }
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TejasSectionHeader(
                title = "AI Personalization",
                modifier = Modifier.weight(1f)
            )
            if (!preferences.isEmpty) {
                TextButton(onClick = onResetAll) {
                    Text("Reset")
                }
            }
        }

        // Language & Communication Card
        SpatialGlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(TejasSpacing.lg)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.lg)) {
                PreferredLanguageSelector(
                    selectedCode = preferences.preferredLanguageCode,
                    onClick = { showLanguageDialog = true }
                )

                HorizontalDivider(color = colors.borderSubtle.copy(alpha = 0.6f))

                EnumChipPreferenceGroup(
                    title = "Communication Style",
                    subtitle = preferences.communicationStyle?.description
                        ?: "Not set — choose how TEJAS phrases responses",
                    options = CommunicationStyle.entries,
                    selected = preferences.communicationStyle,
                    labelOf = { it.label },
                    onSelect = onSelectCommunicationStyle
                )

                HorizontalDivider(color = colors.borderSubtle.copy(alpha = 0.6f))

                EnumChipPreferenceGroup(
                    title = "Personality",
                    subtitle = preferences.personality?.description
                        ?: "Not set — choose TEJAS's conversational character",
                    options = AssistantPersonality.entries,
                    selected = preferences.personality,
                    labelOf = { it.label },
                    onSelect = onSelectPersonality
                )
            }
        }

        // Explanations & Depth Card
        SpatialGlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(TejasSpacing.lg)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.lg)) {
                EnumChipPreferenceGroup(
                    title = "Response Length",
                    subtitle = preferences.responseLength?.description
                        ?: "Not set — choose how concise or detailed answers are",
                    options = ResponseLength.entries,
                    selected = preferences.responseLength,
                    labelOf = { it.label },
                    onSelect = onSelectResponseLength
                )

                HorizontalDivider(color = colors.borderSubtle.copy(alpha = 0.6f))

                BooleanPreferenceRow(
                    title = "Step-by-step explanations",
                    description = "Break down complex answers into clear sequential steps",
                    value = preferences.preferStepByStepExplanations,
                    onValueChange = onSetStepByStepExplanations
                )

                HorizontalDivider(color = colors.borderSubtle.copy(alpha = 0.6f))

                EnumChipPreferenceGroup(
                    title = "Technical Knowledge Level",
                    subtitle = preferences.technicalKnowledgeLevel?.description
                        ?: "Not set — tailor technical depth to your comfort",
                    options = TechnicalKnowledgeLevel.entries,
                    selected = preferences.technicalKnowledgeLevel,
                    labelOf = { it.label },
                    onSelect = onSelectTechnicalKnowledgeLevel
                )
            }
        }

        // Voice & Proactivity Card
        SpatialGlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(TejasSpacing.lg)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.lg)) {
                EnumChipPreferenceGroup(
                    title = "Voice Conversation Mode",
                    subtitle = preferences.voiceInteractionMode?.description
                        ?: "Not set — applied when Voice Intelligence is active",
                    options = VoiceInteractionMode.entries,
                    selected = preferences.voiceInteractionMode,
                    labelOf = { it.label },
                    onSelect = onSelectVoiceInteractionMode
                )

                HorizontalDivider(color = colors.borderSubtle.copy(alpha = 0.6f))

                BooleanPreferenceRow(
                    title = "Read voice responses aloud",
                    description = "Automatically speak assistant replies during voice sessions",
                    value = preferences.voiceAutoReadResponses,
                    onValueChange = onSetVoiceAutoReadResponses
                )

                HorizontalDivider(color = colors.borderSubtle.copy(alpha = 0.6f))

                EnumChipPreferenceGroup(
                    title = "Voice Speaking Pace",
                    subtitle = preferences.voiceResponsePace?.description
                        ?: "Not set — preferred speech speed for spoken replies",
                    options = VoiceResponsePace.entries,
                    selected = preferences.voiceResponsePace,
                    labelOf = { it.label },
                    onSelect = onSelectVoiceResponsePace
                )

                HorizontalDivider(color = colors.borderSubtle.copy(alpha = 0.6f))

                EnumChipPreferenceGroup(
                    title = "Proactivity Level",
                    subtitle = preferences.proactivityLevel?.description
                        ?: "Not set — choose how often TEJAS offers suggestions",
                    options = ProactivityLevel.entries,
                    selected = preferences.proactivityLevel,
                    labelOf = { it.label },
                    onSelect = onSelectProactivityLevel
                )
            }
        }
    }
}

@Composable
private fun PreferredLanguageSelector(
    selectedCode: String?,
    onClick: () -> Unit
) {
    val colors = TejasTheme.colors
    val selectedOption = PreferredLanguageCatalog.findByCode(selectedCode)
    val displayText = selectedOption?.let {
        if (it.nativeName != it.displayName) "${it.displayName} (${it.nativeName})" else it.displayName
    } ?: "Not set"

    Surface(
        onClick = onClick,
        shape = TejasShapeTokens.CardShape,
        color = colors.surfaceElevated.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, colors.borderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = TejasSpacing.minTouchTarget)
                .padding(horizontal = TejasSpacing.md, vertical = TejasSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Preferred Language",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(TejasSpacing.xxs))
                Text(
                    text = displayText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selectedOption == null) colors.textSecondary else colors.accentPrimary
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Choose preferred language",
                tint = colors.textSecondary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> EnumChipPreferenceGroup(
    title: String,
    subtitle: String,
    options: List<T>,
    selected: T?,
    labelOf: (T) -> String,
    onSelect: (T?) -> Unit
) {
    val colors = TejasTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(TejasSpacing.xxs))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(TejasSpacing.sm))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelect(if (isSelected) null else option) },
                    label = { Text(labelOf(option)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.accentPrimary.copy(alpha = 0.16f),
                        selectedLabelColor = colors.accentPrimary
                    )
                )
            }
        }
    }
}

@Composable
private fun BooleanPreferenceRow(
    title: String,
    description: String,
    value: Boolean?,
    onValueChange: (Boolean?) -> Unit
) {
    val colors = TejasTheme.colors
    val statusText = when (value) {
        true -> "Enabled"
        false -> "Disabled"
        null -> "Not set"
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(TejasSpacing.xxs))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(TejasSpacing.xxs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (value == null) colors.textSecondary else colors.accentPrimary
                )
                if (value != null) {
                    Spacer(modifier = Modifier.width(TejasSpacing.sm))
                    Text(
                        text = "Clear",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary,
                        modifier = Modifier.clickable { onValueChange(null) }
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(TejasSpacing.md))
        Switch(
            checked = value == true,
            onCheckedChange = { checked -> onValueChange(checked) }
        )
    }
}

@Composable
private fun LanguagePickerDialog(
    selectedCode: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = TejasTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Preferred Language") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(null) }
                        .padding(vertical = TejasSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selectedCode.isNullOrBlank(),
                        onClick = { onSelect(null) }
                    )
                    Spacer(modifier = Modifier.width(TejasSpacing.xs))
                    Column {
                        Text(
                            text = "Not set",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Use default behavior",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
                PreferredLanguageCatalog.supportedLanguages.forEach { option ->
                    val isSelected = option.code.equals(selectedCode, ignoreCase = true)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(option.code) }
                            .padding(vertical = TejasSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = { onSelect(option.code) }
                        )
                        Spacer(modifier = Modifier.width(TejasSpacing.xs))
                        Column {
                            Text(
                                text = option.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (option.nativeName != option.displayName) {
                                Text(
                                    text = option.nativeName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

