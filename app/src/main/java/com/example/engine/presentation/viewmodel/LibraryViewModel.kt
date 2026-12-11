package com.example.presentation.viewmodel

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.AppFailure
import com.example.domain.model.AppResult
import com.example.domain.model.AppSettings
import com.example.domain.model.Folder
import com.example.domain.model.PdfFile
import com.example.domain.model.SortOrder
import com.example.domain.model.ViewMode
import com.example.domain.repository.FolderRepository
import com.example.domain.repository.PdfRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.usecase.ImportPdfUseCase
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

enum class LibraryTab {
    ALL,
    OFFLINE,
    DRIVE_ONLY
}

data class LibraryUiState(
    val selectedTab: LibraryTab = LibraryTab.ALL,
    val isGridView: Boolean = false,
    val viewMode: ViewMode = ViewMode.LIST,
    val sortOrder: SortOrder = SortOrder.DATE_DESC,
    val currentFolderId: String? = null,
    val folderBreadcrumbs: List<Folder> = emptyList(),
    val folders: List<Folder> = emptyList(),
    val allFolders: List<Folder> = emptyList(),
    val files: List<PdfFile> = emptyList(),
    val allActiveFiles: List<PdfFile> = emptyList(),
    val secureFileCount: Int = 0,
    val searchQuery: String = "",
    val showFavoritesOnly: Boolean = false,
    val selectedFileIds: Set<String> = emptySet(),
    val pendingDuplicate: PendingDuplicateImport? = null
) {
    val isSelectionMode: Boolean get() = selectedFileIds.isNotEmpty()
}

sealed interface LibraryEvent {
    data class ShowMessage(val message: String) : LibraryEvent
    data class SharePdfUris(val uris: List<Uri>, val title: String) : LibraryEvent
}

/**
 * ViewModel for My PDFs library: tabs, search, grid/list & sort shared via DataStore,
 * multi-select batch actions, duplicate import prompts, and folder operations.
 */
