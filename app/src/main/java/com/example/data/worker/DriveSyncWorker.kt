package com.example.data.worker

import android.app.Notification
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.PdfLibraryApp
import com.example.R
import com.example.data.repository.SyncRepositoryImpl
import com.example.domain.model.AppFailure
import com.example.domain.model.AppResult
import com.example.domain.repository.PdfRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Background CoroutineWorker executing Google Drive synchronization and reporting
 * upload progress via a dataSync foreground notification with a Cancel action.
 */
@HiltWorker
class DriveSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val syncRepository: SyncRepositoryImpl,
    private val pdfRepository: PdfRepository
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        if (isStopped) return Result.failure()
        runCatching { setForeground(createForegroundInfo(null, 0)) }

        var lastProgressUpdate = 0L
        val syncResult = syncRepository.runFullSyncWithProgress { fileName, percent ->
            if (isStopped) return@runFullSyncWithProgress
            val now = System.currentTimeMillis()
            if (now - lastProgressUpdate > 400L || percent == 100) {
                lastProgressUpdate = now
                runCatching { setForeground(createForegroundInfo(fileName, percent)) }
            }
        }

        if (isStopped) return Result.failure()

        return when (syncResult) {
            is AppResult.Success -> {
                pdfRepository.enforceCachePolicy()
                Result.success()
            }
            is AppResult.Error -> {
                if (syncResult.failure is AppFailure.Network) {
                    Result.retry()
                } else {
                    Result.failure()
                }
            }
        }
    }

    private fun createForegroundInfo(fileName: String?, percent: Int): ForegroundInfo {
        val notification = buildNotification(fileName, percent)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(fileName: String?, percent: Int): Notification {
        val title = applicationContext.getString(R.string.sync_notification_title)
        val content = if (!fileName.isNullOrBlank()) {
            applicationContext.getString(R.string.sync_notification_uploading, fileName, percent)
        } else {
            title
        }
        val cancelPendingIntent = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)

        return NotificationCompat.Builder(applicationContext, PdfLibraryApp.CHANNEL_SYNC)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, percent, fileName == null)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                applicationContext.getString(android.R.string.cancel),
                cancelPendingIntent
            )
            .build()
    }

    companion object {
        const val WORK_NAME = "pdf_library_drive_sync"
        private const val NOTIFICATION_ID = 4102
    }
}
