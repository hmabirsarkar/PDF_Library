package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.AnnotationEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for PDF highlights, underlines, and notes.
 */
@Dao
interface AnnotationDao {
    @Query("SELECT * FROM annotations WHERE file_id = :fileId ORDER BY page ASC, created_at ASC")
    fun observeForFile(fileId: String): Flow<List<AnnotationEntity>>

    @Query("SELECT * FROM annotations ORDER BY updated_at DESC")
    fun observeAll(): Flow<List<AnnotationEntity>>

    @Query("SELECT * FROM annotations WHERE file_id = :fileId ORDER BY page ASC, created_at ASC")
    suspend fun getForFileSnapshot(fileId: String): List<AnnotationEntity>

    @Query("SELECT * FROM annotations WHERE id = :id")
    suspend fun getById(id: String): AnnotationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AnnotationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<AnnotationEntity>)

    @Query("DELETE FROM annotations WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE annotations SET sync_state = :syncState WHERE file_id = :fileId")
    suspend fun markAllSyncState(fileId: String, syncState: String)
}
