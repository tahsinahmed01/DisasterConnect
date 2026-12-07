package com.disasterconnect.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.disasterconnect.data.local.entity.AnnouncementEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AnnouncementDao {
    @Query(
        "SELECT * FROM announcements WHERE is_published = 1 " +
            "ORDER BY COALESCE(published_at, created_at) DESC, id ASC"
    )
    fun observePublishedAnnouncements(): Flow<List<AnnouncementEntity>>

    @Query(
        "SELECT * FROM announcements WHERE is_published = 1 " +
            "ORDER BY COALESCE(published_at, created_at) DESC, id ASC LIMIT 1"
    )
    fun observeLatestAnnouncement(): Flow<AnnouncementEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<AnnouncementEntity>)

    @Query("DELETE FROM announcements")
    suspend fun clearAll()
}
