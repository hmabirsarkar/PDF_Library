package com.example.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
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
            hasDriveAccess = signedIn && hasToken
        )
    }

    override suspend fun saveSession(
        email: String,
        displayName: String?,
        photoUrl: String?,
        accessToken: String?
    ): AppResult<AuthAccount> {
        return runCatching {
            val encryptedToken = accessToken?.takeIf { it.isNotBlank() }?.let {
                encryptionHelper.encryptString(it)
            }
            dataStore.edit { prefs ->
                prefs[KEY_EMAIL] = email
                prefs[KEY_DRIVE_OWNER_EMAIL] = email
                if (displayName != null) prefs[KEY_NAME] = displayName else prefs.remove(KEY_NAME)
                if (photoUrl != null) prefs[KEY_PHOTO] = photoUrl else prefs.remove(KEY_PHOTO)
                prefs[KEY_SIGNED_IN] = true
                if (encryptedToken != null) prefs[KEY_ENC_TOKEN] = encryptedToken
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
            }
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error(AppFailure.Auth("Failed to securely save OAuth token", it)) }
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

    override suspend fun signOut(): AppResult<Unit> {
        return runCatching {
            dataStore.edit { prefs ->
                prefs.remove(KEY_EMAIL)
                prefs.remove(KEY_NAME)
                prefs.remove(KEY_PHOTO)
                prefs.remove(KEY_SIGNED_IN)
                prefs.remove(KEY_ENC_TOKEN)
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
    }
}
