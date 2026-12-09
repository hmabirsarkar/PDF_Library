package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.FolderEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for nested library folders.
 */
@Dao
interface FolderDao {
    @Query("SELECT * FROM folders WHERE ((:parentId IS NULL AND parent_id IS NULL) OR parent_id = :parentId) ORDER BY is_personal_category DESC, name ASC")
    fun observeByParent(parentId: String?): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders ORDER BY is_personal_category DESC, name ASC")
    fun observeAll(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE id = :id")
    suspend fun getById(id: String): FolderEntity?

    @Query("SELECT * FROM folders WHERE parent_id = :parentId")
    suspend fun getChildren(parentId: String): List<FolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(folder: FolderEntity)

    @Query("UPDATE folders SET name = :name WHERE id = :folderId")
    suspend fun rename(folderId: String, name: String)

    @Query("UPDATE folders SET parent_id = :parentId WHERE id = :folderId")
    suspend fun move(folderId: String, parentId: String?)

    @Query("DELETE FROM folders WHERE id = :folderId")
    suspend fun deleteById(folderId: String)
}
