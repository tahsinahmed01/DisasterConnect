package com.disasterconnect.ui.auth

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.disasterconnect.domain.AuthGateway
import com.disasterconnect.domain.ServerEndpointConfig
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

data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val activeServerUrl: String = "",
    val customServerUrl: String? = null,
    val isEmulator: Boolean = false
)

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val authRepository: AuthGateway,
    private val serverConfig: ServerEndpointConfig
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        LoginUiState(
            email = savedStateHandle[KEY_EMAIL] ?: "",
            password = savedStateHandle[KEY_PASSWORD] ?: "",
            activeServerUrl = serverConfig.getBaseUrl(),
            customServerUrl = serverConfig.getCustomBaseUrl(),
            isEmulator = serverConfig.isEmulator
        )
    )
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    private val _loginSuccess = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val loginSuccess: SharedFlow<Unit> = _loginSuccess.asSharedFlow()

    fun onEmailChange(value: String) {
        savedStateHandle[KEY_EMAIL] = value
        _uiState.update { it.copy(email = value, errorMessage = null) }
    }

    fun onPasswordChange(value: String) {
        savedStateHandle[KEY_PASSWORD] = value
        _uiState.update { it.copy(password = value, errorMessage = null) }
    }

    fun submitLogin() {
        val state = _uiState.value
        val trimmedEmail = state.email.trim()
        if (trimmedEmail.isEmpty() || !EMAIL_REGEX.matches(trimmedEmail)) {
            _uiState.update { it.copy(errorMessage = "Please enter a valid email address.") }
            return
        }
        if (state.password.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Password is required.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            authRepository.login(trimmedEmail, state.password)
                .onSuccess {
                    _uiState.update { it.copy(isLoading = false) }
                    _loginSuccess.tryEmit(Unit)
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "Login failed."
                        )
                    }
                }
        }
    }

    fun saveCustomServerUrl(rawUrl: String): String? {
        val result = serverConfig.setCustomBaseUrl(rawUrl)
        return result.fold(
            onSuccess = { normalized ->
                _uiState.update {
                    it.copy(
                        activeServerUrl = normalized,
                        customServerUrl = normalized,
                        errorMessage = null
                    )
                }
                null
            },
            onFailure = { error ->
                error.message ?: "Invalid server URL."
            }
        )
    }

    fun resetServerUrlToAuto() {
        serverConfig.clearCustomBaseUrl()
        _uiState.update {
            it.copy(
                activeServerUrl = serverConfig.getBaseUrl(),
                customServerUrl = null,
                errorMessage = null
            )
        }
    }

    private companion object {
        const val KEY_EMAIL = "login_email"
        const val KEY_PASSWORD = "login_password"
        val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    }
}
