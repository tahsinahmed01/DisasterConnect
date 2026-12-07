package com.disasterconnect.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.disasterconnect.data.local.entity.FacilityEntity
import com.disasterconnect.domain.model.FacilityType
import kotlinx.coroutines.flow.Flow

@Dao
interface FacilityDao {
    @Query(
        "SELECT * FROM facilities WHERE is_active = 1 " +
            "ORDER BY CASE WHEN distance_meters IS NULL THEN 1 ELSE 0 END, distance_meters ASC, name ASC"
    )
    fun observeAllFacilities(): Flow<List<FacilityEntity>>

    @Query(
        "SELECT * FROM facilities WHERE is_active = 1 AND type = :type " +
            "ORDER BY CASE WHEN distance_meters IS NULL THEN 1 ELSE 0 END, distance_meters ASC, name ASC"
    )
    fun observeFacilitiesByType(type: FacilityType): Flow<List<FacilityEntity>>

    @Query(
        "SELECT * FROM facilities WHERE is_active = 1 " +
            "ORDER BY CASE WHEN distance_meters IS NULL THEN 1 ELSE 0 END, distance_meters ASC, name ASC " +
            "LIMIT :limit"
    )
    fun observeNearestFacilities(limit: Int): Flow<List<FacilityEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<FacilityEntity>)

    @Query("DELETE FROM facilities")
    suspend fun clearAll()
}
