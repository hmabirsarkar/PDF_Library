package com.example.domain.usecase

import com.example.domain.model.AppResult
import com.example.domain.repository.PdfRepository
import com.example.domain.repository.SyncRepository
import javax.inject.Inject

/**
 * Triggers a full Google Drive synchronization pass followed by local cache eviction checks.
 */
class SyncLibraryUseCase @Inject constructor(
    private val syncRepository: SyncRepository,
    private val pdfRepository: PdfRepository
) {
    suspend operator fun invoke(): AppResult<Unit> {
        val result = syncRepository.runFullSync()
        if (result is AppResult.Success) {
            pdfRepository.enforceCachePolicy()
        }
        return result
    }
}
