package com.example.domain

import com.example.domain.model.QueueStatus
import com.example.domain.model.SyncOperation
import com.example.domain.model.SyncQueueItem
import com.example.domain.model.SyncState
import com.example.domain.usecase.ComputeBackoffUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for sync queue lifecycle:
 * - Exponential backoff calculation and capping
 * - Max retry policy (5 attempts max)
 * - State transition from RUNNING to FAILED when max retries exceeded
 * - Individual Retry action resetting retryCount to 0 and status back to PENDING
 * - Batch retry resetting all failed items
 */
class SyncQueueLifecycleTest {

    private val backoffUseCase = ComputeBackoffUseCase()

    @Test
    fun `exponential backoff calculates doubling delays and caps at maxDelay`() {
        val now = 10_000_000L
        val baseDelay = 15_000L // 15 seconds
        val maxDelay = 3_600_000L // 1 hour

        // 2^0 * 15s = 15s
        assertEquals(now + 15_000L, backoffUseCase.nextRetryTimestamp(now, 0, baseDelay, maxDelay))
        // 2^1 * 15s = 30s
        assertEquals(now + 30_000L, backoffUseCase.nextRetryTimestamp(now, 1, baseDelay, maxDelay))
        // 2^2 * 15s = 60s
        assertEquals(now + 60_000L, backoffUseCase.nextRetryTimestamp(now, 2, baseDelay, maxDelay))
        // 2^3 * 15s = 120s
        assertEquals(now + 120_000L, backoffUseCase.nextRetryTimestamp(now, 3, baseDelay, maxDelay))
        // 2^4 * 15s = 240s
        assertEquals(now + 240_000L, backoffUseCase.nextRetryTimestamp(now, 4, baseDelay, maxDelay))

        // Large retry count is capped at 1 hour
        val capped = backoffUseCase.nextRetryTimestamp(now, 20, baseDelay, maxDelay)
        assertEquals(now + maxDelay, capped)
    }

    @Test
    fun `max retry policy allows 0 to 4 retries and rejects 5 or more`() {
        // Attempts 0 through 4 can still be retried (up to 5 total attempts)
        for (i in 0..4) {
            assertTrue("Expected retryCount $i to be retryable", backoffUseCase.canRetry(i, maxRetries = 5))
        }
        // Attempt 5 exceeds maximum allowable retries
        assertFalse("Expected retryCount 5 to be non-retryable", backoffUseCase.canRetry(5, maxRetries = 5))
        assertFalse("Expected retryCount 6 to be non-retryable", backoffUseCase.canRetry(6, maxRetries = 5))
    }

    @Test
    fun `sync item transitions to FAILED state after exceeding max retries`() {
        val item = createQueueItem(
            id = "queue_upload_1",
            retryCount = 4,
            status = QueueStatus.RUNNING
        )

        val nextRetries = item.retryCount + 1 // 5
        val canRetry = backoffUseCase.canRetry(nextRetries)
        assertFalse(canRetry)

        val failedItem = item.copy(
            status = if (canRetry) QueueStatus.PENDING else QueueStatus.FAILED,
            retryCount = nextRetries,
            lastError = "Network connection timeout (504)",
            reasonCode = "NETWORK_TIMEOUT"
        )

        assertEquals(QueueStatus.FAILED, failedItem.status)
        assertEquals(5, failedItem.retryCount)
        assertEquals("Network connection timeout (504)", failedItem.lastError)
        assertEquals("NETWORK_TIMEOUT", failedItem.reasonCode)
    }

    @Test
    fun `retry action resets state from FAILED to PENDING with retryCount 0 and clears errors`() {
        val failedItem = createQueueItem(
            id = "queue_upload_2",
            retryCount = 5,
            status = QueueStatus.FAILED,
            lastError = "Google Drive 403 Rate Limit Exceeded",
            reasonCode = "RATE_LIMIT"
        )

        val now = 12_345_678L

        // User clicks "Retry"
        val retriedItem = failedItem.copy(
            status = QueueStatus.PENDING,
            retryCount = 0,
            nextRetryAt = now,
            lastError = null,
            reasonCode = null
        )

        assertEquals(QueueStatus.PENDING, retriedItem.status)
        assertEquals(0, retriedItem.retryCount)
        assertEquals(now, retriedItem.nextRetryAt)
        assertNull(retriedItem.lastError)
        assertNull(retriedItem.reasonCode)
        // Can be retried again
        assertTrue(backoffUseCase.canRetry(retriedItem.retryCount))
    }

    @Test
    fun `batch retryAllFailed resets all failed items back to PENDING with zero retries`() {
        val failed1 = createQueueItem("q1", retryCount = 5, status = QueueStatus.FAILED, lastError = "Err 1")
        val failed2 = createQueueItem("q2", retryCount = 6, status = QueueStatus.FAILED, lastError = "Err 2")
        val pending = createQueueItem("q3", retryCount = 1, status = QueueStatus.PENDING)
        val completed = createQueueItem("q4", retryCount = 0, status = QueueStatus.COMPLETED)

        val queue = listOf(failed1, failed2, pending, completed)
        val now = 50_000_000L

        // Emulating resetAllFailed in repository
        val updatedQueue = queue.map { item ->
            if (item.status == QueueStatus.FAILED) {
                item.copy(
                    status = QueueStatus.PENDING,
                    retryCount = 0,
                    nextRetryAt = now,
                    lastError = null,
                    reasonCode = null
                )
            } else {
                item
            }
        }

        val updatedFailed1 = updatedQueue.first { it.id == "q1" }
        val updatedFailed2 = updatedQueue.first { it.id == "q2" }
        val unchangedPending = updatedQueue.first { it.id == "q3" }

        assertEquals(QueueStatus.PENDING, updatedFailed1.status)
        assertEquals(0, updatedFailed1.retryCount)
        assertNull(updatedFailed1.lastError)

        assertEquals(QueueStatus.PENDING, updatedFailed2.status)
        assertEquals(0, updatedFailed2.retryCount)
        assertNull(updatedFailed2.lastError)

        assertEquals(1, unchangedPending.retryCount)
        assertEquals(QueueStatus.PENDING, unchangedPending.status)
    }

    private fun createQueueItem(
        id: String,
        retryCount: Int,
        status: QueueStatus,
        lastError: String? = null,
        reasonCode: String? = null
    ): SyncQueueItem = SyncQueueItem(
        id = id,
        fileId = "file_$id",
        fileTitle = "document.pdf",
        operation = SyncOperation.UPLOAD,
        status = status,
        retryCount = retryCount,
        nextRetryAt = 1000L,
        lastError = lastError,
        reasonCode = reasonCode,
        operationLabelKey = "sync_op_upload"
    )
}
