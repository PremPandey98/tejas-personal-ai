package com.prem.tejas.domain.repository

import com.prem.tejas.domain.model.ThemePreference
import kotlinx.coroutines.flow.StateFlow

interface SettingsRepository {
    val themePreference: StateFlow<ThemePreference>

    fun getCurrentThemePreference(): ThemePreference

    suspend fun setThemePreference(preference: ThemePreference)
}

