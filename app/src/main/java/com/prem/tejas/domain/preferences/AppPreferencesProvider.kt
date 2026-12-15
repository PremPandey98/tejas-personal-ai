package com.prem.tejas.domain.preferences

import com.prem.tejas.domain.model.ResolvedAssistantConfig
import com.prem.tejas.domain.repository.ProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Centralized reactive source of truth for resolved TEJAS preferences.
 * Avoids repeated database queries across UI screens and ViewModels.
 */
interface AppPreferencesProvider {
    fun observeResolvedConfig(): Flow<ResolvedAssistantConfig>
    suspend fun getResolvedConfig(): ResolvedAssistantConfig
}

@Singleton
class ProfileAppPreferencesProvider @Inject constructor(
    private val profileRepository: ProfileRepository
) : AppPreferencesProvider {

    override fun observeResolvedConfig(): Flow<ResolvedAssistantConfig> =
        profileRepository.observeProfile()
            .map { profile -> AssistantPreferencesResolver.resolve(profile) }
            .distinctUntilChanged()

    override suspend fun getResolvedConfig(): ResolvedAssistantConfig =
        AssistantPreferencesResolver.resolve(profileRepository.getProfile())
}

