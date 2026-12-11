package com.example.domain

import com.example.domain.model.AppFailure
import com.example.domain.model.AppResult
import com.example.domain.model.DriveQuotaResult
import com.example.domain.model.PdfFile
import com.example.domain.model.StorageBreakdownResult
import com.example.domain.model.StorageStats
import com.example.domain.repository.PdfRepository
import com.example.domain.usecase.CacheLimitValidationResult
import com.example.domain.usecase.CacheUnit
import com.example.domain.usecase.GetDriveQuotaUseCase
import com.example.domain.usecase.StorageBreakdownUseCase
import com.example.domain.usecase.ValidateCacheLimitUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying Step 4 storage breakdown single source of truth,
 * Drive about quota states (NotConnected / Loaded / Error), and custom cache limit validation.
 */
class StorageAndQuotaTest {

    @Test
    fun `ValidateCacheLimitUseCase accepts 50 MB to 50 GB and rejects invalid inputs`() {
        val validator = ValidateCacheLimitUseCase()

        assertTrue(validator("", CacheUnit.MB) is CacheLimitValidationResult.Invalid)
        assertTrue(validator("abc", CacheUnit.MB) is CacheLimitValidationResult.Invalid)
        assertTrue(validator("0", CacheUnit.MB) is CacheLimitValidationResult.Invalid)
        assertTrue(validator("-100", CacheUnit.MB) is CacheLimitValidationResult.Invalid)
        assertTrue(validator("49", CacheUnit.MB) is CacheLimitValidationResult.Invalid)
        assertTrue(validator("51", CacheUnit.GB) is CacheLimitValidationResult.Invalid)

        val valid50Mb = validator("50", CacheUnit.MB)
        assertTrue(valid50Mb is CacheLimitValidationResult.Valid)
        assertEquals(50L * 1024L * 1024L, (valid50Mb as CacheLimitValidationResult.Valid).bytes)

        val valid2Gb = validator("2", CacheUnit.GB)
        assertTrue(valid2Gb is CacheLimitValidationResult.Valid)
        assertEquals(2L * 1024L * 1024L * 1024L, (valid2Gb as CacheLimitValidationResult.Valid).bytes)

        val valid50Gb = validator("50", CacheUnit.GB)
        assertTrue(valid50Gb is CacheLimitValidationResult.Valid)
        assertEquals(50L * 1024L * 1024L * 1024L, (valid50Gb as CacheLimitValidationResult.Valid).bytes)
    }

    @Test
    fun `StorageBreakdownUseCase returns sum of four parts and never 0 KB on error`() = runBlocking {
        val successBreakdown = StorageBreakdownResult.Success(
            importedBytes = 10_000L,
            offlineCacheBytes = 20_000L,
            secureFolderBytes = 30_000L,
            thumbnailsBytes = 5_000L,
            totalBytes = 65_000L,
            importedFormatted = "10 KB",
            offlineCacheFormatted = "20 KB",
            secureFolderFormatted = "29 KB",
            thumbnailsFormatted = "5 KB",
            totalFormatted = "63 KB",
            evictableBytes = 15_000L,
            evictableFormatted = "15 KB"
        )
        val repoSuccess = StubPdfRepository(breakdown = successBreakdown, quota = DriveQuotaResult.NotConnected)
        val result = StorageBreakdownUseCase(repoSuccess)()

        assertTrue(result is StorageBreakdownResult.Success)
        val s = result as StorageBreakdownResult.Success
        assertEquals(
            s.importedBytes + s.offlineCacheBytes + s.secureFolderBytes + s.thumbnailsBytes,
            s.totalBytes
        )

        val repoError = StubPdfRepository(
            breakdown = StorageBreakdownResult.Error("Disk read failed"),
            quota = DriveQuotaResult.NotConnected
        )
        val errResult = StorageBreakdownUseCase(repoError)()
        assertTrue(errResult is StorageBreakdownResult.Error)
    }

