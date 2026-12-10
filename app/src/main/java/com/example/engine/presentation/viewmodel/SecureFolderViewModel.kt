package com.example.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.AppResult
import com.example.domain.model.PdfFile
import com.example.domain.repository.PdfRepository
import com.example.domain.repository.SecurityRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.usecase.ImportPdfUseCase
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

data class SecureFolderUiState(
    val encryptedFiles: List<PdfFile> = emptyList(),
    val requiresGate: Boolean = true,
    val noLockMethodWarning: Boolean = false
)

sealed interface SecureFolderEvent {
    data class ShowMessage(val message: String) : SecureFolderEvent
    data class OpenPdf(val fileId: String) : SecureFolderEvent
}

/**
 * ViewModel for AES-256-GCM encrypted Secure Folder documents.
 * Lock state is intentionally kept in memory only so process death or leaving Secure Folder
 * always re-engages the lock gate.
 */
@HiltViewModel
class SecureFolderViewModel @Inject constructor(
    private val pdfRepository: PdfRepository,
    private val settingsRepository: SettingsRepository,
    private val securityRepository: SecurityRepository,
    private val importPdfUseCase: ImportPdfUseCase
) : ViewModel() {

    private val _isUnlocked = MutableStateFlow(false)
    private val _events = MutableSharedFlow<SecureFolderEvent>()
    val events: SharedFlow<SecureFolderEvent> = _events.asSharedFlow()

    val uiState: StateFlow<SecureFolderUiState> = combine(
        pdfRepository.observeEncryptedPdfs(),
        settingsRepository.observeSettings(),
        securityRepository.hasPinConfigured(),
        _isUnlocked
    ) { files, settings, hasPin, unlocked ->
        val hasActiveMethod = settings.biometricEnabled || (settings.pinEnabled && hasPin)
        SecureFolderUiState(
            encryptedFiles = files,
            requiresGate = hasActiveMethod && !unlocked,
            noLockMethodWarning = !hasActiveMethod
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SecureFolderUiState()
    )

    fun unlock() {
        _isUnlocked.value = true
    }

    fun lock() {
        _isUnlocked.value = false
    }

    fun importEncryptedPdf(uriString: String) {
        viewModelScope.launch {
            when (val res = importPdfUseCase(uriString, encryptInSecureFolder = true)) {
                is AppResult.Success -> {
                    _events.emit(SecureFolderEvent.ShowMessage("Encrypted & added to Secure Folder"))
                    _events.emit(SecureFolderEvent.OpenPdf(res.data.id))
                }
                is AppResult.Error -> _events.emit(SecureFolderEvent.ShowMessage(res.failure.message))
            }
        }
    }

    fun deleteEncryptedPdf(fileId: String) {
        viewModelScope.launch {
            when (val res = pdfRepository.permanentlyDelete(fileId)) {
                is AppResult.Success -> _events.emit(SecureFolderEvent.ShowMessage("Deleted from Secure Folder"))
                is AppResult.Error -> _events.emit(SecureFolderEvent.ShowMessage(res.failure.message))
            }
        }
    }
}
