package com.disasterconnect.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.disasterconnect.core.location.LocationProvider
import com.disasterconnect.data.repository.AnnouncementRepository
import com.disasterconnect.data.repository.AuthRepository
import com.disasterconnect.data.repository.FacilityRepository
import com.disasterconnect.data.repository.ReportRepository
import com.disasterconnect.domain.model.Announcement
import com.disasterconnect.domain.model.Facility
import com.disasterconnect.domain.model.SyncState
import com.disasterconnect.domain.model.User
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val user: User? = null,
    val totalReportsCount: Int = 0,
    val pendingSyncCount: Int = 0,
    val nearestFacilities: List<Facility> = emptyList(),
    val latestAnnouncement: Announcement? = null
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    authRepository: AuthRepository,
    reportRepository: ReportRepository,
    private val facilityRepository: FacilityRepository,
    private val announcementRepository: AnnouncementRepository,
    private val locationProvider: LocationProvider
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        authRepository.observeCurrentUser(),
        reportRepository.observeMyReports(),
        facilityRepository.observeNearestFacilities(3),
        announcementRepository.observeLatestAnnouncement()
    ) { user, reports, facilities, latestAnnouncement ->
        HomeUiState(
            user = user,
            totalReportsCount = reports.size,
            pendingSyncCount = reports.count {
                it.syncState == SyncState.PENDING || it.syncState == SyncState.FAILED
            },
            nearestFacilities = facilities,
            latestAnnouncement = latestAnnouncement
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    init {
        refreshDashboardData()
    }

    fun refreshDashboardData() {
        viewModelScope.launch {
            announcementRepository.refreshAnnouncements()
        }
        viewModelScope.launch {
            val gps = if (locationProvider.hasLocationPermission()) {
                locationProvider.getCurrentLocation().getOrNull()
            } else {
                null
            }
            facilityRepository.refreshFacilities(gps?.latitude, gps?.longitude)
        }
    }
}
