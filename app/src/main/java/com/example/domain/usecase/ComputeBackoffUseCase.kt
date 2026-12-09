package com.example.domain.usecase

import javax.inject.Inject
import kotlin.math.min
import kotlin.math.pow

/**
 * Calculates exponential backoff delays and retry eligibility for failed sync queue items.
 */
class ComputeBackoffUseCase @Inject constructor() {

    fun canRetry(retryCount: Int, maxRetries: Int = DEFAULT_MAX_RETRIES): Boolean {
        return retryCount < maxRetries
    }

    fun nextRetryTimestamp(
        nowMillis: Long,
        retryCount: Int,
        baseDelayMillis: Long = DEFAULT_BASE_DELAY_MS,
        maxDelayMillis: Long = DEFAULT_MAX_DELAY_MS
    ): Long {
        val factor = 2.0.pow(retryCount.coerceAtLeast(0).toDouble()).toLong()
        val delay = min(baseDelayMillis * factor, maxDelayMillis)
        return nowMillis + delay
    }

    companion object {
        const val DEFAULT_MAX_RETRIES = 5
        const val DEFAULT_BASE_DELAY_MS = 15_000L
        const val DEFAULT_MAX_DELAY_MS = 3_600_000L
    }
}
