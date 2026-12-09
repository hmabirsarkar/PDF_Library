package com.example.data.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.dao.PdfFileDao
import com.example.data.local.toDomain
import com.example.domain.repository.PdfRepository
import com.example.domain.usecase.PurgeExpiredTrashUseCase
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/**
 * Daily periodic worker permanently deleting trashed PDFs older than 30 days
 * from both local storage and Google Drive.
 */
@HiltWorker
class TrashCleanupWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val pdfFileDao: PdfFileDao,
    private val pdfRepository: PdfRepository,
    private val purgeExpiredTrashUseCase: PurgeExpiredTrashUseCase
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val trashed = pdfFileDao.getTrashSnapshot().map { it.toDomain() }
        val expired = purgeExpiredTrashUseCase.findExpiredTrash(
            trashedFiles = trashed,
            nowMillis = System.currentTimeMillis()
        )
        for (file in expired) {
            pdfRepository.permanentlyDelete(file.id)
        }
        return Result.success()
    }

    companion object {
        const val WORK_NAME = "pdf_library_trash_cleanup"

        fun schedule(workManager: WorkManager) {
            val request = PeriodicWorkRequestBuilder<TrashCleanupWorker>(1, TimeUnit.DAYS)
                .build()
            workManager.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
