package com.example.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.domain.model.AppFailure
import com.example.domain.model.AppResult
import com.example.domain.repository.SecurityRepository
import com.example.engine.PinHasher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * Stores and verifies the salted PBKDF2 PIN hash and 5-attempt lockout state in DataStore.
 */
@Singleton
class SecurityRepositoryImpl @Inject constructor(
    @Named("security_datastore") private val dataStore: DataStore<Preferences>,
    private val pinHasher: PinHasher
) : SecurityRepository {

    override fun hasPinConfigured(): Flow<Boolean> = dataStore.data.map { prefs ->
        !prefs[KEY_PIN_HASH].isNullOrBlank() && !prefs[KEY_PIN_SALT].isNullOrBlank()
    }

    override fun observeFailedAttempts(): Flow<Int> = dataStore.data.map { prefs ->
        prefs[KEY_FAILED_ATTEMPTS] ?: 0
    }

    override fun observeLockoutUntilMillis(): Flow<Long> = dataStore.data.map { prefs ->
        prefs[KEY_LOCKOUT_UNTIL] ?: 0L
    }

    override suspend fun savePin(pin: String): AppResult<Unit> {
        if (pin.length !in 4..6 || !pin.all(Char::isDigit)) {
            return AppResult.Error(AppFailure.Encryption("PIN must be 4 to 6 digits"))
        }
        return runCatching {
            val salt = pinHasher.generateSalt()
            val hash = pinHasher.hashPin(pin, salt)
            dataStore.edit {
                it[KEY_PIN_SALT] = salt
                it[KEY_PIN_HASH] = hash
                it[KEY_FAILED_ATTEMPTS] = 0
                it[KEY_LOCKOUT_UNTIL] = 0L
            }
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error(AppFailure.Encryption("Failed to save PIN", it)) }
        )
    }

    override suspend fun verifyPin(pin: String): AppResult<Boolean> {
        return runCatching {
            val prefs = dataStore.data.first()
            val salt = prefs[KEY_PIN_SALT] ?: return AppResult.Success(false)
            val hash = prefs[KEY_PIN_HASH] ?: return AppResult.Success(false)
            pinHasher.verifyPin(pin, salt, hash)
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
                it[KEY_FAILED_ATTEMPTS] = 0
                it[KEY_LOCKOUT_UNTIL] = 0L
            }
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error(AppFailure.Encryption("Failed to clear PIN", it)) }
        )
    }

    override suspend fun registerFailedAttempt(nowMillis: Long): AppResult<Long> {
        return runCatching {
            var newLockoutUntil = 0L
            dataStore.edit { prefs ->
                val currentAttempts = (prefs[KEY_FAILED_ATTEMPTS] ?: 0) + 1
                if (currentAttempts >= MAX_ATTEMPTS) {
                    newLockoutUntil = nowMillis + LOCKOUT_DURATION_MS
                    prefs[KEY_LOCKOUT_UNTIL] = newLockoutUntil
                    prefs[KEY_FAILED_ATTEMPTS] = 0
                } else {
                    prefs[KEY_FAILED_ATTEMPTS] = currentAttempts
                }
            }
            newLockoutUntil
        }.fold(
            onSuccess = { AppResult.Success(it) },
            onFailure = { AppResult.Error(AppFailure.Encryption("Failed to record PIN attempt", it)) }
        )
    }

    override suspend fun resetLockout(): AppResult<Unit> {
        return runCatching {
            dataStore.edit {
                it[KEY_FAILED_ATTEMPTS] = 0
                it[KEY_LOCKOUT_UNTIL] = 0L
            }
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error(AppFailure.Encryption("Failed to reset lockout", it)) }
        )
    }

    companion object {
        const val MAX_ATTEMPTS = 5
        const val LOCKOUT_DURATION_MS = 30_000L

        private val KEY_PIN_SALT = stringPreferencesKey("pin_salt")
        private val KEY_PIN_HASH = stringPreferencesKey("pin_hash")
        private val KEY_FAILED_ATTEMPTS = intPreferencesKey("failed_pin_attempts")
        private val KEY_LOCKOUT_UNTIL = longPreferencesKey("lockout_until_millis")
    }
}
