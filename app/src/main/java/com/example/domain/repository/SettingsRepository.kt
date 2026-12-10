package com.example.domain.repository

import com.example.domain.model.AppLanguage
import com.example.domain.model.AppSettings
import com.example.domain.model.AutoLockTimeout
import com.example.domain.model.SortOrder
import com.example.domain.model.ThemeMode
import com.example.domain.model.ViewMode
import kotlinx.coroutines.flow.Flow

/**
 * Contract for persisting user preferences.
 */
interface SettingsRepository {
    fun observeSettings(): Flow<AppSettings>
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setLanguage(language: AppLanguage)
    suspend fun setCacheLimitBytes(bytes: Long)
    suspend fun setViewMode(mode: ViewMode)
    suspend fun setSortOrder(order: SortOrder)
    suspend fun setWifiOnlySync(enabled: Boolean)
    suspend fun setAutoSyncEnabled(enabled: Boolean)
    suspend fun setNotificationsEnabled(enabled: Boolean)
    suspend fun setAppLockEnabled(enabled: Boolean)
    suspend fun setBiometricEnabled(enabled: Boolean)
    suspend fun setPinEnabled(enabled: Boolean)
    suspend fun setAutoLockTimeout(timeout: AutoLockTimeout)
    suspend fun setOnboardingCompleted(completed: Boolean)
    suspend fun setLastSyncAt(timestamp: Long)
}
