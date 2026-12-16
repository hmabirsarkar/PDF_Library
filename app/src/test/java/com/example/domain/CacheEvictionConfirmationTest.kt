package com.example.domain

import com.example.domain.model.ActivityLogCategoryFilter
import com.example.domain.model.ActivityLogEntry
import com.example.domain.model.ActivityLogType
import com.example.domain.model.AppFailure
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppResult
import com.example.domain.model.AppSettings
import com.example.domain.model.AuthAccount
import com.example.domain.model.AutoLockTimeout
import com.example.domain.model.DriveQuotaResult
import com.example.domain.model.PdfFile
import com.example.domain.model.SortOrder
import com.example.domain.model.StorageBreakdownResult
import com.example.domain.model.StorageStats
import com.example.domain.model.SyncState
import com.example.domain.model.ThemeMode
import com.example.domain.model.TranslationModelStatus
import com.example.domain.model.TranslationResult
import com.example.domain.model.ViewMode
import com.example.domain.repository.ActivityLogRepository
import com.example.domain.repository.AuthRepository
import com.example.domain.repository.PdfRepository
import com.example.domain.repository.SecurityRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.repository.TranslationRepository
import com.example.domain.usecase.CacheUnit
import com.example.domain.usecase.EvictCacheUseCase
import com.example.domain.usecase.ManageLockUseCase
import com.example.domain.usecase.StorageBreakdownUseCase
import com.example.domain.usecase.ValidateCacheLimitUseCase
import com.example.presentation.viewmodel.SettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Unit tests verifying:
 * - Cache eviction respects custom limit (e.g. 700 MB), LRU order, and skips Keep Offline & pending files
 * - Lowering cache limit below current usage triggers eviction ONLY after explicit confirmation
 * - Dismissing lower cache limit confirmation cancels without evicting or changing settings
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CacheEvictionConfirmationTest {

    private val testDispatcher = StandardTestDispatcher()
    private val evictCacheUseCase = EvictCacheUseCase()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `LRU eviction respects custom limit and strictly preserves Keep Offline and Pending files`() {
        val mb = 1024L * 1024L
        val customLimit = 700L * mb

        // Keep Offline file (100 MB, opened long ago) - must NEVER be evicted
        val keepOffline = pdf(id = "keep_1", size = 100L * mb, isOffline = true, lastOpened = 10L)
        // Pending upload file (150 MB, opened long ago) - must NEVER be evicted
        val pendingUpload = pdf(id = "pending_1", size = 150L * mb, syncState = SyncState.PENDING, lastOpened = 20L)
        // Oldest evictable file (200 MB, opened at 50L)
        val evictableOldest = pdf(id = "old_1", size = 200L * mb, isOffline = false, lastOpened = 50L)
        // Middle evictable file (200 MB, opened at 100L)
        val evictableMiddle = pdf(id = "mid_1", size = 200L * mb, isOffline = false, lastOpened = 100L)
        // Recent evictable file (200 MB, opened at 500L)
        val evictableRecent = pdf(id = "recent_1", size = 200L * mb, isOffline = false, lastOpened = 500L)

        // Total cached size: 100 + 150 + 200 + 200 + 200 = 850 MB
        // Target limit: 700 MB
        // Eviction needed: 150 MB
        val allFiles = listOf(keepOffline, pendingUpload, evictableOldest, evictableMiddle, evictableRecent)

        val candidates = evictCacheUseCase.selectCandidatesForEviction(
            files = allFiles,
            cacheLimitBytes = customLimit,
            recentAutoCacheCount = 1
        )

        val candidateIds = candidates.map { it.id }
        assertFalse("Keep offline files must never be evicted", candidateIds.contains("keep_1"))
        assertFalse("Pending upload files must never be evicted", candidateIds.contains("pending_1"))
        assertFalse("Most recent file must be protected", candidateIds.contains("recent_1"))
        assertTrue("Oldest non-offline file must be selected for eviction", candidateIds.contains("old_1"))
        assertEquals("Should evict exactly old_1 (200 MB) to bring 850 MB down to 650 MB (<= 700 MB)", listOf("old_1"), candidateIds)
    }

    @Test
    fun `lowering cache limit below current usage requires confirmation before evicting`() = runTest {
        val mb = 1024L * 1024L
        val initialLimit = 1000L * mb
        val currentUsage = 800L * mb
        val newTargetLimit = 700L * mb

        val fakeSettingsRepo = FakeSettingsRepo(initialLimit = initialLimit)
        val fakePdfRepo = FakePdfRepo(currentUsage = currentUsage)
        val viewModel = createViewModel(fakeSettingsRepo, fakePdfRepo)
        backgroundScope.launch(kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()

        // User submits 700 MB custom limit
        viewModel.submitCustomCacheLimit("700", CacheUnit.MB) {}
        advanceUntilIdle()

        // 1. Pending confirmation state is activated because 700 MB < 800 MB current usage
        val uiState = viewModel.uiState.value
        assertEquals(newTargetLimit, uiState.pendingLowerCacheLimitBytes)
        // 2. Settings repo MUST NOT be updated yet
        assertEquals(initialLimit, fakeSettingsRepo.current.cacheLimitBytes)
        // 3. Eviction policy MUST NOT be enforced yet
        assertEquals(0, fakePdfRepo.enforceCachePolicyCalls)

        // 4. User confirms the reduction
        viewModel.confirmLowerCacheLimit()
        advanceUntilIdle()

        // 5. State is cleared, new limit applied, and eviction policy enforced
        assertNull(viewModel.uiState.value.pendingLowerCacheLimitBytes)
        assertEquals(newTargetLimit, fakeSettingsRepo.current.cacheLimitBytes)
        assertEquals(1, fakePdfRepo.enforceCachePolicyCalls)
    }

    @Test
    fun `dismissing lower cache limit confirmation aborts eviction and leaves limit unchanged`() = runTest {
        val mb = 1024L * 1024L
        val initialLimit = 1000L * mb
        val currentUsage = 850L * mb

        val fakeSettingsRepo = FakeSettingsRepo(initialLimit = initialLimit)
        val fakePdfRepo = FakePdfRepo(currentUsage = currentUsage)
        val viewModel = createViewModel(fakeSettingsRepo, fakePdfRepo)
        backgroundScope.launch(kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()

        viewModel.submitCustomCacheLimit("700", CacheUnit.MB) {}
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.pendingLowerCacheLimitBytes)

        // User dismisses / cancels the confirmation dialog
        viewModel.dismissLowerCacheLimitConfirmation()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.pendingLowerCacheLimitBytes)
        assertEquals(initialLimit, fakeSettingsRepo.current.cacheLimitBytes)
        assertEquals(0, fakePdfRepo.enforceCachePolicyCalls)
    }

    @Test
    fun `increasing cache limit or setting limit above current usage applies immediately without confirmation`() = runTest {
        val mb = 1024L * 1024L
        val initialLimit = 500L * mb
        val currentUsage = 300L * mb
        val newTargetLimit = 700L * mb

        val fakeSettingsRepo = FakeSettingsRepo(initialLimit = initialLimit)
        val fakePdfRepo = FakePdfRepo(currentUsage = currentUsage)
        val viewModel = createViewModel(fakeSettingsRepo, fakePdfRepo)
        backgroundScope.launch(kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()

        // 700 MB is greater than currentUsage 300 MB
        viewModel.submitCustomCacheLimit("700", CacheUnit.MB) {}
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.pendingLowerCacheLimitBytes)
        assertEquals(newTargetLimit, fakeSettingsRepo.current.cacheLimitBytes)
        assertEquals(1, fakePdfRepo.enforceCachePolicyCalls)
    }

    private fun createViewModel(
        settingsRepo: FakeSettingsRepo,
        pdfRepo: FakePdfRepo
    ): SettingsViewModel {
        val fakeSecurity = FakeSecurityRepo()
        val fakeTranslation = FakeTranslationRepo()
        val fakeAuth = FakeAuthRepo()
        val fakeActivityLog = FakeActivityLogRepo()
        val manageLock = ManageLockUseCase(fakeSecurity, settingsRepo, pdfRepo)
        val storageBreakdown = StorageBreakdownUseCase(pdfRepo)
        val validateLimit = ValidateCacheLimitUseCase()

        return SettingsViewModel(
            settingsRepository = settingsRepo,
            securityRepository = fakeSecurity,
            pdfRepository = pdfRepo,
            translationRepository = fakeTranslation,
            manageLockUseCase = manageLock,
            storageBreakdownUseCase = storageBreakdown,
            validateCacheLimitUseCase = validateLimit,
            authRepository = fakeAuth,
            activityLogRepository = fakeActivityLog
        )
    }

    private fun pdf(
        id: String,
        size: Long,
        isOffline: Boolean = false,
        syncState: SyncState = SyncState.SYNCED,
        lastOpened: Long = 100L
    ): PdfFile = PdfFile(
        id = id,
        title = "$id.pdf",
        driveId = "drive_$id",
        localPath = null,
        cachePath = "/cache/$id.pdf",
        sizeBytes = size,
        pageCount = 10,
        folderId = null,
        isFavorite = false,
        isOffline = isOffline,
        isEncrypted = false,
        syncState = syncState,
        lastOpenedAt = lastOpened,
        lastReadPage = 0,
        createdAt = 1L,
        updatedAt = lastOpened,
        deletedAt = null
    )

    private class FakeSettingsRepo(initialLimit: Long) : SettingsRepository {
        private val state = MutableStateFlow(AppSettings(cacheLimitBytes = initialLimit))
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

    private class FakePdfRepo(private val currentUsage: Long) : PdfRepository {
        var enforceCachePolicyCalls = 0
        var clearEvictableCacheCalls = 0

        override suspend fun enforceCachePolicy(): AppResult<Long> {
            enforceCachePolicyCalls++
            return AppResult.Success(0L)
        }

        override suspend fun clearEvictableCache(): AppResult<Long> {
            clearEvictableCacheCalls++
            return AppResult.Success(currentUsage)
        }

        override suspend fun getStorageBreakdown(): StorageBreakdownResult =
            StorageBreakdownResult.Success(
                importedBytes = 100L,
                offlineCacheBytes = currentUsage,
                secureFolderBytes = 100L,
                thumbnailsBytes = 100L,
                totalBytes = currentUsage + 300L,
                importedFormatted = "100 B",
                offlineCacheFormatted = "${currentUsage / (1024 * 1024)} MB",
                secureFolderFormatted = "100 B",
                thumbnailsFormatted = "100 B",
                totalFormatted = "${(currentUsage + 300L) / (1024 * 1024)} MB",
                evictableBytes = currentUsage,
                evictableFormatted = "${currentUsage / (1024 * 1024)} MB"
            )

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
        override suspend fun autoCachePriorityFiles(): AppResult<Int> = AppResult.Success(0)
        override suspend fun getStorageStats(): AppResult<StorageStats> = AppResult.Success(StorageStats(0L, 0L, 0L, 0L, null))
        override suspend fun getDriveQuota(): DriveQuotaResult = DriveQuotaResult.NotConnected
        override suspend fun moveOutOfSecureFolder(fileId: String, targetFolderId: String?): AppResult<PdfFile> = AppResult.Error(AppFailure.Storage("Unused"))
        override suspend fun clearSecureFolder(): AppResult<Unit> = AppResult.Success(Unit)
    }

    private class FakeSecurityRepo : SecurityRepository {
        override fun hasPinConfigured(): Flow<Boolean> = flowOf(false)
        override fun observeFailedAttempts(): Flow<Int> = flowOf(0)
        override fun observeLockoutUntilMillis(): Flow<Long> = flowOf(0L)
        override suspend fun savePin(pin: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun verifyPin(pin: String): AppResult<Boolean> = AppResult.Success(true)
        override suspend fun clearPin(): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun registerFailedAttempt(nowMillis: Long): AppResult<Long> = AppResult.Success(0L)
        override suspend fun resetLockout(): AppResult<Unit> = AppResult.Success(Unit)
    }

    private class FakeTranslationRepo : TranslationRepository {
        override suspend fun translate(text: String, source: AppLanguage, target: AppLanguage): AppResult<TranslationResult> =
            AppResult.Success(TranslationResult(text, "trans", source, target))
        override suspend fun isModelDownloaded(language: AppLanguage): AppResult<Boolean> = AppResult.Success(true)
        override suspend fun getModelStatus(language: AppLanguage): AppResult<TranslationModelStatus> =
            AppResult.Success(TranslationModelStatus.READY)
        override suspend fun downloadModel(language: AppLanguage, wifiOnly: Boolean): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun deleteModel(language: AppLanguage): AppResult<Unit> = AppResult.Success(Unit)
    }

    private class FakeAuthRepo : AuthRepository {
        override fun observeAccount(): Flow<AuthAccount> = flowOf(
            AuthAccount(
                email = null,
                displayName = null,
                photoUrl = null,
                isSignedIn = false,
                hasDriveAccess = false
            )
        )
        override suspend fun saveSession(email: String, displayName: String?, photoUrl: String?, accessToken: String?, connectedSince: Long?, accountType: String?): AppResult<AuthAccount> =
            AppResult.Success(
                AuthAccount(
                    email = email,
                    displayName = displayName,
                    photoUrl = photoUrl,
                    isSignedIn = true,
                    hasDriveAccess = true
                )
            )
        override suspend fun updateAccessToken(accessToken: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun updateAccountType(accountType: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun getAccessToken(): AppResult<String> = AppResult.Success("token")
        override suspend fun getDriveOwnerEmail(): String? = null
        override suspend fun disconnectDrive(): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun signOut(): AppResult<Unit> = AppResult.Success(Unit)
    }

    private class FakeActivityLogRepo : ActivityLogRepository {
        override fun observeRecentLogs(sinceTimestamp: Long, filter: ActivityLogCategoryFilter): Flow<List<ActivityLogEntry>> =
            flowOf(emptyList())
        override suspend fun getRecentLogs(sinceTimestamp: Long): List<ActivityLogEntry> = emptyList()
        override suspend fun logEvent(type: ActivityLogType, messageKey: String, fileId: String?, details: String?) {}
        override suspend fun pruneLogsOlderThan(cutoffTimestamp: Long): Int = 0
        override suspend fun clearAll() {}
    }
}
