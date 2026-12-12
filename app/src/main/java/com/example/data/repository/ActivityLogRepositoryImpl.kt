package com.example.data.repository

import com.example.data.local.dao.ActivityLogDao
import com.example.data.local.dao.PdfFileDao
import com.example.data.local.entity.ActivityLogEntity
import com.example.data.local.toDomain
import com.example.domain.model.ActivityLogCategoryFilter
import com.example.domain.model.ActivityLogEntry
import com.example.domain.model.ActivityLogType
import com.example.domain.repository.ActivityLogRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ActivityLogRepositoryImpl @Inject constructor(
    private val activityLogDao: ActivityLogDao,
    private val pdfFileDao: PdfFileDao
) : ActivityLogRepository {

    override fun observeRecentLogs(
        sinceTimestamp: Long,
        filter: ActivityLogCategoryFilter
    ): Flow<List<ActivityLogEntry>> {
        return combine(
            activityLogDao.observeRecentLogs(sinceTimestamp),
            pdfFileDao.observeAllActive()
        ) { logs, pdfs ->
            val titleMap = pdfs.associateBy({ it.id }, { it.title })
            logs.map { entity ->
                entity.toDomain(fileTitle = entity.fileId?.let { titleMap[it] })
            }.filter { entry ->
                matchesFilter(entry.type, filter)
            }
        }
    }

    override suspend fun getRecentLogs(sinceTimestamp: Long): List<ActivityLogEntry> =
        withContext(Dispatchers.IO) {
            val logs = activityLogDao.getRecentLogsSnapshot(sinceTimestamp)
            val pdfs = pdfFileDao.getAllActiveSnapshot().associateBy({ it.id }, { it.title })
            logs.map { entity ->
                entity.toDomain(fileTitle = entity.fileId?.let { pdfs[it] })
            }
        }

    override suspend fun logEvent(
        type: ActivityLogType,
        messageKey: String,
        fileId: String?,
        details: String?
    ) = withContext(Dispatchers.IO) {
        val entry = ActivityLogEntity(
            id = UUID.randomUUID().toString(),
            type = type.name,
            messageKey = messageKey,
            fileId = fileId,
            createdAt = System.currentTimeMillis()
        )
        activityLogDao.insert(entry)
    }

    override suspend fun pruneLogsOlderThan(cutoffTimestamp: Long): Int =
        withContext(Dispatchers.IO) {
            activityLogDao.deleteOlderThan(cutoffTimestamp)
        }

    override suspend fun clearAll() = withContext(Dispatchers.IO) {
        activityLogDao.clearAll()
        Unit
    }

    private fun matchesFilter(type: ActivityLogType, filter: ActivityLogCategoryFilter): Boolean {
        return when (filter) {
            ActivityLogCategoryFilter.ALL -> true
            ActivityLogCategoryFilter.SYNC -> type == ActivityLogType.SYNC_STARTED || type == ActivityLogType.SYNC_FINISHED
            ActivityLogCategoryFilter.UPLOADS -> type == ActivityLogType.UPLOAD_SUCCESS || type == ActivityLogType.UPLOAD_FAILED
            ActivityLogCategoryFilter.DELETIONS -> type == ActivityLogType.DELETION_FROM_DRIVE
            ActivityLogCategoryFilter.ACCOUNT -> type == ActivityLogType.SIGN_IN ||
                type == ActivityLogType.SIGN_OUT ||
                type == ActivityLogType.DISCONNECT ||
                type == ActivityLogType.TOKEN_EXPIRED ||
                type == ActivityLogType.CACHE_CLEARED
        }
    }
}
