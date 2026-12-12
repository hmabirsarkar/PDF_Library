package com.example.data.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.repository.SyncRepositoryImpl
import com.example.domain.model.AppResult
import com.example.domain.repository.PdfRepository
import com.example.domain.repository.SettingsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * 15-minute periodic WorkManager job executing automatic background sync when enabled.
 */
@HiltWorker
class PeriodicSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val syncRepository: SyncRepositoryImpl,
    private val settingsRepository: SettingsRepository,
    private val pdfRepository: PdfRepository
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val settings = settingsRepository.observeSettings().first()
        if (!settings.autoSyncEnabled) {
            return Result.success()
        }

        return when (val syncResult = syncRepository.runFullSync()) {
            is AppResult.Success -> {
                pdfRepository.enforceCachePolicy()
                Result.success()
            }
            is AppResult.Error -> {
                Result.retry()
            }
        }
    }

    companion object {
        const val PERIODIC_WORK_NAME = "pdf_library_periodic_sync"

        fun schedule(workManager: WorkManager, wifiOnly: Boolean) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<PeriodicSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()

            workManager.enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancel(workManager: WorkManager) {
            workManager.cancelUniqueWork(PERIODIC_WORK_NAME)
        }
    }
}
