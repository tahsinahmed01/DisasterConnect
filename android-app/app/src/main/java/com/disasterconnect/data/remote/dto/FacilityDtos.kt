package com.disasterconnect.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FacilityDto(
    val id: String,
    val name: String,
    val type: String,
    val lat: Double,
    val lng: Double,
    val address: String? = null,
    val capacity: Int? = null,
    val phone: String? = null,
    @SerialName("is_active")
    val isActive: Boolean = true,
    @SerialName("distance_m")
    val distanceM: Double? = null,
    @SerialName("created_at")
    val createdAt: String,
    @SerialName("updated_at")
    val updatedAt: String
)

@Serializable
data class FacilityListDto(
    val data: List<FacilityDto>,
    val meta: PageMetaDto
)

@Serializable
data class NearbyFacilityMetaDto(
    val lat: Double,
    val lng: Double,
    @SerialName("radius_km")
    val radiusKm: Double,
    val total: Int
)

@Serializable
data class NearbyFacilityListDto(
    val data: List<FacilityDto>,
    val meta: NearbyFacilityMetaDto
)
