package com.disasterconnect.data.repository

import com.disasterconnect.data.local.dao.FacilityDao
import com.disasterconnect.data.remote.ApiErrorParser
import com.disasterconnect.data.remote.api.DisasterConnectApi
import com.disasterconnect.data.remote.toEntity
import com.disasterconnect.domain.model.Facility
import com.disasterconnect.domain.model.FacilityType
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class FacilityRepository @Inject constructor(
    private val facilityDao: FacilityDao,
    private val api: DisasterConnectApi,
    private val errorParser: ApiErrorParser
) {
    fun observeFacilities(type: FacilityType? = null): Flow<List<Facility>> {
        val source = if (type == null) {
            facilityDao.observeAllFacilities()
        } else {
            facilityDao.observeFacilitiesByType(type)
        }
        return source.map { rows -> rows.map { it.toDomain() } }
    }

    fun observeNearestFacilities(limit: Int = 3): Flow<List<Facility>> =
        facilityDao.observeNearestFacilities(limit).map { rows -> rows.map { it.toDomain() } }

    suspend fun refreshFacilities(userLat: Double?, userLng: Double?): Result<Unit> = runCatching {
        val entities = if (userLat != null && userLng != null) {
            val nearby = api.getNearbyFacilities(
                lat = userLat,
                lng = userLng,
                radiusKm = 50.0,
                limit = 100
            )
            if (nearby.data.isNotEmpty()) {
                nearby.data.map { dto ->
                    dto.toEntity(
                        overrideDistanceMeters = dto.distanceM
                            ?: distanceMetersBetween(userLat, userLng, dto.lat, dto.lng)
                    )
                }
            } else {
                api.getFacilities(limit = 100, offset = 0).data.map { dto ->
                    dto.toEntity(
                        overrideDistanceMeters = distanceMetersBetween(userLat, userLng, dto.lat, dto.lng)
                    )
                }
            }
        } else {
            api.getFacilities(limit = 100, offset = 0).data.map { it.toEntity() }
        }

        if (entities.isNotEmpty()) {
            facilityDao.clearAll()
            facilityDao.upsertAll(entities)
        }
    }.recoverCatching { throwable ->
        throw IllegalStateException(errorParser.parse(throwable).message, throwable)
    }

    companion object {
        private const val EARTH_RADIUS_METERS = 6_371_000.0

        fun distanceMetersBetween(
            lat1: Double,
            lng1: Double,
            lat2: Double,
            lng2: Double
        ): Double {
            val dLat = Math.toRadians(lat2 - lat1)
            val dLng = Math.toRadians(lng2 - lng1)
            val rLat1 = Math.toRadians(lat1)
            val rLat2 = Math.toRadians(lat2)
            val a = sin(dLat / 2).pow(2) + cos(rLat1) * cos(rLat2) * sin(dLng / 2).pow(2)
            val c = 2 * atan2(sqrt(a), sqrt(1 - a))
            return EARTH_RADIUS_METERS * c
        }
    }
}
