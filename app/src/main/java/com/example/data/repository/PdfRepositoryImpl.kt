package com.example.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.OpenableColumns
import androidx.work.WorkManager
import com.example.R
import com.example.data.local.dao.AnnotationDao
import com.example.data.local.dao.PdfFileDao
import com.example.data.local.dao.SyncQueueDao
import com.example.data.local.entity.SyncQueueEntity
import com.example.data.local.toDomain
import com.example.data.local.toEntity
import com.example.data.remote.DriveClient
import com.example.data.worker.ThumbnailGeneratorWorker
import com.example.domain.model.AppFailure
import com.example.domain.model.AppResult
import com.example.domain.model.DriveQuotaResult
import com.example.domain.model.PdfFile
import com.example.domain.model.QueueStatus
import com.example.domain.model.StorageBreakdownResult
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
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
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
    private val evictCacheUseCase: EvictCacheUseCase,
    private val workManager: WorkManager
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
        encryptInSecureFolder: Boolean,
        allowDuplicate: Boolean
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

            val contentHash = computeSha256(tempImport)
            if (!encryptInSecureFolder && !allowDuplicate && contentHash != null) {
                val existing = pdfFileDao.findActiveByContentHash(contentHash)
                if (existing != null) {
                    runCatching { tempImport.delete() }
                    return@withContext AppResult.Error(
                        AppFailure.DuplicateFile(
                            existingTitle = existing.title,
                            existingFileId = existing.id,
                            message = context.getString(R.string.duplicate_pdf_message, existing.title)
                        )
                    )
                }
            }

            val sizeBytes = tempImport.length()
            if (sizeBytes <= 0L) {
                runCatching { tempImport.delete() }
                return@withContext AppResult.Error(
                    AppFailure.PdfProcessing(context.getString(R.string.import_failed_corrupted_message))
                )
            }

            val pageCountRes = pdfiumEngine.getPageCount(tempImport)
            if (pageCountRes is AppResult.Error && pageCountRes.failure !is AppFailure.PasswordRequired) {
                runCatching { tempImport.delete() }
                return@withContext AppResult.Error(
                    AppFailure.PdfProcessing(context.getString(R.string.import_failed_corrupted_message))
                )
            }

            val hasPassword = pageCountRes is AppResult.Error &&
                pageCountRes.failure is AppFailure.PasswordRequired
            val pageCount = pageCountRes.getOrNull() ?: 1
            val extractedText = if (!encryptInSecureFolder && !hasPassword) {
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
                thumbnailPath = null,
                sizeBytes = sizeBytes,
                pageCount = pageCount,
                folderId = folderId,
                isFavorite = false,
                isOffline = true,
                isSecure = encryptInSecureFolder,
                isEncrypted = encryptInSecureFolder,
                hasPassword = hasPassword,
                syncState = if (encryptInSecureFolder) SyncState.SYNCED else SyncState.PENDING,
                lastOpenedAt = now,
                lastReadPage = 0,
                contentHash = contentHash,
                extractedText = extractedText,
                createdAt = now,
                updatedAt = now,
                deletedAt = null
            )
            pdfFileDao.upsert(pdfFile.toEntity())

            if (!encryptInSecureFolder) {
                enqueueUploadIfSignedIn(pdfFile.id)
                if (!hasPassword) {
                    ThumbnailGeneratorWorker.enqueue(workManager, pdfFile.id)
                }
            }
            AppResult.Success(pdfFile)
        }.getOrElse {
            AppResult.Error(AppFailure.Storage("Failed importing PDF", it))
        }
    }

    override suspend fun renamePdf(fileId: String, newTitle: String): AppResult<Unit> =
        withContext(Dispatchers.IO) {
            val trimmed = newTitle.trim()
            if (trimmed.isEmpty()) {
                return@withContext AppResult.Error(
                    AppFailure.Storage(context.getString(R.string.file_rename_empty_error))
                )
            }
            val entity = pdfFileDao.getById(fileId)
                ?: return@withContext AppResult.Error(AppFailure.NotFound("PDF not found"))

            val finalTitle = if (trimmed.endsWith(".pdf", ignoreCase = true)) {
                trimmed
            } else {
                "$trimmed.pdf"
            }

            val duplicate = pdfFileDao.findActiveByTitleInFolder(finalTitle, entity.folderId)
            if (duplicate != null && duplicate.id != fileId) {
                return@withContext AppResult.Error(
                    AppFailure.Storage(context.getString(R.string.file_rename_duplicate_error))
                )
            }

            val now = System.currentTimeMillis()
            val oldThumb = entity.thumbnailPath?.let { File(it) }
            val newThumbFile = cacheManager.allocateThumbnailFile(entity.id, now)
            var updatedThumbPath = entity.thumbnailPath
            if (oldThumb != null && oldThumb.exists() && oldThumb.length() > 0L) {
                runCatching {
                    oldThumb.copyTo(newThumbFile, overwrite = true)
                    oldThumb.delete()
                    updatedThumbPath = newThumbFile.absolutePath
                }
            }

            pdfFileDao.update(
                entity.copy(
                    title = finalTitle,
                    thumbnailPath = updatedThumbPath,
                    updatedAt = now
                )
            )
            if (!entity.isSecure && !entity.isEncrypted && !entity.hasPassword) {
                ThumbnailGeneratorWorker.enqueue(workManager, entity.id)
            }
            AppResult.Success(Unit)
        }

    override suspend fun generateThumbnail(fileId: String): AppResult<String> =
        withContext(Dispatchers.IO) {
            val entity = pdfFileDao.getById(fileId)
                ?: return@withContext AppResult.Error(AppFailure.NotFound("PDF not found"))
            if (entity.isSecure || entity.isEncrypted || entity.hasPassword) {
                return@withContext AppResult.Error(
                    AppFailure.PdfProcessing("Thumbnails are not generated for locked PDFs")
                )
            }

            val readableFile = listOfNotNull(entity.localPath, entity.cachePath)
                .map { File(it) }
                .firstOrNull { it.exists() && it.length() > 0L }
                ?: return@withContext AppResult.Error(
                    AppFailure.OfflineUnavailable("No local PDF copy for thumbnail")
                )

            val destFile = cacheManager.allocateThumbnailFile(entity.id, entity.updatedAt)
            when (
                val res = pdfiumEngine.renderAndSavePage1Thumbnail(
                    fileId = entity.id,
                    file = readableFile,
                    updatedAt = entity.updatedAt,
                    destFile = destFile,
                    targetWidthPx = 300
                )
            ) {
                is AppResult.Success -> {
                    if (entity.thumbnailPath != destFile.absolutePath) {
                        pdfFileDao.update(entity.copy(thumbnailPath = destFile.absolutePath))
                    }
                    AppResult.Success(destFile.absolutePath)
                }
                is AppResult.Error -> {
                    if (res.failure is AppFailure.PasswordRequired && !entity.hasPassword) {
                        pdfFileDao.update(entity.copy(hasPassword = true))
                    }
                    res
                }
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
        if (newFav && entity.localPath.isNullOrBlank() && entity.cachePath.isNullOrBlank()) {
            autoCachePriorityFiles()
        }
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
        entity.thumbnailPath?.let { runCatching { File(it).delete() } }
        cacheManager.deleteThumbnailsForFile(fileId)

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
                isSecure = false,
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

            if (entity.isSecure || entity.isEncrypted) {
                var encPath = entity.localPath
                var encFile = encPath?.let { File(it) }
                if (!entity.isEncrypted && entity.isSecure) {
                    val plainSource = listOfNotNull(entity.localPath, entity.cachePath)
                        .map { File(it) }
                        .firstOrNull { it.exists() }
                        ?: return@withContext AppResult.Error(AppFailure.NotFound("Secure PDF file missing"))
                    val targetEncFile = cacheManager.allocateSecureFile(entity.id)
                    runCatching {
                        encryptionHelper.encryptFile(plainSource, targetEncFile)
                        plainSource.delete()
                        pdfFileDao.update(
                            entity.copy(
                                isSecure = true,
                                isEncrypted = true,
                                localPath = targetEncFile.absolutePath,
                                cachePath = null,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    }.getOrElse {
                        return@withContext AppResult.Error(AppFailure.Encryption("Unable to encrypt Secure Folder PDF", it))
                    }
                    encFile = targetEncFile
                    encPath = targetEncFile.absolutePath
                }

                if (encFile == null || !encFile.exists()) {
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
        val protectedCachePaths = active
            .filter { it.isOffline || !it.isSafelyUploaded }
            .mapNotNull { it.cachePath }
            .toSet()

        val freed = cacheManager.clearEvictableFiles(protectedCachePaths)
        for (file in active) {
            val clearCachePath = !file.isOffline && file.isSafelyUploaded && file.cachePath != null
            val clearThumbPath = file.thumbnailPath != null && !File(file.thumbnailPath).exists()
            if (clearCachePath || clearThumbPath) {
                pdfFileDao.update(
                    file.copy(
                        cachePath = if (clearCachePath) null else file.cachePath,
                        thumbnailPath = if (clearThumbPath) null else file.thumbnailPath
                    ).toEntity()
                )
            }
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

    override suspend fun autoCachePriorityFiles(): AppResult<Int> = withContext(Dispatchers.IO) {
        if (!isNetworkAvailable()) return@withContext AppResult.Success(0)
        val account = authRepository.observeAccount().first()
        if (!account.isSignedIn || !account.hasDriveAccess) return@withContext AppResult.Success(0)

        val settings = settingsRepository.observeSettings().first()
        val active = pdfFileDao.getAllActiveSnapshot().map { it.toDomain() }
        val toCache = evictCacheUseCase.selectCandidatesForAutoCache(
            files = active,
            cacheLimitBytes = settings.cacheLimitBytes,
            recentAutoCacheCount = 10
        )

        var cachedCount = 0
        for (file in toCache) {
            val driveId = file.driveId ?: continue
            val cacheFile = cacheManager.allocateCacheFile(file.id)
            if (driveClient.downloadPdf(driveId, cacheFile) is AppResult.Success) {
                val pageCount = pdfiumEngine.getPageCount(cacheFile).getOrNull() ?: file.pageCount
                pdfFileDao.update(
                    file.copy(
                        cachePath = cacheFile.absolutePath,
                        pageCount = pageCount,
                        updatedAt = System.currentTimeMillis()
                    ).toEntity()
                )
                cachedCount++
            }
        }
        enforceCachePolicy()
        AppResult.Success(cachedCount)
    }

    override suspend fun getStorageBreakdown(): StorageBreakdownResult = withContext(Dispatchers.IO) {
        runCatching {
            val allDbFiles = pdfFileDao.getAllActiveSnapshot() + pdfFileDao.getTrashSnapshot()
            val visitedPaths = mutableSetOf<String>()

            // 1. Imported PDFs on this phone (all local PDFs, excluding secure files)
            var imported = cacheManager.directorySizeBytes(cacheManager.importedDir)
            cacheManager.importedDir.walkTopDown().filter { it.isFile }.forEach {
                visitedPaths.add(it.absolutePath)
            }
            for (entity in allDbFiles) {
                if (!entity.isSecure && !entity.isEncrypted) {
                    entity.localPath?.let { path ->
                        val f = File(path)
                        if (f.exists() && f.isFile && visitedPaths.add(f.absolutePath)) {
                            imported += f.length()
                        }
                    }
                }
            }

            // 2. Offline cache (files counted against the cache limit: is_offline or auto-cached in cacheDir)
            var cached = cacheManager.directorySizeBytes(cacheManager.cacheDir)
            cacheManager.cacheDir.walkTopDown().filter { it.isFile }.forEach {
                visitedPaths.add(it.absolutePath)
            }
            for (entity in allDbFiles) {
                if (!entity.isSecure && !entity.isEncrypted) {
                    entity.cachePath?.let { path ->
                        val f = File(path)
                        if (f.exists() && f.isFile && visitedPaths.add(f.absolutePath)) {
                            cached += f.length()
                        }
                    }
                }
            }

            // 3. Secure Folder (encrypted files)
            var secure = cacheManager.directorySizeBytes(cacheManager.secureDir)
            cacheManager.secureDir.walkTopDown().filter { it.isFile }.forEach {
                visitedPaths.add(it.absolutePath)
            }
            for (entity in allDbFiles) {
                if (entity.isSecure || entity.isEncrypted) {
                    entity.localPath?.let { path ->
                        val f = File(path)
                        if (f.exists() && f.isFile && visitedPaths.add(f.absolutePath)) {
                            secure += f.length()
                        }
                    }
                }
            }

            // 4. Thumbnails
            var thumbnails = cacheManager.directorySizeBytes(cacheManager.thumbnailsDir)
            cacheManager.thumbnailsDir.walkTopDown().filter { it.isFile }.forEach {
                visitedPaths.add(it.absolutePath)
            }
            for (entity in allDbFiles) {
                entity.thumbnailPath?.let { path ->
                    val f = File(path)
                    if (f.exists() && f.isFile && visitedPaths.add(f.absolutePath)) {
                        thumbnails += f.length()
                    }
                }
            }

            val total = imported + cached + secure + thumbnails

            val protectedCachePaths = pdfFileDao.getAllActiveSnapshot()
                .map { it.toDomain() }
                .filter { it.isOffline || !it.isSafelyUploaded }
                .mapNotNull { it.cachePath }
                .toSet()

            val evictableCacheDirBytes = cacheManager.cacheDir.listFiles()
                ?.filter { it.isFile && it.absolutePath !in protectedCachePaths }
                ?.sumOf { it.length() } ?: 0L
            val evictableTotal = evictableCacheDirBytes + thumbnails

            StorageBreakdownResult.Success(
                importedBytes = imported,
                offlineCacheBytes = cached,
                secureFolderBytes = secure,
                thumbnailsBytes = thumbnails,
                totalBytes = total,
                importedFormatted = formatBytes(imported),
                offlineCacheFormatted = formatBytes(cached),
                secureFolderFormatted = formatBytes(secure),
                thumbnailsFormatted = formatBytes(thumbnails),
                totalFormatted = formatBytes(total),
                evictableBytes = evictableTotal,
                evictableFormatted = formatBytes(evictableTotal)
            )
        }.getOrElse { error ->
            StorageBreakdownResult.Error(error.localizedMessage ?: "Storage breakdown calculation failed")
        }
    }

    override suspend fun getDriveQuota(): DriveQuotaResult = withContext(Dispatchers.IO) {
        val account = authRepository.observeAccount().first()
        if (!account.isSignedIn || !account.hasDriveAccess) {
            return@withContext DriveQuotaResult.NotConnected
        }
        if (!isNetworkAvailable()) {
            return@withContext DriveQuotaResult.Error("Offline — Drive quota unavailable")
        }
        when (val quotaRes = driveClient.fetchStorageQuota()) {
            is AppResult.Success -> {
                val used = quotaRes.data.first
                val limit = quotaRes.data.second
                DriveQuotaResult.Loaded(
                    usedBytes = used,
                    limitBytes = limit,
                    usedFormatted = formatBytes(used),
                    limitFormatted = limit?.let { formatBytes(it) }
                )
            }
            is AppResult.Error -> DriveQuotaResult.Error(quotaRes.failure.message)
        }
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

    override suspend fun moveOutOfSecureFolder(
        fileId: String,
        targetFolderId: String?
    ): AppResult<PdfFile> = withContext(Dispatchers.IO) {
        runCatching {
            val entity = pdfFileDao.getById(fileId)
                ?: return@withContext AppResult.Error(AppFailure.NotFound("PDF not found"))

            val sourcePath = entity.localPath ?: entity.cachePath
                ?: return@withContext AppResult.Error(AppFailure.NotFound("Secure PDF file missing"))
            val sourceFile = File(sourcePath)
            if (!sourceFile.exists()) {
                return@withContext AppResult.Error(AppFailure.NotFound("Secure PDF missing on disk"))
            }

            val destFile = cacheManager.allocateImportedFile(entity.id)
            if (entity.isEncrypted) {
                encryptionHelper.decryptFileToTemp(sourceFile, destFile)
            } else {
                sourceFile.copyTo(destFile, overwrite = true)
            }
            if (sourceFile.absolutePath != destFile.absolutePath) {
                runCatching { sourceFile.delete() }
            }
            cacheManager.clearSecureTempFiles()
            cacheManager.evictBitmapsForFile(entity.id)

            val pageCountRes = pdfiumEngine.getPageCount(destFile)
            val hasPassword = pageCountRes is AppResult.Error &&
                pageCountRes.failure is AppFailure.PasswordRequired
            val pageCount = pageCountRes.getOrNull() ?: entity.pageCount
            val extractedText = entity.extractedText ?: if (!hasPassword) {
                pdfiumEngine.extractSearchableText(destFile).getOrNull()
            } else {
                null
            }
            val now = System.currentTimeMillis()
            val updated = entity.toDomain().copy(
                localPath = destFile.absolutePath,
                cachePath = null,
                folderId = targetFolderId,
                isOffline = true,
                isSecure = false,
                isEncrypted = false,
                hasPassword = hasPassword,
                pageCount = pageCount,
                extractedText = extractedText,
                syncState = SyncState.PENDING,
                updatedAt = now
            )
            pdfFileDao.update(updated.toEntity())
            enqueueUploadIfSignedIn(updated.id)
            if (!hasPassword) {
                ThumbnailGeneratorWorker.enqueue(workManager, updated.id)
            }
            AppResult.Success(updated)
        }.getOrElse { error ->
            AppResult.Error(AppFailure.Encryption("Failed to move PDF out of Secure Folder", error))
        }
    }

    override suspend fun clearSecureFolder(): AppResult<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val allRows = pdfFileDao.getAllActiveSnapshot() + pdfFileDao.getTrashSnapshot()
            val secureRows = allRows.filter { it.isSecure || it.isEncrypted }
            for (row in secureRows) {
                row.localPath?.let { runCatching { File(it).delete() } }
                row.cachePath?.let { runCatching { File(it).delete() } }
                row.thumbnailPath?.let { runCatching { File(it).delete() } }
                cacheManager.evictBitmapsForFile(row.id)
                pdfFileDao.deleteById(row.id)
            }
            cacheManager.secureDir.listFiles()?.forEach { runCatching { it.delete() } }
            cacheManager.clearSecureTempFiles()
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error(AppFailure.Storage("Failed to clear Secure Folder", it)) }
        )
    }

    private fun computeSha256(file: File): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8192)
        FileInputStream(file).use { fis ->
            var read = fis.read(buffer)
            while (read > 0) {
                digest.update(buffer, 0, read)
                read = fis.read(buffer)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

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

    private fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(java.util.Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(java.util.Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(java.util.Locale.US, "%.2f GB", gb)
    }
}
