package com.prem.tejas.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

enum class TejasThemeMode {
    DARK,
    LIGHT,
    SYSTEM
}

val TejasDarkColorScheme = darkColorScheme(
    primary = TejasDarkPrimary,
    onPrimary = TejasDarkOnPrimary,
    primaryContainer = TejasDarkPrimaryContainer,
    onPrimaryContainer = TejasDarkOnPrimaryContainer,
    secondary = TejasDarkSecondary,
    onSecondary = TejasDarkOnSecondary,
    secondaryContainer = TejasDarkSecondaryContainer,
    onSecondaryContainer = TejasDarkOnSecondaryContainer,
    tertiary = TejasDarkTertiary,
    onTertiary = TejasDarkOnTertiary,
    background = TejasDarkBackground,
    onBackground = TejasDarkTextPrimary,
    surface = TejasDarkSurface,
    onSurface = TejasDarkTextPrimary,
    surfaceVariant = TejasDarkSurfaceElevated,
    onSurfaceVariant = TejasDarkTextSecondary,
    outline = TejasDarkOutline,
    outlineVariant = TejasDarkOutlineVariant,
    error = TejasDarkError,
    onError = TejasDarkOnError,
    errorContainer = TejasDarkErrorContainer,
    onErrorContainer = TejasDarkOnErrorContainer
)

val TejasLightColorScheme = lightColorScheme(
    primary = TejasLightPrimary,
    onPrimary = TejasLightOnPrimary,
    primaryContainer = TejasLightPrimaryContainer,
    onPrimaryContainer = TejasLightOnPrimaryContainer,
    secondary = TejasLightSecondary,
    onSecondary = TejasLightOnSecondary,
    secondaryContainer = TejasLightSecondaryContainer,
    onSecondaryContainer = TejasLightOnSecondaryContainer,
    tertiary = TejasLightTertiary,
    onTertiary = TejasLightOnTertiary,
    background = TejasLightBackground,
    onBackground = TejasLightTextPrimary,
    surface = TejasLightSurface,
    onSurface = TejasLightTextPrimary,
    surfaceVariant = TejasLightSurfaceContainer,
    onSurfaceVariant = TejasLightTextSecondary,
    outline = TejasLightOutline,
    outlineVariant = TejasLightOutlineVariant,
    error = TejasLightError,
    onError = TejasLightOnError,
    errorContainer = TejasLightErrorContainer,
    onErrorContainer = TejasLightOnErrorContainer
)

object TejasTheme {
    val colors: TejasExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalTejasColors.current
}

@Composable
fun TejasTheme(
    themeMode: TejasThemeMode = TejasThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (themeMode) {
        TejasThemeMode.DARK -> true
        TejasThemeMode.LIGHT -> false
        TejasThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (useDarkTheme) TejasDarkColorScheme else TejasLightColorScheme
    val extendedColors = if (useDarkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalTejasColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = TejasTypography,
            shapes = TejasShapes,
            content = content
        )
    }
}
