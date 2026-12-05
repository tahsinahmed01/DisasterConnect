package com.disasterconnect.ui.reports

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.disasterconnect.data.repository.ReportRepository
import com.disasterconnect.domain.model.ReportCategory
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CreateReportUiState(
    val category: ReportCategory = ReportCategory.FLOOD,
    val description: String = "",
    val latitudeText: String = DEFAULT_LAT,
    val longitudeText: String = DEFAULT_LNG,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null
) {
    companion object {
        const val DEFAULT_LAT = "24.8949"
        const val DEFAULT_LNG = "91.8687"
    }
}

@HiltViewModel
class CreateReportViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val reportRepository: ReportRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        CreateReportUiState(
            category = ReportCategory.fromApi(
                savedStateHandle[KEY_CATEGORY] ?: ReportCategory.FLOOD.apiValue
            ),
            description = savedStateHandle[KEY_DESCRIPTION] ?: "",
            latitudeText = savedStateHandle[KEY_LAT] ?: CreateReportUiState.DEFAULT_LAT,
            longitudeText = savedStateHandle[KEY_LNG] ?: CreateReportUiState.DEFAULT_LNG
        )
    )
    val uiState: StateFlow<CreateReportUiState> = _uiState.asStateFlow()

    private val _reportSaved = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    val reportSaved: SharedFlow<Long> = _reportSaved.asSharedFlow()

    fun onCategorySelected(category: ReportCategory) {
        savedStateHandle[KEY_CATEGORY] = category.apiValue
        _uiState.update { it.copy(category = category, errorMessage = null) }
    }

    fun onDescriptionChange(value: String) {
        savedStateHandle[KEY_DESCRIPTION] = value
        _uiState.update { it.copy(description = value, errorMessage = null) }
    }

    fun onLatitudeChange(value: String) {
        savedStateHandle[KEY_LAT] = value
        _uiState.update { it.copy(latitudeText = value, errorMessage = null) }
    }

    fun onLongitudeChange(value: String) {
        savedStateHandle[KEY_LNG] = value
        _uiState.update { it.copy(longitudeText = value, errorMessage = null) }
    }

    fun submitReport() {
        val state = _uiState.value
        val trimmedDesc = state.description.trim()
        if (trimmedDesc.length !in 10..2000) {
            _uiState.update {
                it.copy(errorMessage = "Description must be between 10 and 2000 characters.")
            }
            return
        }

        val lat = state.latitudeText.trim().toDoubleOrNull()
        val lng = state.longitudeText.trim().toDoubleOrNull()
        if (lat == null || lat !in -90.0..90.0) {
            _uiState.update { it.copy(errorMessage = "Latitude must be between -90 and 90.") }
            return
        }
        if (lng == null || lng !in -180.0..180.0) {
            _uiState.update { it.copy(errorMessage = "Longitude must be between -180 and 180.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            reportRepository.createReport(
                category = state.category,
                description = trimmedDesc,
                latitude = lat,
                longitude = lng
            ).onSuccess { localId ->
                savedStateHandle[KEY_DESCRIPTION] = ""
                _uiState.update { it.copy(isSubmitting = false, description = "") }
                _reportSaved.tryEmit(localId)
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        errorMessage = error.message ?: "Could not save report locally."
                    )
                }
            }
        }
    }

    private companion object {
        const val KEY_CATEGORY = "report_category"
        const val KEY_DESCRIPTION = "report_description"
        const val KEY_LAT = "report_lat"
        const val KEY_LNG = "report_lng"
    }
}
