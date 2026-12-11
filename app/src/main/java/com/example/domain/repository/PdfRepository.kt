package com.example.domain.repository

import com.example.domain.model.AppResult
import com.example.domain.model.DriveQuotaResult
import com.example.domain.model.PdfFile
import com.example.domain.model.StorageBreakdownResult
import com.example.domain.model.StorageStats
import kotlinx.coroutines.flow.Flow

/**
 * Contract for managing PDF files, offline copies, trash lifecycle, and storage metrics.
 */
interface PdfRepository {
    fun observeActivePdfs(folderId: String?): Flow<List<PdfFile>>
    fun observeAllActivePdfs(): Flow<List<PdfFile>>
    fun observeRecentPdfs(limit: Int = 10): Flow<List<PdfFile>>
    fun observeFavorites(): Flow<List<PdfFile>>
    fun observeTrash(): Flow<List<PdfFile>>
    fun observeEncryptedPdfs(): Flow<List<PdfFile>>
    fun searchPdfs(query: String): Flow<List<PdfFile>>
    fun observePdf(fileId: String): Flow<PdfFile?>
    suspend fun getPdf(fileId: String): PdfFile?

    suspend fun importPdfFromUri(
        uriString: String,
        folderId: String? = null,
        encryptInSecureFolder: Boolean = false,
        allowDuplicate: Boolean = false
    ): AppResult<PdfFile>

    suspend fun renamePdf(fileId: String, newTitle: String): AppResult<Unit>
    suspend fun generateThumbnail(fileId: String): AppResult<String>
    suspend fun toggleFavorite(fileId: String): AppResult<Unit>
    suspend fun setKeepOffline(fileId: String, keepOffline: Boolean): AppResult<Unit>
    suspend fun moveToFolder(fileId: String, folderId: String?): AppResult<Unit>
    suspend fun moveToTrash(fileId: String): AppResult<Unit>
    suspend fun restoreFromTrash(fileId: String): AppResult<Unit>
    suspend fun permanentlyDelete(fileId: String): AppResult<Unit>
    suspend fun updateReadingProgress(fileId: String, page: Int): AppResult<Unit>
    suspend fun saveAnnotatedCopy(fileId: String, customTitle: String? = null): AppResult<PdfFile>
    suspend fun ensureReadablePath(fileId: String): AppResult<String>
    suspend fun clearEvictableCache(): AppResult<Long>
    suspend fun enforceCachePolicy(): AppResult<Long>
    suspend fun autoCachePriorityFiles(): AppResult<Int>
    suspend fun getStorageStats(): AppResult<StorageStats>
    suspend fun getStorageBreakdown(): StorageBreakdownResult
    suspend fun getDriveQuota(): DriveQuotaResult
    suspend fun moveOutOfSecureFolder(fileId: String, targetFolderId: String? = null): AppResult<PdfFile>
    suspend fun clearSecureFolder(): AppResult<Unit>
}
