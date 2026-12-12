package com.example.data.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.domain.repository.ActivityLogRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/**
 * Daily CoroutineWorker that purges activity log records older than 30 days.
 */
@HiltWorker
class ActivityLogPruneWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val activityLogRepository: ActivityLogRepository
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val thirtyDaysAgo = System.currentTimeMillis() - ActivityLogRepository.THIRTY_DAYS_MS
        activityLogRepository.pruneLogsOlderThan(thirtyDaysAgo)
        return Result.success()
    }

    companion object {
        const val WORK_NAME = "pdf_library_activity_prune"

        fun schedule(workManager: WorkManager) {
            val request = PeriodicWorkRequestBuilder<ActivityLogPruneWorker>(1, TimeUnit.DAYS)
                .build()
            workManager.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
