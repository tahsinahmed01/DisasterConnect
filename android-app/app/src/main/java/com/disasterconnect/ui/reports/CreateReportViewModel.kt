package com.disasterconnect.ui.reports

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.disasterconnect.core.location.LocationProvider
import com.disasterconnect.core.media.ImageCompressor
import com.disasterconnect.data.repository.ReportRepository
import com.disasterconnect.domain.model.ReportCategory
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AttachedImageUi(
    val filePath: String,
    val sizeBytes: Long
)

data class CreateReportUiState(
    val category: ReportCategory = ReportCategory.FLOOD,
    val description: String = "",
    val latitudeText: String = DEFAULT_LAT,
    val longitudeText: String = DEFAULT_LNG,
    val userLat: Double? = null,
    val userLng: Double? = null,
    val isFetchingLocation: Boolean = false,
    val locationMessage: String? = null,
    val attachedImages: List<AttachedImageUi> = emptyList(),
    val isProcessingImages: Boolean = false,
    val isSubmitting: Boolean = false,
    val uploadProgressText: String? = null,
    val feedbackMessage: String? = null,
    val errorMessage: String? = null
) {
    val selectedLat: Double
        get() = latitudeText.trim().toDoubleOrNull()?.coerceIn(-90.0, 90.0) ?: DEFAULT_LAT_VALUE

    val selectedLng: Double
        get() = longitudeText.trim().toDoubleOrNull()?.coerceIn(-180.0, 180.0) ?: DEFAULT_LNG_VALUE

    companion object {
        const val DEFAULT_LAT_VALUE = 24.8949
        const val DEFAULT_LNG_VALUE = 91.8687
        const val DEFAULT_LAT = "24.8949"
        const val DEFAULT_LNG = "91.8687"
    }
}

