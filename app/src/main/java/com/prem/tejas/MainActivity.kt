package com.prem.tejas

import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prem.tejas.calendar.CalendarNotificationManager
import com.prem.tejas.domain.model.ThemePreference
import com.prem.tejas.domain.repository.SettingsRepository
import com.prem.tejas.reminders.ReminderNotificationManager
import com.prem.tejas.ui.navigation.TejasNavigation
import com.prem.tejas.ui.screens.settings.SettingsViewModel
import com.prem.tejas.ui.theme.TejasTheme
import com.prem.tejas.ui.theme.TejasThemeMode
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var settingsRepository: SettingsRepository

    private val settingsViewModel: SettingsViewModel by viewModels()

    private var externalModuleTarget by mutableStateOf<String?>(null)
    private var externalCalendarEventId by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleLaunchIntent(intent)

        // Apply saved theme to window & system bars immediately before first Compose frame
        // to eliminate any dark/light flash at startup.
        val initialIsDark = resolveIsDarkFromConfig(settingsRepository.getCurrentThemePreference())
        applyWindowAndSystemBars(initialIsDark)

        setContent {
            val themeMode by settingsViewModel.themeMode.collectAsStateWithLifecycle()
            val isDark = when (themeMode) {
                TejasThemeMode.DARK -> true
                TejasThemeMode.LIGHT -> false
                TejasThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            LaunchedEffect(isDark) {
                applyWindowAndSystemBars(isDark)
            }

            TejasTheme(themeMode = themeMode) {
                TejasNavigation(
                    themeMode = themeMode,
                    onThemeModeChange = settingsViewModel::onThemeModeSelected,
                    pendingExternalModule = externalModuleTarget,
                    onConsumeExternalModule = { externalModuleTarget = null },
                    pendingCalendarEventId = externalCalendarEventId,
                    onConsumeCalendarEventId = { externalCalendarEventId = null }
                )
            }
        }
    }

    private fun resolveIsDarkFromConfig(preference: ThemePreference): Boolean = when (preference) {
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
        ThemePreference.SYSTEM ->
            (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
    }

    private fun applyWindowAndSystemBars(isDark: Boolean) {
        val backgroundColor = if (isDark) 0xFF080D18.toInt() else 0xFFF3F7FC.toInt()
        window.setBackgroundDrawable(ColorDrawable(backgroundColor))
        val style = if (isDark) {
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        }
        enableEdgeToEdge(
            statusBarStyle = style,
            navigationBarStyle = style
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        val target = intent?.getStringExtra(ReminderNotificationManager.EXTRA_OPEN_MODULE)
        if (!target.isNullOrBlank()) {
            externalModuleTarget = target
            intent.removeExtra(ReminderNotificationManager.EXTRA_OPEN_MODULE)
        }
        val calendarEventId = intent?.getLongExtra(
            CalendarNotificationManager.EXTRA_CALENDAR_EVENT_ID,
            -1L
        ) ?: -1L
        if (calendarEventId > 0L) {
            externalCalendarEventId = calendarEventId
            intent?.removeExtra(CalendarNotificationManager.EXTRA_CALENDAR_EVENT_ID)
        }
    }
}
