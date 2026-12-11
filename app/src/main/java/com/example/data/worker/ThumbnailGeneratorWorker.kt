package com.example.data.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.domain.model.AppResult
import com.example.domain.repository.PdfRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Background CoroutineWorker that renders page 1 JPEG thumbnails (~300 px wide)
 * into app cache after PDF import.
 */
@HiltWorker
class ThumbnailGeneratorWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val pdfRepository: PdfRepository
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val fileId = inputData.getString(KEY_FILE_ID)?.takeIf { it.isNotBlank() }
            ?: return Result.failure()

        return when (pdfRepository.generateThumbnail(fileId)) {
            is AppResult.Success -> Result.success()
            is AppResult.Error -> Result.success()
        }
    }

    companion object {
        const val KEY_FILE_ID = "file_id"

        fun enqueue(workManager: WorkManager, fileId: String) {
            val request = OneTimeWorkRequestBuilder<ThumbnailGeneratorWorker>()
                .setInputData(workDataOf(KEY_FILE_ID to fileId))
                .build()
            workManager.enqueueUniqueWork(
                "thumb_$fileId",
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
