package com.example.presentation.viewmodel

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.worker.NetworkSyncMonitor
import com.example.domain.model.AppFailure
import com.example.domain.model.AppResult
import com.example.domain.model.AppSettings
import com.example.domain.model.AuthAccount
import com.example.domain.model.Folder
import com.example.domain.model.PdfFile
import com.example.domain.model.SortOrder
import com.example.domain.model.StorageStats
import com.example.domain.model.SyncQueueItem
import com.example.domain.model.ViewMode
import com.example.domain.repository.AuthRepository
import com.example.domain.repository.FolderRepository
import com.example.domain.repository.PdfRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.repository.SyncRepository
import com.example.domain.usecase.ImportPdfUseCase
import com.example.domain.usecase.SyncLibraryUseCase
import com.example.engine.PdfThumbnailLoader
import com.example.engine.ThumbnailLoadState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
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
import java.io.File
import javax.inject.Inject

data class HomeUiState(
    val searchQuery: String = "",
    val recentFiles: List<PdfFile> = emptyList(),
    val searchResults: List<PdfFile> = emptyList(),
    val favoriteFiles: List<PdfFile> = emptyList(),
    val allActiveFiles: List<PdfFile> = emptyList(),
    val allFolders: List<Folder> = emptyList(),
    val account: AuthAccount = AuthAccount(null, null, null, isSignedIn = false, hasDriveAccess = false),
    val pendingSyncCount: Int = 0,
    val failedSyncCount: Int = 0,
    val storageStats: StorageStats? = null,
    val isSyncing: Boolean = false,
    val isOnline: Boolean = true,
    val isGridView: Boolean = false,
    val sortOrder: SortOrder = SortOrder.DATE_DESC,
    val pendingDuplicate: PendingDuplicateImport? = null
)

sealed interface HomeEvent {
    data class ShowMessage(val message: String) : HomeEvent
    data class OpenPdf(val fileId: String) : HomeEvent
    data class SharePdfUri(val uri: Uri, val title: String) : HomeEvent
}

