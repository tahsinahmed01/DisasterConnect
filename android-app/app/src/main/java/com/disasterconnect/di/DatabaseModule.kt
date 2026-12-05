package com.disasterconnect.di

import android.content.Context
import androidx.room.Room
import com.disasterconnect.data.local.DisasterConnectDatabase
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

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): DisasterConnectDatabase =
        Room.databaseBuilder(
            context,
            DisasterConnectDatabase::class.java,
            "disasterconnect.db"
        ).build()

    @Provides
    fun provideUserDao(db: DisasterConnectDatabase): UserDao = db.userDao()

    @Provides
    fun provideReportDao(db: DisasterConnectDatabase): ReportDao = db.reportDao()
}
