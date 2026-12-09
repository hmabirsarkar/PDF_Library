package com.example.domain.usecase

import com.example.domain.model.PdfFile
import javax.inject.Inject

/**
 * Identifies soft-deleted PDFs whose 30-day trash retention window has expired.
 */
class PurgeExpiredTrashUseCase @Inject constructor() {

    fun findExpiredTrash(
        trashedFiles: List<PdfFile>,
        nowMillis: Long,
        retentionDays: Long = DEFAULT_RETENTION_DAYS
    ): List<PdfFile> {
        val cutoffMillis = nowMillis - retentionDays * MILLIS_PER_DAY
        return trashedFiles.filter { file ->
            val deletedAt = file.deletedAt ?: return@filter false
            deletedAt <= cutoffMillis
        }
    }

    companion object {
        const val DEFAULT_RETENTION_DAYS = 30L
        private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L
    }
}
