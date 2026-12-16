package com.example.domain

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.data.preferences.SecurityRepositoryImpl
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
import com.example.domain.repository.SettingsRepository
import com.example.domain.usecase.ManageLockUseCase
import com.example.engine.PinHasher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Unit and Robolectric tests verifying:
 * - PIN salted PBKDF2 hash & verification
 * - 5 wrong attempts trigger 30-second lockout
 * - Lockout state SURVIVES app restart / process recreation via DataStore persistence
 * - Lockout expires after 30 seconds and allows unlocking
 * - Last-unlock-method warning is flagged when attempting to disable the only active method
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LockoutRestartTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()
    private val testScope = TestScope(testDispatcher)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `PIN hash and verification produces distinct salted hashes and verifies accurately`() {
        val pinHasher = PinHasher()
        val salt1 = pinHasher.generateSalt()
        val salt2 = pinHasher.generateSalt()

        val hash1 = pinHasher.hashPin("4826", salt1)
        val hash2 = pinHasher.hashPin("4826", salt2)

        // Salting guarantees hashes differ even for identical PIN
        assertNotEquals(hash1, hash2)
        assertNotEquals("4826", hash1)

        // Correct PIN + salt verifies
        assertTrue(pinHasher.verifyPin("4826", salt1, hash1))
        // Wrong PIN fails
        assertFalse(pinHasher.verifyPin("0000", salt1, hash1))
        assertFalse(pinHasher.verifyPin("4827", salt1, hash1))
        // Mismatched salt fails
        assertFalse(pinHasher.verifyPin("4826", salt2, hash1))
    }

    @Test
    fun `5 wrong attempts trigger 30s lockout and lockout state survives restart`() = runTest(testDispatcher) {
        val prefsFile = File(tempFolder.root, "security_prefs_test.preferences_pb")
        val pinHasher = PinHasher()

        // 1. First app session: initialize repository and save PIN "7788"
        val session1Job = kotlinx.coroutines.SupervisorJob()
        val session1Scope = kotlinx.coroutines.CoroutineScope(testDispatcher + session1Job)
        val dataStore1 = PreferenceDataStoreFactory.create(
            scope = session1Scope,
            produceFile = { prefsFile }
        )
        val securityRepo1 = SecurityRepositoryImpl(dataStore1, pinHasher)
        val settingsRepo = FakeSettingsRepository()
        val pdfRepo = FakePdfRepository()

        val saveRes = securityRepo1.savePin("7788")
        assertTrue(saveRes is AppResult.Success)
        settingsRepo.setPinEnabled(true)
        settingsRepo.setAppLockEnabled(true)

        val useCase1 = ManageLockUseCase(securityRepo1, settingsRepo, pdfRepo)
        val baseTime = 1_000_000L

        // 4 wrong attempts
        for (i in 1..4) {
            val outcome = useCase1.verifyPinAttempt("1234", nowMillis = baseTime + i)
            assertTrue("Attempt $i should be WrongAttempt", outcome is ManageLockUseCase.PinVerifyOutcome.WrongAttempt)
            assertEquals(0L, (outcome as ManageLockUseCase.PinVerifyOutcome.WrongAttempt).lockoutUntilMillis)
        }

        // 5th wrong attempt triggers 30s lockout
        val fifthOutcome = useCase1.verifyPinAttempt("1234", nowMillis = baseTime + 5)
        assertTrue("5th attempt should trigger LockedOut", fifthOutcome is ManageLockUseCase.PinVerifyOutcome.LockedOut)
        val lockedOut = fifthOutcome as ManageLockUseCase.PinVerifyOutcome.LockedOut
        assertEquals(30, lockedOut.remainingSeconds)

        val persistedLockoutUntil = securityRepo1.observeLockoutUntilMillis().first()
        assertEquals(baseTime + 5 + 30_000L, persistedLockoutUntil)

        // 2. SIMULATE APP TERMINATION: Cancel session 1 scope
        session1Scope.cancel()

        // 3. SIMULATE APP RESTART: Instantiate new session 2 from the same disk file
        val session2Job = kotlinx.coroutines.SupervisorJob()
        val session2Scope = kotlinx.coroutines.CoroutineScope(testDispatcher + session2Job)
        val dataStore2 = PreferenceDataStoreFactory.create(
            scope = session2Scope,
            produceFile = { prefsFile }
        )
        val securityRepo2 = SecurityRepositoryImpl(dataStore2, pinHasher)
        val useCase2 = ManageLockUseCase(securityRepo2, settingsRepo, pdfRepo)

        // Verify the restarted repository loaded the persistent lockout timestamp
        val restartedLockoutUntil = securityRepo2.observeLockoutUntilMillis().first()
        assertEquals(persistedLockoutUntil, restartedLockoutUntil)

        // 10 seconds later, still locked out in restarted session
        val duringLockoutRestart = useCase2.verifyPinAttempt("7788", nowMillis = baseTime + 10_005L)
        assertTrue("Should still be locked out after restart", duringLockoutRestart is ManageLockUseCase.PinVerifyOutcome.LockedOut)
        assertEquals(20, (duringLockoutRestart as ManageLockUseCase.PinVerifyOutcome.LockedOut).remainingSeconds)

        // 31 seconds later, lockout has expired and correct PIN unlocks successfully
        val afterLockoutRestart = useCase2.verifyPinAttempt("7788", nowMillis = baseTime + 35_006L)
        assertTrue("Should unlock successfully after 30s lockout expires", afterLockoutRestart is ManageLockUseCase.PinVerifyOutcome.Success)
        session2Scope.cancel()
    }

    @Test
    fun `warning is triggered when disabling the last remaining unlock method`() {
        val useCase = ManageLockUseCase(
            FakeSecurityRepo(),
            FakeSettingsRepository(),
            FakePdfRepository()
        )

        // Scenario A: Both Biometric and PIN enabled -> turning off one does NOT trigger warning
        val bothEnabled = AppSettings(biometricEnabled = true, pinEnabled = true)
        assertFalse(useCase.isDisablingLastUnlockMethod(bothEnabled, turningOffBiometric = true))
        assertFalse(useCase.isDisablingLastUnlockMethod(bothEnabled, turningOffPin = true))

        // Scenario B: Only Biometric enabled -> turning off Biometric triggers warning
        val biometricOnly = AppSettings(biometricEnabled = true, pinEnabled = false)
        assertTrue(useCase.isDisablingLastUnlockMethod(biometricOnly, turningOffBiometric = true))
        assertFalse(useCase.isDisablingLastUnlockMethod(biometricOnly, turningOffPin = true))

        // Scenario C: Only PIN enabled -> turning off PIN triggers warning
        val pinOnly = AppSettings(biometricEnabled = false, pinEnabled = true)
        assertTrue(useCase.isDisablingLastUnlockMethod(pinOnly, turningOffPin = true))
        assertFalse(useCase.isDisablingLastUnlockMethod(pinOnly, turningOffBiometric = true))
    }

    private class FakeSecurityRepo : com.example.domain.repository.SecurityRepository {
        override fun hasPinConfigured(): Flow<Boolean> = flowOf(true)
        override fun observeFailedAttempts(): Flow<Int> = flowOf(0)
        override fun observeLockoutUntilMillis(): Flow<Long> = flowOf(0L)
        override suspend fun savePin(pin: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun verifyPin(pin: String): AppResult<Boolean> = AppResult.Success(true)
        override suspend fun clearPin(): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun registerFailedAttempt(nowMillis: Long): AppResult<Long> = AppResult.Success(0L)
        override suspend fun resetLockout(): AppResult<Unit> = AppResult.Success(Unit)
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
        ): AppResult<PdfFile> = AppResult.Error(AppFailure.Storage("Unused"))
        override suspend fun toggleFavorite(fileId: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun setKeepOffline(fileId: String, keepOffline: Boolean): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun moveToFolder(fileId: String, folderId: String?): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun renamePdf(fileId: String, newTitle: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun generateThumbnail(fileId: String): AppResult<String> = AppResult.Error(AppFailure.Storage("Unused"))
        override suspend fun moveToTrash(fileId: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun restoreFromTrash(fileId: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun permanentlyDelete(fileId: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun updateReadingProgress(fileId: String, page: Int): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun saveAnnotatedCopy(fileId: String, customTitle: String?): AppResult<PdfFile> = AppResult.Error(AppFailure.Storage("Unused"))
        override suspend fun ensureReadablePath(fileId: String): AppResult<String> = AppResult.Error(AppFailure.Storage("Unused"))
        override suspend fun clearEvictableCache(): AppResult<Long> = AppResult.Success(0L)
        override suspend fun enforceCachePolicy(): AppResult<Long> = AppResult.Success(0L)
        override suspend fun autoCachePriorityFiles(): AppResult<Int> = AppResult.Success(0)
        override suspend fun getStorageStats(): AppResult<StorageStats> = AppResult.Success(StorageStats(0L, 0L, 0L, 0L, null))
        override suspend fun getStorageBreakdown(): StorageBreakdownResult =
            StorageBreakdownResult.Success(0L, 0L, 0L, 0L, 0L, "0", "0", "0", "0", "0")
        override suspend fun getDriveQuota(): DriveQuotaResult = DriveQuotaResult.NotConnected
        override suspend fun moveOutOfSecureFolder(fileId: String, targetFolderId: String?): AppResult<PdfFile> = AppResult.Error(AppFailure.Storage("Unused"))
        override suspend fun clearSecureFolder(): AppResult<Unit> = AppResult.Success(Unit)
    }
}
