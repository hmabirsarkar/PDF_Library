package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.ActivityLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ActivityLogDao {

    @Query("SELECT * FROM activity_log WHERE created_at >= :sinceTimestamp ORDER BY created_at DESC")
    fun observeRecentLogs(sinceTimestamp: Long): Flow<List<ActivityLogEntity>>

    @Query("SELECT * FROM activity_log WHERE created_at >= :sinceTimestamp ORDER BY created_at DESC")
    suspend fun getRecentLogsSnapshot(sinceTimestamp: Long): List<ActivityLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: ActivityLogEntity)

    @Query("DELETE FROM activity_log WHERE created_at < :cutoffTimestamp")
    suspend fun deleteOlderThan(cutoffTimestamp: Long): Int

    @Query("DELETE FROM activity_log")
    suspend fun clearAll(): Int
}
