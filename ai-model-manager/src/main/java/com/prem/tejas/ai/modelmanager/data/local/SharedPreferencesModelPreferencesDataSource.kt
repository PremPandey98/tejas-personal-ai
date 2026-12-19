package com.prem.tejas.ai.modelmanager.data.local

import android.content.Context
import com.prem.tejas.ai.modelmanager.domain.model.ModelManagerPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SharedPreferencesModelPreferencesDataSource @Inject constructor(
    @ApplicationContext context: Context
) : ModelPreferencesDataSource {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val state = MutableStateFlow(readSnapshot())

    override fun observePreferences(): Flow<ModelManagerPreferences> = state.asStateFlow()

    override fun getPreferences(): ModelManagerPreferences = state.value

    override suspend fun setDefaultModelId(modelId: String?) {
        prefs.edit().apply {
            if (modelId.isNullOrBlank()) remove(KEY_DEFAULT_MODEL_ID)
            else putString(KEY_DEFAULT_MODEL_ID, modelId)
        }.apply()
        state.value = readSnapshot()
    }

    override suspend fun setPreferredActiveModelId(modelId: String?) {
        prefs.edit().apply {
            if (modelId.isNullOrBlank()) remove(KEY_ACTIVE_MODEL_ID)
            else putString(KEY_ACTIVE_MODEL_ID, modelId)
        }.apply()
        state.value = readSnapshot()
    }

    override suspend fun setWifiOnlyDownloads(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WIFI_ONLY_DOWNLOADS, enabled).apply()
        state.value = readSnapshot()
    }

    private fun readSnapshot(): ModelManagerPreferences = ModelManagerPreferences(
        defaultModelId = prefs.getString(KEY_DEFAULT_MODEL_ID, null)?.takeIf { it.isNotBlank() },
        preferredActiveModelId = prefs.getString(KEY_ACTIVE_MODEL_ID, null)?.takeIf { it.isNotBlank() },
        wifiOnlyDownloads = prefs.getBoolean(KEY_WIFI_ONLY_DOWNLOADS, true)
    )

    private companion object {
        const val PREFS_NAME = "tejas_ai_model_preferences"
        const val KEY_DEFAULT_MODEL_ID = "default_model_id"
        const val KEY_ACTIVE_MODEL_ID = "preferred_active_model_id"
        const val KEY_WIFI_ONLY_DOWNLOADS = "wifi_only_downloads"
    }
}

