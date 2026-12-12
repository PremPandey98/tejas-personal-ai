package com.prem.tejas.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.domain.model.ThemePreference
import com.prem.tejas.domain.repository.SettingsRepository
import com.prem.tejas.ui.theme.TejasThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    val themeMode: StateFlow<TejasThemeMode> = settingsRepository.themePreference
        .map { it.toUiMode() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = settingsRepository.getCurrentThemePreference().toUiMode()
        )

    fun onThemeModeSelected(mode: TejasThemeMode) {
        viewModelScope.launch {
            settingsRepository.setThemePreference(mode.toDomainPreference())
        }
    }
}

internal fun ThemePreference.toUiMode(): TejasThemeMode = when (this) {
    ThemePreference.DARK -> TejasThemeMode.DARK
    ThemePreference.LIGHT -> TejasThemeMode.LIGHT
    ThemePreference.SYSTEM -> TejasThemeMode.SYSTEM
}

internal fun TejasThemeMode.toDomainPreference(): ThemePreference = when (this) {
    TejasThemeMode.DARK -> ThemePreference.DARK
    TejasThemeMode.LIGHT -> ThemePreference.LIGHT
    TejasThemeMode.SYSTEM -> ThemePreference.SYSTEM
}

