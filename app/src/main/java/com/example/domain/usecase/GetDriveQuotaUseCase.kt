package com.example.domain.usecase

import com.example.domain.model.DriveQuotaResult
import com.example.domain.repository.PdfRepository
import javax.inject.Inject

/**
 * Fetches Google Drive storage quota via the Drive about API (`storageQuota` fields).
 * Returns [DriveQuotaResult.NotConnected] when no Google Drive account is linked,
 * or [DriveQuotaResult.Error] if unavailable instead of falling back to 0 KB.
 */
class GetDriveQuotaUseCase @Inject constructor(
    private val pdfRepository: PdfRepository
) {
    suspend operator fun invoke(): DriveQuotaResult {
        return pdfRepository.getDriveQuota()
    }
}
