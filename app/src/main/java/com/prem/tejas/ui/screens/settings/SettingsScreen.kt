package com.prem.tejas.ui.screens.settings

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MicNone
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.prem.tejas.R
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.components.TejasSectionHeader
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme
import com.prem.tejas.ui.theme.TejasThemeMode

@Composable
fun SettingsScreen(
    themeMode: TejasThemeMode = TejasThemeMode.DARK,
    onThemeModeChange: (TejasThemeMode) -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onOpenMemoryManagement: () -> Unit = {},
    activeModelSubtitle: String = "Local AI Model Manager · Tap to configure",
    onOpenModelManager: () -> Unit = {},
    onShowNotice: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = TejasSpacing.screenHorizontal,
            vertical = TejasSpacing.lg
        ),
        verticalArrangement = Arrangement.spacedBy(TejasSpacing.sectionGap)
    ) {
        item(key = "settings_header") {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(TejasSpacing.xs))
                Text(
                    text = "Configure your TEJAS preferences and system details.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.mutedLavender
                )
            }
        }

        // Profile
        item(key = "settings_profile") {
            Column(modifier = Modifier.fillMaxWidth()) {
                TejasSectionHeader(title = "Profile")
                Spacer(modifier = Modifier.height(TejasSpacing.sm))
                SpatialGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    SettingsRowItem(
                        icon = Icons.Rounded.Person,
                        title = "My Profile",
                        subtitle = "Manage your personal information",
                        iconTint = colors.brandCyan,
                        onClick = onOpenProfile
                    )
                }
            }
        }

        // Appearance
        item(key = "settings_appearance") {
            Column(modifier = Modifier.fillMaxWidth()) {
                TejasSectionHeader(title = "Appearance")
                Spacer(modifier = Modifier.height(TejasSpacing.sm))
                SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = null,
                            tint = colors.brandCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(TejasSpacing.md))
                        Column {
                            Text(
                                text = "Theme Mode",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Preview Dark, Light, or System theme",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.mutedLavender
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(TejasSpacing.md))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
                    ) {
                        ThemeChoiceChip(
                            label = "Dark",
                            selected = themeMode == TejasThemeMode.DARK,
                            onClick = { onThemeModeChange(TejasThemeMode.DARK) },
                            modifier = Modifier.weight(1f)
                        )
                        ThemeChoiceChip(
                            label = "Light",
                            selected = themeMode == TejasThemeMode.LIGHT,
                            onClick = { onThemeModeChange(TejasThemeMode.LIGHT) },
                            modifier = Modifier.weight(1f)
                        )
                        ThemeChoiceChip(
                            label = "System",
                            selected = themeMode == TejasThemeMode.SYSTEM,
                            onClick = { onThemeModeChange(TejasThemeMode.SYSTEM) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(TejasSpacing.md))
                    SettingsDivider()
                    Spacer(modifier = Modifier.height(TejasSpacing.md))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Accent Palette",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Midnight Cyan · Arctic Silver",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.mutedLavender
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)) {
                            AccentSwatch(color = colors.brandCyan)
                            AccentSwatch(color = colors.electricPurple)
                            AccentSwatch(color = colors.brandBlue)
                        }
                    }
                }
            }
        }

        // AI & Assistant
        item(key = "settings_ai") {
            Column(modifier = Modifier.fillMaxWidth()) {
                TejasSectionHeader(title = "AI & Assistant")
                Spacer(modifier = Modifier.height(TejasSpacing.sm))
                SpatialGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    SettingsRowItem(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "AI Models",
                        subtitle = activeModelSubtitle,
                        iconTint = colors.brandCyan,
                        onClick = onOpenModelManager
                    )
                    SettingsDivider()
                    SettingsRowItem(
                        icon = Icons.Rounded.MicNone,
                        title = "Voice Settings",
                        subtitle = "Wake word & speech preferences (Coming soon)",
                        iconTint = colors.lavender,
                        onClick = { onShowNotice("Voice settings — Coming soon") }
                    )
                    SettingsDivider()
                    SettingsRowItem(
                        icon = Icons.Rounded.Psychology,
                        title = "Memory Management",
                        subtitle = "Approved context, suggestions & privacy",
                        iconTint = colors.brandCyan,
                        onClick = onOpenMemoryManagement
                    )
                }
            }
        }

        // Privacy & Security
        item(key = "settings_privacy") {
            Column(modifier = Modifier.fillMaxWidth()) {
                TejasSectionHeader(title = "Privacy & Security")
                Spacer(modifier = Modifier.height(TejasSpacing.sm))
                SpatialGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    SettingsRowItem(
                        icon = Icons.Rounded.Lock,
                        title = "App Lock",
                        subtitle = "Not configured — Coming soon",
                        iconTint = colors.lavender,
                        onClick = { onShowNotice("App Lock — Coming soon") }
                    )
                    SettingsDivider()
                    SettingsRowItem(
                        icon = Icons.Rounded.Fingerprint,
                        title = "Biometric Authentication",
                        subtitle = "Fingerprint unlock (Coming soon)",
                        iconTint = colors.brandCyan,
                        onClick = { onShowNotice("Biometric unlock — Coming soon") }
                    )
                    SettingsDivider()
                    SettingsRowItem(
                        icon = Icons.Rounded.Security,
                        title = "Data Privacy",
                        subtitle = "On-device first design · No cloud sync active",
                        iconTint = colors.success,
                        onClick = { onShowNotice("On-device first privacy architecture") }
                    )
                }
            }
        }

        // Storage & Backup
        item(key = "settings_storage") {
            Column(modifier = Modifier.fillMaxWidth()) {
                TejasSectionHeader(title = "Storage & Backup")
                Spacer(modifier = Modifier.height(TejasSpacing.sm))
                SpatialGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    SettingsRowItem(
                        icon = Icons.Rounded.Storage,
                        title = "Local Storage",
                        subtitle = "Room database not initialized yet",
                        iconTint = colors.brandCyan,
                        onClick = { onShowNotice("Local storage management — Coming soon") }
                    )
                    SettingsDivider()
                    SettingsRowItem(
                        icon = Icons.Rounded.Backup,
                        title = "Backup",
                        subtitle = "Encrypted local backup (Coming soon)",
                        iconTint = colors.lavender,
                        onClick = { onShowNotice("Backup — Coming soon") }
                    )
                    SettingsDivider()
                    SettingsRowItem(
                        icon = Icons.Rounded.IosShare,
                        title = "Export Data",
                        subtitle = "JSON / Markdown export (Coming soon)",
                        iconTint = colors.brandCyan,
                        onClick = { onShowNotice("Export — Coming soon") }
                    )
                }
            }
        }

        // About
        item(key = "settings_about") {
            Column(modifier = Modifier.fillMaxWidth()) {
                TejasSectionHeader(title = "About")
                Spacer(modifier = Modifier.height(TejasSpacing.sm))
                SpatialGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentGlowBorder = true
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.tejas_logo),
                            contentDescription = "TEJAS Logo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.width(TejasSpacing.md))
                        Column {
                            Text(
                                text = "TEJAS (तेजस)",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Version 0.1.0 (Debug)",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.mutedLavender
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(TejasSpacing.md))
                    Text(
                        text = "\"The Power to Know, The Power to Act.\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    Surface(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = TejasSpacing.minTouchTarget),
        shape = TejasShapeTokens.ButtonShape,
        color = if (selected) colors.purpleSurface else colors.darkPurple.copy(alpha = 0.45f),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.primary else colors.mutedLavender
            )
        }
    }
}

@Composable
private fun AccentSwatch(color: Color) {
    Box(
        modifier = Modifier
            .size(16.dp)
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
private fun SettingsRowItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    iconTint: Color,
    onClick: () -> Unit
) {
    val colors = TejasTheme.colors
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = TejasSpacing.minTouchTarget)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TejasSpacing.lg, vertical = TejasSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(TejasSpacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(TejasSpacing.xxs))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedLavender
                )
            }
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
        thickness = 1.dp
    )
}
