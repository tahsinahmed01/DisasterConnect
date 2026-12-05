package com.disasterconnect.ui.profile

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.disasterconnect.data.repository.AuthRepository
import com.disasterconnect.domain.model.User
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileUiState(
    val user: User? = null,
    val nameInput: String = "",
    val phoneInput: String = "",
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null
)

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ProfileUiState(
            nameInput = savedStateHandle[KEY_NAME] ?: "",
            phoneInput = savedStateHandle[KEY_PHONE] ?: ""
        )
    )
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    private val _loggedOut = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val loggedOut: SharedFlow<Unit> = _loggedOut.asSharedFlow()

    init {
        viewModelScope.launch {
            authRepository.observeCurrentUser().collect { user ->
                _uiState.update { current ->
                    val hasSavedEdits = savedStateHandle.get<Boolean>(KEY_DIRTY) == true
                    current.copy(
                        user = user,
                        nameInput = if (hasSavedEdits) current.nameInput else (user?.name ?: ""),
                        phoneInput = if (hasSavedEdits) current.phoneInput else (user?.phone ?: "")
                    )
                }
            }
        }
        viewModelScope.launch {
            authRepository.refreshProfile()
        }
    }

    fun onNameChange(value: String) {
        savedStateHandle[KEY_NAME] = value
        savedStateHandle[KEY_DIRTY] = true
        _uiState.update { it.copy(nameInput = value, errorMessage = null, successMessage = null) }
    }

    fun onPhoneChange(value: String) {
        savedStateHandle[KEY_PHONE] = value
        savedStateHandle[KEY_DIRTY] = true
        _uiState.update { it.copy(phoneInput = value, errorMessage = null, successMessage = null) }
    }

    fun saveProfile() {
        val state = _uiState.value
        val trimmedName = state.nameInput.trim()
        val trimmedPhone = state.phoneInput.trim()

        if (trimmedName.length !in 2..100) {
            _uiState.update { it.copy(errorMessage = "Name must be 2 to 100 characters.") }
            return
        }
        if (trimmedPhone.isNotEmpty() && !PHONE_REGEX.matches(trimmedPhone)) {
            _uiState.update {
                it.copy(errorMessage = "Phone number must be 7-20 digits (e.g. +8801712345678).")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }
            authRepository.updateProfile(trimmedName, trimmedPhone.ifEmpty { null })
                .onSuccess { updated ->
                    savedStateHandle[KEY_DIRTY] = false
                    savedStateHandle[KEY_NAME] = updated.name
                    savedStateHandle[KEY_PHONE] = updated.phone ?: ""
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            user = updated,
                            nameInput = updated.name,
                            phoneInput = updated.phone ?: "",
                            successMessage = "Profile updated."
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = error.message ?: "Failed to update profile."
                        )
                    }
                }
        }
    }

    fun logout() {
        viewModelScope.launch {
            authRepository.logout()
            _loggedOut.tryEmit(Unit)
        }
    }

    private companion object {
        val PHONE_REGEX = Regex("^\\+?[0-9][0-9 \\-]{6,19}$")
        const val KEY_NAME = "profile_name"
        const val KEY_PHONE = "profile_phone"
        const val KEY_DIRTY = "profile_dirty"
    }
}
