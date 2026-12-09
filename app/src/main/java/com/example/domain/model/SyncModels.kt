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
 * Domain model representing a queued synchronization task.
 */
data class SyncQueueItem(
    val id: String,
    val fileId: String,
    val operation: SyncOperation,
    val status: QueueStatus,
    val retryCount: Int,
    val nextRetryAt: Long,
    val lastError: String?
)
