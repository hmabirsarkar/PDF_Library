package com.example.domain.model

/**
 * Synchronization status of a PDF document or annotation record with Google Drive.
 */
enum class SyncState {
    SYNCED,
    PENDING,
    UPLOADING,
    FAILED,
    DRIVE_DELETED
}

/**
 * Domain model representing a PDF document tracked by the library.
 */
data class PdfFile(
    val id: String,
    val title: String,
    val driveId: String?,
    val localPath: String?,
    val cachePath: String?,
    val thumbnailPath: String? = null,
    val sizeBytes: Long,
    val pageCount: Int,
    val folderId: String?,
    val isFavorite: Boolean,
    val isOffline: Boolean,
    val isSecure: Boolean = false,
    val isEncrypted: Boolean = false,
    val hasPassword: Boolean = false,
    val syncState: SyncState,
    val lastOpenedAt: Long?,
    val lastReadPage: Int,
    val contentHash: String? = null,
    val extractedText: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?
) {
    /**
     * Returns true if a readable local file exists (either permanent import path or cached copy).
     */
    val hasLocalCopy: Boolean
        get() = !localPath.isNullOrBlank() || !cachePath.isNullOrBlank()

    /**
     * Returns true if the document is safely backed up on Google Drive.
     */
    val isSafelyUploaded: Boolean
        get() = !driveId.isNullOrBlank() && syncState == SyncState.SYNCED
}
