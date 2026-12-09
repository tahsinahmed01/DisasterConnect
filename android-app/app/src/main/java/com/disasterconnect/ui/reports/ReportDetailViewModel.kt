package com.disasterconnect.ui.reports

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.disasterconnect.core.network.ServerConfig
import com.disasterconnect.core.offline.NearbySosManager
import com.disasterconnect.core.offline.OfflineSosPayload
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
    val isNearbyBroadcasting: Boolean = false,
    val nearbyBroadcastStatus: String? = null,
    val emergencySmsNumber: String = ServerConfig.DEFAULT_EMERGENCY_SMS_NUMBER,
    val actionMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class ReportDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val reportRepository: ReportRepository,
    authRepository: AuthRepository,
    private val nearbySosManager: NearbySosManager,
    private val serverConfig: ServerConfig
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
        combine(
            reportRepository.observeReportByLocalId(localId),
            authRepository.observeCurrentUser(),
            reportRepository.observeReportImages(localId),
            statusHistory,
            isSyncingNow
        ) { report, user, images, history, syncing ->
            arrayOf(report, user, images, history, syncing)
        },
        combine(
            isLoadingHistory,
            isUpdatingAction,
            nearbySosManager.isBroadcasting,
            nearbySosManager.broadcastStatus,
            actionMessage,
            errorMessage
        ) { values -> values }
    ) { left, right ->
        val report = left[0] as Report?
        val user = left[1] as User?
        @Suppress("UNCHECKED_CAST")
        val images = left[2] as List<ReportImage>
        @Suppress("UNCHECKED_CAST")
        val history = left[3] as List<StatusHistoryEntry>
        val syncing = left[4] as Boolean

        val loadingHistory = right[0] as Boolean
        val updatingAction = right[1] as Boolean
        val broadcasting = right[2] as Boolean
        val broadcastStatus = right[3] as String?
        val message = right[4] as String?
        val error = right[5] as String?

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
            isNearbyBroadcasting = broadcasting,
            nearbyBroadcastStatus = broadcastStatus,
            emergencySmsNumber = serverConfig.getEmergencySmsNumber(),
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

    fun toggleNearbyBroadcast() {
        val report = uiState.value.report ?: return
        if (nearbySosManager.isBroadcasting.value) {
            nearbySosManager.stopSosBroadcast()
        } else {
            nearbySosManager.startSosBroadcast(
                OfflineSosPayload(
                    clientUuid = report.clientUuid,
                    category = report.category.apiValue,
                    description = report.description,
                    latitude = report.latitude,
                    longitude = report.longitude,
                    createdAt = report.createdAt
                )
            )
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
