package com.example.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.AppResult
import com.example.domain.model.AppSettings
import com.example.domain.model.AuthAccount
import com.example.domain.model.QueueStatus
import com.example.domain.model.StorageStats
import com.example.domain.model.SyncQueueItem
import com.example.domain.repository.AuthRepository
import com.example.domain.repository.PdfRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.repository.SyncRepository
import com.example.domain.usecase.SyncLibraryUseCase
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

data class CloudUiState(
    val account: AuthAccount = AuthAccount(null, null, null, isSignedIn = false, hasDriveAccess = false),
    val settings: AppSettings = AppSettings(),
    val pendingItems: List<SyncQueueItem> = emptyList(),
    val failedItems: List<SyncQueueItem> = emptyList(),
    val fileTitles: Map<String, String> = emptyMap(),
    val storageStats: StorageStats? = null,
    val isSyncing: Boolean = false
)

sealed interface CloudEvent {
    data class ShowMessage(val message: String) : CloudEvent
}

/**
 * ViewModel for Cloud Services: Drive connection, queue inspection, Failed retries, and storage metrics.
 */
@HiltViewModel
class CloudViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val settingsRepository: SettingsRepository,
    private val syncRepository: SyncRepository,
    private val pdfRepository: PdfRepository,
    private val syncLibraryUseCase: SyncLibraryUseCase
) : ViewModel() {

    private val _storageStats = MutableStateFlow<StorageStats?>(null)
    private val _isSyncing = MutableStateFlow(false)
    private val _events = MutableSharedFlow<CloudEvent>()
    val events: SharedFlow<CloudEvent> = _events.asSharedFlow()

    val uiState: StateFlow<CloudUiState> = combine(
        authRepository.observeAccount(),
        settingsRepository.observeSettings(),
        syncRepository.observeQueue(),
        pdfRepository.observeAllActivePdfs(),
        _storageStats,
        _isSyncing
    ) { values ->
        val account = values[0] as AuthAccount
        val settings = values[1] as AppSettings
        @Suppress("UNCHECKED_CAST")
        val queue = values[2] as List<SyncQueueItem>
        @Suppress("UNCHECKED_CAST")
        val pdfs = values[3] as List<com.example.domain.model.PdfFile>
        val stats = values[4] as StorageStats?
        val syncing = values[5] as Boolean

        CloudUiState(
            account = account,
            settings = settings,
            pendingItems = queue.filter { it.status == QueueStatus.PENDING || it.status == QueueStatus.RUNNING },
            failedItems = queue.filter { it.status == QueueStatus.FAILED },
            fileTitles = pdfs.associateBy({ it.id }, { it.title }),
            storageStats = stats,
            isSyncing = syncing
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CloudUiState()
    )

    init {
        refreshStorage()
    }

    fun setAutoSync(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoSyncEnabled(enabled) }
    }

    fun setWifiOnly(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setWifiOnlySync(enabled) }
    }

    fun syncNow() {
        viewModelScope.launch {
            _isSyncing.value = true
            when (val res = syncLibraryUseCase()) {
                is AppResult.Success -> {
                    refreshStorage()
                    _events.emit(CloudEvent.ShowMessage("Google Drive sync finished"))
                }
                is AppResult.Error -> _events.emit(CloudEvent.ShowMessage(res.failure.message))
            }
            _isSyncing.value = false
        }
    }

    fun retryItem(queueId: String) {
        viewModelScope.launch { syncRepository.retryItem(queueId) }
    }

    fun retryAllFailed() {
        viewModelScope.launch { syncRepository.retryAllFailed() }
    }

    fun refreshStorage() {
        viewModelScope.launch {
            pdfRepository.getStorageStats().onSuccess { _storageStats.value = it }
        }
    }
}
