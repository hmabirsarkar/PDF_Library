package com.example.domain

import com.example.domain.model.AnnotationBundle
import com.example.domain.model.AnnotationType
import com.example.domain.model.Bookmark
import com.example.domain.model.NormalizedRect
import com.example.domain.model.PdfAnnotation
import com.example.domain.model.SyncState
import com.example.domain.usecase.ResolveAnnotationConflictUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying last-write-wins conflict resolution for sidecar annotations and bookmarks.
 */
class AnnotationConflictResolutionTest {

    private val useCase = ResolveAnnotationConflictUseCase()

    @Test
    fun `newer updatedAt wins per annotation ID and disjoint entries merge`() {
        val localNewer = annotation(id = "a1", noteText = "Local newer edit", updatedAt = 500L)
        val localOlder = annotation(id = "a2", noteText = "Local stale edit", updatedAt = 100L)
        val localOnly = annotation(id = "a3", noteText = "Local only", updatedAt = 300L)

        val remoteOlder = annotation(id = "a1", noteText = "Remote older edit", updatedAt = 200L)
        val remoteNewer = annotation(id = "a2", noteText = "Remote fresher edit", updatedAt = 900L)
        val remoteOnly = annotation(id = "a4", noteText = "Remote only", updatedAt = 400L)

        val localBookmarks = listOf(Bookmark("b1", "file1", page = 1, label = "Page 2", createdAt = 100L))
        val remoteBookmarks = listOf(Bookmark("b2", "file1", page = 4, label = "Page 5", createdAt = 200L))

        val merged = useCase.merge(
            fileId = "file1",
            localAnnotations = listOf(localNewer, localOlder, localOnly),
            localBookmarks = localBookmarks,
            remoteBundle = AnnotationBundle(
                fileId = "file1",
                annotations = listOf(remoteOlder, remoteNewer, remoteOnly),
                bookmarks = remoteBookmarks,
                updatedAt = 900L
            )
        )

        assertTrue(merged.hasLocalChangesToPush)
        assertTrue(merged.hasRemoteUpdatesToPersist)

        val byId = merged.annotations.associateBy { it.id }
        assertEquals("Local newer edit", byId["a1"]?.noteText)
        assertEquals("Remote fresher edit", byId["a2"]?.noteText)
        assertEquals("Local only", byId["a3"]?.noteText)
        assertEquals("Remote only", byId["a4"]?.noteText)
        assertEquals(SyncState.SYNCED, byId["a2"]?.syncState)
        assertEquals(SyncState.SYNCED, byId["a4"]?.syncState)

        assertEquals(listOf(1, 4), merged.bookmarks.map { it.page })
    }

    private fun annotation(id: String, noteText: String, updatedAt: Long): PdfAnnotation = PdfAnnotation(
        id = id,
        fileId = "file1",
        page = 0,
        type = AnnotationType.NOTE,
        rects = listOf(NormalizedRect(0.1f, 0.1f, 0.2f, 0.2f)),
        colorArgb = 0xFFFFEB3B,
        noteText = noteText,
        createdAt = 50L,
        updatedAt = updatedAt,
        syncState = SyncState.PENDING
    )
}
