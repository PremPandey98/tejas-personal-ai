package com.prem.tejas.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Midnight Cyan (Dark Theme Palette)
val TejasDarkBackground = Color(0xFF080D18)
val TejasDarkBackgroundSecondary = Color(0xFF0C1424)
val TejasDarkSurface = Color(0xFF101827)
val TejasDarkSurfaceContainer = Color(0xFF101827)
val TejasDarkSurfaceElevated = Color(0xFF162235)
val TejasDarkSurfaceContainerHigh = TejasDarkSurfaceElevated
val TejasDarkOutline = Color(0xFF263D54)
val TejasDarkOutlineVariant = Color(0xFF34516E)

val TejasDarkPrimary = Color(0xFF00D9F5)
val TejasDarkPrimaryVariant = Color(0xFF079FCB)
val TejasDarkOnPrimary = Color(0xFF041B24)
val TejasDarkPrimaryContainer = Color(0xFF0B3247)
val TejasDarkOnPrimaryContainer = Color(0xFFB8F5FF)

val TejasDarkSecondary = Color(0xFF4A91FF)
val TejasDarkOnSecondary = Color(0xFFFFFFFF)
val TejasDarkSecondaryContainer = Color(0xFF162947)
val TejasDarkOnSecondaryContainer = Color(0xFFCFE2FF)

val TejasDarkTertiary = TejasDarkPrimaryVariant
val TejasDarkOnTertiary = Color(0xFFFFFFFF)

val TejasDarkTextPrimary = Color(0xFFF4F7FC)
val TejasDarkTextSecondary = Color(0xFFAAB8CA)

val TejasDarkSuccess = Color(0xFF32C997)
val TejasDarkWarning = Color(0xFFFBBF24)
val TejasDarkError = Color(0xFFFF647C)
val TejasDarkOnError = Color(0xFF2B0810)
val TejasDarkErrorContainer = Color(0xFF3E141E)
val TejasDarkOnErrorContainer = Color(0xFFFFD6DC)

// Arctic Silver (Light Theme Palette)
val TejasLightBackground = Color(0xFFF3F7FC)
val TejasLightBackgroundSecondary = Color(0xFFE9F0F8)
val TejasLightSurface = Color(0xFFFFFFFF)
val TejasLightSurfaceContainer = Color(0xFFEAF1F8)
val TejasLightSurfaceElevated = Color(0xFFFFFFFF)
val TejasLightSurfaceContainerHigh = TejasLightSurfaceElevated
val TejasLightOutline = Color(0xFFDCE6F0)
val TejasLightOutlineVariant = Color(0xFFC4D4E4)

val TejasLightPrimary = Color(0xFF008FCB)
val TejasLightPrimaryVariant = Color(0xFF0876B8)
val TejasLightOnPrimary = Color(0xFFFFFFFF)
val TejasLightPrimaryContainer = Color(0xFFD7F2FC)
val TejasLightOnPrimaryContainer = Color(0xFF042C3D)

val TejasLightSecondary = Color(0xFF477FE0)
val TejasLightOnSecondary = Color(0xFFFFFFFF)
val TejasLightSecondaryContainer = Color(0xFFE1ECFF)
val TejasLightOnSecondaryContainer = Color(0xFF102B5C)

val TejasLightTertiary = TejasLightPrimaryVariant
val TejasLightOnTertiary = Color(0xFFFFFFFF)

val TejasLightTextPrimary = Color(0xFF142338)
val TejasLightTextSecondary = Color(0xFF607187)

val TejasLightSuccess = Color(0xFF168A68)
val TejasLightWarning = Color(0xFFD97706)
val TejasLightError = Color(0xFFC83F58)
val TejasLightOnError = Color(0xFFFFFFFF)
val TejasLightErrorContainer = Color(0xFFFCE4E8)
val TejasLightOnErrorContainer = Color(0xFF6E1828)

