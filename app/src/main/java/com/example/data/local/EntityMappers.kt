package com.example.data.local

import com.example.data.local.entity.ActivityLogEntity
import com.example.data.local.entity.AnnotationEntity
import com.example.data.local.entity.BookmarkEntity
import com.example.data.local.entity.FolderEntity
import com.example.data.local.entity.PdfFileEntity
import com.example.data.local.entity.SyncQueueEntity
import com.example.domain.model.ActivityLogEntry
import com.example.domain.model.ActivityLogType
import com.example.domain.model.AnnotationType
import com.example.domain.model.Bookmark
import com.example.domain.model.Folder
import com.example.domain.model.NormalizedRect
import com.example.domain.model.PdfAnnotation
import com.example.domain.model.PdfFile
import com.example.domain.model.QueueStatus
import com.example.domain.model.SyncOperation
import com.example.domain.model.SyncQueueItem
import com.example.domain.model.SyncState
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class RectDto(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

private val mapperJson = Json { ignoreUnknownKeys = true }

fun PdfFileEntity.toDomain(): PdfFile = PdfFile(
    id = id,
    title = title,
    driveId = driveId,
    localPath = localPath,
    cachePath = cachePath,
    thumbnailPath = thumbnailPath,
    sizeBytes = sizeBytes,
    pageCount = pageCount,
    folderId = folderId,
    isFavorite = isFavorite,
    isOffline = isOffline,
    isSecure = isSecure,
    isEncrypted = isEncrypted,
    hasPassword = hasPassword,
    syncState = runCatching { SyncState.valueOf(syncState) }.getOrDefault(SyncState.PENDING),
    lastOpenedAt = lastOpenedAt,
    lastReadPage = lastReadPage,
    contentHash = contentHash,
    extractedText = extractedText,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt
)

fun PdfFile.toEntity(): PdfFileEntity = PdfFileEntity(
    id = id,
    title = title,
    driveId = driveId,
    localPath = localPath,
    cachePath = cachePath,
    thumbnailPath = thumbnailPath,
    sizeBytes = sizeBytes,
    pageCount = pageCount,
    folderId = folderId,
    isFavorite = isFavorite,
    isOffline = isOffline,
    isSecure = isSecure,
    isEncrypted = isEncrypted,
    hasPassword = hasPassword,
    syncState = syncState.name,
    lastOpenedAt = lastOpenedAt,
    lastReadPage = lastReadPage,
    contentHash = contentHash,
    extractedText = extractedText,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt
)

fun FolderEntity.toDomain(): Folder = Folder(
    id = id,
    name = name,
    parentId = parentId,
    isPersonalCategory = isPersonalCategory,
    createdAt = createdAt
)

fun Folder.toEntity(): FolderEntity = FolderEntity(
    id = id,
    name = name,
    parentId = parentId,
    isPersonalCategory = isPersonalCategory,
    createdAt = createdAt
)

fun AnnotationEntity.toDomain(): PdfAnnotation {
    val parsedRects = runCatching {
        mapperJson.decodeFromString<List<RectDto>>(rectsJson).map {
            NormalizedRect(it.left, it.top, it.right, it.bottom)
        }
    }.getOrDefault(emptyList())
    return PdfAnnotation(
        id = id,
        fileId = fileId,
        page = page,
        type = runCatching { AnnotationType.valueOf(type) }.getOrDefault(AnnotationType.HIGHLIGHT),
        rects = parsedRects,
        colorArgb = color,
        noteText = noteText,
        createdAt = createdAt,
        updatedAt = updatedAt,
        syncState = runCatching { SyncState.valueOf(syncState) }.getOrDefault(SyncState.PENDING)
    )
}

fun PdfAnnotation.toEntity(): AnnotationEntity {
    val serialized = mapperJson.encodeToString(
        rects.map { RectDto(it.left, it.top, it.right, it.bottom) }
    )
    return AnnotationEntity(
        id = id,
        fileId = fileId,
        page = page,
        type = type.name,
        rectsJson = serialized,
        color = colorArgb,
        noteText = noteText,
        createdAt = createdAt,
        updatedAt = updatedAt,
        syncState = syncState.name
    )
}

fun BookmarkEntity.toDomain(): Bookmark = Bookmark(
    id = id,
    fileId = fileId,
    page = page,
    label = label,
    createdAt = createdAt
)

fun Bookmark.toEntity(): BookmarkEntity = BookmarkEntity(
    id = id,
    fileId = fileId,
    page = page,
    label = label,
    createdAt = createdAt
)

fun SyncQueueEntity.toDomain(fileTitle: String? = null): SyncQueueItem = SyncQueueItem(
    id = id,
    fileId = fileId,
    operation = runCatching { SyncOperation.valueOf(operation) }.getOrDefault(SyncOperation.UPLOAD),
    status = runCatching { QueueStatus.valueOf(status) }.getOrDefault(QueueStatus.PENDING),
    retryCount = retryCount,
    nextRetryAt = nextRetryAt,
    lastError = lastError,
    reasonCode = reasonCode,
    operationLabelKey = operationLabelKey,
    fileTitle = fileTitle
)

fun SyncQueueItem.toEntity(): SyncQueueEntity = SyncQueueEntity(
    id = id,
    fileId = fileId,
    operation = operation.name,
    status = status.name,
    retryCount = retryCount,
    nextRetryAt = nextRetryAt,
    lastError = lastError,
    reasonCode = reasonCode,
    operationLabelKey = operationLabelKey
)

fun ActivityLogEntity.toDomain(fileTitle: String? = null): ActivityLogEntry = ActivityLogEntry(
    id = id,
    type = runCatching { ActivityLogType.valueOf(type) }.getOrDefault(ActivityLogType.SYNC_FINISHED),
    messageKey = messageKey,
    fileId = fileId,
    fileTitle = fileTitle,
    createdAt = createdAt
)

fun ActivityLogEntry.toEntity(): ActivityLogEntity = ActivityLogEntity(
    id = id,
    type = type.name,
    messageKey = messageKey,
    fileId = fileId,
    createdAt = createdAt
)
