package com.example.presentation.viewmodel

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppResult
import com.example.domain.model.AppSettings
import com.example.domain.model.StorageStats
import com.example.domain.model.ThemeMode
import com.example.domain.repository.PdfRepository
import com.example.domain.repository.SecurityRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.repository.TranslationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val hasPinConfigured: Boolean = false,
    val storageStats: StorageStats? = null,
    val isBengaliModelReady: Boolean = false,
    val isDownloadingModel: Boolean = false
)

sealed interface SettingsEvent {
    data class ShowMessage(val message: String) : SettingsEvent
}

/**
 * ViewModel for Settings: theme, English/Bengali runtime locale, cache limit, Wi-Fi sync,
 * App Lock + PIN setup, and ML Kit offline model download.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val securityRepository: SecurityRepository,
    private val pdfRepository: PdfRepository,
    private val translationRepository: TranslationRepository
) : ViewModel() {

    private val _storageStats = MutableStateFlow<StorageStats?>(null)
    private val _bengaliReady = MutableStateFlow(false)
    private val _downloadingModel = MutableStateFlow(false)
    private val _events = MutableSharedFlow<SettingsEvent>()
    val events: SharedFlow<SettingsEvent> = _events.asSharedFlow()

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.observeSettings(),
        securityRepository.hasPinConfigured(),
        _storageStats,
        _bengaliReady,
        _downloadingModel
    ) { settings, hasPin, stats, bnReady, downloading ->
        SettingsUiState(
            settings = settings,
            hasPinConfigured = hasPin,
            storageStats = stats,
            isBengaliModelReady = bnReady,
            isDownloadingModel = downloading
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
            pdfRepository.getStorageStats().onSuccess { _storageStats.value = it }
            translationRepository.isModelDownloaded(AppLanguage.BENGALI)
                .onSuccess { _bengaliReady.value = it }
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

    fun setCacheLimitMb(megabytes: Long) {
        viewModelScope.launch {
            settingsRepository.setCacheLimitBytes(megabytes * 1024L * 1024L)
            pdfRepository.enforceCachePolicy()
            refreshInfo()
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            when (val res = pdfRepository.clearEvictableCache()) {
                is AppResult.Success -> {
                    refreshInfo()
                    val mb = res.data / (1024 * 1024)
                    _events.emit(SettingsEvent.ShowMessage("Cleared $mb MB of cached files (Drive copies untouched)"))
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
        viewModelScope.launch { settingsRepository.setAppLockEnabled(enabled) }
    }

    fun saveAppLockPin(pin: String) {
        viewModelScope.launch {
            when (val res = securityRepository.savePin(pin)) {
                is AppResult.Success -> {
                    settingsRepository.setAppLockEnabled(true)
                    _events.emit(SettingsEvent.ShowMessage("App Lock PIN saved"))
                }
                is AppResult.Error -> _events.emit(SettingsEvent.ShowMessage(res.failure.message))
            }
        }
    }

    fun downloadBengaliModel() {
        viewModelScope.launch {
            _downloadingModel.value = true
            when (val res = translationRepository.downloadModel(AppLanguage.BENGALI)) {
                is AppResult.Success -> {
                    _bengaliReady.value = true
                    _events.emit(SettingsEvent.ShowMessage("Bengali offline translation model ready"))
                }
                is AppResult.Error -> _events.emit(SettingsEvent.ShowMessage(res.failure.message))
            }
            _downloadingModel.value = false
        }
    }
}
