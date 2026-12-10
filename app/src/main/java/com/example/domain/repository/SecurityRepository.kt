package com.example.domain.repository

import com.example.domain.model.AppResult
import kotlinx.coroutines.flow.Flow

/**
 * Contract for App Lock PIN hashing and verification.
 */
interface SecurityRepository {
    fun hasPinConfigured(): Flow<Boolean>
    fun observeFailedAttempts(): Flow<Int>
    fun observeLockoutUntilMillis(): Flow<Long>
    suspend fun savePin(pin: String): AppResult<Unit>
    suspend fun verifyPin(pin: String): AppResult<Boolean>
    suspend fun clearPin(): AppResult<Unit>
    suspend fun registerFailedAttempt(nowMillis: Long): AppResult<Long>
    suspend fun resetLockout(): AppResult<Unit>
}
