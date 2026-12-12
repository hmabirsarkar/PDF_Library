package com.example.domain.model

/**
 * Supported background sync operations in the persistent queue.
 */
enum class SyncOperation {
    UPLOAD,
    DOWNLOAD,
    DELETE,
    ANNOTATION_UPDATE
}

/**
 * Execution state of an individual item in the sync queue.
 */
enum class QueueStatus {
    PENDING,
    RUNNING,
    FAILED,
    COMPLETED
}

/**
 * Sync queue filter tabs for Cloud screen.
 */
enum class SyncQueueFilter {
    ALL,
    PENDING,
    FAILED,
    DONE
}

/**
 * High-level Cloud sync status displayed in the prominent Sync status card.
 */
sealed interface CloudSyncStatus {
    data class Syncing(
        val completedCount: Int,
        val totalCount: Int,
        val currentFileName: String? = null
    ) : CloudSyncStatus

    data class UpToDate(val lastSyncedAt: Long?) : CloudSyncStatus

    data class Waiting(
        val isOffline: Boolean,
        val isWifiOnlyRestricted: Boolean
    ) : CloudSyncStatus

    data class Failed(val failedCount: Int) : CloudSyncStatus

    data object NotConnected : CloudSyncStatus

    data object TokenExpired : CloudSyncStatus
}

/**
 * Domain model representing a queued synchronization task.
 */
data class SyncQueueItem(
    val id: String,
    val fileId: String,
    val operation: SyncOperation,
    val status: QueueStatus,
    val retryCount: Int,
    val nextRetryAt: Long,
    val lastError: String?,
    val reasonCode: String? = null,
    val operationLabelKey: String? = null,
    val fileTitle: String? = null
)
