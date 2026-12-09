package com.example.data.repository

import com.example.data.local.dao.AnnotationDao
import com.example.data.local.dao.BookmarkDao
import com.example.data.local.dao.SyncQueueDao
import com.example.data.local.entity.BookmarkEntity
import com.example.data.local.entity.SyncQueueEntity
import com.example.data.local.toDomain
import com.example.data.local.toEntity
import com.example.domain.model.AppResult
import com.example.domain.model.Bookmark
import com.example.domain.model.PdfAnnotation
import com.example.domain.model.QueueStatus
import com.example.domain.model.SyncOperation
import com.example.domain.model.SyncState
import com.example.domain.repository.AnnotationRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Room-backed implementation of [AnnotationRepository] queueing sidecar syncs on every mutation.
 */
@Singleton
class AnnotationRepositoryImpl @Inject constructor(
    private val annotationDao: AnnotationDao,
    private val bookmarkDao: BookmarkDao,
    private val syncQueueDao: SyncQueueDao
) : AnnotationRepository {

    override fun observeAnnotations(fileId: String): Flow<List<PdfAnnotation>> =
        annotationDao.observeForFile(fileId).map { list -> list.map { it.toDomain() } }

    override fun observeAllAnnotations(): Flow<List<PdfAnnotation>> =
        annotationDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeBookmarks(fileId: String): Flow<List<Bookmark>> =
        bookmarkDao.observeForFile(fileId).map { list -> list.map { it.toDomain() } }

    override fun observeAllBookmarks(): Flow<List<Bookmark>> =
        bookmarkDao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun saveAnnotation(annotation: PdfAnnotation): AppResult<PdfAnnotation> =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val updated = annotation.copy(
                updatedAt = now,
                syncState = SyncState.PENDING
            )
            annotationDao.upsert(updated.toEntity())
            enqueueAnnotationSync(annotation.fileId)
            AppResult.Success(updated)
        }

    override suspend fun deleteAnnotation(annotationId: String): AppResult<Unit> =
        withContext(Dispatchers.IO) {
            val existing = annotationDao.getById(annotationId)
            annotationDao.deleteById(annotationId)
            if (existing != null) {
                enqueueAnnotationSync(existing.fileId)
            }
            AppResult.Success(Unit)
        }

    override suspend fun toggleBookmark(
        fileId: String,
        page: Int,
        label: String
    ): AppResult<Boolean> = withContext(Dispatchers.IO) {
        val existing = bookmarkDao.getByFileAndPage(fileId, page)
        val added = if (existing != null) {
            bookmarkDao.deleteById(existing.id)
            false
        } else {
            bookmarkDao.upsert(
                BookmarkEntity(
                    id = UUID.randomUUID().toString(),
                    fileId = fileId,
                    page = page,
                    label = label,
                    createdAt = System.currentTimeMillis()
                )
            )
            true
        }
        enqueueAnnotationSync(fileId)
        AppResult.Success(added)
    }

    override suspend fun deleteBookmark(bookmarkId: String): AppResult<Unit> =
        withContext(Dispatchers.IO) {
            bookmarkDao.deleteById(bookmarkId)
            AppResult.Success(Unit)
        }

    private suspend fun enqueueAnnotationSync(fileId: String) {
        val existing = syncQueueDao.findByFileAndOperation(
            fileId = fileId,
            operation = SyncOperation.ANNOTATION_UPDATE.name
        )
        if (existing == null) {
            syncQueueDao.upsert(
                SyncQueueEntity(
                    id = UUID.randomUUID().toString(),
                    fileId = fileId,
                    operation = SyncOperation.ANNOTATION_UPDATE.name,
                    status = QueueStatus.PENDING.name,
                    retryCount = 0,
                    nextRetryAt = System.currentTimeMillis(),
                    lastError = null
                )
            )
        } else if (existing.status == QueueStatus.FAILED.name || existing.status == QueueStatus.COMPLETED.name) {
            syncQueueDao.upsert(
                existing.copy(
                    status = QueueStatus.PENDING.name,
                    nextRetryAt = System.currentTimeMillis(),
                    lastError = null
                )
            )
        }
    }
}
