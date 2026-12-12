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
import com.example.data.worker.PeriodicSyncWorker
import com.example.domain.model.ActivityLogType
import com.example.domain.model.AnnotationBundle
import com.example.domain.model.AppFailure
import com.example.domain.model.AppResult
import com.example.domain.model.QueueStatus
import com.example.domain.model.SyncOperation
import com.example.domain.model.SyncQueueFilter
import com.example.domain.model.SyncQueueItem
import com.example.domain.model.SyncState
import com.example.domain.repository.ActivityLogRepository
import com.example.domain.repository.AuthRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.repository.SyncRepository
import com.example.domain.usecase.ComputeBackoffUseCase
import com.example.domain.usecase.ResolveAnnotationConflictUseCase
import com.example.engine.CacheManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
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
    private val activityLogRepository: ActivityLogRepository,
    private val cacheManager: CacheManager,
    private val workManager: WorkManager,
    private val resolveConflictUseCase: ResolveAnnotationConflictUseCase,
    private val computeBackoffUseCase: ComputeBackoffUseCase
) : SyncRepository {

    private val _isSyncing = MutableStateFlow(false)
    private val _syncProgress = MutableStateFlow(0 to 0)

    override fun observeIsSyncing(): Flow<Boolean> = _isSyncing.asStateFlow()

    override fun observeSyncProgress(): Flow<Pair<Int, Int>> = _syncProgress.asStateFlow()

    override fun observeQueue(): Flow<List<SyncQueueItem>> =
        combine(syncQueueDao.observeAll(), pdfFileDao.observeAllActive()) { queueList, pdfList ->
            val titleMap = pdfList.associateBy({ it.id }, { it.title })
            queueList.map { it.toDomain(fileTitle = titleMap[it.fileId]) }
        }

    override fun observeQueueWithFilter(filter: SyncQueueFilter): Flow<List<SyncQueueItem>> =
        observeQueue().map { items ->
            when (filter) {
                SyncQueueFilter.ALL -> items
                SyncQueueFilter.PENDING -> items.filter { it.status == QueueStatus.PENDING || it.status == QueueStatus.RUNNING }
                SyncQueueFilter.FAILED -> items.filter { it.status == QueueStatus.FAILED }
                SyncQueueFilter.DONE -> items.filter { it.status == QueueStatus.COMPLETED }
            }
        }

    override fun observeFailedQueue(): Flow<List<SyncQueueItem>> =
        combine(syncQueueDao.observeFailed(), pdfFileDao.observeAllActive()) { queueList, pdfList ->
            val titleMap = pdfList.associateBy({ it.id }, { it.title })
            queueList.map { it.toDomain(fileTitle = titleMap[it.fileId]) }
        }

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
                    lastError = null,
                    reasonCode = null,
                    operationLabelKey = operationToLabelKey(operation)
                )
            )
        } else {
            syncQueueDao.upsert(
                existing.copy(
                    status = QueueStatus.PENDING.name,
                    nextRetryAt = now,
                    lastError = null,
                    reasonCode = null,
                    operationLabelKey = operationToLabelKey(operation)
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
                lastError = null,
                reasonCode = null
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

    override suspend fun cancelSyncWork() {
        workManager.cancelUniqueWork(DriveSyncWorker.WORK_NAME)
        _isSyncing.value = false
    }

    override suspend fun runFullSync(): AppResult<Unit> = runFullSyncWithProgress { _, _ -> }

    suspend fun runFullSyncWithProgress(
        onUploadProgress: suspend (fileName: String, percent: Int) -> Unit
    ): AppResult<Unit> = withContext(Dispatchers.IO) {
        val account = authRepository.observeAccount().first()
        if (!account.isSignedIn || !account.hasDriveAccess) {
            return@withContext AppResult.Error(AppFailure.Auth("Sign in to Google Drive to sync"))
        }

        _isSyncing.value = true
        activityLogRepository.logEvent(ActivityLogType.SYNC_STARTED, "log_sync_started")

        try {
            val folderId = when (val folderRes = driveClient.getOrCreateLibraryFolder()) {
                is AppResult.Success -> folderRes.data
                is AppResult.Error -> {
                    _isSyncing.value = false
                    return@withContext folderRes
                }
            }

            // 1. Process due queue items (UPLOAD, DOWNLOAD, DELETE, ANNOTATION_UPDATE)
            val now = System.currentTimeMillis()
            val dueItems = syncQueueDao.getDueItems(now)
            val totalQueueCount = dueItems.size
            var processedCount = 0
            _syncProgress.value = 0 to totalQueueCount

            for (item in dueItems) {
                syncQueueDao.upsert(item.copy(status = QueueStatus.RUNNING.name))
                val opResult = processQueueItem(folderId, item, onUploadProgress)
                processedCount++
                _syncProgress.value = processedCount to totalQueueCount

                when (opResult) {
                    is AppResult.Success -> {
                        syncQueueDao.deleteById(item.id)
                        if (item.operation == SyncOperation.UPLOAD.name) {
                            activityLogRepository.logEvent(
                                ActivityLogType.UPLOAD_SUCCESS,
                                "log_upload_success",
                                fileId = item.fileId
                            )
                        }
                    }
                    is AppResult.Error -> {
                        val nextRetries = item.retryCount + 1
                        val canRetry = computeBackoffUseCase.canRetry(nextRetries)
                        val reasonCode = classifyFailureReason(opResult.failure)
                        syncQueueDao.upsert(
                            item.copy(
                                status = if (canRetry) QueueStatus.PENDING.name else QueueStatus.FAILED.name,
                                retryCount = nextRetries,
                                nextRetryAt = computeBackoffUseCase.nextRetryTimestamp(now, nextRetries),
                                lastError = opResult.failure.message,
                                reasonCode = reasonCode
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
                            activityLogRepository.logEvent(
                                ActivityLogType.UPLOAD_FAILED,
                                "log_upload_failed",
                                fileId = item.fileId,
                                details = opResult.failure.message
                            )
                        }
                    }
                }
            }

            // 2. Reconcile Drive files -> detect deletions from Drive and import new remote PDFs
            val remoteFiles = when (val listRes = driveClient.listLibraryPdfs(folderId)) {
                is AppResult.Success -> listRes.data
                is AppResult.Error -> {
                    _isSyncing.value = false
                    return@withContext listRes
                }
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
                    activityLogRepository.logEvent(
                        ActivityLogType.DELETION_FROM_DRIVE,
                        "log_deletion_from_drive",
                        fileId = local.id
                    )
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
            activityLogRepository.logEvent(ActivityLogType.SYNC_FINISHED, "log_sync_finished")
            AppResult.Success(Unit)
        } finally {
            _isSyncing.value = false
        }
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

    override fun schedulePeriodicSync(enabled: Boolean, wifiOnly: Boolean) {
        if (enabled) {
            PeriodicSyncWorker.schedule(workManager, wifiOnly)
        } else {
            PeriodicSyncWorker.cancel(workManager)
        }
    }

    private fun operationToLabelKey(op: SyncOperation): String {
        return when (op) {
            SyncOperation.UPLOAD -> "sync_op_upload"
            SyncOperation.DOWNLOAD -> "sync_op_download"
            SyncOperation.DELETE -> "sync_op_delete"
            SyncOperation.ANNOTATION_UPDATE -> "sync_op_annotation"
        }
    }

    private fun classifyFailureReason(failure: AppFailure): String {
        val msg = failure.message.lowercase()
        return when {
            failure is AppFailure.Auth || msg.contains("401") || msg.contains("403") || msg.contains("token") || msg.contains("expired") -> "TOKEN_EXPIRED"
            msg.contains("quota") || msg.contains("storage") || msg.contains("full") -> "DRIVE_STORAGE_FULL"
            msg.contains("offline") || msg.contains("network") || msg.contains("host") || msg.contains("connect") -> "NO_INTERNET"
            msg.contains("not found") || msg.contains("missing") -> "FILE_NOT_FOUND"
            msg.contains("changed") || msg.contains("conflict") -> "FILE_CHANGED_ON_DRIVE"
            else -> "NETWORK_ERROR"
        }
    }
}
