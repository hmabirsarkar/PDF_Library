package com.example.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.AppResult
import com.example.domain.model.PdfFile
import com.example.domain.repository.PdfRepository
import com.example.domain.usecase.ImportPdfUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SecureFolderUiState(
    val encryptedFiles: List<PdfFile> = emptyList()
)

sealed interface SecureFolderEvent {
    data class ShowMessage(val message: String) : SecureFolderEvent
    data class OpenPdf(val fileId: String) : SecureFolderEvent
}

/**
 * ViewModel for AES-256-GCM encrypted Secure Folder documents.
 */
@HiltViewModel
class SecureFolderViewModel @Inject constructor(
    private val pdfRepository: PdfRepository,
    private val importPdfUseCase: ImportPdfUseCase
) : ViewModel() {

    private val _events = MutableSharedFlow<SecureFolderEvent>()
    val events: SharedFlow<SecureFolderEvent> = _events.asSharedFlow()

    val uiState: StateFlow<SecureFolderUiState> = pdfRepository.observeEncryptedPdfs()
        .map { SecureFolderUiState(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SecureFolderUiState()
        )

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
