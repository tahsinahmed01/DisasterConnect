package com.disasterconnect.ui.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.disasterconnect.core.network.NetworkMonitor
import com.disasterconnect.core.notifications.FcmTokenManager
import com.disasterconnect.core.realtime.RealtimeSocketClient
import com.disasterconnect.data.repository.AuthRepository
import com.disasterconnect.data.repository.ReportRepository
import com.disasterconnect.data.security.TokenStore
import com.disasterconnect.data.sync.SyncScheduler
import com.disasterconnect.domain.model.User
import com.disasterconnect.domain.model.UserRole
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

sealed interface StartupDestination {
    data object Loading : StartupDestination
    data object CitizenHome : StartupDestination
    data object ResponderHome : StartupDestination
    data object VolunteerPending : StartupDestination
    data object AdminHome : StartupDestination
    data object Login : StartupDestination
}

@HiltViewModel
class StartupViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val reportRepository: ReportRepository,
    tokenStore: TokenStore,
    networkMonitor: NetworkMonitor,
    private val syncScheduler: SyncScheduler,
    private val fcmTokenManager: FcmTokenManager,
    private val realtimeSocketClient: RealtimeSocketClient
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
                fcmTokenManager.syncCurrentToken()
                realtimeSocketClient.connectIfAuthenticated()
                _startupDestination.value = resolveHomeDestination()
            } else {
                _startupDestination.value = StartupDestination.Login
            }
        }
    }

    suspend fun resolveHomeDestination(): StartupDestination {
        val user = authRepository.observeCurrentUser().firstOrNull()
        return destinationForUser(user)
    }

    suspend fun resolveLocalReportId(serverId: String): Long? =
        reportRepository.resolveLocalIdForServerId(serverId)

    companion object {
        fun destinationForUser(user: User?): StartupDestination = when {
            user == null -> StartupDestination.CitizenHome
            user.role == UserRole.ADMIN -> StartupDestination.AdminHome
            user.role == UserRole.VOLUNTEER && user.isApproved -> StartupDestination.ResponderHome
            user.role == UserRole.VOLUNTEER -> StartupDestination.VolunteerPending
            else -> StartupDestination.CitizenHome
        }
    }
}
