package com.disasterconnect.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.disasterconnect.data.local.dao.ReportDao
import com.disasterconnect.data.local.entity.ReportEntity
import com.disasterconnect.data.local.entity.ReportImageEntity
import com.disasterconnect.domain.model.ReportCategory
import com.disasterconnect.domain.model.ReportStatus
import com.disasterconnect.domain.model.SyncState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReportDaoInstrumentedTest {

    private lateinit var db: DisasterConnectDatabase
    private lateinit var reportDao: ReportDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, DisasterConnectDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        reportDao = db.reportDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun insertAndObserveReportsByUserId_ordersNewestFirst() = runTest {
        reportDao.insertReport(
            ReportEntity(
                clientUuid = "uuid-1",
                userId = "user-a",
                category = ReportCategory.FLOOD,
                description = "Older flood report in Sylhet",
                latitude = 24.89,
                longitude = 91.87,
                createdAt = "2026-12-09T08:00:00Z"
            )
        )
        reportDao.insertReport(
            ReportEntity(
                clientUuid = "uuid-2",
                userId = "user-a",
                category = ReportCategory.MEDICAL,
                description = "Newer medical emergency",
                latitude = 24.90,
                longitude = 91.86,
                createdAt = "2026-12-09T10:00:00Z"
            )
        )
        reportDao.insertReport(
            ReportEntity(
                clientUuid = "uuid-3",
                userId = "user-b",
                category = ReportCategory.FIRE,
                description = "Another user report",
                latitude = 24.91,
                longitude = 91.85,
                createdAt = "2026-12-09T11:00:00Z"
            )
        )

        val userAReports = reportDao.observeReportsByUserId("user-a").first()
        assertEquals(2, userAReports.size)
        assertEquals("uuid-2", userAReports[0].clientUuid)
        assertEquals("uuid-1", userAReports[1].clientUuid)
    }

    @Test
    fun getReportsBySyncStates_returnsOldestPendingAndFailedAndSupportsReset() = runTest {
        val failedId = reportDao.insertReport(
            ReportEntity(
                clientUuid = "uuid-failed",
                userId = "user-a",
                category = ReportCategory.ROAD_BLOCKAGE,
                description = "Tree across feeder road",
                latitude = 24.89,
                longitude = 91.87,
                syncState = SyncState.FAILED,
                retryCount = 5,
                lastError = "Timeout",
                createdAt = "2026-12-09T09:00:00Z"
            )
        )
        reportDao.insertReport(
            ReportEntity(
                clientUuid = "uuid-pending",
                userId = "user-a",
                category = ReportCategory.FLOOD,
                description = "Water level rising",
                latitude = 24.89,
                longitude = 91.87,
                syncState = SyncState.PENDING,
                createdAt = "2026-12-09T09:30:00Z"
            )
        )
        reportDao.insertReport(
            ReportEntity(
                clientUuid = "uuid-synced",
                serverId = "srv-1",
                userId = "user-a",
                category = ReportCategory.OTHER,
                description = "Already synced report",
                latitude = 24.89,
                longitude = 91.87,
                syncState = SyncState.SYNCED,
                createdAt = "2026-12-09T09:45:00Z"
            )
        )

        val queue = reportDao.getReportsBySyncStates(listOf(SyncState.PENDING, SyncState.FAILED))
        assertEquals(2, queue.size)
        assertEquals("uuid-failed", queue[0].clientUuid)
        assertEquals("uuid-pending", queue[1].clientUuid)

        reportDao.resetReportForRetry(failedId)
        val reloaded = reportDao.getReportByLocalId(failedId)
        assertNotNull(reloaded)
        assertEquals(SyncState.PENDING, reloaded!!.syncState)
        assertEquals(0, reloaded.retryCount)
    }

    @Test
    fun observeResponderFeed_ordersByPriorityDescThenCreatedAsc_andHandlesPendingImages() = runTest {
        val lowId = reportDao.insertReport(
            ReportEntity(
                clientUuid = "uuid-low",
                serverId = "srv-low",
                userId = "user-a",
                category = ReportCategory.OTHER,
                description = "Low priority incident",
                latitude = 24.89,
                longitude = 91.87,
                priorityScore = 20,
                status = ReportStatus.SUBMITTED,
                syncState = SyncState.SYNCED,
                createdAt = "2026-12-09T08:00:00Z"
            )
        )
        val highId = reportDao.insertReport(
            ReportEntity(
                clientUuid = "uuid-high",
                serverId = "srv-high",
                userId = "user-a",
                category = ReportCategory.MEDICAL,
                description = "Critical medical incident",
                latitude = 24.89,
                longitude = 91.87,
                priorityScore = 85,
                status = ReportStatus.SUBMITTED,
                syncState = SyncState.SYNCED,
                createdAt = "2026-12-09T09:00:00Z"
            )
        )

        val feed = reportDao.observeResponderFeed().first()
        assertEquals(listOf(highId, lowId), feed.map { it.localId })

        reportDao.insertImages(
            listOf(
                ReportImageEntity(
                    reportLocalId = highId,
                    localUri = "/cache/photo1.jpg",
                    createdAt = "2026-12-09T09:00:00Z"
                )
            )
        )
        val syncedWithPending = reportDao.getSyncedReportsWithPendingImages()
        assertEquals(1, syncedWithPending.size)
        assertEquals(highId, syncedWithPending[0].localId)

        reportDao.deletePendingImagesForReport(highId)
        assertTrue(reportDao.getPendingImagesForReport(highId).isEmpty())
    }
}
