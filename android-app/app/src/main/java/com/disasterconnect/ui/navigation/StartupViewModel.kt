package com.disasterconnect.ui.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.disasterconnect.core.network.NetworkMonitor
import com.disasterconnect.data.repository.AuthRepository
import com.disasterconnect.data.security.TokenStore
import com.disasterconnect.data.sync.SyncScheduler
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
    tokenStore: TokenStore,
    networkMonitor: NetworkMonitor,
    private val syncScheduler: SyncScheduler
) : ViewModel() {

    private val _startupDestination = MutableStateFlow<StartupDestination>(StartupDestination.Loading)
    val startupDestination: StateFlow<StartupDestination> = _startupDestination.asStateFlow()

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline

    val sessionExpiredEvents: SharedFlow<Unit> = tokenStore.sessionExpiredEvents

    init {
        viewModelScope.launch {
            val valid = authRepository.checkStartupSession()
            if (valid) {
                syncScheduler.enqueueSync(replaceExisting = false)
            }
            _startupDestination.value = if (valid) {
                StartupDestination.Home
            } else {
                StartupDestination.Login
            }
        }
    }
}
