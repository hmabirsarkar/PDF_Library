package com.example.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppSettings
import com.example.domain.model.ThemeMode
import com.example.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * DataStore-backed implementation of [SettingsRepository].
 */
@Singleton
class SettingsRepositoryImpl @Inject constructor(
    @Named("settings_datastore") private val dataStore: DataStore<Preferences>
) : SettingsRepository {

    override fun observeSettings(): Flow<AppSettings> = dataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[KEY_THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            language = prefs[KEY_LANG]?.let { tag ->
                AppLanguage.entries.firstOrNull { it.tag == tag }
            } ?: AppLanguage.ENGLISH,
            cacheLimitBytes = prefs[KEY_CACHE_LIMIT] ?: DEFAULT_CACHE_LIMIT_BYTES,
            wifiOnlySync = prefs[KEY_WIFI_ONLY] ?: false,
            autoSyncEnabled = prefs[KEY_AUTO_SYNC] ?: true,
            notificationsEnabled = prefs[KEY_NOTIFICATIONS] ?: true,
            appLockEnabled = prefs[KEY_APP_LOCK] ?: false,
            onboardingCompleted = prefs[KEY_ONBOARDING] ?: false,
            lastSyncAt = prefs[KEY_LAST_SYNC]
        )
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[KEY_THEME] = mode.name }
    }

    override suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { it[KEY_LANG] = language.tag }
    }

    override suspend fun setCacheLimitBytes(bytes: Long) {
        dataStore.edit { it[KEY_CACHE_LIMIT] = bytes.coerceAtLeast(50L * 1024L * 1024L) }
    }

    override suspend fun setWifiOnlySync(enabled: Boolean) {
        dataStore.edit { it[KEY_WIFI_ONLY] = enabled }
    }

    override suspend fun setAutoSyncEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_AUTO_SYNC] = enabled }
    }

    override suspend fun setNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_NOTIFICATIONS] = enabled }
    }

    override suspend fun setAppLockEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_APP_LOCK] = enabled }
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[KEY_ONBOARDING] = completed }
    }

    override suspend fun setLastSyncAt(timestamp: Long) {
        dataStore.edit { it[KEY_LAST_SYNC] = timestamp }
    }

    companion object {
        private const val DEFAULT_CACHE_LIMIT_BYTES = 500L * 1024L * 1024L
        private val KEY_THEME = stringPreferencesKey("theme_mode")
        private val KEY_LANG = stringPreferencesKey("app_language")
        private val KEY_CACHE_LIMIT = longPreferencesKey("cache_limit_bytes")
        private val KEY_WIFI_ONLY = booleanPreferencesKey("wifi_only_sync")
        private val KEY_AUTO_SYNC = booleanPreferencesKey("auto_sync_enabled")
        private val KEY_NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        private val KEY_APP_LOCK = booleanPreferencesKey("app_lock_enabled")
        private val KEY_ONBOARDING = booleanPreferencesKey("onboarding_completed")
        private val KEY_LAST_SYNC = longPreferencesKey("last_sync_at")
    }
}
