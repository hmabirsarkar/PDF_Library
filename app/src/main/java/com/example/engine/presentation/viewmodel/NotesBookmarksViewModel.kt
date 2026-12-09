package com.example.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.Bookmark
import com.example.domain.model.PdfAnnotation
import com.example.domain.model.PdfFile
import com.example.domain.repository.AnnotationRepository
import com.example.domain.repository.PdfRepository
import dagger.hilt.android.lifecycle.HiltViewModel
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
    val notes: List<AnnotatedEntry> = emptyList(),
    val bookmarks: List<BookmarkEntry> = emptyList()
)

/**
 * ViewModel aggregating all annotations/notes and bookmarks across the library.
 */
@HiltViewModel
class NotesBookmarksViewModel @Inject constructor(
    private val annotationRepository: AnnotationRepository,
    pdfRepository: PdfRepository
) : ViewModel() {

    val uiState: StateFlow<NotesBookmarksUiState> = combine(
        annotationRepository.observeAllAnnotations(),
        annotationRepository.observeAllBookmarks(),
        pdfRepository.observeAllActivePdfs()
    ) { annotations, bookmarks, files ->
        val titleMap = files.associateBy({ it.id }, { it.title })
        NotesBookmarksUiState(
            notes = annotations.map { ann ->
                AnnotatedEntry(ann, titleMap[ann.fileId] ?: "Document")
            },
            bookmarks = bookmarks.map { bm ->
                BookmarkEntry(bm, titleMap[bm.fileId] ?: "Document")
            }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = NotesBookmarksUiState()
    )

    fun deleteAnnotation(annotationId: String) {
        viewModelScope.launch { annotationRepository.deleteAnnotation(annotationId) }
    }

    fun deleteBookmark(bookmarkId: String) {
        viewModelScope.launch { annotationRepository.deleteBookmark(bookmarkId) }
    }
}
