package com.prem.tejas.data.repository

import com.prem.tejas.data.preferences.ThemePreferencesStorage
import com.prem.tejas.domain.model.ThemePreference
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsRepositoryImplTest {

    @Test
    fun `defaults to Dark when no saved preference exists`() {
        val storage = InMemoryThemeStorage()
        val repository = SettingsRepositoryImpl(storage, StandardTestDispatcher())

        assertEquals(ThemePreference.DARK, repository.getCurrentThemePreference())
        assertEquals(ThemePreference.DARK, repository.themePreference.value)
    }

    @Test
    fun `falls back to Dark when persisted value is invalid`() {
        val storage = InMemoryThemeStorage(storedValue = "CORRUPTED_VALUE")
        val repository = SettingsRepositoryImpl(storage, StandardTestDispatcher())

        assertEquals(ThemePreference.DARK, repository.getCurrentThemePreference())
    }

    @Test
    fun `saves Light and Dark modes and restores on fresh repository instance`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val storage = InMemoryThemeStorage()
        val firstRepo = SettingsRepositoryImpl(storage, dispatcher)

        firstRepo.setThemePreference(ThemePreference.LIGHT)
        assertEquals(ThemePreference.LIGHT, firstRepo.themePreference.value)
        assertEquals("LIGHT", storage.readThemeModeName())

        val recreatedAfterLight = SettingsRepositoryImpl(storage, dispatcher)
        assertEquals(ThemePreference.LIGHT, recreatedAfterLight.getCurrentThemePreference())

        recreatedAfterLight.setThemePreference(ThemePreference.DARK)
        assertEquals(ThemePreference.DARK, recreatedAfterLight.themePreference.value)
        assertEquals("DARK", storage.readThemeModeName())

        val recreatedAfterDark = SettingsRepositoryImpl(storage, dispatcher)
        assertEquals(ThemePreference.DARK, recreatedAfterDark.getCurrentThemePreference())
    }

    @Test
    fun `saves and restores System mode cleanly`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val storage = InMemoryThemeStorage()
        val repo = SettingsRepositoryImpl(storage, dispatcher)

        repo.setThemePreference(ThemePreference.SYSTEM)
        val restored = SettingsRepositoryImpl(storage, dispatcher)

        assertEquals(ThemePreference.SYSTEM, restored.getCurrentThemePreference())
    }

    private class InMemoryThemeStorage(
        private var storedValue: String? = null
    ) : ThemePreferencesStorage {
        override fun readThemeModeName(): String? = storedValue
        override fun writeThemeModeName(value: String): Boolean {
            storedValue = value
            return true
        }
    }
}

