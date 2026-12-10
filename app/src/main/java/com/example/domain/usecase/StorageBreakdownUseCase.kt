package com.example.domain.usecase

import com.example.domain.model.StorageBreakdownResult
import com.example.domain.repository.PdfRepository
import javax.inject.Inject

/**
 * Single source of truth use case for computing on-device storage usage:
 * - Imported PDFs on this phone (all local PDFs, excluding secure files)
 * - Offline cache (files counted against the cache limit: is_offline or auto-cached)
 * - Secure Folder (encrypted files)
 * - Thumbnails
 * - Total = sum of the four parts.
 *
 * Returns a sealed result. Never represents unavailable data as 0 KB.
 * Google Drive usage is explicitly excluded.
 */
class StorageBreakdownUseCase @Inject constructor(
    private val pdfRepository: PdfRepository
) {
    suspend operator fun invoke(): StorageBreakdownResult {
        return pdfRepository.getStorageBreakdown()
    }
}
