package com.prem.tejas.data.repository

import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.data.preferences.ThemePreferencesStorage
import com.prem.tejas.domain.model.ThemePreference
import com.prem.tejas.domain.repository.SettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val storage: ThemePreferencesStorage,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : SettingsRepository {

    private val _themePreference = MutableStateFlow(loadPersistedTheme())
    override val themePreference: StateFlow<ThemePreference> = _themePreference.asStateFlow()

    override fun getCurrentThemePreference(): ThemePreference = _themePreference.value

    override suspend fun setThemePreference(preference: ThemePreference) {
        _themePreference.value = preference
        withContext(ioDispatcher) {
            storage.writeThemeModeName(preference.name)
        }
    }

    private fun loadPersistedTheme(): ThemePreference {
        val raw = storage.readThemeModeName() ?: return DEFAULT_THEME
        return runCatching { ThemePreference.valueOf(raw) }.getOrDefault(DEFAULT_THEME)
    }

    companion object {
        val DEFAULT_THEME = ThemePreference.DARK
    }
}

