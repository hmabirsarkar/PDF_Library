package com.example.domain.model

/**
 * Sealed result representing computed local on-device storage usage breakdown.
 * Excludes Google Drive usage. Never represents unavailable data as 0 KB.
 */
sealed interface StorageBreakdownResult {
    data class Success(
        val importedBytes: Long,
        val offlineCacheBytes: Long,
        val secureFolderBytes: Long,
        val thumbnailsBytes: Long,
        val totalBytes: Long,
        val importedFormatted: String,
        val offlineCacheFormatted: String,
        val secureFolderFormatted: String,
        val thumbnailsFormatted: String,
        val totalFormatted: String,
        val evictableBytes: Long = 0L,
        val evictableFormatted: String = "0 KB"
    ) : StorageBreakdownResult

    data class Error(val message: String) : StorageBreakdownResult
}

/**
 * Sealed result representing Google Drive quota retrieved from Drive about API (storageQuota).
 * Represents NotConnected separately from 0 KB and Error when offline/failing.
 */
sealed interface DriveQuotaResult {
    data object NotConnected : DriveQuotaResult
    data class Loaded(
        val usedBytes: Long,
        val limitBytes: Long?,
        val usedFormatted: String,
        val limitFormatted: String?
    ) : DriveQuotaResult

    data class Error(val message: String) : DriveQuotaResult
}