    @Test
    fun `GetDriveQuotaUseCase returns NotConnected, Loaded, and Error states cleanly`() = runBlocking {
        val notConnected = GetDriveQuotaUseCase(
            StubPdfRepository(
                breakdown = StorageBreakdownResult.Error("unused"),
                quota = DriveQuotaResult.NotConnected
            )
        )()
        assertEquals(DriveQuotaResult.NotConnected, notConnected)

        val loaded = GetDriveQuotaUseCase(
            StubPdfRepository(
                breakdown = StorageBreakdownResult.Error("unused"),
                quota = DriveQuotaResult.Loaded(
                    usedBytes = 120L * 1024L * 1024L,
                    limitBytes = 15L * 1024L * 1024L * 1024L,
                    usedFormatted = "120.0 MB",
                    limitFormatted = "15.00 GB"
                )
            )
        )()
        assertTrue(loaded is DriveQuotaResult.Loaded)
        assertEquals("120.0 MB", (loaded as DriveQuotaResult.Loaded).usedFormatted)
        assertEquals("15.00 GB", loaded.limitFormatted)

        val error = GetDriveQuotaUseCase(
            StubPdfRepository(
                breakdown = StorageBreakdownResult.Error("unused"),
                quota = DriveQuotaResult.Error("Network unavailable")
            )
        )()
        assertTrue(error is DriveQuotaResult.Error)
    }

    private class StubPdfRepository(
        private val breakdown: StorageBreakdownResult,
        private val quota: DriveQuotaResult
    ) : PdfRepository {
        override fun observeActivePdfs(folderId: String?): Flow<List<PdfFile>> = flowOf(emptyList())
        override fun observeAllActivePdfs(): Flow<List<PdfFile>> = flowOf(emptyList())
        override fun observeRecentPdfs(limit: Int): Flow<List<PdfFile>> = flowOf(emptyList())
        override fun observeFavorites(): Flow<List<PdfFile>> = flowOf(emptyList())
        override fun observeTrash(): Flow<List<PdfFile>> = flowOf(emptyList())
        override fun observeEncryptedPdfs(): Flow<List<PdfFile>> = flowOf(emptyList())
        override fun searchPdfs(query: String): Flow<List<PdfFile>> = flowOf(emptyList())
        override fun observePdf(fileId: String): Flow<PdfFile?> = flowOf(null)
        override suspend fun getPdf(fileId: String): PdfFile? = null
        override suspend fun importPdfFromUri(
            uriString: String,
            folderId: String?,
            encryptInSecureFolder: Boolean,
            allowDuplicate: Boolean
        ): AppResult<PdfFile> =
            AppResult.Error(AppFailure.Storage("Unused"))
        override suspend fun toggleFavorite(fileId: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun setKeepOffline(fileId: String, keepOffline: Boolean): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun moveToFolder(fileId: String, folderId: String?): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun renamePdf(fileId: String, newTitle: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun generateThumbnail(fileId: String): AppResult<String> = AppResult.Error(AppFailure.Storage("Unused"))
        override suspend fun moveToTrash(fileId: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun restoreFromTrash(fileId: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun permanentlyDelete(fileId: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun updateReadingProgress(fileId: String, page: Int): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun saveAnnotatedCopy(fileId: String, customTitle: String?): AppResult<PdfFile> =
            AppResult.Error(AppFailure.Storage("Unused"))
        override suspend fun ensureReadablePath(fileId: String): AppResult<String> =
            AppResult.Error(AppFailure.Storage("Unused"))
        override suspend fun clearEvictableCache(): AppResult<Long> = AppResult.Success(0L)
        override suspend fun enforceCachePolicy(): AppResult<Long> = AppResult.Success(0L)
        override suspend fun autoCachePriorityFiles(): AppResult<Int> = AppResult.Success(0)
        override suspend fun getStorageStats(): AppResult<StorageStats> =
            AppResult.Success(StorageStats(0L, 0L, 0L, 0L, null))
        override suspend fun getStorageBreakdown(): StorageBreakdownResult = breakdown
        override suspend fun getDriveQuota(): DriveQuotaResult = quota
        override suspend fun moveOutOfSecureFolder(fileId: String, targetFolderId: String?): AppResult<PdfFile> =
            AppResult.Error(AppFailure.Storage("Unused"))
        override suspend fun clearSecureFolder(): AppResult<Unit> = AppResult.Success(Unit)
    }
}
