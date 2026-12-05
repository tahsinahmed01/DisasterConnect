package com.disasterconnect.ui.reports

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.disasterconnect.data.repository.ReportRepository
import com.disasterconnect.domain.model.Report
import com.disasterconnect.domain.model.ReportImage
import com.disasterconnect.domain.model.StatusHistoryEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ReportDetailUiState(
    val report: Report? = null,
    val images: List<ReportImage> = emptyList(),
    val statusHistory: List<StatusHistoryEntry> = emptyList(),
    val isSyncingNow: Boolean = false,
    val isLoadingHistory: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class ReportDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val reportRepository: ReportRepository
) : ViewModel() {

    private val localId: Long = savedStateHandle.get<Long>("localId") ?: -1L
    private val statusHistory = MutableStateFlow<List<StatusHistoryEntry>>(emptyList())
    private val isSyncingNow = MutableStateFlow(false)
    private val isLoadingHistory = MutableStateFlow(false)
    private val errorMessage = MutableStateFlow<String?>(null)
    private var fetchedServerId: String? = null

    val uiState: StateFlow<ReportDetailUiState> = combine(
        reportRepository.observeReportByLocalId(localId),
        reportRepository.observeReportImages(localId),
        statusHistory,
        isSyncingNow,
        isLoadingHistory,
        errorMessage
    ) { values ->
        val report = values[0] as Report?
        @Suppress("UNCHECKED_CAST")
        val images = values[1] as List<ReportImage>
        @Suppress("UNCHECKED_CAST")
        val history = values[2] as List<StatusHistoryEntry>
        val syncing = values[3] as Boolean
        val loadingHistory = values[4] as Boolean
        val error = values[5] as String?

        if (report?.serverId != null && report.serverId != fetchedServerId) {
            fetchedServerId = report.serverId
            loadHistory(report.serverId)
        }

        ReportDetailUiState(
            report = report,
            images = images,
            statusHistory = history,
            isSyncingNow = syncing,
            isLoadingHistory = loadingHistory,
            errorMessage = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ReportDetailUiState()
    )

    fun retrySync() {
        if (localId <= 0 || isSyncingNow.value) return
        viewModelScope.launch {
            isSyncingNow.value = true
            errorMessage.value = null
            val ok = reportRepository.syncSingleReport(localId)
            if (!ok) {
                errorMessage.value = "Sync failed. Report remains saved locally."
            }
            isSyncingNow.value = false
        }
    }

    private fun loadHistory(serverId: String) {
        viewModelScope.launch {
            isLoadingHistory.value = true
            reportRepository.fetchStatusHistory(serverId)
                .onSuccess { history ->
                    statusHistory.value = history
                }
            isLoadingHistory.value = false
        }
    }
}
