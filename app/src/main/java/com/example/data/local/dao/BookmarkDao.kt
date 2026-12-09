package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.BookmarkEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for PDF page bookmarks.
 */
@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks WHERE file_id = :fileId ORDER BY page ASC")
    fun observeForFile(fileId: String): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks ORDER BY created_at DESC")
    fun observeAll(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE file_id = :fileId ORDER BY page ASC")
    suspend fun getForFileSnapshot(fileId: String): List<BookmarkEntity>

    @Query("SELECT * FROM bookmarks WHERE file_id = :fileId AND page = :page LIMIT 1")
    suspend fun getByFileAndPage(fileId: String, page: Int): BookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: BookmarkEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<BookmarkEntity>)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteById(id: String)
}
