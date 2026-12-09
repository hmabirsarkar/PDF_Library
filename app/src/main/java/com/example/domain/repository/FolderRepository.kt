package com.example.domain.repository

import com.example.domain.model.AppResult
import com.example.domain.model.Folder
import kotlinx.coroutines.flow.Flow

/**
 * Contract for hierarchical folder CRUD operations.
 */
interface FolderRepository {
    fun observeFolders(parentId: String?): Flow<List<Folder>>
    fun observeAllFolders(): Flow<List<Folder>>
    suspend fun createFolder(name: String, parentId: String? = null): AppResult<Folder>
    suspend fun renameFolder(folderId: String, newName: String): AppResult<Unit>
    suspend fun moveFolder(folderId: String, newParentId: String?): AppResult<Unit>
    suspend fun deleteFolder(folderId: String): AppResult<Unit>
    suspend fun ensurePersonalDocumentsFolder(): AppResult<Folder>
}
