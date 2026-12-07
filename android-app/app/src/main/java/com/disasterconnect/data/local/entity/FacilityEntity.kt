package com.disasterconnect.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.disasterconnect.domain.model.Facility
import com.disasterconnect.domain.model.FacilityType

@Entity(tableName = "facilities")
data class FacilityEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val type: FacilityType,
    val latitude: Double,
    val longitude: Double,
    val address: String? = null,
    val capacity: Int? = null,
    val phone: String? = null,
    @ColumnInfo(name = "is_active")
    val isActive: Boolean = true,
    @ColumnInfo(name = "distance_meters")
    val distanceMeters: Double? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: String,
    @ColumnInfo(name = "updated_at")
    val updatedAt: String
) {
    fun toDomain(): Facility = Facility(
        id = id,
        name = name,
        type = type,
        latitude = latitude,
        longitude = longitude,
        address = address,
        capacity = capacity,
        phone = phone,
        isActive = isActive,
        distanceMeters = distanceMeters,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}
