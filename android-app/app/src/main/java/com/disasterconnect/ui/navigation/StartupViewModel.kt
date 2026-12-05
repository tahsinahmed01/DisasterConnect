package com.disasterconnect.ui.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.disasterconnect.data.repository.AuthRepository
import com.disasterconnect.data.security.TokenStore
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface StartupDestination {
    data object Loading : StartupDestination
    data object Home : StartupDestination
    data object Login : StartupDestination
}

@HiltViewModel
class StartupViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    tokenStore: TokenStore
) : ViewModel() {

    private val _startupDestination = MutableStateFlow<StartupDestination>(StartupDestination.Loading)
    val startupDestination: StateFlow<StartupDestination> = _startupDestination.asStateFlow()

    val sessionExpiredEvents: SharedFlow<Unit> = tokenStore.sessionExpiredEvents

    init {
        viewModelScope.launch {
            val valid = authRepository.checkStartupSession()
            _startupDestination.value = if (valid) {
                StartupDestination.Home
            } else {
                StartupDestination.Login
            }
        }
    }
}
