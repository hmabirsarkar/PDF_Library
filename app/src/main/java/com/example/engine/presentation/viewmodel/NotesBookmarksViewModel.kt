package com.example.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.AnnotationType
import com.example.domain.model.Bookmark
import com.example.domain.model.PdfAnnotation
import com.example.domain.model.PdfFile
import com.example.domain.repository.AnnotationRepository
import com.example.domain.repository.PdfRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AnnotatedEntry(
    val annotation: PdfAnnotation,
    val fileTitle: String
)

data class BookmarkEntry(
    val bookmark: Bookmark,
    val fileTitle: String
)

data class NotesBookmarksUiState(
    val highlights: List<AnnotatedEntry> = emptyList(),
    val notes: List<AnnotatedEntry> = emptyList(),
    val bookmarks: List<BookmarkEntry> = emptyList(),
    val files: List<PdfFile> = emptyList(),
    val searchQuery: String = "",
    val selectedFileId: String? = null
)

/**
 * ViewModel aggregating highlights, notes, and bookmarks across all active PDFs,
 * with search, file-based filtering, and confirmation-backed deletion.
 */
@HiltViewModel
class NotesBookmarksViewModel @Inject constructor(
    private val annotationRepository: AnnotationRepository,
    pdfRepository: PdfRepository
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _selectedFileId = MutableStateFlow<String?>(null)

    val uiState: StateFlow<NotesBookmarksUiState> = combine(
        annotationRepository.observeAllAnnotations(),
        annotationRepository.observeAllBookmarks(),
        pdfRepository.observeAllActivePdfs(),
        _searchQuery,
        _selectedFileId
    ) { annotations, bookmarks, files, query, fileFilter ->
        val titleMap = files.associateBy({ it.id }, { it.title })
        val q = query.trim().lowercase()

        val allAnnotated = annotations.map { ann ->
            AnnotatedEntry(ann, titleMap[ann.fileId] ?: "Document")
        }
        val allBookmarks = bookmarks.map { bm ->
            BookmarkEntry(bm, titleMap[bm.fileId] ?: "Document")
        }

        val filteredAnnotated = allAnnotated.filter { entry ->
            val matchesFile = fileFilter == null || entry.annotation.fileId == fileFilter
            val matchesQuery = q.isEmpty() ||
                entry.fileTitle.lowercase().contains(q) ||
                (entry.annotation.noteText?.lowercase()?.contains(q) == true) ||
                "page ${entry.annotation.page + 1}".contains(q)
            matchesFile && matchesQuery
        }

        val filteredBookmarks = allBookmarks.filter { entry ->
            val matchesFile = fileFilter == null || entry.bookmark.fileId == fileFilter
            val matchesQuery = q.isEmpty() ||
                entry.fileTitle.lowercase().contains(q) ||
                entry.bookmark.label.lowercase().contains(q) ||
                "page ${entry.bookmark.page + 1}".contains(q)
            matchesFile && matchesQuery
        }

        val highlights = filteredAnnotated.filter {
            it.annotation.type == AnnotationType.HIGHLIGHT || it.annotation.type == AnnotationType.UNDERLINE
        }
        val notes = filteredAnnotated.filter {
            it.annotation.type == AnnotationType.NOTE
        }

        NotesBookmarksUiState(
            highlights = highlights,
            notes = notes,
            bookmarks = filteredBookmarks,
            files = files,
            searchQuery = query,
            selectedFileId = fileFilter
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = NotesBookmarksUiState()
    )

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSelectedFileFilter(fileId: String?) {
        _selectedFileId.value = fileId
    }

    fun deleteAnnotation(annotationId: String) {
        viewModelScope.launch { annotationRepository.deleteAnnotation(annotationId) }
    }

    fun deleteBookmark(bookmarkId: String) {
        viewModelScope.launch { annotationRepository.deleteBookmark(bookmarkId) }
    }
}
