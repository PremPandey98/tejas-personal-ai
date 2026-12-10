package com.prem.tejas

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.prem.tejas.calendar.CalendarNotificationManager
import com.prem.tejas.reminders.ReminderNotificationManager
import com.prem.tejas.ui.navigation.TejasNavigation
import com.prem.tejas.ui.theme.TejasTheme
import com.prem.tejas.ui.theme.TejasThemeMode
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private var externalModuleTarget by mutableStateOf<String?>(null)
    private var externalCalendarEventId by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleLaunchIntent(intent)
        setContent {
            var themeMode by rememberSaveable { mutableStateOf(TejasThemeMode.DARK) }
            val isDark = when (themeMode) {
                TejasThemeMode.DARK -> true
                TejasThemeMode.LIGHT -> false
                TejasThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            LaunchedEffect(isDark) {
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

            TejasTheme(themeMode = themeMode) {
                TejasNavigation(
                    themeMode = themeMode,
                    onThemeModeChange = { themeMode = it },
                    pendingExternalModule = externalModuleTarget,
                    onConsumeExternalModule = { externalModuleTarget = null },
                    pendingCalendarEventId = externalCalendarEventId,
                    onConsumeCalendarEventId = { externalCalendarEventId = null }
                )
            }
        }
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
