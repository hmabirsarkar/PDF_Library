package com.example.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.AppResult
import com.example.domain.model.PdfFile
import com.example.domain.repository.PdfRepository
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

data class TrashUiState(
    val trashedFiles: List<PdfFile> = emptyList()
)

sealed interface TrashEvent {
    data class ShowMessage(val message: String) : TrashEvent
}

/**
 * ViewModel for Trash management with 30-day retention, restore, and permanent deletion.
 */
@HiltViewModel
class TrashViewModel @Inject constructor(
    private val pdfRepository: PdfRepository
) : ViewModel() {

    private val _events = MutableSharedFlow<TrashEvent>()
    val events: SharedFlow<TrashEvent> = _events.asSharedFlow()

    val uiState: StateFlow<TrashUiState> = pdfRepository.observeTrash()
        .map { TrashUiState(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = TrashUiState()
        )

    fun restore(fileId: String) {
        viewModelScope.launch {
            when (val res = pdfRepository.restoreFromTrash(fileId)) {
                is AppResult.Success -> _events.emit(TrashEvent.ShowMessage("Restored to library"))
                is AppResult.Error -> _events.emit(TrashEvent.ShowMessage(res.failure.message))
            }
        }
    }

    fun deletePermanently(fileId: String) {
        viewModelScope.launch {
            when (val res = pdfRepository.permanentlyDelete(fileId)) {
                is AppResult.Success -> _events.emit(TrashEvent.ShowMessage("Permanently deleted"))
                is AppResult.Error -> _events.emit(TrashEvent.ShowMessage(res.failure.message))
            }
        }
    }
}