@HiltViewModel
class LibraryViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val pdfRepository: PdfRepository,
    private val folderRepository: FolderRepository,
    private val importPdfUseCase: ImportPdfUseCase,
    private val settingsRepository: SettingsRepository,
    private val thumbnailLoader: PdfThumbnailLoader
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(LibraryTab.ALL)
    private val _currentFolderId = MutableStateFlow<String?>(null)
    private val _searchQuery = MutableStateFlow("")
    private val _showFavoritesOnly = MutableStateFlow(false)
    private val _selectedFileIds = MutableStateFlow<Set<String>>(emptySet())
    private val _pendingDuplicate = MutableStateFlow<PendingDuplicateImport?>(null)
    private val importQueue = ArrayDeque<Pair<String, String?>>()

    private val _events = MutableSharedFlow<LibraryEvent>()
    val events: SharedFlow<LibraryEvent> = _events.asSharedFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val childFoldersFlow = _currentFolderId.flatMapLatest { parentId ->
        folderRepository.observeFolders(parentId)
    }

    val uiState: StateFlow<LibraryUiState> = combine(
        _selectedTab,
        settingsRepository.observeSettings(),
        _currentFolderId,
        childFoldersFlow,
        folderRepository.observeAllFolders(),
        pdfRepository.observeAllActivePdfs(),
        pdfRepository.observeEncryptedPdfs().map { it.size },
        _searchQuery,
        _showFavoritesOnly,
        _selectedFileIds,
        _pendingDuplicate
    ) { values ->
        val tab = values[0] as LibraryTab
        val settings = values[1] as AppSettings
        val currentFolder = values[2] as String?
        @Suppress("UNCHECKED_CAST")
        val childFolders = (values[3] as List<Folder>).filterNot { it.isPersonalCategory }
        @Suppress("UNCHECKED_CAST")
        val allFolders = (values[4] as List<Folder>).filterNot { it.isPersonalCategory }
        @Suppress("UNCHECKED_CAST")
        val allPdfs = values[5] as List<PdfFile>
        val secureCount = values[6] as Int
        val query = values[7] as String
        val favOnly = values[8] as Boolean
        @Suppress("UNCHECKED_CAST")
        val selectedIds = values[9] as Set<String>
        val pendingDup = values[10] as PendingDuplicateImport?

        val filteredByFolder = if (query.isNotBlank() || favOnly) {
            allPdfs
        } else {
            allPdfs.filter { it.folderId == currentFolder }
        }

        val filteredByTab = filteredByFolder.filter { file ->
            when (tab) {
                LibraryTab.ALL -> true
                LibraryTab.OFFLINE -> file.hasLocalCopy || file.isOffline
                LibraryTab.DRIVE_ONLY -> !file.hasLocalCopy && !file.driveId.isNullOrBlank()
            }
        }

        val filteredByQuery = if (query.isBlank()) {
            filteredByTab
        } else {
            val q = query.trim().lowercase()
            filteredByTab.filter {
                it.title.lowercase().contains(q) ||
                    (it.extractedText?.lowercase()?.contains(q) == true)
            }
        }

        val matchingFiles = if (favOnly) filteredByQuery.filter { it.isFavorite } else filteredByQuery
        val sortedFiles = sortPdfFiles(matchingFiles, settings.sortOrder)

        val activeIdSet = allPdfs.map { it.id }.toSet()
        val validSelection = selectedIds.intersect(activeIdSet)

        val sortedChildFolders = childFolders.sortedBy { it.name.lowercase() }
        val breadcrumbs = buildBreadcrumbs(currentFolder, allFolders)

        LibraryUiState(
            selectedTab = tab,
            isGridView = settings.viewMode == ViewMode.GRID,
            viewMode = settings.viewMode,
            sortOrder = settings.sortOrder,
            currentFolderId = currentFolder,
            folderBreadcrumbs = breadcrumbs,
            folders = if (query.isBlank()) sortedChildFolders else emptyList(),
            allFolders = allFolders,
            files = sortedFiles,
            allActiveFiles = allPdfs,
            secureFileCount = secureCount,
            searchQuery = query,
            showFavoritesOnly = favOnly,
            selectedFileIds = validSelection,
            pendingDuplicate = pendingDup
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryUiState()
    )

    private fun sortPdfFiles(files: List<PdfFile>, order: SortOrder): List<PdfFile> =
        when (order) {
            SortOrder.DATE_DESC -> files.sortedByDescending { it.updatedAt }
            SortOrder.DATE_ASC -> files.sortedBy { it.updatedAt }
            SortOrder.NAME_ASC -> files.sortedBy { it.title.lowercase() }
            SortOrder.NAME_DESC -> files.sortedByDescending { it.title.lowercase() }
            SortOrder.SIZE_DESC -> files.sortedByDescending { it.sizeBytes }
            SortOrder.SIZE_ASC -> files.sortedBy { it.sizeBytes }
        }

    private fun buildBreadcrumbs(currentId: String?, allFolders: List<Folder>): List<Folder> {
        if (currentId == null) return emptyList()
        val byId = allFolders.associateBy { it.id }
        val chain = mutableListOf<Folder>()
        var cursor: String? = currentId
        var guard = 0
        while (cursor != null && guard++ < 20) {
            val folder = byId[cursor] ?: break
            chain.add(0, folder)
            cursor = folder.parentId
        }
        return chain
    }

    suspend fun loadThumbnail(file: PdfFile): ThumbnailLoadState =
        thumbnailLoader.loadOrGenerate(file)

    fun selectTab(tab: LibraryTab) {
        _selectedTab.value = tab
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

    fun toggleFavoritesFilter() {
        _showFavoritesOnly.value = !_showFavoritesOnly.value
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun openFolder(folderId: String?) {
        _selectedFileIds.value = emptySet()
        _currentFolderId.value = folderId
    }

    fun navigateUpFolder(): Boolean {
        val current = _currentFolderId.value ?: return false
        val parent = uiState.value.allFolders.firstOrNull { it.id == current }?.parentId
        _selectedFileIds.value = emptySet()
        _currentFolderId.value = parent
        return true
    }

    fun enterSelection(fileId: String) {
        _selectedFileIds.value = _selectedFileIds.value + fileId
    }

    fun toggleFileSelection(fileId: String) {
        val current = _selectedFileIds.value
        _selectedFileIds.value = if (fileId in current) current - fileId else current + fileId
    }

    fun selectAllVisible() {
        _selectedFileIds.value = uiState.value.files.map { it.id }.toSet()
    }

    fun clearSelection() {
        _selectedFileIds.value = emptySet()
    }

    fun importPdf(uriString: String) {
        importPdfs(listOf(uriString))
    }

    fun importPdfs(uriStrings: List<String>) {
        if (uriStrings.isEmpty()) return
        val targetFolder = _currentFolderId.value
        viewModelScope.launch {
            uriStrings.forEach { uri -> importQueue.addLast(uri to targetFolder) }
            if (_pendingDuplicate.value == null) {
                drainImportQueue()
            }
        }
    }

    private suspend fun drainImportQueue() {
        var importedCount = 0
        var lastTitle = ""
        while (importQueue.isNotEmpty()) {
            val (uri, folder) = importQueue.removeFirst()
            when (val res = importPdfUseCase(uri, folderId = folder, allowDuplicate = false)) {
                is AppResult.Success -> {
                    importedCount++
                    lastTitle = res.data.title
                }
                is AppResult.Error -> {
                    val failure = res.failure
                    if (failure is AppFailure.DuplicateFile) {
                        _pendingDuplicate.value = PendingDuplicateImport(
                            uriString = uri,
                            existingTitle = failure.existingTitle,
                            folderId = folder
                        )
                        if (importedCount > 0) {
                            _events.emit(LibraryEvent.ShowMessage("Imported $importedCount PDF(s)"))
                        }
                        return
                    } else {
                        _events.emit(LibraryEvent.ShowMessage(failure.message))
                    }
                }
            }
        }
        if (importedCount == 1) {
            _events.emit(LibraryEvent.ShowMessage("Imported $lastTitle"))
        } else if (importedCount > 1) {
            _events.emit(LibraryEvent.ShowMessage("Imported $importedCount PDFs"))
        }
    }

    fun confirmDuplicateImport() {
        val dup = _pendingDuplicate.value ?: return
        _pendingDuplicate.value = null
        viewModelScope.launch {
            when (
                val res = importPdfUseCase(
                    uriString = dup.uriString,
                    folderId = dup.folderId,
                    allowDuplicate = true
                )
            ) {
                is AppResult.Success -> _events.emit(LibraryEvent.ShowMessage("Imported ${res.data.title}"))
                is AppResult.Error -> _events.emit(LibraryEvent.ShowMessage(res.failure.message))
            }
            drainImportQueue()
        }
    }

    fun dismissDuplicateImport() {
        _pendingDuplicate.value = null
        viewModelScope.launch {
            drainImportQueue()
        }
    }

    fun createFolder(name: String) {
        viewModelScope.launch {
            when (val res = folderRepository.createFolder(name, _currentFolderId.value)) {
                is AppResult.Success -> _events.emit(LibraryEvent.ShowMessage("Created folder ${res.data.name}"))
                is AppResult.Error -> _events.emit(LibraryEvent.ShowMessage(res.failure.message))
            }
        }
    }

    fun renameFolder(folderId: String, newName: String) {
        viewModelScope.launch {
            when (val res = folderRepository.renameFolder(folderId, newName)) {
                is AppResult.Success -> _events.emit(LibraryEvent.ShowMessage("Folder renamed"))
                is AppResult.Error -> _events.emit(LibraryEvent.ShowMessage(res.failure.message))
            }
        }
    }

    fun deleteFolder(folderId: String) {
        viewModelScope.launch {
            when (val res = folderRepository.deleteFolder(folderId)) {
                is AppResult.Success -> _events.emit(LibraryEvent.ShowMessage("Folder deleted; files moved to Trash"))
                is AppResult.Error -> _events.emit(LibraryEvent.ShowMessage(res.failure.message))
            }
        }
    }

    fun renamePdf(fileId: String, newTitle: String) {
        viewModelScope.launch {
            when (val res = pdfRepository.renamePdf(fileId, newTitle)) {
                is AppResult.Success -> _events.emit(LibraryEvent.ShowMessage("Renamed document"))
                is AppResult.Error -> _events.emit(LibraryEvent.ShowMessage(res.failure.message))
            }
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

    fun moveFileToFolder(fileId: String, targetFolderId: String?) {
        viewModelScope.launch {
            when (val res = pdfRepository.moveToFolder(fileId, targetFolderId)) {
                is AppResult.Success -> _events.emit(LibraryEvent.ShowMessage("Moved document"))
                is AppResult.Error -> _events.emit(LibraryEvent.ShowMessage(res.failure.message))
            }
        }
    }

    fun moveToTrash(fileId: String) {
        viewModelScope.launch {
            when (val res = pdfRepository.moveToTrash(fileId)) {
                is AppResult.Success -> _events.emit(LibraryEvent.ShowMessage("Moved to Trash (30-day retention)"))
                is AppResult.Error -> _events.emit(LibraryEvent.ShowMessage(res.failure.message))
            }
        }
    }

    fun moveSelectedToTrash() {
        val ids = _selectedFileIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            ids.forEach { pdfRepository.moveToTrash(it) }
            _selectedFileIds.value = emptySet()
            _events.emit(LibraryEvent.ShowMessage("Moved ${ids.size} PDF(s) to Trash"))
        }
    }

    fun moveSelectedToFolder(targetFolderId: String?) {
        val ids = _selectedFileIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            ids.forEach { pdfRepository.moveToFolder(it, targetFolderId) }
            _selectedFileIds.value = emptySet()
            _events.emit(LibraryEvent.ShowMessage("Moved ${ids.size} PDF(s)"))
        }
    }

    fun setSelectedKeepOffline(keepOffline: Boolean) {
        val ids = _selectedFileIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            ids.forEach { pdfRepository.setKeepOffline(it, keepOffline) }
            _selectedFileIds.value = emptySet()
            _events.emit(
                LibraryEvent.ShowMessage(
                    if (keepOffline) "Kept ${ids.size} PDF(s) offline"
                    else "Removed offline pin from ${ids.size} PDF(s)"
                )
            )
        }
    }

    fun sharePdf(file: PdfFile) {
        sharePdfs(listOf(file))
    }

    fun shareSelectedPdfs() {
        val ids = _selectedFileIds.value
        val selected = uiState.value.files.filter { it.id in ids }
        if (selected.isEmpty()) return
        sharePdfs(selected)
        _selectedFileIds.value = emptySet()
    }

    private fun sharePdfs(files: List<PdfFile>) {
        viewModelScope.launch {
            val uris = mutableListOf<Uri>()
            for (file in files) {
                when (val pathRes = pdfRepository.ensureReadablePath(file.id)) {
                    is AppResult.Success -> {
                        val f = File(pathRes.data)
                        uris += FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            f
                        )
                    }
                    is AppResult.Error -> _events.emit(LibraryEvent.ShowMessage(pathRes.failure.message))
                }
            }
            if (uris.isNotEmpty()) {
                val subject = if (files.size == 1) files.first().title else "${files.size} PDFs"
                _events.emit(LibraryEvent.SharePdfUris(uris, subject))
            }
        }
    }
}
