package com.disasterconnect.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.disasterconnect.data.local.dao.AnnouncementDao
import com.disasterconnect.data.local.dao.FacilityDao
import com.disasterconnect.data.local.dao.ReportDao
import com.disasterconnect.data.local.dao.UserDao
import com.disasterconnect.data.local.entity.AnnouncementEntity
import com.disasterconnect.data.local.entity.FacilityEntity
import com.disasterconnect.data.local.entity.ReportEntity
import com.disasterconnect.data.local.entity.ReportImageEntity
import com.disasterconnect.data.local.entity.UserEntity

@Database(
    entities = [
        UserEntity::class,
        ReportEntity::class,
        ReportImageEntity::class,
        FacilityEntity::class,
        AnnouncementEntity::class
    ],
    version = 2,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class DisasterConnectDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun reportDao(): ReportDao
    abstract fun facilityDao(): FacilityDao
    abstract fun announcementDao(): AnnouncementDao
}
