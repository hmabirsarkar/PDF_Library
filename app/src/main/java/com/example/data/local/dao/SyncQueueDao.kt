package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.SyncQueueEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for persistent background sync queue items.
 */
@Dao
interface SyncQueueDao {
    @Query("SELECT * FROM sync_queue ORDER BY next_retry_at ASC")
    fun observeAll(): Flow<List<SyncQueueEntity>>

    @Query("SELECT * FROM sync_queue WHERE status = 'FAILED' ORDER BY next_retry_at ASC")
    fun observeFailed(): Flow<List<SyncQueueEntity>>

    @Query("SELECT * FROM sync_queue WHERE status IN ('PENDING', 'RUNNING') AND next_retry_at <= :nowMillis ORDER BY next_retry_at ASC")
    suspend fun getDueItems(nowMillis: Long): List<SyncQueueEntity>

    @Query("SELECT * FROM sync_queue WHERE file_id = :fileId AND operation = :operation LIMIT 1")
    suspend fun findByFileAndOperation(fileId: String, operation: String): SyncQueueEntity?

    @Query("SELECT * FROM sync_queue WHERE id = :id")
    suspend fun getById(id: String): SyncQueueEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SyncQueueEntity)

    @Query("DELETE FROM sync_queue WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM sync_queue WHERE status = 'COMPLETED'")
    suspend fun clearCompleted()

    @Query("UPDATE sync_queue SET status = 'PENDING', next_retry_at = :nowMillis WHERE status = 'FAILED'")
    suspend fun resetAllFailed(nowMillis: Long)
}
