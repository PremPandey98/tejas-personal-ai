package com.prem.tejas.ai.modelmanager.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Lightweight palette bridge so `:ai-model-manager` renders using `:app`'s exact
 * Midnight Cyan dark and Arctic Silver light tokens without depending on `:app`.
 */
@Immutable
data class ModelManagerThemePalette(
    val accentPrimary: Color = Color(0xFF00D9F5),
    val accentSecondary: Color = Color(0xFF4A91FF),
    val electricPurple: Color = Color(0xFF8B5CF6),
    val mutedLavender: Color = Color(0xFFAAB8CA),
    val glassFillTop: Color = Color(0xFF131E33),
    val glassFillBottom: Color = Color(0xFF0D1526),
    val glassBorderCyan: Color = Color(0xFF00D9F5),
    val borderSubtle: Color = Color(0xFF263D54),
    val success: Color = Color(0xFF32C997),
    val warning: Color = Color(0xFFFBBF24),
    val surfaceElevated: Color = Color(0xFF162235)
)

val LocalModelManagerPalette = compositionLocalOf { ModelManagerThemePalette() }

