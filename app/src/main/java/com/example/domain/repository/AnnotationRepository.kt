package com.example.domain.repository

import com.example.domain.model.AppResult
import com.example.domain.model.Bookmark
import com.example.domain.model.PdfAnnotation
import kotlinx.coroutines.flow.Flow

/**
 * Contract for PDF annotations and page bookmarks stored locally and synced as sidecar JSON.
 */
interface AnnotationRepository {
    fun observeAnnotations(fileId: String): Flow<List<PdfAnnotation>>
    fun observeAllAnnotations(): Flow<List<PdfAnnotation>>
    fun observeBookmarks(fileId: String): Flow<List<Bookmark>>
    fun observeAllBookmarks(): Flow<List<Bookmark>>

    suspend fun saveAnnotation(annotation: PdfAnnotation): AppResult<PdfAnnotation>
    suspend fun deleteAnnotation(annotationId: String): AppResult<Unit>
    suspend fun toggleBookmark(fileId: String, page: Int, label: String): AppResult<Boolean>
    suspend fun deleteBookmark(bookmarkId: String): AppResult<Unit>
}
