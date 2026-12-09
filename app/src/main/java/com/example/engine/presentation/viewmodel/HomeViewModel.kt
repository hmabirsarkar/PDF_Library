package com.example.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.AppResult
import com.example.domain.model.AuthAccount
import com.example.domain.model.PdfFile
import com.example.domain.model.StorageStats
import com.example.domain.model.SyncQueueItem
import com.example.domain.repository.AuthRepository
import com.example.domain.repository.PdfRepository
import com.example.domain.repository.SyncRepository
import com.example.domain.usecase.ImportPdfUseCase
import com.example.domain.usecase.SyncLibraryUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val searchQuery: String = "",
    val recentFiles: List<PdfFile> = emptyList(),
    val searchResults: List<PdfFile> = emptyList(),
    val favoriteFiles: List<PdfFile> = emptyList(),
    val account: AuthAccount = AuthAccount(null, null, null, isSignedIn = false, hasDriveAccess = false),
    val pendingSyncCount: Int = 0,
    val failedSyncCount: Int = 0,
    val storageStats: StorageStats? = null,
    val isSyncing: Boolean = false
)

sealed interface HomeEvent {
    data class ShowMessage(val message: String) : HomeEvent
    data class OpenPdf(val fileId: String) : HomeEvent
}

/**
 * ViewModel for the Home dashboard: search, sync banner, quick access, and recent files.
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val pdfRepository: PdfRepository,
    private val authRepository: AuthRepository,
    private val syncRepository: SyncRepository,
    private val importPdfUseCase: ImportPdfUseCase,
    private val syncLibraryUseCase: SyncLibraryUseCase
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _isSyncing = MutableStateFlow(false)
    private val _storageStats = MutableStateFlow<StorageStats?>(null)
    private val _events = MutableSharedFlow<HomeEvent>()
    val events: SharedFlow<HomeEvent> = _events.asSharedFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val searchResultsFlow = _searchQuery.flatMapLatest { q ->
        if (q.isBlank()) {
            pdfRepository.observeRecentPdfs(0)
        } else {
            pdfRepository.searchPdfs(q)
        }
    }

    val uiState: StateFlow<HomeUiState> = combine(
        _searchQuery,
        pdfRepository.observeRecentPdfs(10),
        searchResultsFlow,
        pdfRepository.observeFavorites(),
        authRepository.observeAccount(),
        syncRepository.observeQueue(),
        _storageStats,
        _isSyncing
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val query = values[0] as String
        @Suppress("UNCHECKED_CAST")
        val recents = values[1] as List<PdfFile>
        @Suppress("UNCHECKED_CAST")
        val searchRes = values[2] as List<PdfFile>
        @Suppress("UNCHECKED_CAST")
        val favorites = values[3] as List<PdfFile>
        val account = values[4] as AuthAccount
        @Suppress("UNCHECKED_CAST")
        val queue = values[5] as List<SyncQueueItem>
        val stats = values[6] as StorageStats?
        val syncing = values[7] as Boolean

        HomeUiState(
            searchQuery = query,
            recentFiles = recents,
            searchResults = if (query.isBlank()) emptyList() else searchRes,
            favoriteFiles = favorites,
            account = account,
            pendingSyncCount = queue.count { it.status.name in listOf("PENDING", "RUNNING") },
            failedSyncCount = queue.count { it.status.name == "FAILED" },
            storageStats = stats,
            isSyncing = syncing
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    init {
        refreshStorageStats()
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun importPdf(uriString: String) {
        viewModelScope.launch {
            when (val res = importPdfUseCase(uriString)) {
                is AppResult.Success -> {
                    refreshStorageStats()
                    _events.emit(HomeEvent.OpenPdf(res.data.id))
                }
                is AppResult.Error -> _events.emit(HomeEvent.ShowMessage(res.failure.message))
            }
        }
    }

    fun triggerSyncNow() {
        viewModelScope.launch {
            _isSyncing.value = true
            when (val res = syncLibraryUseCase()) {
                is AppResult.Success -> {
                    refreshStorageStats()
                    _events.emit(HomeEvent.ShowMessage("Sync completed"))
                }
                is AppResult.Error -> _events.emit(HomeEvent.ShowMessage(res.failure.message))
            }
            _isSyncing.value = false
        }
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            pdfRepository.getStorageStats().onSuccess { _storageStats.value = it }
        }
    }
}
