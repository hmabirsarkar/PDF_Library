package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.PdfFileEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for PDF file records.
 */
@Dao
interface PdfFileDao {
    @Query("SELECT * FROM pdf_files WHERE deleted_at IS NULL AND is_secure = 0 AND is_encrypted = 0 AND ((:folderId IS NULL AND folder_id IS NULL) OR folder_id = :folderId) ORDER BY updated_at DESC")
    fun observeByFolder(folderId: String?): Flow<List<PdfFileEntity>>

    @Query("SELECT * FROM pdf_files WHERE deleted_at IS NULL AND is_secure = 0 AND is_encrypted = 0 ORDER BY updated_at DESC")
    fun observeAllActive(): Flow<List<PdfFileEntity>>

    @Query("SELECT * FROM pdf_files WHERE deleted_at IS NULL AND is_secure = 0 AND is_encrypted = 0 AND last_opened_at IS NOT NULL ORDER BY last_opened_at DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<PdfFileEntity>>

    @Query("SELECT * FROM pdf_files WHERE deleted_at IS NULL AND is_secure = 0 AND is_encrypted = 0 AND is_favorite = 1 ORDER BY updated_at DESC")
    fun observeFavorites(): Flow<List<PdfFileEntity>>

    @Query("SELECT * FROM pdf_files WHERE deleted_at IS NOT NULL ORDER BY deleted_at DESC")
    fun observeTrash(): Flow<List<PdfFileEntity>>

    @Query("SELECT * FROM pdf_files WHERE deleted_at IS NULL AND (is_secure = 1 OR is_encrypted = 1) ORDER BY updated_at DESC")
    fun observeEncrypted(): Flow<List<PdfFileEntity>>

    @Query(
        """
        SELECT * FROM pdf_files
        WHERE deleted_at IS NULL AND is_secure = 0 AND is_encrypted = 0
          AND (title LIKE '%' || :query || '%' OR extracted_text LIKE '%' || :query || '%')
        ORDER BY updated_at DESC
        """
    )
    fun search(query: String): Flow<List<PdfFileEntity>>

    @Query("SELECT * FROM pdf_files WHERE id = :id")
    fun observeById(id: String): Flow<PdfFileEntity?>

    @Query("SELECT * FROM pdf_files WHERE id = :id")
    suspend fun getById(id: String): PdfFileEntity?

    @Query("SELECT * FROM pdf_files WHERE drive_id = :driveId LIMIT 1")
    suspend fun getByDriveId(driveId: String): PdfFileEntity?

    @Query("SELECT * FROM pdf_files WHERE deleted_at IS NULL")
    suspend fun getAllActiveSnapshot(): List<PdfFileEntity>

    @Query("SELECT * FROM pdf_files WHERE deleted_at IS NOT NULL")
    suspend fun getTrashSnapshot(): List<PdfFileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PdfFileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<PdfFileEntity>)

    @Update
    suspend fun update(entity: PdfFileEntity)

    @Query("DELETE FROM pdf_files WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE pdf_files SET folder_id = NULL WHERE folder_id = :folderId")
    suspend fun clearFolderAssignment(folderId: String)

    @Query(
        """
        SELECT * FROM pdf_files
        WHERE deleted_at IS NULL AND is_secure = 0 AND is_encrypted = 0 AND content_hash = :contentHash
        LIMIT 1
        """
    )
    suspend fun findActiveByContentHash(contentHash: String): PdfFileEntity?

    @Query(
        """
        SELECT * FROM pdf_files
        WHERE deleted_at IS NULL AND is_secure = 0 AND is_encrypted = 0
          AND ((:folderId IS NULL AND folder_id IS NULL) OR folder_id = :folderId)
          AND LOWER(title) = LOWER(:title)
        LIMIT 1
        """
    )
    suspend fun findActiveByTitleInFolder(title: String, folderId: String?): PdfFileEntity?

    @Query(
        """
        UPDATE pdf_files
        SET deleted_at = :deletedAt, updated_at = :deletedAt, folder_id = NULL
        WHERE folder_id = :folderId AND deleted_at IS NULL
        """
    )
    suspend fun moveFolderFilesToTrash(folderId: String, deletedAt: Long)
}