/**
 * ViewModel for the Home dashboard: search, sync & offline banners, quick access,
 * shared grid/list & sort preferences, recent files, favorites, and file actions.
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val pdfRepository: PdfRepository,
    private val folderRepository: FolderRepository,
    private val authRepository: AuthRepository,
    private val syncRepository: SyncRepository,
    private val settingsRepository: SettingsRepository,
    private val importPdfUseCase: ImportPdfUseCase,
    private val syncLibraryUseCase: SyncLibraryUseCase,
    private val networkSyncMonitor: NetworkSyncMonitor,
    private val thumbnailLoader: PdfThumbnailLoader
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _isSyncing = MutableStateFlow(false)
    private val _storageStats = MutableStateFlow<StorageStats?>(null)
    private val _pendingDuplicate = MutableStateFlow<PendingDuplicateImport?>(null)
    private val importQueue = ArrayDeque<String>()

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
        pdfRepository.observeAllActivePdfs(),
        folderRepository.observeAllFolders(),
        authRepository.observeAccount(),
        syncRepository.observeQueue(),
        settingsRepository.observeSettings(),
        networkSyncMonitor.isOnline,
        _storageStats,
        _isSyncing,
        _pendingDuplicate
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val query = values[0] as String
        @Suppress("UNCHECKED_CAST")
        val recents = values[1] as List<PdfFile>
        @Suppress("UNCHECKED_CAST")
        val searchRes = values[2] as List<PdfFile>
        @Suppress("UNCHECKED_CAST")
        val favorites = values[3] as List<PdfFile>
        @Suppress("UNCHECKED_CAST")
        val allActive = values[4] as List<PdfFile>
        @Suppress("UNCHECKED_CAST")
        val allFolders = (values[5] as List<Folder>).filterNot { it.isPersonalCategory }
        val account = values[6] as AuthAccount
        @Suppress("UNCHECKED_CAST")
        val queue = values[7] as List<SyncQueueItem>
        val settings = values[8] as AppSettings
        val isOnline = values[9] as Boolean
        val stats = values[10] as StorageStats?
        val syncing = values[11] as Boolean
        val pendingDup = values[12] as PendingDuplicateImport?

        val sortedRecents = sortFiles(recents, settings.sortOrder, useLastOpenedForDateDesc = true)
        val sortedSearch = if (query.isBlank()) {
            emptyList()
        } else {
            sortFiles(searchRes, settings.sortOrder, useLastOpenedForDateDesc = false)
        }

        HomeUiState(
            searchQuery = query,
            recentFiles = sortedRecents,
            searchResults = sortedSearch,
            favoriteFiles = favorites,
            allActiveFiles = allActive,
            allFolders = allFolders,
            account = account,
            pendingSyncCount = queue.count { it.status.name in listOf("PENDING", "RUNNING") },
            failedSyncCount = queue.count { it.status.name == "FAILED" },
            storageStats = stats,
            isSyncing = syncing,
            isOnline = isOnline,
            isGridView = settings.viewMode == ViewMode.GRID,
            sortOrder = settings.sortOrder,
            pendingDuplicate = pendingDup
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    init {
        refreshStorageStats()
    }

    private fun sortFiles(
        files: List<PdfFile>,
        order: SortOrder,
        useLastOpenedForDateDesc: Boolean
    ): List<PdfFile> = when (order) {
        SortOrder.DATE_DESC -> if (useLastOpenedForDateDesc) {
            files.sortedByDescending { it.lastOpenedAt ?: it.updatedAt }
        } else {
            files.sortedByDescending { it.updatedAt }
        }
        SortOrder.DATE_ASC -> files.sortedBy { it.updatedAt }
        SortOrder.NAME_ASC -> files.sortedBy { it.title.lowercase() }
        SortOrder.NAME_DESC -> files.sortedByDescending { it.title.lowercase() }
        SortOrder.SIZE_DESC -> files.sortedByDescending { it.sizeBytes }
        SortOrder.SIZE_ASC -> files.sortedBy { it.sizeBytes }
    }

    suspend fun loadThumbnail(file: PdfFile): ThumbnailLoadState =
        thumbnailLoader.loadOrGenerate(file)

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun toggleGridList() {
        val nextMode = if (uiState.value.isGridView) ViewMode.LIST else ViewMode.GRID
        viewModelScope.launch {
            settingsRepository.setViewMode(nextMode)
        }
    }

    fun setSortOrder(order: SortOrder) {
        viewModelScope.launch {
            settingsRepository.setSortOrder(order)
        }
    }

    fun importPdf(uriString: String) {
        importPdfs(listOf(uriString))
    }

    fun importPdfs(uriStrings: List<String>) {
        if (uriStrings.isEmpty()) return
        viewModelScope.launch {
            importQueue.addAll(uriStrings)
            if (_pendingDuplicate.value == null) {
                drainImportQueue(openSingle = uriStrings.size == 1)
            }
        }
    }

    private suspend fun drainImportQueue(openSingle: Boolean) {
        var importedCount = 0
        var lastId: String? = null
        while (importQueue.isNotEmpty()) {
            val nextUri = importQueue.removeFirst()
            when (val res = importPdfUseCase(nextUri, allowDuplicate = false)) {
                is AppResult.Success -> {
                    importedCount++
                    lastId = res.data.id
                    refreshStorageStats()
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
                        _events.emit(HomeEvent.ShowMessage(failure.message))
                    }
                }
            }
        }
        if (openSingle && importedCount == 1 && lastId != null) {
            _events.emit(HomeEvent.OpenPdf(lastId))
        } else if (importedCount > 0) {
            _events.emit(HomeEvent.ShowMessage("Imported $importedCount PDF(s)"))
        }
    }

    fun confirmDuplicateImport() {
        val dup = _pendingDuplicate.value ?: return
        _pendingDuplicate.value = null
        viewModelScope.launch {
            when (val res = importPdfUseCase(dup.uriString, allowDuplicate = true)) {
                is AppResult.Success -> {
                    refreshStorageStats()
                    if (importQueue.isEmpty()) {
                        _events.emit(HomeEvent.OpenPdf(res.data.id))
                    } else {
                        drainImportQueue(openSingle = false)
                    }
                }
                is AppResult.Error -> {
                    _events.emit(HomeEvent.ShowMessage(res.failure.message))
                    drainImportQueue(openSingle = false)
                }
            }
        }
    }

    fun dismissDuplicateImport() {
        _pendingDuplicate.value = null
        viewModelScope.launch {
            drainImportQueue(openSingle = false)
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

    fun retryFailedSync() {
        viewModelScope.launch {
            _isSyncing.value = true
            syncRepository.retryAllFailed()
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

    fun toggleFavorite(fileId: String) {
        viewModelScope.launch {
            pdfRepository.toggleFavorite(fileId)
        }
    }

    fun setKeepOffline(fileId: String, keepOffline: Boolean) {
        viewModelScope.launch {
            pdfRepository.setKeepOffline(fileId, keepOffline)
        }
    }

    fun renamePdf(fileId: String, newTitle: String) {
        viewModelScope.launch {
            when (val res = pdfRepository.renamePdf(fileId, newTitle)) {
                is AppResult.Success -> _events.emit(HomeEvent.ShowMessage("Renamed document"))
                is AppResult.Error -> _events.emit(HomeEvent.ShowMessage(res.failure.message))
            }
        }
    }

    fun moveFileToFolder(fileId: String, targetFolderId: String?) {
        viewModelScope.launch {
            when (val res = pdfRepository.moveToFolder(fileId, targetFolderId)) {
                is AppResult.Success -> _events.emit(HomeEvent.ShowMessage("Moved document"))
                is AppResult.Error -> _events.emit(HomeEvent.ShowMessage(res.failure.message))
            }
        }
    }

    fun moveToTrash(fileId: String) {
        viewModelScope.launch {
            when (val res = pdfRepository.moveToTrash(fileId)) {
                is AppResult.Success -> {
                    refreshStorageStats()
                    _events.emit(HomeEvent.ShowMessage("Moved to Trash (30-day retention)"))
                }
                is AppResult.Error -> _events.emit(HomeEvent.ShowMessage(res.failure.message))
            }
        }
    }

    fun sharePdf(file: PdfFile) {
        viewModelScope.launch {
            when (val pathRes = pdfRepository.ensureReadablePath(file.id)) {
                is AppResult.Success -> {
                    val f = File(pathRes.data)
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        f
                    )
                    _events.emit(HomeEvent.SharePdfUri(uri, file.title))
                }
                is AppResult.Error -> _events.emit(HomeEvent.ShowMessage(pathRes.failure.message))
            }
        }
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            pdfRepository.getStorageStats().onSuccess { _storageStats.value = it }
        }
    }
}
