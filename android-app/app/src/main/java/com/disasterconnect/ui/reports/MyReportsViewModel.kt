package com.disasterconnect.ui.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.disasterconnect.data.repository.ReportRepository
import com.disasterconnect.domain.model.Report
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MyReportsUiState(
    val reports: List<Report> = emptyList(),
    val isRefreshing: Boolean = false,
    val hasLoadedRoom: Boolean = false,
    val syncError: String? = null
)

@HiltViewModel
class MyReportsViewModel @Inject constructor(
    private val reportRepository: ReportRepository
) : ViewModel() {

    private val isRefreshing = MutableStateFlow(false)
    private val syncError = MutableStateFlow<String?>(null)

    val uiState: StateFlow<MyReportsUiState> = combine(
        reportRepository.observeMyReports(),
        isRefreshing,
        syncError
    ) { reports, refreshing, error ->
        MyReportsUiState(
            reports = reports,
            isRefreshing = refreshing,
            hasLoadedRoom = true,
            syncError = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MyReportsUiState()
    )

    init {
        refreshAndSync()
    }

    fun refreshAndSync() {
        if (isRefreshing.value) return
        viewModelScope.launch {
            isRefreshing.value = true
            syncError.value = null
            reportRepository.refreshMyReportsFromServer()
                .onFailure { error ->
                    syncError.value = error.message
                }
            isRefreshing.value = false
        }
    }

    fun retryFailedReport(localId: Long) {
        viewModelScope.launch {
            syncError.value = null
            val ok = reportRepository.retryFailedReport(localId)
            if (!ok) {
                syncError.value = "Retry queued — will sync automatically when connected."
            }
        }
    }
}
