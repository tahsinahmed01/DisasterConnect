package com.disasterconnect.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.disasterconnect.data.repository.ReportRepository
import com.disasterconnect.data.security.TokenStore
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val reportRepository: ReportRepository,
    private val tokenStore: TokenStore
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        if (tokenStore.getAccessToken().isNullOrBlank()) {
            return Result.success()
        }

        val outcome = reportRepository.syncBatchPendingReports()
        return if (outcome.shouldRetry) {
            Result.retry()
        } else {
            Result.success()
        }
    }
}
