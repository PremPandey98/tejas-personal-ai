package com.prem.tejas.data.preferences

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

interface ThemePreferencesStorage {
    fun readThemeModeName(): String?
    fun writeThemeModeName(value: String): Boolean
}

@Singleton
class AndroidThemePreferencesStorage @Inject constructor(
    @param:ApplicationContext context: Context
) : ThemePreferencesStorage {

    private val preferences = context.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    override fun readThemeModeName(): String? =
        preferences.getString(KEY_THEME_MODE, null)

    override fun writeThemeModeName(value: String): Boolean =
        preferences.edit().putString(KEY_THEME_MODE, value).commit()

    private companion object {
        const val PREFERENCES_NAME = "tejas_settings"
        const val KEY_THEME_MODE = "theme_mode"
    }
}

