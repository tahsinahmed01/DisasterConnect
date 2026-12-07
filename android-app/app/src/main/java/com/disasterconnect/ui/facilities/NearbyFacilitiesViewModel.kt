package com.disasterconnect.ui.facilities

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.disasterconnect.core.location.LocationProvider
import com.disasterconnect.data.repository.FacilityRepository
import com.disasterconnect.domain.model.Facility
import com.disasterconnect.domain.model.FacilityType
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class FacilitiesViewMode {
    MAP,
    LIST
}

data class NearbyFacilitiesUiState(
    val facilities: List<Facility> = emptyList(),
    val selectedFilter: FacilityType? = null,
    val viewMode: FacilitiesViewMode = FacilitiesViewMode.MAP,
    val selectedFacility: Facility? = null,
    val userLat: Double? = null,
    val userLng: Double? = null,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class NearbyFacilitiesViewModel @Inject constructor(
    private val facilityRepository: FacilityRepository,
    private val locationProvider: LocationProvider
) : ViewModel() {

    private val selectedFilter = MutableStateFlow<FacilityType?>(null)
    private val viewMode = MutableStateFlow(FacilitiesViewMode.MAP)
    private val selectedFacility = MutableStateFlow<Facility?>(null)
    private val userCoords = MutableStateFlow<Pair<Double?, Double?>>(null to null)
    private val isRefreshing = MutableStateFlow(false)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val facilitiesFlow = selectedFilter.flatMapLatest { filter ->
        facilityRepository.observeFacilities(filter)
    }

    val uiState: StateFlow<NearbyFacilitiesUiState> = combine(
        facilitiesFlow,
        selectedFilter,
        viewMode,
        selectedFacility,
        userCoords,
        isRefreshing,
        errorMessage
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val facilities = values[0] as List<Facility>
        val filter = values[1] as FacilityType?
        val mode = values[2] as FacilitiesViewMode
        val selected = values[3] as Facility?
        @Suppress("UNCHECKED_CAST")
        val coords = values[4] as Pair<Double?, Double?>
        val refreshing = values[5] as Boolean
        val error = values[6] as String?

        NearbyFacilitiesUiState(
            facilities = facilities,
            selectedFilter = filter,
            viewMode = mode,
            selectedFacility = selected,
            userLat = coords.first,
            userLng = coords.second,
            isRefreshing = refreshing,
            errorMessage = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = NearbyFacilitiesUiState()
    )

    init {
        refresh()
    }

    fun selectFilter(type: FacilityType?) {
        selectedFilter.value = type
    }

    fun selectViewMode(mode: FacilitiesViewMode) {
        viewMode.value = mode
    }

    fun selectFacility(facility: Facility?) {
        selectedFacility.value = facility
    }

    fun refresh() {
        viewModelScope.launch {
            isRefreshing.value = true
            errorMessage.value = null

            val gps = if (locationProvider.hasLocationPermission()) {
                locationProvider.getCurrentLocation().getOrNull()
            } else {
                null
            }

            if (gps != null) {
                userCoords.value = gps.latitude to gps.longitude
            }

            facilityRepository.refreshFacilities(gps?.latitude, gps?.longitude)
                .onFailure { err ->
                    errorMessage.value = err.message ?: "Offline — showing cached facilities."
                }
            isRefreshing.value = false
        }
    }
}
