package com.example.presentation.viewmodel

import android.app.Activity
import android.content.Intent
import androidx.activity.result.IntentSenderRequest
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.AppFailure
import com.example.domain.model.AppResult
import com.example.domain.model.AppSettings
import com.example.domain.model.AuthAccount
import com.example.domain.model.AppUpdateInfo
import com.example.domain.model.UpdateState
import com.example.domain.repository.AuthRepository
import com.example.domain.repository.SecurityRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.repository.SyncRepository
import com.example.domain.usecase.ImportPdfUseCase
import com.example.domain.usecase.ManageLockUseCase
import com.example.engine.AppUpdateManager
import com.example.engine.CacheManager
import com.example.presentation.auth.GoogleDriveAuthHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import javax.inject.Inject

data class PendingDuplicateImport(
    val uriString: String,
    val existingTitle: String,
    val folderId: String? = null
)

data class MainUiState(
    val settings: AppSettings = AppSettings(),
    val account: AuthAccount = AuthAccount(null, null, null, isSignedIn = false, hasDriveAccess = false),
    val isLocked: Boolean = false,
    val isSigningIn: Boolean = false,
    val isSettingsLoaded: Boolean = false,
    val isInitialUpdateCheckDone: Boolean = false,
    val pendingDuplicate: PendingDuplicateImport? = null
) {
    val isStartupReady: Boolean
        get() = isSettingsLoaded && isInitialUpdateCheckDone
}

sealed interface MainEvent {
    data class RequestDriveConsent(val intentSenderRequest: IntentSenderRequest) : MainEvent
    data class OpenImportedPdf(val fileId: String) : MainEvent
    data class ShowMessage(val message: String) : MainEvent
}

/**
 * Root ViewModel managing App Lock lifecycle transitions, Google Sign-In/Drive authorization,
 * incoming Android Share / View PDF intents, and automatic in-app updates.
 */
