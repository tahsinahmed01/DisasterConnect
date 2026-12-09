package com.disasterconnect.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.disasterconnect.data.local.DisasterConnectDatabase
import com.disasterconnect.data.local.dao.AnnouncementDao
import com.disasterconnect.data.local.dao.FacilityDao
import com.disasterconnect.data.local.dao.ReportDao
import com.disasterconnect.data.local.dao.UserDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS facilities (
                    id TEXT NOT NULL PRIMARY KEY,
                    name TEXT NOT NULL,
                    type TEXT NOT NULL,
                    latitude REAL NOT NULL,
                    longitude REAL NOT NULL,
                    address TEXT,
                    capacity INTEGER,
                    phone TEXT,
                    is_active INTEGER NOT NULL,
                    distance_meters REAL,
                    created_at TEXT NOT NULL,
                    updated_at TEXT NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS announcements (
                    id TEXT NOT NULL PRIMARY KEY,
                    title TEXT NOT NULL,
                    body TEXT NOT NULL,
                    severity TEXT NOT NULL,
                    created_by TEXT,
                    is_published INTEGER NOT NULL,
                    published_at TEXT,
                    created_at TEXT NOT NULL
                )
                """.trimIndent()
            )
        }
    }

    private val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE report_images ADD COLUMN media_type TEXT NOT NULL DEFAULT 'image'"
            )
            db.execSQL(
                "ALTER TABLE reports ADD COLUMN origin TEXT NOT NULL DEFAULT 'LOCAL'"
            )
        }
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): DisasterConnectDatabase =
        Room.databaseBuilder(
            context,
            DisasterConnectDatabase::class.java,
            "disasterconnect.db"
        )
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .build()

    @Provides
    fun provideUserDao(db: DisasterConnectDatabase): UserDao = db.userDao()

    @Provides
    fun provideReportDao(db: DisasterConnectDatabase): ReportDao = db.reportDao()

    @Provides
    fun provideFacilityDao(db: DisasterConnectDatabase): FacilityDao = db.facilityDao()

    @Provides
    fun provideAnnouncementDao(db: DisasterConnectDatabase): AnnouncementDao = db.announcementDao()
}
