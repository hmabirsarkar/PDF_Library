package com.example.domain.repository

import com.example.domain.model.AppResult
import com.example.domain.model.SyncOperation
import com.example.domain.model.SyncQueueFilter
import com.example.domain.model.SyncQueueItem
import kotlinx.coroutines.flow.Flow

/**
 * Contract for managing the background Google Drive sync queue and manual/scheduled sync.
 */
interface SyncRepository {
    fun observeQueue(): Flow<List<SyncQueueItem>>
    fun observeQueueWithFilter(filter: SyncQueueFilter): Flow<List<SyncQueueItem>>
    fun observeFailedQueue(): Flow<List<SyncQueueItem>>
    fun observeIsSyncing(): Flow<Boolean>
    fun observeSyncProgress(): Flow<Pair<Int, Int>>

    suspend fun enqueueOperation(fileId: String, operation: SyncOperation): AppResult<Unit>
    suspend fun retryItem(queueId: String): AppResult<Unit>
    suspend fun retryAllFailed(): AppResult<Unit>
    suspend fun runFullSync(): AppResult<Unit>
    fun scheduleSyncWork(wifiOnly: Boolean)
    fun schedulePeriodicSync(enabled: Boolean, wifiOnly: Boolean)
    suspend fun cancelSyncWork()
}
