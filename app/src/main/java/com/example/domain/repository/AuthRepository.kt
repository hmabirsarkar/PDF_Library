package com.example.domain.repository

import com.example.domain.model.AppResult
import com.example.domain.model.AuthAccount
import kotlinx.coroutines.flow.Flow

/**
 * Contract for Google account session state and encrypted OAuth token management.
 */
interface AuthRepository {
    fun observeAccount(): Flow<AuthAccount>
    suspend fun saveSession(
        email: String,
        displayName: String?,
        photoUrl: String?,
        accessToken: String?,
        connectedSince: Long? = null,
        accountType: String? = null
    ): AppResult<AuthAccount>

    suspend fun updateAccessToken(accessToken: String): AppResult<Unit>
    suspend fun updateAccountType(accountType: String): AppResult<Unit>
    suspend fun getAccessToken(): AppResult<String>
    suspend fun getDriveOwnerEmail(): String?
    suspend fun disconnectDrive(): AppResult<Unit>
    suspend fun signOut(): AppResult<Unit>
}
