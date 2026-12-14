package com.example.presentation.viewmodel

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppResult
import com.example.domain.model.AppSettings
import com.example.domain.model.AutoLockTimeout
import com.example.domain.model.ActivityLogType
import com.example.domain.model.StorageBreakdownResult
import com.example.domain.model.ThemeMode
import com.example.domain.model.TranslationModelStatus
import com.example.domain.repository.ActivityLogRepository
import com.example.domain.repository.AuthRepository
import com.example.domain.repository.PdfRepository
import com.example.domain.repository.SecurityRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.repository.TranslationRepository
import com.example.domain.usecase.CacheLimitValidationResult
import com.example.domain.usecase.CacheUnit
import com.example.domain.usecase.ManageLockUseCase
import com.example.domain.usecase.StorageBreakdownUseCase
import com.example.domain.usecase.ValidateCacheLimitUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private data class StorageSettingsSlice(
    val isLoading: Boolean = true,
    val breakdown: StorageBreakdownResult? = null,
    val pendingLowerCacheLimitBytes: Long? = null,
    val customCacheValidationError: String? = null
)

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val hasPinConfigured: Boolean = false,
    val secureFileCount: Int = 0,
    val isSignedIn: Boolean = false,
    val isLoadingStorage: Boolean = true,
    val storageBreakdown: StorageBreakdownResult? = null,
    val pendingLowerCacheLimitBytes: Long? = null,
    val customCacheValidationError: String? = null,
    val isBengaliModelReady: Boolean = false,
    val isDownloadingModel: Boolean = false,
    val englishModelStatus: TranslationModelStatus = TranslationModelStatus.NOT_DOWNLOADED,
    val bengaliModelStatus: TranslationModelStatus = TranslationModelStatus.NOT_DOWNLOADED,
    val modelSizeBytes: Long = 30L * 1024L * 1024L
)

sealed interface SettingsEvent {
    data class ShowMessage(val message: String) : SettingsEvent
}

