package com.disasterconnect.ui.reports

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.disasterconnect.data.repository.AuthRepository
import com.disasterconnect.data.repository.ReportRepository
import com.disasterconnect.domain.model.Report
import com.disasterconnect.domain.model.ReportImage
import com.disasterconnect.domain.model.ReportStatus
import com.disasterconnect.domain.model.StatusHistoryEntry
import com.disasterconnect.domain.model.User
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
    val currentUser: User? = null,
    val images: List<ReportImage> = emptyList(),
    val statusHistory: List<StatusHistoryEntry> = emptyList(),
    val isSyncingNow: Boolean = false,
    val isLoadingHistory: Boolean = false,
    val isUpdatingAction: Boolean = false,
    val actionMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class ReportDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val reportRepository: ReportRepository,
    authRepository: AuthRepository
) : ViewModel() {

    private val localId: Long = savedStateHandle.get<Long>("localId") ?: -1L
    private val statusHistory = MutableStateFlow<List<StatusHistoryEntry>>(emptyList())
    private val isSyncingNow = MutableStateFlow(false)
    private val isLoadingHistory = MutableStateFlow(false)
    private val isUpdatingAction = MutableStateFlow(false)
    private val actionMessage = MutableStateFlow<String?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)
    private var fetchedServerId: String? = null

    val uiState: StateFlow<ReportDetailUiState> = combine(
        reportRepository.observeReportByLocalId(localId),
        authRepository.observeCurrentUser(),
        reportRepository.observeReportImages(localId),
        statusHistory,
        isSyncingNow,
        isLoadingHistory,
        isUpdatingAction,
        actionMessage,
        errorMessage
    ) { values ->
        val report = values[0] as Report?
        val user = values[1] as User?
        @Suppress("UNCHECKED_CAST")
        val images = values[2] as List<ReportImage>
        @Suppress("UNCHECKED_CAST")
        val history = values[3] as List<StatusHistoryEntry>
        val syncing = values[4] as Boolean
        val loadingHistory = values[5] as Boolean
        val updatingAction = values[6] as Boolean
        val message = values[7] as String?
        val error = values[8] as String?

        if (report?.serverId != null && report.serverId != fetchedServerId) {
            fetchedServerId = report.serverId
            loadHistory(report.serverId)
        }

        ReportDetailUiState(
            report = report,
            currentUser = user,
            images = images,
            statusHistory = history,
            isSyncingNow = syncing,
            isLoadingHistory = loadingHistory,
            isUpdatingAction = updatingAction,
            actionMessage = message,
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

    fun acceptReport() {
        val serverId = uiState.value.report?.serverId ?: return
        if (isUpdatingAction.value) return

        viewModelScope.launch {
            isUpdatingAction.value = true
            errorMessage.value = null
            actionMessage.value = null
            reportRepository.acceptReport(serverId)
                .onSuccess { detail ->
                    statusHistory.value = detail.statusHistory.map {
                        StatusHistoryEntry(
                            id = it.id,
                            changedBy = it.changedBy,
                            oldStatus = it.oldStatus?.let { s -> ReportStatus.fromApi(s) },
                            newStatus = ReportStatus.fromApi(it.newStatus),
                            note = it.note,
                            createdAt = it.createdAt
                        )
                    }
                    actionMessage.value = "Report accepted and assigned to you."
                }
                .onFailure { err ->
                    errorMessage.value = err.message ?: "Could not accept report."
                    loadHistory(serverId)
                }
            isUpdatingAction.value = false
        }
    }

    fun updateStatus(nextStatus: ReportStatus, note: String?) {
        val serverId = uiState.value.report?.serverId ?: return
        if (isUpdatingAction.value) return

        viewModelScope.launch {
            isUpdatingAction.value = true
            errorMessage.value = null
            actionMessage.value = null
            reportRepository.updateReportStatus(serverId, nextStatus, note)
                .onSuccess { detail ->
                    statusHistory.value = detail.statusHistory.map {
                        StatusHistoryEntry(
                            id = it.id,
                            changedBy = it.changedBy,
                            oldStatus = it.oldStatus?.let { s -> ReportStatus.fromApi(s) },
                            newStatus = ReportStatus.fromApi(it.newStatus),
                            note = it.note,
                            createdAt = it.createdAt
                        )
                    }
                    actionMessage.value = "Status updated to ${nextStatus.label}."
                }
                .onFailure { err ->
                    errorMessage.value = err.message ?: "Failed to update report status."
                }
            isUpdatingAction.value = false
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
