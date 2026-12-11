package com.example.data.repository

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.local.dao.AnnotationDao
import com.example.data.local.dao.BookmarkDao
import com.example.data.local.dao.PdfFileDao
import com.example.data.local.dao.SyncQueueDao
import com.example.data.local.entity.PdfFileEntity
import com.example.data.local.entity.SyncQueueEntity
import com.example.data.local.toDomain
import com.example.data.local.toEntity
import com.example.data.remote.DriveClient
import com.example.data.worker.DriveSyncWorker
import com.example.domain.model.AnnotationBundle
import com.example.domain.model.AppFailure
import com.example.domain.model.AppResult
import com.example.domain.model.QueueStatus
import com.example.domain.model.SyncOperation
import com.example.domain.model.SyncQueueItem
import com.example.domain.model.SyncState
import com.example.domain.repository.AuthRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.repository.SyncRepository
import com.example.domain.usecase.ComputeBackoffUseCase
import com.example.domain.usecase.ResolveAnnotationConflictUseCase
import com.example.engine.CacheManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates Google Drive synchronization, queue retries, remote deletion propagation,
 * and last-write-wins annotation sidecar merges.
 */
@Singleton
class SyncRepositoryImpl @Inject constructor(
    private val syncQueueDao: SyncQueueDao,
    private val pdfFileDao: PdfFileDao,
    private val annotationDao: AnnotationDao,
    private val bookmarkDao: BookmarkDao,
    private val driveClient: DriveClient,
    private val authRepository: AuthRepository,
    private val settingsRepository: SettingsRepository,
    private val cacheManager: CacheManager,
    private val workManager: WorkManager,
    private val resolveConflictUseCase: ResolveAnnotationConflictUseCase,
    private val computeBackoffUseCase: ComputeBackoffUseCase
) : SyncRepository {

    override fun observeQueue(): Flow<List<SyncQueueItem>> =
        syncQueueDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeFailedQueue(): Flow<List<SyncQueueItem>> =
        syncQueueDao.observeFailed().map { list -> list.map { it.toDomain() } }

    override suspend fun enqueueOperation(
        fileId: String,
        operation: SyncOperation
    ): AppResult<Unit> = withContext(Dispatchers.IO) {
        val existing = syncQueueDao.findByFileAndOperation(fileId, operation.name)
        val now = System.currentTimeMillis()
        if (existing == null) {
            syncQueueDao.upsert(
                SyncQueueEntity(
                    id = UUID.randomUUID().toString(),
                    fileId = fileId,
                    operation = operation.name,
                    status = QueueStatus.PENDING.name,
                    retryCount = 0,
                    nextRetryAt = now,
                    lastError = null
                )
            )
        } else {
            syncQueueDao.upsert(
                existing.copy(
                    status = QueueStatus.PENDING.name,
                    nextRetryAt = now,
                    lastError = null
                )
            )
        }
        val settings = settingsRepository.observeSettings().first()
        if (settings.autoSyncEnabled) {
            scheduleSyncWork(settings.wifiOnlySync)
        }
        AppResult.Success(Unit)
    }

    override suspend fun retryItem(queueId: String): AppResult<Unit> = withContext(Dispatchers.IO) {
        val item = syncQueueDao.getById(queueId)
            ?: return@withContext AppResult.Error(AppFailure.NotFound("Queue item not found"))
        syncQueueDao.upsert(
            item.copy(
                status = QueueStatus.PENDING.name,
                retryCount = 0,
                nextRetryAt = System.currentTimeMillis(),
                lastError = null
            )
        )
        val settings = settingsRepository.observeSettings().first()
        scheduleSyncWork(settings.wifiOnlySync)
        AppResult.Success(Unit)
    }

    override suspend fun retryAllFailed(): AppResult<Unit> = withContext(Dispatchers.IO) {
        syncQueueDao.resetAllFailed(System.currentTimeMillis())
        val settings = settingsRepository.observeSettings().first()
        scheduleSyncWork(settings.wifiOnlySync)
        AppResult.Success(Unit)
    }

    override suspend fun runFullSync(): AppResult<Unit> = runFullSyncWithProgress { _, _ -> }

    suspend fun runFullSyncWithProgress(
        onUploadProgress: suspend (fileName: String, percent: Int) -> Unit
    ): AppResult<Unit> = withContext(Dispatchers.IO) {
        val account = authRepository.observeAccount().first()
        if (!account.isSignedIn || !account.hasDriveAccess) {
            return@withContext AppResult.Error(AppFailure.Auth("Sign in to Google Drive to sync"))
        }

        val folderId = when (val folderRes = driveClient.getOrCreateLibraryFolder()) {
            is AppResult.Success -> folderRes.data
            is AppResult.Error -> return@withContext folderRes
        }

        // 1. Process due queue items (UPLOAD, DOWNLOAD, DELETE, ANNOTATION_UPDATE)
        val now = System.currentTimeMillis()
        val dueItems = syncQueueDao.getDueItems(now)
        for (item in dueItems) {
            syncQueueDao.upsert(item.copy(status = QueueStatus.RUNNING.name))
            val opResult = processQueueItem(folderId, item, onUploadProgress)
            when (opResult) {
                is AppResult.Success -> {
                    syncQueueDao.deleteById(item.id)
                }
                is AppResult.Error -> {
                    val nextRetries = item.retryCount + 1
                    val canRetry = computeBackoffUseCase.canRetry(nextRetries)
                    syncQueueDao.upsert(
                        item.copy(
                            status = if (canRetry) QueueStatus.PENDING.name else QueueStatus.FAILED.name,
                            retryCount = nextRetries,
                            nextRetryAt = computeBackoffUseCase.nextRetryTimestamp(now, nextRetries),
                            lastError = opResult.failure.message
                        )
                    )
                    if (item.operation == SyncOperation.UPLOAD.name) {
                        pdfFileDao.getById(item.fileId)?.let { pdf ->
                            pdfFileDao.update(
                                pdf.copy(
                                    syncState = if (canRetry) SyncState.PENDING.name else SyncState.FAILED.name
                                )
                            )
                        }
                    }
                }
            }
        }

        // 2. Reconcile Drive files -> detect deletions from Drive and import new remote PDFs
        val remoteFiles = when (val listRes = driveClient.listLibraryPdfs(folderId)) {
            is AppResult.Success -> listRes.data
            is AppResult.Error -> return@withContext listRes
        }
        val remoteById = remoteFiles.associateBy { it.id }
        val localActive = pdfFileDao.getAllActiveSnapshot()

        // If a previously synced file no longer exists on Google Drive, remove local copy, thumbnail & DB record
        for (local in localActive) {
            val remoteId = local.driveId ?: continue
            if (local.syncState == SyncState.SYNCED.name && remoteId !in remoteById) {
                local.localPath?.let { runCatching { File(it).delete() } }
                local.cachePath?.let { runCatching { File(it).delete() } }
                local.thumbnailPath?.let { runCatching { File(it).delete() } }
                cacheManager.deleteThumbnailsForFile(local.id)
                pdfFileDao.deleteById(local.id)
            }
        }

        // Insert newly discovered Drive-only PDFs
        for (remote in remoteFiles) {
            val existing = pdfFileDao.getByDriveId(remote.id)
            if (existing == null) {
                val ts = System.currentTimeMillis()
                val newId = remote.appProperties?.get("localFileId") ?: UUID.randomUUID().toString()
                pdfFileDao.upsert(
                    PdfFileEntity(
                        id = newId,
                        title = remote.name,
                        driveId = remote.id,
                        localPath = null,
                        cachePath = null,
                        sizeBytes = remote.size?.toLongOrNull() ?: 0L,
                        pageCount = 1,
                        folderId = null,
                        isFavorite = false,
                        isOffline = false,
                        isEncrypted = false,
                        syncState = SyncState.SYNCED.name,
                        lastOpenedAt = null,
                        lastReadPage = 0,
                        extractedText = null,
                        createdAt = ts,
                        updatedAt = ts,
                        deletedAt = null
                    )
                )
            }
        }

        // 3. Auto-cache 10 most recent + favorites when online within cacheLimitBytes
        val refreshed = pdfFileDao.getAllActiveSnapshot()
        val autoCacheTargets = (
            refreshed.filter { it.isFavorite } +
                refreshed.sortedByDescending { it.lastOpenedAt ?: 0L }.take(10)
            ).distinctBy { it.id }

        val cacheLimitBytes = settingsRepository.observeSettings().first().cacheLimitBytes
        var currentCacheBytes = refreshed
            .filter { !it.cachePath.isNullOrBlank() && it.deletedAt == null }
            .sumOf { it.sizeBytes }

        for (target in autoCacheTargets) {
            val driveId = target.driveId ?: continue
            val hasFile = target.localPath?.let { File(it).exists() } == true ||
                target.cachePath?.let { File(it).exists() } == true
            if (!hasFile && target.deletedAt == null && !target.isEncrypted && !target.isSecure) {
                if (currentCacheBytes + target.sizeBytes <= cacheLimitBytes) {
                    val dest = cacheManager.allocateCacheFile(target.id)
                    if (driveClient.downloadPdf(driveId, dest) is AppResult.Success) {
                        pdfFileDao.update(target.copy(cachePath = dest.absolutePath))
                        currentCacheBytes += target.sizeBytes
                    }
                }
            }
        }

        // 4. Sync annotation sidecars for all synced Drive files
        for (entity in pdfFileDao.getAllActiveSnapshot()) {
            val driveId = entity.driveId ?: continue
            if (!entity.isEncrypted) {
                syncAnnotationsForFile(folderId, entity.id, driveId)
            }
        }

        settingsRepository.setLastSyncAt(System.currentTimeMillis())
        AppResult.Success(Unit)
    }

    private suspend fun processQueueItem(
        folderId: String,
        item: SyncQueueEntity,
        onUploadProgress: suspend (String, Int) -> Unit
    ): AppResult<Unit> {
        return when (SyncOperation.valueOf(item.operation)) {
            SyncOperation.UPLOAD -> {
                val pdf = pdfFileDao.getById(item.fileId) ?: return AppResult.Success(Unit)
                if (pdf.isEncrypted || pdf.deletedAt != null) return AppResult.Success(Unit)
                val path = pdf.localPath ?: pdf.cachePath
                    ?: return AppResult.Error(AppFailure.NotFound("Local PDF missing for upload"))
                val localFile = File(path)
                val uploadRes = driveClient.uploadPdfResumable(
                    folderId = folderId,
                    localFile = localFile,
                    remoteName = pdf.title,
                    localId = pdf.id
                ) { pct ->
                    // Progress forwarded synchronously; notification throttled in worker
                    onUploadProgressNonSuspend(pdf.title, pct, onUploadProgress)
                }
                when (uploadRes) {
                    is AppResult.Success -> {
                        pdfFileDao.update(
                            pdf.copy(
                                driveId = uploadRes.data.id,
                                syncState = SyncState.SYNCED.name,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                        syncAnnotationsForFile(folderId, pdf.id, uploadRes.data.id)
                        AppResult.Success(Unit)
                    }
                    is AppResult.Error -> uploadRes
                }
            }
            SyncOperation.DOWNLOAD -> {
                val pdf = pdfFileDao.getById(item.fileId) ?: return AppResult.Success(Unit)
                val driveId = pdf.driveId ?: return AppResult.Success(Unit)
                val dest = cacheManager.allocateCacheFile(pdf.id)
                driveClient.downloadPdf(driveId, dest).map {
                    pdfFileDao.update(pdf.copy(cachePath = dest.absolutePath))
                }
            }
            SyncOperation.DELETE -> {
                driveClient.deleteFilePermanently(item.fileId)
            }
            SyncOperation.ANNOTATION_UPDATE -> {
                val pdf = pdfFileDao.getById(item.fileId) ?: return AppResult.Success(Unit)
                val driveId = pdf.driveId ?: return AppResult.Success(Unit)
                syncAnnotationsForFile(folderId, pdf.id, driveId)
            }
        }
    }

    private fun onUploadProgressNonSuspend(
        name: String,
        percent: Int,
        callback: suspend (String, Int) -> Unit
    ) {
        kotlinx.coroutines.runBlocking {
            callback(name, percent)
        }
    }

    private suspend fun syncAnnotationsForFile(
        folderId: String,
        localFileId: String,
        driveFileId: String
    ): AppResult<Unit> {
        val localAnnotations = annotationDao.getForFileSnapshot(localFileId).map { it.toDomain() }
        val localBookmarks = bookmarkDao.getForFileSnapshot(localFileId).map { it.toDomain() }

        val remoteBundle = when (
            val remoteRes = driveClient.fetchAnnotationSidecar(folderId, driveFileId, localFileId)
        ) {
            is AppResult.Success -> remoteRes.data
            is AppResult.Error -> return remoteRes
        }

        val merged = resolveConflictUseCase.merge(
            fileId = localFileId,
            localAnnotations = localAnnotations,
            localBookmarks = localBookmarks,
            remoteBundle = remoteBundle
        )

        if (merged.hasRemoteUpdatesToPersist) {
            annotationDao.upsertAll(merged.annotations.map { it.toEntity() })
            bookmarkDao.upsertAll(merged.bookmarks.map { it.toEntity() })
        }

        if (merged.hasLocalChangesToPush) {
            val bundle = AnnotationBundle(
                fileId = localFileId,
                annotations = merged.annotations,
                bookmarks = merged.bookmarks,
                updatedAt = System.currentTimeMillis()
            )
            val pushRes = driveClient.uploadAnnotationSidecar(folderId, driveFileId, bundle)
            if (pushRes is AppResult.Error) return pushRes
        }

        annotationDao.markAllSyncState(localFileId, SyncState.SYNCED.name)
        return AppResult.Success(Unit)
    }

    override fun scheduleSyncWork(wifiOnly: Boolean) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<DriveSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(
            DriveSyncWorker.WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request
        )
    }
}