/**
 * ViewModel for Settings: appearance, language, notifications, independent Biometric & PIN lock,
 * auto-lock timeout, phone-only storage breakdown & custom offline cache limit, Wi-Fi only sync,
 * and Google Drive sign-out.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val securityRepository: SecurityRepository,
    private val pdfRepository: PdfRepository,
    private val translationRepository: TranslationRepository,
    private val manageLockUseCase: ManageLockUseCase,
    private val storageBreakdownUseCase: StorageBreakdownUseCase,
    private val validateCacheLimitUseCase: ValidateCacheLimitUseCase,
    private val authRepository: AuthRepository,
    private val activityLogRepository: ActivityLogRepository
) : ViewModel() {

    private val _storageState = MutableStateFlow(StorageSettingsSlice())
    private val _bengaliReady = MutableStateFlow(false)
    private val _downloadingModel = MutableStateFlow(false)
    private val _englishModelStatus = MutableStateFlow(TranslationModelStatus.NOT_DOWNLOADED)
    private val _bengaliModelStatus = MutableStateFlow(TranslationModelStatus.NOT_DOWNLOADED)
    private val _events = MutableSharedFlow<SettingsEvent>()
    val events: SharedFlow<SettingsEvent> = _events.asSharedFlow()

    val uiState: StateFlow<SettingsUiState> = combine(
        combine(
            settingsRepository.observeSettings(),
            securityRepository.hasPinConfigured(),
            pdfRepository.observeEncryptedPdfs().map { it.size },
            authRepository.observeAccount().map { it.isSignedIn }
        ) { settings, hasPin, secureCount, signedIn ->
            Quad(settings, hasPin, secureCount, signedIn)
        },
        _storageState,
        combine(
            _bengaliReady,
            _downloadingModel,
            _englishModelStatus,
            _bengaliModelStatus
        ) { bnReady, downloading, enStatus, bnStatus ->
            Quad(bnReady, downloading, enStatus, bnStatus)
        }
    ) { (settings, hasPin, secureCount, signedIn), storage, (bnReady, downloading, enStatus, bnStatus) ->
        SettingsUiState(
            settings = settings,
            hasPinConfigured = hasPin,
            secureFileCount = secureCount,
            isSignedIn = signedIn,
            isLoadingStorage = storage.isLoading,
            storageBreakdown = storage.breakdown,
            pendingLowerCacheLimitBytes = storage.pendingLowerCacheLimitBytes,
            customCacheValidationError = storage.customCacheValidationError,
            isBengaliModelReady = bnReady,
            isDownloadingModel = downloading,
            englishModelStatus = enStatus,
            bengaliModelStatus = bnStatus
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState()
    )

    init {
        refreshInfo()
    }

    fun refreshInfo() {
        viewModelScope.launch {
            _storageState.update { it.copy(isLoading = true) }
            val breakdownDeferred = async { storageBreakdownUseCase() }
            val enModelDeferred = async { translationRepository.getModelStatus(AppLanguage.ENGLISH) }
            val bnModelDeferred = async { translationRepository.getModelStatus(AppLanguage.BENGALI) }

            val breakdown = breakdownDeferred.await()
            enModelDeferred.await().onSuccess { _englishModelStatus.value = it }
            bnModelDeferred.await().onSuccess {
                _bengaliModelStatus.value = it
                _bengaliReady.value = (it == TranslationModelStatus.READY)
            }

            _storageState.update {
                it.copy(
                    isLoading = false,
                    breakdown = breakdown
                )
            }
        }
    }

    fun confirmSignOut() {
        viewModelScope.launch {
            activityLogRepository.logEvent(ActivityLogType.SIGN_OUT, "log_sign_out")
            authRepository.signOut()
            val isBn = uiState.value.settings.language == AppLanguage.BENGALI
            val msg = if (isBn) "গুগল ড্রাইভ থেকে সাইন আউট করা হয়েছে" else "Signed out from Google Drive"
            _events.emit(SettingsEvent.ShowMessage(msg))
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            settingsRepository.setLanguage(language)
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language.tag))
        }
    }

    fun submitCustomCacheLimit(
        input: String,
        unit: CacheUnit,
        onDismissCustomDialog: () -> Unit
    ) {
        when (val validation = validateCacheLimitUseCase(input, unit)) {
            is CacheLimitValidationResult.Invalid -> {
                val isBn = uiState.value.settings.language == AppLanguage.BENGALI
                _storageState.update {
                    it.copy(customCacheValidationError = if (isBn) validation.errorBn else validation.errorEn)
                }
            }
            is CacheLimitValidationResult.Valid -> {
                _storageState.update { it.copy(customCacheValidationError = null) }
                onDismissCustomDialog()
                val currentUsage = (_storageState.value.breakdown as? StorageBreakdownResult.Success)?.offlineCacheBytes ?: 0L
                if (validation.bytes < currentUsage) {
                    _storageState.update { it.copy(pendingLowerCacheLimitBytes = validation.bytes) }
                } else {
                    applyCacheLimitBytes(validation.bytes)
                }
            }
        }
    }

    fun clearCustomCacheValidationError() {
        _storageState.update { it.copy(customCacheValidationError = null) }
    }

    fun confirmLowerCacheLimit() {
        val target = _storageState.value.pendingLowerCacheLimitBytes ?: return
        _storageState.update { it.copy(pendingLowerCacheLimitBytes = null) }
        applyCacheLimitBytes(target)
    }

    fun dismissLowerCacheLimitConfirmation() {
        _storageState.update { it.copy(pendingLowerCacheLimitBytes = null) }
    }

    private fun applyCacheLimitBytes(bytes: Long) {
        viewModelScope.launch {
            settingsRepository.setCacheLimitBytes(bytes)
            pdfRepository.enforceCachePolicy()
            refreshInfo()
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            when (val res = pdfRepository.clearEvictableCache()) {
                is AppResult.Success -> {
                    refreshInfo()
                    val mb = res.data / (1024.0 * 1024.0)
                    val isBn = uiState.value.settings.language == AppLanguage.BENGALI
                    val msg = if (isBn) {
                        String.format(java.util.Locale.US, "%.1f MB ক্যাশ পরিষ্কার করা হয়েছে (ড্রাইভ ও অফলাইন ফাইল অক্ষত রয়েছে)", mb)
                    } else {
                        String.format(java.util.Locale.US, "Cleared %.1f MB of local cache & thumbnails (Drive and Keep Offline files untouched)", mb)
                    }
                    _events.emit(SettingsEvent.ShowMessage(msg))
                }
                is AppResult.Error -> _events.emit(SettingsEvent.ShowMessage(res.failure.message))
            }
        }
    }

    fun setWifiOnlySync(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setWifiOnlySync(enabled) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setNotificationsEnabled(enabled) }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch { manageLockUseCase.setAppLockEnabled(enabled) }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch { manageLockUseCase.setBiometricEnabled(enabled) }
    }

    fun setAutoLockTimeout(timeout: AutoLockTimeout) {
        viewModelScope.launch { manageLockUseCase.setAutoLockTimeout(timeout) }
    }

    fun isDisablingLastUnlockMethod(
        turningOffBiometric: Boolean = false,
        turningOffPin: Boolean = false
    ): Boolean {
        return manageLockUseCase.isDisablingLastUnlockMethod(
            settings = uiState.value.settings,
            turningOffBiometric = turningOffBiometric,
            turningOffPin = turningOffPin
        )
    }

    fun enablePin(
        pin: String,
        confirmPin: String,
        alsoEnableAppLock: Boolean = false,
        onResult: (success: Boolean, errorMessage: String?) -> Unit
    ) {
        viewModelScope.launch {
            when (val res = manageLockUseCase.enablePin(pin, confirmPin)) {
                is AppResult.Success -> {
                    if (alsoEnableAppLock) {
                        manageLockUseCase.setAppLockEnabled(true)
                    }
                    _events.emit(SettingsEvent.ShowMessage("PIN lock enabled"))
                    onResult(true, null)
                }
                is AppResult.Error -> onResult(false, res.failure.message)
            }
        }
    }

    fun disablePinWithVerification(
        currentPin: String,
        onResult: (success: Boolean) -> Unit
    ) {
        viewModelScope.launch {
            when (val res = manageLockUseCase.disablePinWithVerification(currentPin)) {
                is AppResult.Success -> {
                    if (res.data) {
                        _events.emit(SettingsEvent.ShowMessage("PIN lock disabled"))
                        onResult(true)
                    } else {
                        onResult(false)
                    }
                }
                is AppResult.Error -> {
                    _events.emit(SettingsEvent.ShowMessage(res.failure.message))
                    onResult(false)
                }
            }
        }
    }

    fun verifyCurrentPin(currentPin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val verified = (securityRepository.verifyPin(currentPin) as? AppResult.Success)?.data == true
            onResult(verified)
        }
    }

    fun downloadModel(language: AppLanguage) {
        viewModelScope.launch {
            if (language == AppLanguage.ENGLISH) {
                _englishModelStatus.value = TranslationModelStatus.DOWNLOADING
            } else {
                _bengaliModelStatus.value = TranslationModelStatus.DOWNLOADING
                _downloadingModel.value = true
            }
            when (val res = translationRepository.downloadModel(language)) {
                is AppResult.Success -> {
                    if (language == AppLanguage.ENGLISH) {
                        _englishModelStatus.value = TranslationModelStatus.READY
                        _events.emit(SettingsEvent.ShowMessage("English offline translation model ready"))
                    } else {
                        _bengaliModelStatus.value = TranslationModelStatus.READY
                        _bengaliReady.value = true
                        _events.emit(SettingsEvent.ShowMessage("Bengali offline translation model ready"))
                    }
                }
                is AppResult.Error -> {
                    if (language == AppLanguage.ENGLISH) {
                        _englishModelStatus.value = TranslationModelStatus.NOT_DOWNLOADED
                    } else {
                        _bengaliModelStatus.value = TranslationModelStatus.NOT_DOWNLOADED
                    }
                    _events.emit(SettingsEvent.ShowMessage(res.failure.message))
                }
            }
            if (language == AppLanguage.BENGALI) {
                _downloadingModel.value = false
            }
        }
    }

    fun deleteModel(language: AppLanguage) {
        viewModelScope.launch {
            when (val res = translationRepository.deleteModel(language)) {
                is AppResult.Success -> {
                    if (language == AppLanguage.ENGLISH) {
                        _englishModelStatus.value = TranslationModelStatus.NOT_DOWNLOADED
                        _events.emit(SettingsEvent.ShowMessage("English translation model deleted"))
                    } else {
                        _bengaliModelStatus.value = TranslationModelStatus.NOT_DOWNLOADED
                        _bengaliReady.value = false
                        _events.emit(SettingsEvent.ShowMessage("Bengali translation model deleted"))
                    }
                }
                is AppResult.Error -> _events.emit(SettingsEvent.ShowMessage(res.failure.message))
            }
        }
    }

    fun downloadBengaliModel() {
        downloadModel(AppLanguage.BENGALI)
    }
}
