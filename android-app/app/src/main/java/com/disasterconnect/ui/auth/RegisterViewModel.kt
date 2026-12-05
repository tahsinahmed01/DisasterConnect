package com.disasterconnect.ui.auth

import android.util.Patterns
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.disasterconnect.data.repository.AuthRepository
import com.disasterconnect.domain.model.UserRole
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

data class RegisterUiState(
    val name: String = "",
    val email: String = "",
    val phone: String = "",
    val password: String = "",
    val role: UserRole = UserRole.CITIZEN,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class RegisterViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        RegisterUiState(
            name = savedStateHandle[KEY_NAME] ?: "",
            email = savedStateHandle[KEY_EMAIL] ?: "",
            phone = savedStateHandle[KEY_PHONE] ?: "",
            password = savedStateHandle[KEY_PASSWORD] ?: "",
            role = UserRole.fromApi(savedStateHandle[KEY_ROLE] ?: UserRole.CITIZEN.apiValue)
        )
    )
    val uiState: StateFlow<RegisterUiState> = _uiState.asStateFlow()

    private val _registerSuccess = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val registerSuccess: SharedFlow<Unit> = _registerSuccess.asSharedFlow()

    fun onNameChange(value: String) {
        savedStateHandle[KEY_NAME] = value
        _uiState.update { it.copy(name = value, errorMessage = null) }
    }

    fun onEmailChange(value: String) {
        savedStateHandle[KEY_EMAIL] = value
        _uiState.update { it.copy(email = value, errorMessage = null) }
    }

    fun onPhoneChange(value: String) {
        savedStateHandle[KEY_PHONE] = value
        _uiState.update { it.copy(phone = value, errorMessage = null) }
    }

    fun onPasswordChange(value: String) {
        savedStateHandle[KEY_PASSWORD] = value
        _uiState.update { it.copy(password = value, errorMessage = null) }
    }

    fun onRoleSelected(role: UserRole) {
        if (role != UserRole.CITIZEN && role != UserRole.VOLUNTEER) return
        savedStateHandle[KEY_ROLE] = role.apiValue
        _uiState.update { it.copy(role = role, errorMessage = null) }
    }

    fun submitRegister() {
        val state = _uiState.value
        val trimmedName = state.name.trim()
        val trimmedEmail = state.email.trim()
        val trimmedPhone = state.phone.trim()

        if (trimmedName.length !in 2..100) {
            _uiState.update { it.copy(errorMessage = "Name must be between 2 and 100 characters.") }
            return
        }
        if (trimmedEmail.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches()) {
            _uiState.update { it.copy(errorMessage = "Please enter a valid email address.") }
            return
        }
        if (trimmedPhone.isNotEmpty() && !PHONE_REGEX.matches(trimmedPhone)) {
            _uiState.update {
                it.copy(errorMessage = "Phone number must be 7-20 digits (e.g. +8801712345678).")
            }
            return
        }
        if (state.password.length !in 8..72) {
            _uiState.update { it.copy(errorMessage = "Password must be 8 to 72 characters.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            authRepository.register(
                name = trimmedName,
                email = trimmedEmail,
                phone = trimmedPhone.ifEmpty { null },
                password = state.password,
                role = state.role
            ).onSuccess {
                _uiState.update { it.copy(isLoading = false) }
                _registerSuccess.tryEmit(Unit)
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = error.message ?: "Registration failed."
                    )
                }
            }
        }
    }

    private companion object {
        val PHONE_REGEX = Regex("^\\+?[0-9][0-9 \\-]{6,19}$")
        const val KEY_NAME = "reg_name"
        const val KEY_EMAIL = "reg_email"
        const val KEY_PHONE = "reg_phone"
        const val KEY_PASSWORD = "reg_password"
        const val KEY_ROLE = "reg_role"
    }
}
