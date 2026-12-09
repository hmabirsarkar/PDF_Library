package com.example.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.dao.AnnotationDao
import com.example.data.local.dao.PdfFileDao
import com.example.data.local.dao.SyncQueueDao
import com.example.data.local.entity.SyncQueueEntity
import com.example.data.local.toDomain
import com.example.data.local.toEntity
import com.example.data.remote.DriveClient
import com.example.domain.model.AppFailure
import com.example.domain.model.AppResult
import com.example.domain.model.PdfFile
import com.example.domain.model.QueueStatus
import com.example.domain.model.StorageStats
import com.example.domain.model.SyncOperation
import com.example.domain.model.SyncState
import com.example.domain.repository.AuthRepository
import com.example.domain.repository.PdfRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.usecase.EvictCacheUseCase
import com.example.engine.AnnotationPdfExporter
import com.example.engine.CacheManager
import com.example.engine.KeystoreEncryptionHelper
import com.example.engine.PdfiumEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Room + App-private storage + Drive-backed implementation of [PdfRepository].
 */
@Singleton
class PdfRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val pdfFileDao: PdfFileDao,
    private val annotationDao: AnnotationDao,
    private val syncQueueDao: SyncQueueDao,
    private val cacheManager: CacheManager,
    private val pdfiumEngine: PdfiumEngine,
    private val annotationPdfExporter: AnnotationPdfExporter,
    private val encryptionHelper: KeystoreEncryptionHelper,
    private val driveClient: DriveClient,
    private val authRepository: AuthRepository,
    private val settingsRepository: SettingsRepository,
    private val evictCacheUseCase: EvictCacheUseCase
) : PdfRepository {

    override fun observeActivePdfs(folderId: String?): Flow<List<PdfFile>> =
        pdfFileDao.observeByFolder(folderId).map { list -> list.map { it.toDomain() } }

    override fun observeAllActivePdfs(): Flow<List<PdfFile>> =
        pdfFileDao.observeAllActive().map { list -> list.map { it.toDomain() } }

    override fun observeRecentPdfs(limit: Int): Flow<List<PdfFile>> =
        pdfFileDao.observeRecent(limit).map { list -> list.map { it.toDomain() } }

    override fun observeFavorites(): Flow<List<PdfFile>> =
        pdfFileDao.observeFavorites().map { list -> list.map { it.toDomain() } }

    override fun observeTrash(): Flow<List<PdfFile>> =
        pdfFileDao.observeTrash().map { list -> list.map { it.toDomain() } }

    override fun observeEncryptedPdfs(): Flow<List<PdfFile>> =
        pdfFileDao.observeEncrypted().map { list -> list.map { it.toDomain() } }

    override fun searchPdfs(query: String): Flow<List<PdfFile>> =
        pdfFileDao.search(query.trim()).map { list -> list.map { it.toDomain() } }

    override fun observePdf(fileId: String): Flow<PdfFile?> =
        pdfFileDao.observeById(fileId).map { it?.toDomain() }

    override suspend fun getPdf(fileId: String): PdfFile? =
        pdfFileDao.getById(fileId)?.toDomain()

    override suspend fun importPdfFromUri(
        uriString: String,
        folderId: String?,
        encryptInSecureFolder: Boolean
    ): AppResult<PdfFile> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(uriString)
            val id = UUID.randomUUID().toString()
            val title = resolveDisplayName(uri) ?: "Document_${System.currentTimeMillis()}.pdf"
            val tempImport = cacheManager.allocateImportedFile("${id}_raw")

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempImport).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext AppResult.Error(
                AppFailure.Storage("Unable to read selected PDF from device storage")
            )

            val sizeBytes = tempImport.length()
            val pageCount = pdfiumEngine.getPageCount(tempImport).getOrNull() ?: 1
            val extractedText = if (!encryptInSecureFolder) {
                pdfiumEngine.extractSearchableText(tempImport).getOrNull()
            } else {
                null
            }

            val finalPath: String
            if (encryptInSecureFolder) {
                val encFile = cacheManager.allocateSecureFile(id)
                encryptionHelper.encryptFile(tempImport, encFile)
                tempImport.delete()
                finalPath = encFile.absolutePath
            } else {
                val destFile = cacheManager.allocateImportedFile(id)
                if (!tempImport.renameTo(destFile)) {
                    tempImport.copyTo(destFile, overwrite = true)
                    tempImport.delete()
                }
                finalPath = destFile.absolutePath
            }

            val now = System.currentTimeMillis()
            val pdfFile = PdfFile(
                id = id,
                title = title,
                driveId = null,
                localPath = finalPath,
                cachePath = null,
                sizeBytes = sizeBytes,
                pageCount = pageCount,
                folderId = folderId,
                isFavorite = false,
                isOffline = true,
                isEncrypted = encryptInSecureFolder,
                syncState = if (encryptInSecureFolder) SyncState.SYNCED else SyncState.PENDING,
                lastOpenedAt = now,
                lastReadPage = 0,
                extractedText = extractedText,
                createdAt = now,
                updatedAt = now,
                deletedAt = null
            )
            pdfFileDao.upsert(pdfFile.toEntity())

            if (!encryptInSecureFolder) {
                enqueueUploadIfSignedIn(pdfFile.id)
            }
            AppResult.Success(pdfFile)
        }.getOrElse {
            AppResult.Error(AppFailure.Storage("Failed importing PDF", it))
        }
    }

    private suspend fun enqueueUploadIfSignedIn(fileId: String) {
        val existing = syncQueueDao.findByFileAndOperation(fileId, SyncOperation.UPLOAD.name)
        if (existing == null) {
            syncQueueDao.upsert(
                SyncQueueEntity(
                    id = UUID.randomUUID().toString(),
                    fileId = fileId,
                    operation = SyncOperation.UPLOAD.name,
                    status = QueueStatus.PENDING.name,
                    retryCount = 0,
                    nextRetryAt = System.currentTimeMillis(),
                    lastError = null
                )
            )
        }
    }

    override suspend fun toggleFavorite(fileId: String): AppResult<Unit> = withContext(Dispatchers.IO) {
        val entity = pdfFileDao.getById(fileId)
            ?: return@withContext AppResult.Error(AppFailure.NotFound("PDF not found"))
        val newFav = !entity.isFavorite
        pdfFileDao.update(
            entity.copy(
                isFavorite = newFav,
                isOffline = entity.isOffline || newFav,
                updatedAt = System.currentTimeMillis()
            )
        )
        AppResult.Success(Unit)
    }

    override suspend fun setKeepOffline(fileId: String, keepOffline: Boolean): AppResult<Unit> =
        withContext(Dispatchers.IO) {
            val entity = pdfFileDao.getById(fileId)
                ?: return@withContext AppResult.Error(AppFailure.NotFound("PDF not found"))
            pdfFileDao.update(
                entity.copy(isOffline = keepOffline, updatedAt = System.currentTimeMillis())
            )
            if (keepOffline && entity.localPath.isNullOrBlank() && entity.cachePath.isNullOrBlank()) {
                val driveId = entity.driveId
                if (!driveId.isNullOrBlank() && isNetworkAvailable()) {
                    val dest = cacheManager.allocateCacheFile(entity.id)
                    if (driveClient.downloadPdf(driveId, dest) is AppResult.Success) {
                        pdfFileDao.update(
                            entity.copy(
                                isOffline = true,
                                cachePath = dest.absolutePath,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    }
                }
            }
            enforceCachePolicy()
            AppResult.Success(Unit)
        }

    override suspend fun moveToFolder(fileId: String, folderId: String?): AppResult<Unit> =
        withContext(Dispatchers.IO) {
            val entity = pdfFileDao.getById(fileId)
                ?: return@withContext AppResult.Error(AppFailure.NotFound("PDF not found"))
            pdfFileDao.update(entity.copy(folderId = folderId, updatedAt = System.currentTimeMillis()))
            AppResult.Success(Unit)
        }

    override suspend fun moveToTrash(fileId: String): AppResult<Unit> = withContext(Dispatchers.IO) {
        val entity = pdfFileDao.getById(fileId)
            ?: return@withContext AppResult.Error(AppFailure.NotFound("PDF not found"))
        val now = System.currentTimeMillis()
        pdfFileDao.update(entity.copy(deletedAt = now, updatedAt = now))
        AppResult.Success(Unit)
    }

    override suspend fun restoreFromTrash(fileId: String): AppResult<Unit> = withContext(Dispatchers.IO) {
        val entity = pdfFileDao.getById(fileId)
            ?: return@withContext AppResult.Error(AppFailure.NotFound("PDF not found"))
        pdfFileDao.update(entity.copy(deletedAt = null, updatedAt = System.currentTimeMillis()))
        AppResult.Success(Unit)
    }

    override suspend fun permanentlyDelete(fileId: String): AppResult<Unit> = withContext(Dispatchers.IO) {
        val entity = pdfFileDao.getById(fileId)
            ?: return@withContext AppResult.Error(AppFailure.NotFound("PDF not found"))
        entity.localPath?.let { runCatching { File(it).delete() } }
        entity.cachePath?.let { runCatching { File(it).delete() } }
        cacheManager.evictBitmapsForFile(fileId)

        if (!entity.driveId.isNullOrBlank()) {
            val deleteRes = driveClient.deleteFilePermanently(entity.driveId)
            if (deleteRes is AppResult.Error) {
                syncQueueDao.upsert(
                    SyncQueueEntity(
                        id = UUID.randomUUID().toString(),
                        fileId = entity.driveId,
                        operation = SyncOperation.DELETE.name,
                        status = QueueStatus.PENDING.name,
                        retryCount = 0,
                        nextRetryAt = System.currentTimeMillis(),
                        lastError = deleteRes.failure.message
                    )
                )
            }
        }
        pdfFileDao.deleteById(fileId)
        AppResult.Success(Unit)
    }

    override suspend fun updateReadingProgress(fileId: String, page: Int): AppResult<Unit> =
        withContext(Dispatchers.IO) {
            val entity = pdfFileDao.getById(fileId)
                ?: return@withContext AppResult.Error(AppFailure.NotFound("PDF not found"))
            val now = System.currentTimeMillis()
            pdfFileDao.update(
                entity.copy(
                    lastReadPage = page.coerceAtLeast(0),
                    lastOpenedAt = now,
                    updatedAt = now
                )
            )
            AppResult.Success(Unit)
        }

    override suspend fun saveAnnotatedCopy(fileId: String, customTitle: String?): AppResult<PdfFile> =
        withContext(Dispatchers.IO) {
            val sourcePath = when (val pathRes = ensureReadablePath(fileId)) {
                is AppResult.Success -> pathRes.data
                is AppResult.Error -> return@withContext pathRes
            }
            val sourceEntity = pdfFileDao.getById(fileId)
                ?: return@withContext AppResult.Error(AppFailure.NotFound("Source PDF missing"))
            val annotations = annotationDao.getForFileSnapshot(fileId).map { it.toDomain() }

            val newId = UUID.randomUUID().toString()
            val baseName = sourceEntity.title.removeSuffix(".pdf").removeSuffix(".PDF")
            val newTitle = customTitle?.takeIf { it.isNotBlank() } ?: "${baseName}_annotated.pdf"
            val destFile = cacheManager.allocateImportedFile(newId)

            val exportResult = annotationPdfExporter.exportAnnotatedCopy(
                sourceFile = File(sourcePath),
                destinationFile = destFile,
                annotations = annotations
            )
            if (exportResult is AppResult.Error) {
                return@withContext exportResult
            }

            val now = System.currentTimeMillis()
            val newPdf = PdfFile(
                id = newId,
                title = newTitle,
                driveId = null,
                localPath = destFile.absolutePath,
                cachePath = null,
                sizeBytes = destFile.length(),
                pageCount = sourceEntity.pageCount,
                folderId = sourceEntity.folderId,
                isFavorite = false,
                isOffline = true,
                isEncrypted = false,
                syncState = SyncState.PENDING,
                lastOpenedAt = now,
                lastReadPage = sourceEntity.lastReadPage,
                extractedText = sourceEntity.extractedText,
                createdAt = now,
                updatedAt = now,
                deletedAt = null
            )
            pdfFileDao.upsert(newPdf.toEntity())
            enqueueUploadIfSignedIn(newId)
            AppResult.Success(newPdf)
        }

    override suspend fun ensureReadablePath(fileId: String): AppResult<String> =
        withContext(Dispatchers.IO) {
            val entity = pdfFileDao.getById(fileId)
                ?: return@withContext AppResult.Error(AppFailure.NotFound("PDF record not found"))

            if (entity.isEncrypted) {
                val encPath = entity.localPath
                    ?: return@withContext AppResult.Error(AppFailure.NotFound("Encrypted PDF file missing"))
                val encFile = File(encPath)
                if (!encFile.exists()) {
                    return@withContext AppResult.Error(AppFailure.NotFound("Encrypted PDF missing on disk"))
                }
                val temp = cacheManager.allocateSecureTempFile(entity.id)
                return@withContext runCatching {
                    encryptionHelper.decryptFileToTemp(encFile, temp)
                    AppResult.Success(temp.absolutePath)
                }.getOrElse {
                    AppResult.Error(AppFailure.Encryption("Unable to decrypt Secure Folder PDF", it))
                }
            }

            entity.localPath?.let { path ->
                if (File(path).exists()) return@withContext AppResult.Success(path)
            }
            entity.cachePath?.let { path ->
                if (File(path).exists()) return@withContext AppResult.Success(path)
            }

            val driveId = entity.driveId
            if (driveId.isNullOrBlank()) {
                return@withContext AppResult.Error(
                    AppFailure.OfflineUnavailable("This file is not available offline.")
                )
            }
            if (!isNetworkAvailable()) {
                return@withContext AppResult.Error(
                    AppFailure.OfflineUnavailable("This file is not available offline.")
                )
            }

            val cacheFile = cacheManager.allocateCacheFile(entity.id)
            return@withContext when (val downloadRes = driveClient.downloadPdf(driveId, cacheFile)) {
                is AppResult.Success -> {
                    val pageCount = pdfiumEngine.getPageCount(cacheFile).getOrNull() ?: entity.pageCount
                    val text = entity.extractedText ?: pdfiumEngine.extractSearchableText(cacheFile).getOrNull()
                    pdfFileDao.update(
                        entity.copy(
                            cachePath = cacheFile.absolutePath,
                            pageCount = pageCount,
                            extractedText = text,
                            lastOpenedAt = System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    enforceCachePolicy()
                    AppResult.Success(cacheFile.absolutePath)
                }
                is AppResult.Error -> AppResult.Error(downloadRes.failure)
            }
        }

    override suspend fun clearEvictableCache(): AppResult<Long> = withContext(Dispatchers.IO) {
        val active = pdfFileDao.getAllActiveSnapshot().map { it.toDomain() }
        var freed = 0L
        for (file in active) {
            val cache = file.cachePath?.let { File(it) } ?: continue
            // Never delete local-only files not safely uploaded to Drive
            if (!file.isSafelyUploaded || file.isOffline) continue
            if (cache.exists()) {
                freed += cache.length()
                cache.delete()
            }
            pdfFileDao.update(file.copy(cachePath = null).toEntity())
        }
        AppResult.Success(freed)
    }

    override suspend fun enforceCachePolicy(): AppResult<Long> = withContext(Dispatchers.IO) {
        val settings = settingsRepository.observeSettings().first()
        val active = pdfFileDao.getAllActiveSnapshot().map { it.toDomain() }
        val candidates = evictCacheUseCase.selectCandidatesForEviction(
            files = active,
            cacheLimitBytes = settings.cacheLimitBytes
        )
        var freed = 0L
        for (candidate in candidates) {
            val path = candidate.cachePath ?: continue
            val f = File(path)
            if (f.exists()) {
                freed += f.length()
                f.delete()
            }
            pdfFileDao.update(candidate.copy(cachePath = null).toEntity())
        }
        AppResult.Success(freed)
    }

    override suspend fun getStorageStats(): AppResult<StorageStats> = withContext(Dispatchers.IO) {
        val imported = cacheManager.directorySizeBytes(cacheManager.importedDir)
        val cached = cacheManager.directorySizeBytes(cacheManager.cacheDir)
        val encrypted = cacheManager.directorySizeBytes(cacheManager.secureDir)

        val account = authRepository.observeAccount().first()
        var driveUsed = 0L
        var driveLimit: Long? = null
        if (account.isSignedIn && account.hasDriveAccess && isNetworkAvailable()) {
            val quotaRes = driveClient.fetchStorageQuota()
            if (quotaRes is AppResult.Success) {
                driveUsed = quotaRes.data.first
                driveLimit = quotaRes.data.second
            }
        } else {
            // Estimate Drive usage from synced records when offline
            driveUsed = pdfFileDao.getAllActiveSnapshot()
                .filter { !it.driveId.isNullOrBlank() }
                .sumOf { it.sizeBytes }
        }
        AppResult.Success(
            StorageStats(
                localImportedBytes = imported,
                localCacheBytes = cached,
                encryptedSecureBytes = encrypted,
                driveUsageBytes = driveUsed,
                driveLimitBytes = driveLimit
            )
        )
    }

    private fun resolveDisplayName(uri: Uri): String? {
        val cursor = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        return cursor?.use {
            if (it.moveToFirst()) {
                val idx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) it.getString(idx) else null
            } else {
                null
            }
        }
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
