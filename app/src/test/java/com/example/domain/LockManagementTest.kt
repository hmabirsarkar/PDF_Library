package com.example.domain

import com.example.domain.model.AppFailure
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppResult
import com.example.domain.model.AppSettings
import com.example.domain.model.AutoLockTimeout
import com.example.domain.model.DriveQuotaResult
import com.example.domain.model.PdfFile
import com.example.domain.model.SortOrder
import com.example.domain.model.StorageBreakdownResult
import com.example.domain.model.StorageStats
import com.example.domain.model.ThemeMode
import com.example.domain.model.ViewMode
import com.example.domain.repository.PdfRepository
import com.example.domain.repository.SecurityRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.usecase.ManageLockUseCase
import com.example.engine.PinHasher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for salted PBKDF2 [PinHasher] and [ManageLockUseCase] rules:
 * - PIN 4-6 digit validation & salted hash verification
 * - Last-unlock-method warning check
 * - 5 wrong attempts triggering 30-second lockout
 * - App-wide auto-lock background elapsed evaluation
 * - Forgot PIN vault reset requiring exact "RESET" word
 */
class LockManagementTest {

    @Test
    fun `PinHasher produces salted distinct hashes and verifies correctly`() {
        val hasher = PinHasher()
        val salt1 = hasher.generateSalt()
        val salt2 = hasher.generateSalt()
        val hash1 = hasher.hashPin("1234", salt1)
        val hash2 = hasher.hashPin("1234", salt2)

        assertNotEquals(hash1, hash2)
        assertNotEquals("1234", hash1)
        assertTrue(hasher.verifyPin("1234", salt1, hash1))
        assertFalse(hasher.verifyPin("4321", salt1, hash1))
    }

    @Test
    fun `enablePin enforces 4 to 6 numeric digits and confirmation match`() = runBlocking {
        val securityRepo = FakeSecurityRepository()
        val settingsRepo = FakeSettingsRepository()
        val pdfRepo = FakePdfRepository()
        val useCase = ManageLockUseCase(securityRepo, settingsRepo, pdfRepo)

        assertTrue(useCase.enablePin("123", "123") is AppResult.Error)
        assertTrue(useCase.enablePin("1234567", "1234567") is AppResult.Error)
        assertTrue(useCase.enablePin("1234", "1235") is AppResult.Error)

        val ok = useCase.enablePin("2580", "2580")
        assertTrue(ok is AppResult.Success)
        assertTrue(settingsRepo.current.pinEnabled)
    }

    @Test
    fun `5 wrong PIN attempts triggers 30s lockout`() = runBlocking {
        val securityRepo = FakeSecurityRepository()
        val settingsRepo = FakeSettingsRepository()
        val pdfRepo = FakePdfRepository()
        val useCase = ManageLockUseCase(securityRepo, settingsRepo, pdfRepo)

        useCase.enablePin("2580", "2580")

        val baseTime = 1_000_000L
        for (attempt in 1..4) {
            val outcome = useCase.verifyPinAttempt("0000", nowMillis = baseTime + attempt)
            assertTrue(outcome is ManageLockUseCase.PinVerifyOutcome.WrongAttempt)
        }
        val fifth = useCase.verifyPinAttempt("0000", nowMillis = baseTime + 5)
        assertTrue(fifth is ManageLockUseCase.PinVerifyOutcome.LockedOut)
        assertEquals(30, (fifth as ManageLockUseCase.PinVerifyOutcome.LockedOut).remainingSeconds)

        // Even correct PIN is rejected while locked out
        val duringLockout = useCase.verifyPinAttempt("2580", nowMillis = baseTime + 10_000L)
        assertTrue(duringLockout is ManageLockUseCase.PinVerifyOutcome.LockedOut)

        // After 30s passes, correct PIN unlocks
        val afterLockout = useCase.verifyPinAttempt("2580", nowMillis = baseTime + 31_000L)
        assertTrue(afterLockout is ManageLockUseCase.PinVerifyOutcome.Success)
    }

    @Test
    fun `isDisablingLastUnlockMethod detects disabling last active method`() {
        val useCase = ManageLockUseCase(FakeSecurityRepository(), FakeSettingsRepository(), FakePdfRepository())

        val bothOn = AppSettings(biometricEnabled = true, pinEnabled = true)
        assertFalse(useCase.isDisablingLastUnlockMethod(bothOn, turningOffBiometric = true))
        assertFalse(useCase.isDisablingLastUnlockMethod(bothOn, turningOffPin = true))

        val bioOnly = AppSettings(biometricEnabled = true, pinEnabled = false)
        assertTrue(useCase.isDisablingLastUnlockMethod(bioOnly, turningOffBiometric = true))

        val pinOnly = AppSettings(biometricEnabled = false, pinEnabled = true)
        assertTrue(useCase.isDisablingLastUnlockMethod(pinOnly, turningOffPin = true))
    }

