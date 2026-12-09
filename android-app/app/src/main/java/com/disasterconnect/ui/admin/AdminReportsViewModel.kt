package com.disasterconnect.ui.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.disasterconnect.data.repository.ReportRepository
import com.disasterconnect.domain.model.Report
import com.disasterconnect.domain.model.ReportCategory
import com.disasterconnect.domain.model.ReportStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AdminReportsUiState(
    val reports: List<Report> = emptyList(),
    val selectedCategory: ReportCategory? = null,
    val selectedStatus: ReportStatus? = null,
    val isRefreshing: Boolean = false,
    val isUpdatingReportId: String? = null,
    val actionMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class AdminReportsViewModel @Inject constructor(
    private val reportRepository: ReportRepository
) : ViewModel() {

    private val selectedCategory = MutableStateFlow<ReportCategory?>(null)
    private val selectedStatus = MutableStateFlow<ReportStatus?>(null)
    private val isRefreshing = MutableStateFlow(false)
    private val isUpdatingReportId = MutableStateFlow<String?>(null)
    private val actionMessage = MutableStateFlow<String?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<AdminReportsUiState> = combine(
        reportRepository.observeResponderFeed(),
        selectedCategory,
        selectedStatus,
        isRefreshing,
        isUpdatingReportId,
        actionMessage,
        errorMessage
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val allReports = values[0] as List<Report>
        val categoryFilter = values[1] as ReportCategory?
        val statusFilter = values[2] as ReportStatus?
        val refreshing = values[3] as Boolean
        val updatingId = values[4] as String?
        val message = values[5] as String?
        val error = values[6] as String?

        val filtered = allReports.filter { report ->
            (categoryFilter == null || report.category == categoryFilter) &&
                (statusFilter == null || report.status == statusFilter)
        }

        AdminReportsUiState(
            reports = filtered,
            selectedCategory = categoryFilter,
            selectedStatus = statusFilter,
            isRefreshing = refreshing,
            isUpdatingReportId = updatingId,
            actionMessage = message,
            errorMessage = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AdminReportsUiState()
    )

    init {
        refresh()
    }

    fun selectCategory(category: ReportCategory?) {
        selectedCategory.value = category
        refresh()
    }

    fun selectStatus(status: ReportStatus?) {
        selectedStatus.value = status
        refresh()
    }

    fun refresh() {
        if (isRefreshing.value) return
        viewModelScope.launch {
            isRefreshing.value = true
            errorMessage.value = null
            reportRepository.refreshResponderFeed(
                category = selectedCategory.value,
                status = selectedStatus.value
            ).onFailure { err ->
                errorMessage.value = err.message ?: "Could not load reports."
            }
            isRefreshing.value = false
        }
    }

    fun toggleFlag(report: Report) {
        val serverId = report.serverId ?: return
        if (isUpdatingReportId.value != null) return
        viewModelScope.launch {
            isUpdatingReportId.value = serverId
            errorMessage.value = null
            actionMessage.value = null
            val targetFlag = !report.isFlagged
            reportRepository.flagReport(
                serverId = serverId,
                isFlagged = targetFlag,
                note = if (targetFlag) "Flagged by admin" else "Flag cleared by admin"
            ).onSuccess {
                actionMessage.value = if (targetFlag) "Report flagged." else "Report unflagged."
            }.onFailure { err ->
                errorMessage.value = err.message ?: "Failed to update flag."
            }
            isUpdatingReportId.value = null
        }
    }

    fun overridePriority(report: Report, newPriority: Int) {
        val serverId = report.serverId ?: return
        if (isUpdatingReportId.value != null) return
        viewModelScope.launch {
            isUpdatingReportId.value = serverId
            errorMessage.value = null
            actionMessage.value = null
            reportRepository.overrideReportPriority(
                serverId = serverId,
                priorityScore = newPriority.coerceIn(0, 100),
                note = "Priority manually set to $newPriority"
            ).onSuccess {
                actionMessage.value = "Priority updated to $newPriority."
            }.onFailure { err ->
                errorMessage.value = err.message ?: "Failed to update priority."
            }
            isUpdatingReportId.value = null
        }
    }
}
