package com.example.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.domain.model.AppFailure
import com.example.domain.model.AppResult
import com.example.domain.repository.SecurityRepository
import com.example.engine.KeystoreEncryptionHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * Stores and verifies the salted PBKDF2 App Lock PIN hash in DataStore.
 */
@Singleton
class SecurityRepositoryImpl @Inject constructor(
    @Named("security_datastore") private val dataStore: DataStore<Preferences>,
    private val encryptionHelper: KeystoreEncryptionHelper
) : SecurityRepository {

    override fun hasPinConfigured(): Flow<Boolean> = dataStore.data.map { prefs ->
        !prefs[KEY_PIN_HASH].isNullOrBlank() && !prefs[KEY_PIN_SALT].isNullOrBlank()
    }

    override suspend fun savePin(pin: String): AppResult<Unit> {
        if (pin.length < 4) {
            return AppResult.Error(AppFailure.Encryption("PIN must be at least 4 digits"))
        }
        return runCatching {
            val salt = encryptionHelper.generateSalt()
            val hash = encryptionHelper.hashPin(pin, salt)
            dataStore.edit {
                it[KEY_PIN_SALT] = salt
                it[KEY_PIN_HASH] = hash
            }
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error(AppFailure.Encryption("Failed to save App Lock PIN", it)) }
        )
    }

    override suspend fun verifyPin(pin: String): AppResult<Boolean> {
        return runCatching {
            val prefs = dataStore.data.first()
            val salt = prefs[KEY_PIN_SALT] ?: return AppResult.Success(false)
            val hash = prefs[KEY_PIN_HASH] ?: return AppResult.Success(false)
            encryptionHelper.verifyPin(pin, salt, hash)
        }.fold(
            onSuccess = { AppResult.Success(it) },
            onFailure = { AppResult.Error(AppFailure.Encryption("PIN verification error", it)) }
        )
    }

    override suspend fun clearPin(): AppResult<Unit> {
        return runCatching {
            dataStore.edit {
                it.remove(KEY_PIN_SALT)
                it.remove(KEY_PIN_HASH)
            }
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error(AppFailure.Encryption("Failed to clear PIN", it)) }
        )
    }

    companion object {
        private val KEY_PIN_SALT = stringPreferencesKey("pin_salt")
        private val KEY_PIN_HASH = stringPreferencesKey("pin_hash")
    }
}