    @Test
    fun `shouldLockAfterBackground respects Immediately, 1 minute, and 5 minutes`() {
        val useCase = ManageLockUseCase(FakeSecurityRepository(), FakeSettingsRepository(), FakePdfRepository())

        val immediateSettings = AppSettings(
            appLockEnabled = true,
            pinEnabled = true,
            autoLockTimeout = AutoLockTimeout.IMMEDIATELY
        )
        assertTrue(useCase.shouldLockAfterBackground(immediateSettings, 1000L, 1000L))

        val oneMinSettings = immediateSettings.copy(autoLockTimeout = AutoLockTimeout.ONE_MINUTE)
        assertFalse(useCase.shouldLockAfterBackground(oneMinSettings, 1000L, 60_999L))
        assertTrue(useCase.shouldLockAfterBackground(oneMinSettings, 1000L, 61_000L))

        val fiveMinSettings = immediateSettings.copy(autoLockTimeout = AutoLockTimeout.FIVE_MINUTES)
        assertFalse(useCase.shouldLockAfterBackground(fiveMinSettings, 1000L, 300_999L))
        assertTrue(useCase.shouldLockAfterBackground(fiveMinSettings, 1000L, 301_000L))

        // App lock off -> never locks app-wide
        val disabledAppLock = immediateSettings.copy(appLockEnabled = false)
        assertFalse(useCase.shouldLockAfterBackground(disabledAppLock, 1000L, 500_000L))
    }

    @Test
    fun `resetVaultAndClearPin wipes Secure Folder and PIN only with exact RESET confirmation`() = runBlocking {
        val securityRepo = FakeSecurityRepository()
        val settingsRepo = FakeSettingsRepository()
        val pdfRepo = FakePdfRepository()
        val useCase = ManageLockUseCase(securityRepo, settingsRepo, pdfRepo)

        useCase.enablePin("9999", "9999")
        settingsRepo.setAppLockEnabled(true)

        val wrongWord = useCase.resetVaultAndClearPin("delete")
        assertTrue(wrongWord is AppResult.Error)
        assertFalse(pdfRepo.secureCleared)

        val validReset = useCase.resetVaultAndClearPin("RESET")
        assertTrue(validReset is AppResult.Success)
        assertTrue(pdfRepo.secureCleared)
        assertFalse(settingsRepo.current.pinEnabled)
        assertFalse(settingsRepo.current.appLockEnabled)
    }

    @Test
    fun `validateGoogleOwnerForReset enforces Drive owner account email matching`() = runBlocking {
        val useCase = ManageLockUseCase(FakeSecurityRepository(), FakeSettingsRepository(), FakePdfRepository())

        assertTrue(useCase.validateGoogleOwnerForReset("Owner@Gmail.com", "owner@gmail.com"))
        assertFalse(useCase.validateGoogleOwnerForReset("owner@gmail.com", "intruder@gmail.com"))
        assertFalse(useCase.validateGoogleOwnerForReset("owner@gmail.com", "   "))
        assertTrue(useCase.validateGoogleOwnerForReset(null, "firstuser@gmail.com"))

        val pdfRepo = FakePdfRepository()
        val unverifiedReset = useCase.resetVaultAndClearPin("RESET", googleOwnerVerified = false)
        assertTrue(unverifiedReset is AppResult.Error)
        assertFalse(pdfRepo.secureCleared)
    }

    private class FakeSecurityRepository : SecurityRepository {
        private val hasher = PinHasher()
        private var salt: String? = null
        private var hash: String? = null
        private val failed = MutableStateFlow(0)
        private val lockoutUntil = MutableStateFlow(0L)

        override fun hasPinConfigured(): Flow<Boolean> = MutableStateFlow(hash != null)
        override fun observeFailedAttempts(): Flow<Int> = failed
        override fun observeLockoutUntilMillis(): Flow<Long> = lockoutUntil

        override suspend fun savePin(pin: String): AppResult<Unit> {
            val s = hasher.generateSalt()
            salt = s
            hash = hasher.hashPin(pin, s)
            failed.value = 0
            lockoutUntil.value = 0L
            return AppResult.Success(Unit)
        }

        override suspend fun verifyPin(pin: String): AppResult<Boolean> {
            val s = salt ?: return AppResult.Success(false)
            val h = hash ?: return AppResult.Success(false)
            return AppResult.Success(hasher.verifyPin(pin, s, h))
        }

        override suspend fun clearPin(): AppResult<Unit> {
            salt = null
            hash = null
            failed.value = 0
            lockoutUntil.value = 0L
            return AppResult.Success(Unit)
        }

        override suspend fun registerFailedAttempt(nowMillis: Long): AppResult<Long> {
            val next = failed.value + 1
            return if (next >= 5) {
                val until = nowMillis + 30_000L
                lockoutUntil.value = until
                failed.value = 0
                AppResult.Success(until)
            } else {
                failed.value = next
                AppResult.Success(0L)
            }
        }

        override suspend fun resetLockout(): AppResult<Unit> {
            failed.value = 0
            lockoutUntil.value = 0L
            return AppResult.Success(Unit)
        }
    }

    private class FakeSettingsRepository : SettingsRepository {
        private val state = MutableStateFlow(AppSettings())
        val current: AppSettings get() = state.value

