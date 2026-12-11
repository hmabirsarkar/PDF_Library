package com.example.presentation.viewmodel

import android.content.Context
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.domain.model.AppResult
import com.example.domain.model.PdfFile
import com.example.domain.repository.PdfRepository
import com.example.domain.repository.SecurityRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.usecase.ImportPdfUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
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
 * Lock state is intentionally kept in memory only so process death, leaving Secure Folder,
 * or backgrounding the app always re-engages the lock gate.
 */
@HiltViewModel
class SecureFolderViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val pdfRepository: PdfRepository,
    private val settingsRepository: SettingsRepository,
    private val securityRepository: SecurityRepository,
    private val importPdfUseCase: ImportPdfUseCase
) : ViewModel(), DefaultLifecycleObserver {

    private val _isUnlocked = MutableStateFlow(false)
    private var suppressNextBackgroundLock = false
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

    init {
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
    }

    override fun onStop(owner: LifecycleOwner) {
        if (suppressNextBackgroundLock) {
            suppressNextBackgroundLock = false
            return
        }
        _isUnlocked.value = false
    }

    override fun onCleared() {
        ProcessLifecycleOwner.get().lifecycle.removeObserver(this)
        super.onCleared()
    }

    fun suppressLockForExternalPicker() {
        suppressNextBackgroundLock = true
    }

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
                    _events.emit(
                        SecureFolderEvent.ShowMessage(
                            context.getString(R.string.secure_folder_encrypted_added)
                        )
                    )
                    _events.emit(SecureFolderEvent.OpenPdf(res.data.id))
                }
                is AppResult.Error -> _events.emit(SecureFolderEvent.ShowMessage(res.failure.message))
            }
        }
    }

    fun moveOutOfSecureFolder(fileId: String) {
        viewModelScope.launch {
            when (val res = pdfRepository.moveOutOfSecureFolder(fileId)) {
                is AppResult.Success -> _events.emit(
                    SecureFolderEvent.ShowMessage(
                        context.getString(R.string.secure_folder_moved_out, res.data.title)
                    )
                )
                is AppResult.Error -> _events.emit(SecureFolderEvent.ShowMessage(res.failure.message))
            }
        }
    }

    fun deleteEncryptedPdf(fileId: String) {
        viewModelScope.launch {
            when (val res = pdfRepository.permanentlyDelete(fileId)) {
                is AppResult.Success -> _events.emit(
                    SecureFolderEvent.ShowMessage(
                        context.getString(R.string.secure_folder_deleted)
                    )
                )
                is AppResult.Error -> _events.emit(SecureFolderEvent.ShowMessage(res.failure.message))
            }
        }
    }
}
