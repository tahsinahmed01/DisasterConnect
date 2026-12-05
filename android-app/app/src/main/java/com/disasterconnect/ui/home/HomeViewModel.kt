package com.disasterconnect.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.disasterconnect.data.repository.AuthRepository
import com.disasterconnect.data.repository.ReportRepository
import com.disasterconnect.domain.model.SyncState
import com.disasterconnect.domain.model.User
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class HomeUiState(
    val user: User? = null,
    val totalReportsCount: Int = 0,
    val pendingSyncCount: Int = 0
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    authRepository: AuthRepository,
    reportRepository: ReportRepository
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        authRepository.observeCurrentUser(),
        reportRepository.observeMyReports()
    ) { user, reports ->
        HomeUiState(
            user = user,
            totalReportsCount = reports.size,
            pendingSyncCount = reports.count {
                it.syncState == SyncState.PENDING || it.syncState == SyncState.FAILED
            }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )
}