        override fun observeSettings(): Flow<AppSettings> = state
        override suspend fun setThemeMode(mode: ThemeMode) { state.value = state.value.copy(themeMode = mode) }
        override suspend fun setLanguage(language: AppLanguage) { state.value = state.value.copy(language = language) }
        override suspend fun setCacheLimitBytes(bytes: Long) { state.value = state.value.copy(cacheLimitBytes = bytes) }
        override suspend fun setViewMode(mode: ViewMode) { state.value = state.value.copy(viewMode = mode) }
        override suspend fun setSortOrder(order: SortOrder) { state.value = state.value.copy(sortOrder = order) }
        override suspend fun setWifiOnlySync(enabled: Boolean) { state.value = state.value.copy(wifiOnlySync = enabled) }
        override suspend fun setAutoSyncEnabled(enabled: Boolean) { state.value = state.value.copy(autoSyncEnabled = enabled) }
        override suspend fun setNotificationsEnabled(enabled: Boolean) { state.value = state.value.copy(notificationsEnabled = enabled) }
        override suspend fun setAppLockEnabled(enabled: Boolean) { state.value = state.value.copy(appLockEnabled = enabled) }
        override suspend fun setBiometricEnabled(enabled: Boolean) { state.value = state.value.copy(biometricEnabled = enabled) }
        override suspend fun setPinEnabled(enabled: Boolean) { state.value = state.value.copy(pinEnabled = enabled) }
        override suspend fun setAutoLockTimeout(timeout: AutoLockTimeout) { state.value = state.value.copy(autoLockTimeout = timeout) }
        override suspend fun setOnboardingCompleted(completed: Boolean) { state.value = state.value.copy(onboardingCompleted = completed) }
        override suspend fun setLastSyncAt(timestamp: Long) { state.value = state.value.copy(lastSyncAt = timestamp) }
    }

    private class FakePdfRepository : PdfRepository {
        var secureCleared = false
        override fun observeActivePdfs(folderId: String?): Flow<List<PdfFile>> = flowOf(emptyList())
        override fun observeAllActivePdfs(): Flow<List<PdfFile>> = flowOf(emptyList())
        override fun observeRecentPdfs(limit: Int): Flow<List<PdfFile>> = flowOf(emptyList())
        override fun observeFavorites(): Flow<List<PdfFile>> = flowOf(emptyList())
        override fun observeTrash(): Flow<List<PdfFile>> = flowOf(emptyList())
        override fun observeEncryptedPdfs(): Flow<List<PdfFile>> = flowOf(emptyList())
        override fun searchPdfs(query: String): Flow<List<PdfFile>> = flowOf(emptyList())
        override fun observePdf(fileId: String): Flow<PdfFile?> = flowOf(null)
        override suspend fun getPdf(fileId: String): PdfFile? = null
        override suspend fun importPdfFromUri(
            uriString: String,
            folderId: String?,
            encryptInSecureFolder: Boolean,
            allowDuplicate: Boolean
        ): AppResult<PdfFile> =
            AppResult.Error(AppFailure.Storage("Not implemented"))
        override suspend fun toggleFavorite(fileId: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun setKeepOffline(fileId: String, keepOffline: Boolean): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun moveToFolder(fileId: String, folderId: String?): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun renamePdf(fileId: String, newTitle: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun generateThumbnail(fileId: String): AppResult<String> = AppResult.Error(AppFailure.Storage("Not implemented"))
        override suspend fun moveToTrash(fileId: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun restoreFromTrash(fileId: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun permanentlyDelete(fileId: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun updateReadingProgress(fileId: String, page: Int): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun saveAnnotatedCopy(fileId: String, customTitle: String?): AppResult<PdfFile> =
            AppResult.Error(AppFailure.Storage("Not implemented"))
        override suspend fun ensureReadablePath(fileId: String): AppResult<String> =
            AppResult.Error(AppFailure.Storage("Not implemented"))
        override suspend fun clearEvictableCache(): AppResult<Long> = AppResult.Success(0L)
        override suspend fun enforceCachePolicy(): AppResult<Long> = AppResult.Success(0L)
        override suspend fun autoCachePriorityFiles(): AppResult<Int> = AppResult.Success(0)
        override suspend fun getStorageStats(): AppResult<StorageStats> =
            AppResult.Success(StorageStats(0L, 0L, 0L, 0L, null))
        override suspend fun getStorageBreakdown(): StorageBreakdownResult =
            StorageBreakdownResult.Success(0L, 0L, 0L, 0L, 0L, "0 KB", "0 KB", "0 KB", "0 KB", "0 KB")
        override suspend fun getDriveQuota(): DriveQuotaResult = DriveQuotaResult.NotConnected
        override suspend fun moveOutOfSecureFolder(fileId: String, targetFolderId: String?): AppResult<PdfFile> =
            AppResult.Error(AppFailure.Storage("Not implemented"))
        override suspend fun clearSecureFolder(): AppResult<Unit> {
            secureCleared = true
            return AppResult.Success(Unit)
        }
    }
}
