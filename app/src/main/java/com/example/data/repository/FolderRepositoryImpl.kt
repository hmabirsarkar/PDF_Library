package com.example.data.repository

import com.example.data.local.dao.FolderDao
import com.example.data.local.dao.PdfFileDao
import com.example.data.local.entity.FolderEntity
import com.example.data.local.toDomain
import com.example.domain.model.AppFailure
import com.example.domain.model.AppResult
import com.example.domain.model.Folder
import com.example.domain.repository.FolderRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Room-backed implementation of [FolderRepository] supporting nested folders and Personal Documents.
 */
@Singleton
class FolderRepositoryImpl @Inject constructor(
    private val folderDao: FolderDao,
    private val pdfFileDao: PdfFileDao
) : FolderRepository {

    override fun observeFolders(parentId: String?): Flow<List<Folder>> =
        folderDao.observeByParent(parentId).map { list -> list.map { it.toDomain() } }

    override fun observeAllFolders(): Flow<List<Folder>> =
        folderDao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun createFolder(name: String, parentId: String?): AppResult<Folder> =
        withContext(Dispatchers.IO) {
            val trimmed = name.trim()
            if (trimmed.isEmpty()) {
                return@withContext AppResult.Error(AppFailure.Storage("Folder name cannot be empty"))
            }
            val entity = FolderEntity(
                id = UUID.randomUUID().toString(),
                name = trimmed,
                parentId = parentId,
                isPersonalCategory = false,
                createdAt = System.currentTimeMillis()
            )
            folderDao.upsert(entity)
            AppResult.Success(entity.toDomain())
        }

    override suspend fun renameFolder(folderId: String, newName: String): AppResult<Unit> =
        withContext(Dispatchers.IO) {
            val trimmed = newName.trim()
            if (trimmed.isEmpty()) {
                return@withContext AppResult.Error(AppFailure.Storage("Folder name cannot be empty"))
            }
            val existing = folderDao.getById(folderId)
                ?: return@withContext AppResult.Error(AppFailure.NotFound("Folder not found"))
            if (existing.isPersonalCategory) {
                return@withContext AppResult.Error(AppFailure.Storage("Personal Documents folder cannot be renamed"))
            }
            folderDao.rename(folderId, trimmed)
            AppResult.Success(Unit)
        }

    override suspend fun moveFolder(folderId: String, newParentId: String?): AppResult<Unit> =
        withContext(Dispatchers.IO) {
            if (folderId == newParentId) {
                return@withContext AppResult.Error(AppFailure.Storage("Cannot move a folder inside itself"))
            }
            folderDao.move(folderId, newParentId)
            AppResult.Success(Unit)
        }

    override suspend fun deleteFolder(folderId: String): AppResult<Unit> =
        withContext(Dispatchers.IO) {
            val existing = folderDao.getById(folderId)
                ?: return@withContext AppResult.Error(AppFailure.NotFound("Folder not found"))
            if (existing.isPersonalCategory) {
                return@withContext AppResult.Error(AppFailure.Storage("Personal Documents folder cannot be deleted"))
            }
            deleteRecursively(folderId)
            AppResult.Success(Unit)
        }

    private suspend fun deleteRecursively(folderId: String) {
        val children = folderDao.getChildren(folderId)
        for (child in children) {
            deleteRecursively(child.id)
        }
        pdfFileDao.moveFolderFilesToTrash(folderId, System.currentTimeMillis())
        folderDao.deleteById(folderId)
    }

    override suspend fun ensurePersonalDocumentsFolder(): AppResult<Folder> =
        withContext(Dispatchers.IO) {
            val existing = folderDao.getById(Folder.PERSONAL_DOCUMENTS_FOLDER_ID)
            if (existing != null) return@withContext AppResult.Success(existing.toDomain())
            val entity = FolderEntity(
                id = Folder.PERSONAL_DOCUMENTS_FOLDER_ID,
                name = "Personal Documents",
                parentId = null,
                isPersonalCategory = true,
                createdAt = System.currentTimeMillis()
            )
            folderDao.upsert(entity)
            AppResult.Success(entity.toDomain())
        }
}
