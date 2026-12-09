package com.example.domain

import com.example.domain.model.PdfFile
import com.example.domain.model.SyncState
import com.example.domain.usecase.ComputeBackoffUseCase
import com.example.domain.usecase.PurgeExpiredTrashUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for sync queue retry/backoff policy and 30-day trash expiration logic.
 */
class SyncQueueAndBackoffTest {

    private val backoffUseCase = ComputeBackoffUseCase()
    private val trashPurgeUseCase = PurgeExpiredTrashUseCase()

    @Test
    fun `exponential backoff grows and respects max retries`() {
        val now = 1_000_000L
        assertTrue(backoffUseCase.canRetry(0))
        assertTrue(backoffUseCase.canRetry(4))
        assertFalse(backoffUseCase.canRetry(5))

        val firstRetry = backoffUseCase.nextRetryTimestamp(now, retryCount = 0, baseDelayMillis = 15_000L)
        val secondRetry = backoffUseCase.nextRetryTimestamp(now, retryCount = 1, baseDelayMillis = 15_000L)
        val cappedRetry = backoffUseCase.nextRetryTimestamp(
            now,
            retryCount = 15,
            baseDelayMillis = 15_000L,
            maxDelayMillis = 3_600_000L
        )

        assertEquals(now + 15_000L, firstRetry)
        assertEquals(now + 30_000L, secondRetry)
        assertEquals(now + 3_600_000L, cappedRetry)
    }

    @Test
    fun `trash purge selects only files deleted 30 or more days ago`() {
        val dayMs = 24L * 60L * 60L * 1000L
        val now = 100L * dayMs

        val expired = dummyPdf(id = "expired", deletedAt = now - 31L * dayMs)
        val exactCutoff = dummyPdf(id = "cutoff", deletedAt = now - 30L * dayMs)
        val recent = dummyPdf(id = "recent", deletedAt = now - 5L * dayMs)

        val result = trashPurgeUseCase.findExpiredTrash(listOf(expired, exactCutoff, recent), now)
        assertEquals(listOf("expired", "cutoff"), result.map { it.id })
    }

    private fun dummyPdf(id: String, deletedAt: Long): PdfFile = PdfFile(
        id = id,
        title = "$id.pdf",
        driveId = "drive_$id",
        localPath = null,
        cachePath = null,
        sizeBytes = 1024L,
        pageCount = 1,
        folderId = null,
        isFavorite = false,
        isOffline = false,
        isEncrypted = false,
        syncState = SyncState.SYNCED,
        lastOpenedAt = null,
        lastReadPage = 0,
        createdAt = 1L,
        updatedAt = 1L,
        deletedAt = deletedAt
    )
}
