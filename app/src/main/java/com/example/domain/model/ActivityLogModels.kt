package com.example.domain.model

/**
 * Categorical entry types for the 30-day activity log.
 */
enum class ActivityLogType {
    SYNC_STARTED,
    SYNC_FINISHED,
    UPLOAD_SUCCESS,
    UPLOAD_FAILED,
    DELETION_FROM_DRIVE,
    SIGN_IN,
    SIGN_OUT,
    DISCONNECT,
    TOKEN_EXPIRED,
    CACHE_CLEARED
}

/**
 * Filter categories for the Activity Log screen.
 */
enum class ActivityLogCategoryFilter {
    ALL,
    SYNC,
    UPLOADS,
    DELETIONS,
    ACCOUNT
}

/**
 * Domain representation of an activity log record.
 */
data class ActivityLogEntry(
    val id: String,
    val type: ActivityLogType,
    val messageKey: String,
    val fileId: String? = null,
    val fileTitle: String? = null,
    val details: String? = null,
    val createdAt: Long
)
