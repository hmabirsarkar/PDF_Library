package com.example.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.domain.model.AppFailure
import com.example.domain.model.AppResult
import com.example.domain.model.AuthAccount
import com.example.domain.repository.AuthRepository
import com.example.engine.KeystoreEncryptionHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * Stores signed-in Google account metadata and AES-256-GCM encrypted OAuth access tokens.
 * Tokens are never logged.
 */
@Singleton
class AuthRepositoryImpl @Inject constructor(
    @Named("auth_datastore") private val dataStore: DataStore<Preferences>,
    private val encryptionHelper: KeystoreEncryptionHelper
) : AuthRepository {

    override fun observeAccount(): Flow<AuthAccount> = dataStore.data.map { prefs ->
        val signedIn = prefs[KEY_SIGNED_IN] ?: false
        val hasToken = !prefs[KEY_ENC_TOKEN].isNullOrBlank()
        AuthAccount(
            email = prefs[KEY_EMAIL],
            displayName = prefs[KEY_NAME],
            photoUrl = prefs[KEY_PHOTO],
            isSignedIn = signedIn,
            hasDriveAccess = signedIn && hasToken,
            connectedSince = prefs[KEY_CONNECTED_SINCE],
            accountType = prefs[KEY_ACCOUNT_TYPE],
            lastSignInAt = prefs[KEY_LAST_SIGNIN_AT]
        )
    }

    override suspend fun saveSession(
        email: String,
        displayName: String?,
        photoUrl: String?,
        accessToken: String?,
        connectedSince: Long?,
        accountType: String?
    ): AppResult<AuthAccount> {
        return runCatching {
            val encryptedToken = accessToken?.takeIf { it.isNotBlank() }?.let {
                encryptionHelper.encryptString(it)
            }
            val now = System.currentTimeMillis()
            dataStore.edit { prefs ->
                prefs[KEY_EMAIL] = email
                prefs[KEY_DRIVE_OWNER_EMAIL] = email
                if (displayName != null) prefs[KEY_NAME] = displayName else prefs.remove(KEY_NAME)
                if (photoUrl != null) prefs[KEY_PHOTO] = photoUrl else prefs.remove(KEY_PHOTO)
                prefs[KEY_SIGNED_IN] = true
                if (encryptedToken != null) prefs[KEY_ENC_TOKEN] = encryptedToken

                val existingConnectedSince = prefs[KEY_CONNECTED_SINCE]
                if (existingConnectedSince == null || existingConnectedSince <= 0L) {
                    prefs[KEY_CONNECTED_SINCE] = connectedSince ?: now
                }
                if (accountType != null) {
                    prefs[KEY_ACCOUNT_TYPE] = accountType
                } else if (!prefs.contains(KEY_ACCOUNT_TYPE)) {
                    val inferredType = if (email.endsWith("@gmail.com", ignoreCase = true) ||
                        email.endsWith("@googlemail.com", ignoreCase = true)
                    ) {
                        "Personal Gmail"
                    } else {
                        "Google Workspace"
                    }
                    prefs[KEY_ACCOUNT_TYPE] = inferredType
                }
                prefs[KEY_LAST_SIGNIN_AT] = now
            }
            observeAccount().first()
        }.fold(
            onSuccess = { AppResult.Success(it) },
            onFailure = { AppResult.Error(AppFailure.Auth("Failed to persist sign-in session", it)) }
        )
    }

    override suspend fun updateAccessToken(accessToken: String): AppResult<Unit> {
        return runCatching {
            val encrypted = encryptionHelper.encryptString(accessToken)
            dataStore.edit { prefs ->
                prefs[KEY_ENC_TOKEN] = encrypted
                val currentEmail = prefs[KEY_EMAIL]
                if (!currentEmail.isNullOrBlank()) {
                    prefs[KEY_DRIVE_OWNER_EMAIL] = currentEmail
                }
                if (!prefs.contains(KEY_CONNECTED_SINCE)) {
                    prefs[KEY_CONNECTED_SINCE] = System.currentTimeMillis()
                }
                prefs[KEY_LAST_SIGNIN_AT] = System.currentTimeMillis()
            }
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error(AppFailure.Auth("Failed to securely save OAuth token", it)) }
        )
    }

    override suspend fun updateAccountType(accountType: String): AppResult<Unit> {
        return runCatching {
            dataStore.edit { prefs ->
                prefs[KEY_ACCOUNT_TYPE] = accountType
            }
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error(AppFailure.Auth("Failed to update account type", it)) }
        )
    }

    override suspend fun getAccessToken(): AppResult<String> {
        return runCatching {
            val prefs = dataStore.data.first()
            val enc = prefs[KEY_ENC_TOKEN]
                ?: return AppResult.Error(AppFailure.Auth("Google Drive is not authorized"))
            encryptionHelper.decryptString(enc)
        }.fold(
            onSuccess = { AppResult.Success(it) },
            onFailure = { AppResult.Error(AppFailure.Auth("Unable to read OAuth token", it)) }
        )
    }

    override suspend fun getDriveOwnerEmail(): String? {
        val prefs = dataStore.data.first()
        return prefs[KEY_EMAIL]?.takeIf { it.isNotBlank() }
            ?: prefs[KEY_DRIVE_OWNER_EMAIL]?.takeIf { it.isNotBlank() }
    }

    override suspend fun disconnectDrive(): AppResult<Unit> {
        return runCatching {
            dataStore.edit { prefs ->
                prefs.remove(KEY_ENC_TOKEN)
            }
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error(AppFailure.Auth("Failed to disconnect Drive", it)) }
        )
    }

    override suspend fun signOut(): AppResult<Unit> {
        return runCatching {
            dataStore.edit { prefs ->
                prefs.remove(KEY_EMAIL)
                prefs.remove(KEY_NAME)
                prefs.remove(KEY_PHOTO)
                prefs.remove(KEY_SIGNED_IN)
                prefs.remove(KEY_ENC_TOKEN)
                prefs.remove(KEY_CONNECTED_SINCE)
                prefs.remove(KEY_ACCOUNT_TYPE)
                prefs.remove(KEY_LAST_SIGNIN_AT)
            }
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error(AppFailure.Auth("Failed to sign out cleanly", it)) }
        )
    }

    companion object {
        private val KEY_EMAIL = stringPreferencesKey("account_email")
        private val KEY_DRIVE_OWNER_EMAIL = stringPreferencesKey("drive_owner_email")
        private val KEY_NAME = stringPreferencesKey("account_name")
        private val KEY_PHOTO = stringPreferencesKey("account_photo")
        private val KEY_SIGNED_IN = booleanPreferencesKey("account_signed_in")
        private val KEY_ENC_TOKEN = stringPreferencesKey("account_enc_token")
        private val KEY_CONNECTED_SINCE = longPreferencesKey("account_connected_since")
        private val KEY_ACCOUNT_TYPE = stringPreferencesKey("account_type")
        private val KEY_LAST_SIGNIN_AT = longPreferencesKey("account_last_signin_at")
    }
}