@HiltViewModel
class MainViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val securityRepository: SecurityRepository,
    private val authRepository: AuthRepository,
    private val syncRepository: SyncRepository,
    private val importPdfUseCase: ImportPdfUseCase,
    private val manageLockUseCase: ManageLockUseCase,
    private val cacheManager: CacheManager,
    private val googleDriveAuthHelper: GoogleDriveAuthHelper,
    private val appUpdateManager: AppUpdateManager
) : ViewModel(), DefaultLifecycleObserver {

    private val _isLocked = MutableStateFlow(false)
    private val _isSigningIn = MutableStateFlow(false)
    private val _isInitialUpdateCheckDone = MutableStateFlow(false)
    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    private var downloadedApkFile: File? = null
    private var lastUpdateCheckAtMillis: Long = 0L

    private val _events = MutableSharedFlow<MainEvent>()
    val events: SharedFlow<MainEvent> = _events.asSharedFlow()

    private val _pendingConsentEmail = MutableStateFlow<GoogleDriveAuthHelper.GoogleUserProfile?>(null)
    private val _pendingDuplicate = MutableStateFlow<PendingDuplicateImport?>(null)
    private val pendingIncomingQueue = ArrayDeque<String>()
    private var backgroundedAtMillis: Long? = null

    val uiState: StateFlow<MainUiState> = combine(
        combine(
            settingsRepository.observeSettings(),
            authRepository.observeAccount(),
            _isLocked.asStateFlow(),
            _isSigningIn.asStateFlow(),
            _pendingDuplicate.asStateFlow()
        ) { settings, account, locked, signingIn, duplicate ->
            MainUiState(
                settings = settings,
                account = account,
                isLocked = locked && settings.appLockEnabled,
                isSigningIn = signingIn,
                isSettingsLoaded = true,
                pendingDuplicate = duplicate
            )
        },
        _isInitialUpdateCheckDone.asStateFlow()
    ) { partialState, updateCheckDone ->
        partialState.copy(isInitialUpdateCheckDone = updateCheckDone)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = MainUiState(isSettingsLoaded = false, isInitialUpdateCheckDone = false)
    )

    init {
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        appUpdateManager.getCachedPendingUpdate()?.let { cached ->
            _updateState.value = UpdateState.UpdateAvailable(cached)
        }
        viewModelScope.launch {
            cacheManager.clearSecureTempFiles()
            var settings = settingsRepository.observeSettings().first()
            val hasPin = securityRepository.hasPinConfigured().first()
            if (hasPin && !settings.pinEnabled && settings.appLockEnabled) {
                settingsRepository.setPinEnabled(true)
                settings = settings.copy(pinEnabled = true)
            }
            if (settings.appLockEnabled && (settings.biometricEnabled || (settings.pinEnabled && hasPin))) {
                _isLocked.value = true
            }
            withTimeoutOrNull(4_500L) {
                performUpdateCheck(manual = false)
            }
            _isInitialUpdateCheckDone.value = true
        }
    }

    fun checkForUpdates(manual: Boolean = false) {
        viewModelScope.launch {
            performUpdateCheck(manual = manual)
        }
    }

    private suspend fun performUpdateCheck(manual: Boolean) {
        if (manual) {
            _events.emit(MainEvent.ShowMessage("Checking for updates..."))
        }
        lastUpdateCheckAtMillis = System.currentTimeMillis()
        when (val res = appUpdateManager.checkForUpdate()) {
            is AppResult.Success -> {
                val info = res.data
                if (info != null) {
                    val current = _updateState.value as? UpdateState.UpdateAvailable
                    if (current != null && current.updateInfo.versionName == info.versionName) {
                        _updateState.value = current.copy(updateInfo = info)
                    } else {
                        _updateState.value = UpdateState.UpdateAvailable(info)
                    }
                } else {
                    _updateState.value = UpdateState.UpToDate
                    if (manual) {
                        _events.emit(MainEvent.ShowMessage("You are using the latest version (v${com.example.BuildConfig.VERSION_NAME})"))
                    }
                }
            }
            is AppResult.Error -> {
                if (_updateState.value !is UpdateState.UpdateAvailable) {
                    _updateState.value = UpdateState.UpToDate
                }
                if (manual) {
                    _events.emit(MainEvent.ShowMessage("Could not check for updates: ${res.failure.message}"))
                }
            }
        }
    }

    fun startUpdateDownloadAndInstall() {
        val initial = _updateState.value as? UpdateState.UpdateAvailable ?: return
        viewModelScope.launch {
            _updateState.value = initial.copy(isDownloading = true, downloadProgress = 0f, error = null)
            when (val downloadRes = appUpdateManager.downloadApk(initial.updateInfo) { downloaded, total, progress ->
                val latest = _updateState.value as? UpdateState.UpdateAvailable ?: initial
                _updateState.value = latest.copy(
                    isDownloading = true,
                    downloadedBytes = downloaded,
                    totalBytes = total,
                    downloadProgress = progress,
                    error = null
                )
            }) {
                is AppResult.Success -> {
                    val apkFile = downloadRes.data
                    downloadedApkFile = apkFile
                    val latest = _updateState.value as? UpdateState.UpdateAvailable ?: initial
                    if (appUpdateManager.canInstallPackages()) {
                        _updateState.value = latest.copy(
                            isDownloading = false,
                            downloadProgress = 1f,
                            isReadyToInstall = true,
                            requiresInstallPermission = false,
                            error = null
                        )
                        appUpdateManager.launchPackageInstaller(apkFile)
                    } else {
                        _updateState.value = latest.copy(
                            isDownloading = false,
                            downloadProgress = 1f,
                            isReadyToInstall = true,
                            requiresInstallPermission = true,
                            error = null
                        )
                    }
                }
                is AppResult.Error -> {
                    val latest = _updateState.value as? UpdateState.UpdateAvailable ?: initial
                    _updateState.value = latest.copy(
                        isDownloading = false,
                        error = downloadRes.failure.message
                    )
                }
            }
        }
    }

    fun grantInstallPermission(activity: Activity) {
        runCatching {
            activity.startActivity(appUpdateManager.requestInstallPermissionIntent())
        }
    }

    fun launchInstaller() {
        val file = downloadedApkFile ?: return
        val current = _updateState.value as? UpdateState.UpdateAvailable ?: return
        if (appUpdateManager.canInstallPackages()) {
            _updateState.value = current.copy(requiresInstallPermission = false)
            appUpdateManager.launchPackageInstaller(file)
        } else {
            _updateState.value = current.copy(requiresInstallPermission = true)
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        backgroundedAtMillis = System.currentTimeMillis()
    }

    override fun onStart(owner: LifecycleOwner) {
        val bgAt = backgroundedAtMillis
        backgroundedAtMillis = null
        val now = System.currentTimeMillis()
        if (bgAt != null) {
            viewModelScope.launch {
                val settings = settingsRepository.observeSettings().first()
                if (manageLockUseCase.shouldLockAfterBackground(settings, bgAt, now)) {
                    _isLocked.value = true
                }
            }
        }

        val currentUpdate = _updateState.value
        if (currentUpdate is UpdateState.UpdateAvailable) {
            if (currentUpdate.requiresInstallPermission && appUpdateManager.canInstallPackages()) {
                _updateState.value = currentUpdate.copy(requiresInstallPermission = false)
                launchInstaller()
            }
        } else if (_isInitialUpdateCheckDone.value && now - lastUpdateCheckAtMillis > 60_000L) {
            checkForUpdates(manual = false)
        }
    }

    fun unlockApp() {
        _isLocked.value = false
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            settingsRepository.setOnboardingCompleted(true)
        }
    }

    fun handleIncomingPdfUri(uriString: String) {
        handleIncomingPdfUris(listOf(uriString))
    }

    fun handleIncomingPdfUris(uriStrings: List<String>) {
        if (uriStrings.isEmpty()) return
        viewModelScope.launch {
            pendingIncomingQueue.addAll(uriStrings)
            if (_pendingDuplicate.value == null) {
                processNextIncomingUri(openOnSuccess = uriStrings.size == 1)
            }
        }
    }

    private suspend fun processNextIncomingUri(openOnSuccess: Boolean) {
        var lastOpenedId: String? = null
        while (pendingIncomingQueue.isNotEmpty()) {
            val nextUri = pendingIncomingQueue.removeFirst()
            when (val res = importPdfUseCase(nextUri, allowDuplicate = false)) {
                is AppResult.Success -> {
                    lastOpenedId = res.data.id
                    if (openOnSuccess && pendingIncomingQueue.isEmpty()) {
                        _events.emit(MainEvent.OpenImportedPdf(res.data.id))
                    }
                }
                is AppResult.Error -> {
                    val failure = res.failure
                    if (failure is AppFailure.DuplicateFile) {
                        _pendingDuplicate.value = PendingDuplicateImport(
                            uriString = nextUri,
                            existingTitle = failure.existingTitle
                        )
                        return
                    } else {
                        _events.emit(MainEvent.ShowMessage(failure.message))
                    }
                }
            }
        }
        if (!openOnSuccess && lastOpenedId != null) {
            _events.emit(MainEvent.OpenImportedPdf(lastOpenedId))
        }
    }

    fun confirmIncomingDuplicateImport() {
        val dup = _pendingDuplicate.value ?: return
        _pendingDuplicate.value = null
        viewModelScope.launch {
            when (val res = importPdfUseCase(dup.uriString, allowDuplicate = true)) {
                is AppResult.Success -> {
                    if (pendingIncomingQueue.isEmpty()) {
                        _events.emit(MainEvent.OpenImportedPdf(res.data.id))
                    } else {
                        processNextIncomingUri(openOnSuccess = false)
                    }
                }
                is AppResult.Error -> {
                    _events.emit(MainEvent.ShowMessage(res.failure.message))
                    processNextIncomingUri(openOnSuccess = false)
                }
            }
        }
    }

    fun dismissIncomingDuplicateImport() {
        _pendingDuplicate.value = null
        viewModelScope.launch {
            processNextIncomingUri(openOnSuccess = false)
        }
    }

    fun startGoogleSignIn(activity: Activity) {
        viewModelScope.launch {
            _isSigningIn.value = true
            when (val signInRes = googleDriveAuthHelper.signInWithGoogle(activity)) {
                is AppResult.Success -> {
                    val profile = signInRes.data
                    _pendingConsentEmail.value = profile
                    authRepository.saveSession(profile.email, profile.displayName, profile.photoUrl, null)
                    when (val authRes = googleDriveAuthHelper.requestDriveAuthorization(activity)) {
                        is AppResult.Success -> when (val outcome = authRes.data) {
                            is GoogleDriveAuthHelper.DriveAuthOutcome.Authorized -> {
                                authRepository.updateAccessToken(outcome.accessToken)
                                settingsRepository.setOnboardingCompleted(true)
                                syncRepository.scheduleSyncWork(uiState.value.settings.wifiOnlySync)
                                _events.emit(MainEvent.ShowMessage("Connected to Google Drive (${profile.email})"))
                            }
                            is GoogleDriveAuthHelper.DriveAuthOutcome.NeedsConsent -> {
                                _events.emit(MainEvent.RequestDriveConsent(outcome.intentSenderRequest))
                            }
                        }
                        is AppResult.Error -> {
                            _events.emit(MainEvent.ShowMessage(authRes.failure.message))
                        }
                    }
                }
                is AppResult.Error -> {
                    _events.emit(MainEvent.ShowMessage(signInRes.failure.message))
                }
            }
            _isSigningIn.value = false
        }
    }

    fun onDriveConsentResult(activity: Activity, data: Intent?) {
        viewModelScope.launch {
            when (val tokenRes = googleDriveAuthHelper.extractTokenFromConsentResult(activity, data)) {
                is AppResult.Success -> {
                    authRepository.updateAccessToken(tokenRes.data)
                    settingsRepository.setOnboardingCompleted(true)
                    syncRepository.scheduleSyncWork(uiState.value.settings.wifiOnlySync)
                    _events.emit(MainEvent.ShowMessage("Google Drive authorized"))
                }
                is AppResult.Error -> {
                    _events.emit(MainEvent.ShowMessage(tokenRes.failure.message))
                }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            googleDriveAuthHelper.clearCredentialSession()
            authRepository.signOut()
            _events.emit(MainEvent.ShowMessage("Signed out"))
        }
    }

    override fun onCleared() {
        ProcessLifecycleOwner.get().lifecycle.removeObserver(this)
        super.onCleared()
    }
}
