package com.disasterconnect.data.repository

import com.disasterconnect.data.local.dao.AnnouncementDao
import com.disasterconnect.data.remote.ApiErrorParser
import com.disasterconnect.data.remote.api.DisasterConnectApi
import com.disasterconnect.data.remote.toEntity
import com.disasterconnect.domain.model.Announcement
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class AnnouncementRepository @Inject constructor(
    private val announcementDao: AnnouncementDao,
    private val api: DisasterConnectApi,
    private val errorParser: ApiErrorParser
) {
    fun observePublishedAnnouncements(): Flow<List<Announcement>> =
        announcementDao.observePublishedAnnouncements().map { rows -> rows.map { it.toDomain() } }

    fun observeLatestAnnouncement(): Flow<Announcement?> =
        announcementDao.observeLatestAnnouncement().map { it?.toDomain() }

    suspend fun refreshAnnouncements(): Result<Unit> = runCatching {
        val response = api.getAnnouncements(limit = 50, offset = 0)
        announcementDao.clearAll()
        if (response.data.isNotEmpty()) {
            announcementDao.upsertAll(response.data.map { it.toEntity() })
        }
    }.recoverCatching { throwable ->
        throw IllegalStateException(errorParser.parse(throwable).message, throwable)
    }
}
