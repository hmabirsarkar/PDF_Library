package com.example.domain

import com.example.domain.model.AppLanguage
import com.example.domain.model.AppSettings
import com.example.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingAndStateTest {

    private class FakeSettingsRepository : SettingsRepository {
        private val state = MutableStateFlow(AppSettings(onboardingCompleted = false, language = AppLanguage.ENGLISH))

        override fun observeSettings(): Flow<AppSettings> = state

        override suspend fun setOnboardingCompleted(completed: Boolean) {
            state.value = state.value.copy(onboardingCompleted = completed)
        }

        override suspend fun setLanguage(language: AppLanguage) {
            state.value = state.value.copy(language = language)
        }

        override suspend fun setThemeMode(mode: com.example.domain.model.ThemeMode) {}
        override suspend fun setCacheLimitBytes(bytes: Long) {}
        override suspend fun setViewMode(mode: com.example.domain.model.ViewMode) {}
        override suspend fun setSortOrder(order: com.example.domain.model.SortOrder) {}
        override suspend fun setWifiOnlySync(enabled: Boolean) {}
        override suspend fun setAutoSyncEnabled(enabled: Boolean) {}
        override suspend fun setNotificationsEnabled(enabled: Boolean) {}
        override suspend fun setAppLockEnabled(enabled: Boolean) {}
        override suspend fun setBiometricEnabled(enabled: Boolean) {}
        override suspend fun setPinEnabled(enabled: Boolean) {}
        override suspend fun setAutoLockTimeout(timeout: com.example.domain.model.AutoLockTimeout) {}
        override suspend fun setLastSyncAt(timestamp: Long) {}
    }

    @Test
    fun `first run defaults to incomplete onboarding and updates when completed`() = runBlocking {
        val repo = FakeSettingsRepository()
        assertFalse(repo.observeSettings().first().onboardingCompleted)

        repo.setOnboardingCompleted(true)
        assertTrue(repo.observeSettings().first().onboardingCompleted)
    }

    @Test
    fun `language selection toggles between English and Bengali`() = runBlocking {
        val repo = FakeSettingsRepository()
        assertEquals(AppLanguage.ENGLISH, repo.observeSettings().first().language)

        repo.setLanguage(AppLanguage.BENGALI)
        assertEquals(AppLanguage.BENGALI, repo.observeSettings().first().language)

        repo.setLanguage(AppLanguage.ENGLISH)
        assertEquals(AppLanguage.ENGLISH, repo.observeSettings().first().language)
    }
}
