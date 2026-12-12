package com.prem.tejas.ui.screens.settings

import com.prem.tejas.data.preferences.ThemePreferencesStorage
import com.prem.tejas.data.repository.SettingsRepositoryImpl
import com.prem.tejas.ui.theme.TejasThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state defaults to Dark when storage is empty`() = runTest(testDispatcher) {
        val storage = InMemoryThemeStorage()
        val viewModel = SettingsViewModel(SettingsRepositoryImpl(storage, testDispatcher))

        assertEquals(TejasThemeMode.DARK, viewModel.themeMode.value)
    }

    @Test
    fun `saving Light mode persists and restores across recreated repository and ViewModel`() = runTest(testDispatcher) {
        val storage = InMemoryThemeStorage()
        val firstViewModel = SettingsViewModel(SettingsRepositoryImpl(storage, testDispatcher))

        firstViewModel.onThemeModeSelected(TejasThemeMode.LIGHT)
        advanceUntilIdle()

        assertEquals(TejasThemeMode.LIGHT, firstViewModel.themeMode.value)
        assertEquals("LIGHT", storage.readThemeModeName())

        // Recreate both repository (simulating cold process start) and ViewModel
        val restoredViewModel = SettingsViewModel(SettingsRepositoryImpl(storage, testDispatcher))
        assertEquals(TejasThemeMode.LIGHT, restoredViewModel.themeMode.value)
    }

    @Test
    fun `saving Dark mode overwrites Light mode and synchronizes shared consumers`() = runTest(testDispatcher) {
        val storage = InMemoryThemeStorage(storedValue = "LIGHT")
        val sharedRepo = SettingsRepositoryImpl(storage, testDispatcher)
        val activityVm = SettingsViewModel(sharedRepo)
        val settingsVm = SettingsViewModel(sharedRepo)

        assertEquals(TejasThemeMode.LIGHT, activityVm.themeMode.value)
        assertEquals(TejasThemeMode.LIGHT, settingsVm.themeMode.value)

        settingsVm.onThemeModeSelected(TejasThemeMode.DARK)
        advanceUntilIdle()

        assertEquals(TejasThemeMode.DARK, activityVm.themeMode.value)
        assertEquals(TejasThemeMode.DARK, settingsVm.themeMode.value)
        assertEquals("DARK", storage.readThemeModeName())
    }

    @Test
    fun `saving System mode persists across ViewModel recreation`() = runTest(testDispatcher) {
        val storage = InMemoryThemeStorage()
        val vm1 = SettingsViewModel(SettingsRepositoryImpl(storage, testDispatcher))

        vm1.onThemeModeSelected(TejasThemeMode.SYSTEM)
        advanceUntilIdle()

        val vm2 = SettingsViewModel(SettingsRepositoryImpl(storage, testDispatcher))
        assertEquals(TejasThemeMode.SYSTEM, vm2.themeMode.value)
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

