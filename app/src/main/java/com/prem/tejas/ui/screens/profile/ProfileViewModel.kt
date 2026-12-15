package com.prem.tejas.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.domain.model.AiPersonalizationPreferences
import com.prem.tejas.domain.model.AssistantPersonality
import com.prem.tejas.domain.model.CommunicationStyle
import com.prem.tejas.domain.model.LearningMethod
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.ProactivityLevel
import com.prem.tejas.domain.model.ProfileEntryCategory
import com.prem.tejas.domain.model.ProfileField
import com.prem.tejas.domain.model.ResponseLength
import com.prem.tejas.domain.model.TechnicalKnowledgeLevel
import com.prem.tejas.domain.model.UserProfile
import com.prem.tejas.domain.model.UserProfileDraft
import com.prem.tejas.domain.model.VoiceInteractionMode
import com.prem.tejas.domain.model.VoiceResponsePace
import com.prem.tejas.domain.repository.ProfileRepository
import com.prem.tejas.domain.validation.ProfileValidator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ProfileUiEvent {
    data class ShowMessage(val message: String) : ProfileUiEvent
}

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val profileRepository: ProfileRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<ProfileUiEvent>()
    val events: SharedFlow<ProfileUiEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            profileRepository.observeProfile()
                .catch { throwable ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = throwable.message ?: "Unable to load profile."
                        )
                    }
                }
                .collect { loadedProfile ->
                    val resolved = loadedProfile ?: UserProfile()
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            profile = resolved,
                            draft = if (state.isEditing) {
                                state.draft
                            } else {
                                UserProfileDraft.fromProfile(resolved)
                            },
                            errorMessage = null
                        )
                    }
                }
        }
    }

    fun startEditing() {
        _uiState.update { state ->
            state.copy(
                isEditing = true,
                draft = UserProfileDraft.fromProfile(state.profile),
                fieldErrors = emptyMap(),
                errorMessage = null
            )
        }
    }

    fun cancelEditing() {
        _uiState.update { state ->
            state.copy(
                isEditing = false,
                draft = UserProfileDraft.fromProfile(state.profile),
                fieldErrors = emptyMap(),
                errorMessage = null
            )
        }
    }

    fun updateField(field: ProfileField, value: String) {
        _uiState.update { state ->
            val updatedDraft = when (field) {
                ProfileField.FULL_NAME -> state.draft.copy(fullName = value)
                ProfileField.NICKNAME -> state.draft.copy(nickname = value)
                ProfileField.DATE_OF_BIRTH -> state.draft.copy(dateOfBirth = value)
                ProfileField.GENDER -> state.draft.copy(gender = value)
                ProfileField.LOCATION -> state.draft.copy(location = value)
                ProfileField.OCCUPATION -> state.draft.copy(occupation = value)
                ProfileField.ABOUT_ME -> state.draft.copy(aboutMe = value)
                ProfileField.EMAIL -> state.draft.copy(email = value)
                ProfileField.PHONE_NUMBER -> state.draft.copy(phoneNumber = value)
                ProfileField.PHOTO -> state.draft
            }
            state.copy(
                draft = updatedDraft,
                fieldErrors = state.fieldErrors - field,
                errorMessage = null
            )
        }
    }

    fun saveProfile() {
        val currentDraft = _uiState.value.draft
        val validation = ProfileValidator.validate(currentDraft)
        if (!validation.isValid) {
            _uiState.update {
                it.copy(
                    fieldErrors = validation.errors,
                    errorMessage = validation.errors.values.firstOrNull()
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null, fieldErrors = emptyMap()) }
            profileRepository.saveProfile(currentDraft)
                .onSuccess { saved ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            isEditing = false,
                            profile = saved,
                            draft = UserProfileDraft.fromProfile(saved),
                            fieldErrors = emptyMap()
                        )
                    }
                    _events.emit(ProfileUiEvent.ShowMessage("Profile saved"))
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = throwable.message ?: "Unable to save profile."
                        )
                    }
                }
        }
    }

    fun onPhotoSelected(sourceUriString: String?) {
        if (sourceUriString.isNullOrBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isPhotoProcessing = true, errorMessage = null) }
            profileRepository.saveProfilePhoto(sourceUriString)
                .onSuccess { updated ->
                    _uiState.update {
                        it.copy(
                            isPhotoProcessing = false,
                            profile = updated
                        )
                    }
                    _events.emit(ProfileUiEvent.ShowMessage("Profile photo updated"))
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            isPhotoProcessing = false,
                            errorMessage = throwable.message ?: "Unable to save selected photo."
                        )
                    }
                }
        }
    }

    fun removePhoto() {
        viewModelScope.launch {
            _uiState.update { it.copy(isPhotoProcessing = true, errorMessage = null) }
            profileRepository.removeProfilePhoto()
                .onSuccess { updated ->
                    _uiState.update {
                        it.copy(
                            isPhotoProcessing = false,
                            profile = updated
                        )
                    }
                    _events.emit(ProfileUiEvent.ShowMessage("Profile photo removed"))
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            isPhotoProcessing = false,
                            errorMessage = throwable.message ?: "Unable to remove photo."
                        )
                    }
                }
        }
    }

    fun clearSingleField(field: ProfileField) {
        viewModelScope.launch {
            profileRepository.clearField(field)
                .onSuccess { updated ->
                    _uiState.update {
                        it.copy(
                            profile = updated,
                            draft = UserProfileDraft.fromProfile(updated)
                        )
                    }
                    _events.emit(ProfileUiEvent.ShowMessage("Field cleared"))
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(errorMessage = throwable.message ?: "Unable to clear field.")
                    }
                }
        }
    }

    fun requestDeleteProfile() {
        _uiState.update { it.copy(showDeleteConfirmDialog = true) }
    }

    fun dismissDeleteProfile() {
        _uiState.update { it.copy(showDeleteConfirmDialog = false) }
    }

    fun confirmDeleteProfile() {
        viewModelScope.launch {
            _uiState.update { it.copy(showDeleteConfirmDialog = false, isSaving = true, errorMessage = null) }
            profileRepository.deleteProfile()
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            isEditing = false,
                            profile = UserProfile(),
                            draft = UserProfileDraft(),
                            fieldErrors = emptyMap()
                        )
                    }
                    _events.emit(ProfileUiEvent.ShowMessage("Profile deleted"))
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = throwable.message ?: "Unable to delete profile."
                        )
                    }
                }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun selectPreferredLanguage(languageCode: String?) {
        updateAiPersonalization { it.copy(preferredLanguageCode = languageCode) }
    }

    fun selectCommunicationStyle(style: CommunicationStyle?) {
        updateAiPersonalization { it.copy(communicationStyle = style) }
    }

    fun selectPersonality(personality: AssistantPersonality?) {
        updateAiPersonalization { it.copy(personality = personality) }
    }

    fun selectResponseLength(length: ResponseLength?) {
        updateAiPersonalization { it.copy(responseLength = length) }
    }

    fun setPreferStepByStepExplanations(enabled: Boolean?) {
        updateAiPersonalization { it.copy(preferStepByStepExplanations = enabled) }
    }

    fun selectTechnicalKnowledgeLevel(level: TechnicalKnowledgeLevel?) {
        updateAiPersonalization { it.copy(technicalKnowledgeLevel = level) }
    }

    fun selectVoiceInteractionMode(mode: VoiceInteractionMode?) {
        updateAiPersonalization { it.copy(voiceInteractionMode = mode) }
    }

    fun setVoiceAutoReadResponses(enabled: Boolean?) {
        updateAiPersonalization { it.copy(voiceAutoReadResponses = enabled) }
    }

    fun selectVoiceResponsePace(pace: VoiceResponsePace?) {
        updateAiPersonalization { it.copy(voiceResponsePace = pace) }
    }

    fun selectProactivityLevel(level: ProactivityLevel?) {
        updateAiPersonalization { it.copy(proactivityLevel = level) }
    }

    fun addProfileEntry(category: ProfileEntryCategory, value: String) {
        viewModelScope.launch {
            profileRepository.addProfileEntry(category, value)
                .onSuccess { updated ->
                    _uiState.update { it.copy(profile = updated, errorMessage = null) }
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(errorMessage = throwable.message ?: "Unable to add entry.")
                    }
                }
        }
    }

    fun updateProfileEntry(entryId: Long, newValue: String) {
        viewModelScope.launch {
            profileRepository.updateProfileEntry(entryId, newValue)
                .onSuccess { updated ->
                    _uiState.update { it.copy(profile = updated, errorMessage = null) }
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(errorMessage = throwable.message ?: "Unable to update entry.")
                    }
                }
        }
    }

    fun removeProfileEntry(entryId: Long) {
        viewModelScope.launch {
            profileRepository.removeProfileEntry(entryId)
                .onSuccess { updated ->
                    _uiState.update { it.copy(profile = updated, errorMessage = null) }
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(errorMessage = throwable.message ?: "Unable to remove entry.")
                    }
                }
        }
    }

    fun updateCareerOverview(currentProfession: String?, careerDirection: String?) {
        viewModelScope.launch {
            profileRepository.updateCareerOverview(currentProfession, careerDirection)
                .onSuccess { updated ->
                    _uiState.update {
                        it.copy(
                            profile = updated,
                            draft = if (it.isEditing) it.draft else UserProfileDraft.fromProfile(updated),
                            errorMessage = null
                        )
                    }
                    _events.emit(ProfileUiEvent.ShowMessage("Career overview saved"))
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(errorMessage = throwable.message ?: "Unable to save career overview.")
                    }
                }
        }
    }

    fun toggleLearningMethod(method: LearningMethod) {
        viewModelScope.launch {
            profileRepository.toggleLearningMethod(method)
                .onSuccess { updated ->
                    _uiState.update { it.copy(profile = updated, errorMessage = null) }
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(errorMessage = throwable.message ?: "Unable to update learning method.")
                    }
                }
        }
    }

    fun setMemoryEnabled(enabled: Boolean) {
        viewModelScope.launch {
            profileRepository.setMemoryEnabled(enabled)
                .onSuccess { updated ->
                    _uiState.update { it.copy(profile = updated, errorMessage = null) }
                    _events.emit(
                        ProfileUiEvent.ShowMessage(
                            if (enabled) "Personal memory enabled" else "Personal memory paused"
                        )
                    )
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(errorMessage = throwable.message ?: "Unable to update memory setting.")
                    }
                }
        }
    }

    fun updateMemorySearchQuery(query: String) {
        _uiState.update { it.copy(memorySearchQuery = query) }
    }

    fun selectMemoryCategory(category: MemoryCategory?) {
        _uiState.update { it.copy(selectedMemoryCategory = category) }
    }

    fun addMemoryItem(category: MemoryCategory, title: String, content: String) {
        viewModelScope.launch {
            profileRepository.addMemoryItem(category, title, content)
                .onSuccess { updated ->
                    _uiState.update { it.copy(profile = updated, errorMessage = null) }
                    _events.emit(ProfileUiEvent.ShowMessage("Memory saved locally"))
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(errorMessage = throwable.message ?: "Unable to save memory.")
                    }
                }
        }
    }

    fun updateMemoryItem(memoryId: Long, category: MemoryCategory, title: String, content: String) {
        viewModelScope.launch {
            profileRepository.updateMemoryItem(memoryId, category, title, content)
                .onSuccess { updated ->
                    _uiState.update { it.copy(profile = updated, errorMessage = null) }
                    _events.emit(ProfileUiEvent.ShowMessage("Memory updated"))
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(errorMessage = throwable.message ?: "Unable to update memory.")
                    }
                }
        }
    }

    fun deleteMemoryItem(memoryId: Long) {
        viewModelScope.launch {
            profileRepository.deleteMemoryItem(memoryId)
                .onSuccess { updated ->
                    _uiState.update { it.copy(profile = updated, errorMessage = null) }
                    _events.emit(ProfileUiEvent.ShowMessage("Memory deleted"))
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(errorMessage = throwable.message ?: "Unable to delete memory.")
                    }
                }
        }
    }

    fun requestClearAllMemories() {
        _uiState.update { it.copy(showClearAllMemoriesDialog = true) }
    }

    fun dismissClearAllMemories() {
        _uiState.update { it.copy(showClearAllMemoriesDialog = false) }
    }

    fun confirmClearAllMemories() {
        viewModelScope.launch {
            _uiState.update { it.copy(showClearAllMemoriesDialog = false, errorMessage = null) }
            profileRepository.clearAllMemories()
                .onSuccess { updated ->
                    _uiState.update {
                        it.copy(
                            profile = updated,
                            memorySearchQuery = "",
                            selectedMemoryCategory = null
                        )
                    }
                    _events.emit(ProfileUiEvent.ShowMessage("All saved memories cleared"))
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(errorMessage = throwable.message ?: "Unable to clear memories.")
                    }
                }
        }
    }

    fun resetAiPersonalization() {
        viewModelScope.launch {
            profileRepository.clearAiPersonalization()
                .onSuccess { updated ->
                    _uiState.update { it.copy(profile = updated, errorMessage = null) }
                    _events.emit(ProfileUiEvent.ShowMessage("AI personalization reset"))
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(errorMessage = throwable.message ?: "Unable to reset AI personalization.")
                    }
                }
        }
    }

    private fun updateAiPersonalization(
        transform: (AiPersonalizationPreferences) -> AiPersonalizationPreferences
    ) {
        val previousProfile = _uiState.value.profile
        val updatedPreferences = transform(previousProfile.aiPersonalization)
        _uiState.update { state ->
            state.copy(
                profile = state.profile.copy(aiPersonalization = updatedPreferences),
                errorMessage = null
            )
        }
        viewModelScope.launch {
            profileRepository.updateAiPersonalization(updatedPreferences)
                .onSuccess { updated ->
                    _uiState.update { it.copy(profile = updated, errorMessage = null) }
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            profile = previousProfile,
                            errorMessage = throwable.message ?: "Unable to update AI personalization."
                        )
                    }
                }
        }
    }
}

