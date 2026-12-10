package com.example.presentation.viewmodel

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.AppResult
import com.example.domain.model.Folder
import com.example.domain.model.PdfFile
import com.example.domain.repository.FolderRepository
import com.example.domain.repository.PdfRepository
import com.example.domain.usecase.ImportPdfUseCase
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
    val currentFolderId: String? = null,
    val folderBreadcrumbs: List<Folder> = emptyList(),
    val folders: List<Folder> = emptyList(),
    val allFolders: List<Folder> = emptyList(),
    val files: List<PdfFile> = emptyList(),
    val secureFileCount: Int = 0,
    val searchQuery: String = "",
    val showFavoritesOnly: Boolean = false
)

sealed interface LibraryEvent {
    data class ShowMessage(val message: String) : LibraryEvent
    data class SharePdfUri(val uri: Uri, val title: String) : LibraryEvent
}

/**
 * ViewModel for My PDFs library: tabs, grid/list toggle, nested folders, Personal Documents, and file actions.
 */
@HiltViewModel
class LibraryViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val pdfRepository: PdfRepository,
    private val folderRepository: FolderRepository,
    private val importPdfUseCase: ImportPdfUseCase
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(LibraryTab.ALL)
    private val _isGridView = MutableStateFlow(false)
    private val _currentFolderId = MutableStateFlow<String?>(null)
    private val _searchQuery = MutableStateFlow("")
    private val _showFavoritesOnly = MutableStateFlow(false)
    private val _events = MutableSharedFlow<LibraryEvent>()
    val events: SharedFlow<LibraryEvent> = _events.asSharedFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val childFoldersFlow = _currentFolderId.flatMapLatest { parentId ->
        folderRepository.observeFolders(parentId)
    }

    val uiState: StateFlow<LibraryUiState> = combine(
        _selectedTab,
        _isGridView,
        _currentFolderId,
        childFoldersFlow,
        folderRepository.observeAllFolders(),
        pdfRepository.observeAllActivePdfs(),
        pdfRepository.observeEncryptedPdfs().map { it.size },
        _searchQuery,
        _showFavoritesOnly
    ) { values ->
        val tab = values[0] as LibraryTab
        val grid = values[1] as Boolean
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

        val finalFiles = if (favOnly) filteredByQuery.filter { it.isFavorite } else filteredByQuery
        val breadcrumbs = buildBreadcrumbs(currentFolder, allFolders)

        LibraryUiState(
            selectedTab = tab,
            isGridView = grid,
            currentFolderId = currentFolder,
            folderBreadcrumbs = breadcrumbs,
            folders = if (query.isBlank()) childFolders else emptyList(),
            allFolders = allFolders,
            files = finalFiles,
            secureFileCount = secureCount,
            searchQuery = query,
            showFavoritesOnly = favOnly
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryUiState()
    )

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

    fun selectTab(tab: LibraryTab) {
        _selectedTab.value = tab
    }

    fun toggleGridList() {
        _isGridView.value = !_isGridView.value
    }

    fun toggleFavoritesFilter() {
        _showFavoritesOnly.value = !_showFavoritesOnly.value
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun openFolder(folderId: String?) {
        _currentFolderId.value = folderId
    }

    fun navigateUpFolder(): Boolean {
        val current = _currentFolderId.value ?: return false
        val parent = uiState.value.allFolders.firstOrNull { it.id == current }?.parentId
        _currentFolderId.value = parent
        return true
    }

    fun importPdf(uriString: String) {
        viewModelScope.launch {
            when (val res = importPdfUseCase(uriString, folderId = _currentFolderId.value)) {
                is AppResult.Success -> _events.emit(LibraryEvent.ShowMessage("Imported ${res.data.title}"))
                is AppResult.Error -> _events.emit(LibraryEvent.ShowMessage(res.failure.message))
            }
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
                is AppResult.Success -> _events.emit(LibraryEvent.ShowMessage("Folder deleted"))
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
                    _events.emit(LibraryEvent.SharePdfUri(uri, file.title))
                }
                is AppResult.Error -> _events.emit(LibraryEvent.ShowMessage(pathRes.failure.message))
            }
        }
    }
}
