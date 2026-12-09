package com.disasterconnect.ui.responder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.disasterconnect.core.location.LocationProvider
import com.disasterconnect.core.realtime.RealtimeSocketClient
import com.disasterconnect.data.repository.AuthRepository
import com.disasterconnect.data.repository.ReportRepository
import com.disasterconnect.domain.model.Report
import com.disasterconnect.domain.model.ReportCategory
import com.disasterconnect.domain.model.ReportStatus
import com.disasterconnect.domain.model.User
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ResponderHomeUiState(
    val currentUser: User? = null,
    val reports: List<Report> = emptyList(),
    val selectedCategory: ReportCategory? = null,
    val selectedStatus: ReportStatus? = null,
    val userLat: Double? = null,
    val userLng: Double? = null,
    val isRefreshing: Boolean = false,
    val isSocketConnected: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class ResponderHomeViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val reportRepository: ReportRepository,
    private val locationProvider: LocationProvider,
    realtimeSocketClient: RealtimeSocketClient
) : ViewModel() {

    private val selectedCategory = MutableStateFlow<ReportCategory?>(null)
    private val selectedStatus = MutableStateFlow<ReportStatus?>(null)
    private val userCoords = MutableStateFlow<Pair<Double?, Double?>>(null to null)
    private val isRefreshing = MutableStateFlow(false)
    private val errorMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<ResponderHomeUiState> = combine(
        authRepository.observeCurrentUser(),
        reportRepository.observeResponderFeed(),
        selectedCategory,
        selectedStatus,
        userCoords,
        isRefreshing,
        realtimeSocketClient.isConnected,
        errorMessage
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val user = values[0] as User?
        @Suppress("UNCHECKED_CAST")
        val allReports = values[1] as List<Report>
        val category = values[2] as ReportCategory?
        val status = values[3] as ReportStatus?
        @Suppress("UNCHECKED_CAST")
        val coords = values[4] as Pair<Double?, Double?>
        val refreshing = values[5] as Boolean
        val socketConnected = values[6] as Boolean
        val error = values[7] as String?

        val filtered = allReports.filter { report ->
            (category == null || report.category == category) &&
                (status == null || report.status == status)
        }

        ResponderHomeUiState(
            currentUser = user,
            reports = filtered,
            selectedCategory = category,
            selectedStatus = status,
            userLat = coords.first,
            userLng = coords.second,
            isRefreshing = refreshing,
            isSocketConnected = socketConnected,
            errorMessage = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ResponderHomeUiState()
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
        viewModelScope.launch {
            isRefreshing.value = true
            errorMessage.value = null

            if (locationProvider.hasLocationPermission()) {
                locationProvider.getCurrentLocation().getOrNull()?.let { gps ->
                    userCoords.value = gps.latitude to gps.longitude
                }
            }

            reportRepository.refreshResponderFeed(
                category = selectedCategory.value,
                status = selectedStatus.value
            ).onFailure { err ->
                errorMessage.value = err.message ?: "Unable to refresh responder feed."
            }
            isRefreshing.value = false
        }
    }

    fun checkApprovalStatus(onApproved: () -> Unit) {
        viewModelScope.launch {
            isRefreshing.value = true
            errorMessage.value = null
            authRepository.refreshProfile()
                .onSuccess { updated ->
                    if (updated.isApproved) {
                        onApproved()
                    }
                }
                .onFailure { err ->
                    errorMessage.value = err.message
                }
            isRefreshing.value = false
        }
    }
}