@HiltViewModel
class CreateReportViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val reportRepository: ReportRepository,
    private val locationProvider: LocationProvider,
    private val imageCompressor: ImageCompressor
) : ViewModel() {

    private var hasAutoFetchedGps = false

    private val _uiState = MutableStateFlow(
        CreateReportUiState(
            category = ReportCategory.fromApi(
                savedStateHandle[KEY_CATEGORY] ?: ReportCategory.FLOOD.apiValue
            ),
            description = savedStateHandle[KEY_DESCRIPTION] ?: "",
            latitudeText = savedStateHandle[KEY_LAT] ?: CreateReportUiState.DEFAULT_LAT,
            longitudeText = savedStateHandle[KEY_LNG] ?: CreateReportUiState.DEFAULT_LNG,
            attachedImages = restoreSavedImages(savedStateHandle.get<ArrayList<String>>(KEY_IMAGES))
        )
    )
    val uiState: StateFlow<CreateReportUiState> = _uiState.asStateFlow()

    private val _reportSaved = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    val reportSaved: SharedFlow<Long> = _reportSaved.asSharedFlow()

    fun autoFetchLocationOnce() {
        if (hasAutoFetchedGps) return
        hasAutoFetchedGps = true
        fetchCurrentLocation(overwriteCoordinates = savedStateHandle.get<String>(KEY_LAT) == null)
    }

    fun fetchCurrentLocation(overwriteCoordinates: Boolean = true) {
        if (!locationProvider.hasLocationPermission() || _uiState.value.isFetchingLocation) return
        viewModelScope.launch {
            _uiState.update { it.copy(isFetchingLocation = true, locationMessage = "Fetching GPS...") }
            locationProvider.getCurrentLocation()
                .onSuccess { coords ->
                    val latFormatted = "%.6f".format(java.util.Locale.US, coords.latitude)
                    val lngFormatted = "%.6f".format(java.util.Locale.US, coords.longitude)
                    _uiState.update { current ->
                        val nextLat = if (overwriteCoordinates) latFormatted else current.latitudeText
                        val nextLng = if (overwriteCoordinates) lngFormatted else current.longitudeText
                        if (overwriteCoordinates) {
                            savedStateHandle[KEY_LAT] = nextLat
                            savedStateHandle[KEY_LNG] = nextLng
                        }
                        current.copy(
                            userLat = coords.latitude,
                            userLng = coords.longitude,
                            latitudeText = nextLat,
                            longitudeText = nextLng,
                            isFetchingLocation = false,
                            locationMessage = "GPS locked (%.4f, %.4f)".format(
                                java.util.Locale.US,
                                coords.latitude,
                                coords.longitude
                            )
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isFetchingLocation = false,
                            locationMessage = error.message ?: "Unable to obtain GPS fix."
                        )
                    }
                }
        }
    }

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

    fun onMapPinMoved(lat: Double, lng: Double) {
        val latText = "%.6f".format(java.util.Locale.US, lat)
        val lngText = "%.6f".format(java.util.Locale.US, lng)
        savedStateHandle[KEY_LAT] = latText
        savedStateHandle[KEY_LNG] = lngText
        _uiState.update {
            it.copy(
                latitudeText = latText,
                longitudeText = lngText,
                locationMessage = "Pin updated manually (%.4f, %.4f)".format(
                    java.util.Locale.US,
                    lat,
                    lng
                ),
                errorMessage = null
            )
        }
    }

    fun onImagesSelected(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val remainingSlots = (ReportRepository.MAX_REPORT_IMAGES - _uiState.value.attachedImages.size)
            .coerceAtLeast(0)
        if (remainingSlots == 0) {
            _uiState.update {
                it.copy(errorMessage = "Maximum ${ReportRepository.MAX_REPORT_IMAGES} images allowed per report.")
            }
            return
        }

        val toProcess = uris.take(remainingSlots)
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessingImages = true, errorMessage = null) }
            val added = mutableListOf<AttachedImageUi>()
            var lastError: String? = null

            for (uri in toProcess) {
                imageCompressor.compressToMaxOneMb(uri)
                    .onSuccess { compressed ->
                        added += AttachedImageUi(
                            filePath = compressed.filePath,
                            sizeBytes = compressed.sizeBytes
                        )
                    }
                    .onFailure { err ->
                        lastError = err.message ?: "Failed to process selected image."
                    }
            }

            _uiState.update { current ->
                val merged = (current.attachedImages + added).take(ReportRepository.MAX_REPORT_IMAGES)
                savedStateHandle[KEY_IMAGES] = ArrayList(merged.map { it.filePath })
                current.copy(
                    attachedImages = merged,
                    isProcessingImages = false,
                    errorMessage = lastError
                )
            }
        }
    }

    fun removeImage(filePath: String) {
        _uiState.update { current ->
            val updated = current.attachedImages.filterNot { it.filePath == filePath }
            savedStateHandle[KEY_IMAGES] = ArrayList(updated.map { it.filePath })
            current.copy(attachedImages = updated)
        }
    }

    fun reportError(message: String) {
        _uiState.update { it.copy(errorMessage = message) }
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
            _uiState.update {
                it.copy(
                    isSubmitting = true,
                    uploadProgressText = "Saving report...",
                    feedbackMessage = null,
                    errorMessage = null
                )
            }
            reportRepository.createReport(
                category = state.category,
                description = trimmedDesc,
                latitude = lat,
                longitude = lng,
                localImagePaths = state.attachedImages.map { it.filePath },
                onProgress = { progress ->
                    _uiState.update { it.copy(uploadProgressText = progress) }
                }
            ).onSuccess { outcome ->
                savedStateHandle[KEY_DESCRIPTION] = ""
                savedStateHandle[KEY_IMAGES] = arrayListOf<String>()
                val feedback = when {
                    !outcome.syncedReport -> "Report saved offline and queued for sync."
                    outcome.totalImages > 0 && outcome.uploadedImages == outcome.totalImages ->
                        "Report and ${outcome.uploadedImages} photo(s) uploaded."
                    outcome.warningMessage != null -> outcome.warningMessage
                    else -> "Report submitted successfully."
                }
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        description = "",
                        attachedImages = emptyList(),
                        uploadProgressText = null,
                        feedbackMessage = feedback
                    )
                }
                _reportSaved.tryEmit(outcome.localId)
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        uploadProgressText = null,
                        errorMessage = error.message ?: "Could not save report locally."
                    )
                }
            }
        }
    }

    private fun restoreSavedImages(paths: List<String>?): List<AttachedImageUi> =
        paths.orEmpty().mapNotNull { path ->
            val file = File(path)
            if (file.exists()) AttachedImageUi(filePath = path, sizeBytes = file.length()) else null
        }

    private companion object {
        const val KEY_CATEGORY = "report_category"
        const val KEY_DESCRIPTION = "report_description"
        const val KEY_LAT = "report_lat"
        const val KEY_LNG = "report_lng"
        const val KEY_IMAGES = "report_images"
    }
}