@Immutable
data class TejasExtendedColors(
    val backgroundSecondary: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val surfaceElevated: Color,
    val borderSubtle: Color,
    val textSecondary: Color,
    val accentPrimary: Color,
    val accentPrimaryVariant: Color,
    val accentSecondary: Color,
    val brandCyan: Color,
    val brandBlue: Color,
    val glassFillTop: Color,
    val glassFillBottom: Color,
    val glassBorderCyan: Color,
    val glassBorderPurple: Color,
    val darkPurple: Color,
    val purpleSurface: Color,
    val electricPurple: Color,
    val lavender: Color,
    val mutedLavender: Color,
    val navFillTop: Color,
    val navFillBottom: Color,
    val navSelectedPillStart: Color,
    val navSelectedPillEnd: Color,
    val success: Color,
    val warning: Color
)

val DarkExtendedColors = TejasExtendedColors(
    backgroundSecondary = TejasDarkBackgroundSecondary,
    surfaceContainer = TejasDarkSurfaceContainer,
    surfaceContainerHigh = TejasDarkSurfaceContainerHigh,
    surfaceElevated = TejasDarkSurfaceElevated,
    borderSubtle = TejasDarkOutline,
    textSecondary = TejasDarkTextSecondary,
    accentPrimary = TejasDarkPrimary,
    accentPrimaryVariant = TejasDarkPrimaryVariant,
    accentSecondary = TejasDarkSecondary,
    brandCyan = TejasDarkPrimary,
    brandBlue = TejasDarkSecondary,
    glassFillTop = Color(0xE6162235),
    glassFillBottom = Color(0xF0101827),
    glassBorderCyan = Color(0x4D00D9F5),
    // Compatibility aliases mapped to Midnight Cyan
    glassBorderPurple = TejasDarkOutline,
    darkPurple = TejasDarkSurface,
    purpleSurface = TejasDarkSurfaceElevated,
    electricPurple = TejasDarkSecondary,
    lavender = TejasDarkPrimaryVariant,
    mutedLavender = TejasDarkTextSecondary,
    navFillTop = Color(0xF0101827),
    navFillBottom = Color(0xF5080D18),
    navSelectedPillStart = Color(0x3300D9F5),
    navSelectedPillEnd = Color(0x2E4A91FF),
    success = TejasDarkSuccess,
    warning = TejasDarkWarning
)

val LightExtendedColors = TejasExtendedColors(
    backgroundSecondary = TejasLightBackgroundSecondary,
    surfaceContainer = TejasLightSurfaceContainer,
    surfaceContainerHigh = TejasLightSurfaceContainerHigh,
    surfaceElevated = TejasLightSurfaceElevated,
    borderSubtle = TejasLightOutline,
    textSecondary = TejasLightTextSecondary,
    accentPrimary = TejasLightPrimary,
    accentPrimaryVariant = TejasLightPrimaryVariant,
    accentSecondary = TejasLightSecondary,
    brandCyan = TejasLightPrimary,
    brandBlue = TejasLightSecondary,
    glassFillTop = Color(0xFAFFFFFF),
    glassFillBottom = Color(0xF2F3F7FC),
    glassBorderCyan = Color(0x44008FCB),
    // Compatibility aliases mapped to Arctic Silver
    glassBorderPurple = TejasLightOutline,
    darkPurple = TejasLightSurfaceContainer,
    purpleSurface = TejasLightSurfaceElevated,
    electricPurple = TejasLightSecondary,
    lavender = TejasLightPrimaryVariant,
    mutedLavender = TejasLightTextSecondary,
    navFillTop = Color(0xFAFFFFFF),
    navFillBottom = Color(0xF5EBF2FA),
    navSelectedPillStart = Color(0xFFD7F2FC),
    navSelectedPillEnd = Color(0xFFE1ECFF),
    success = TejasLightSuccess,
    warning = TejasLightWarning
)

val LocalTejasColors = staticCompositionLocalOf { DarkExtendedColors }
