package com.example.domain.repository

import com.example.domain.model.ActivityLogCategoryFilter
import com.example.domain.model.ActivityLogEntry
import com.example.domain.model.ActivityLogType
import kotlinx.coroutines.flow.Flow

/**
 * Contract for storing, querying, and pruning the 30-day activity log.
 */
interface ActivityLogRepository {
    fun observeRecentLogs(
        sinceTimestamp: Long = System.currentTimeMillis() - THIRTY_DAYS_MS,
        filter: ActivityLogCategoryFilter = ActivityLogCategoryFilter.ALL
    ): Flow<List<ActivityLogEntry>>

    suspend fun getRecentLogs(
        sinceTimestamp: Long = System.currentTimeMillis() - THIRTY_DAYS_MS
    ): List<ActivityLogEntry>

    suspend fun logEvent(
        type: ActivityLogType,
        messageKey: String,
        fileId: String? = null,
        details: String? = null
    )

    suspend fun pruneLogsOlderThan(cutoffTimestamp: Long = System.currentTimeMillis() - THIRTY_DAYS_MS): Int

    suspend fun clearAll()

    companion object {
        const val THIRTY_DAYS_MS = 30L * 24 * 60 * 60 * 1000L
    }
}
