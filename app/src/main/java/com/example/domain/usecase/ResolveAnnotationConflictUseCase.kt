package com.example.domain.usecase

import com.example.domain.model.AnnotationBundle
import com.example.domain.model.Bookmark
import com.example.domain.model.PdfAnnotation
import com.example.domain.model.SyncState
import javax.inject.Inject

/**
 * Resolves annotation and bookmark conflicts between local Room state and remote Drive sidecar JSON.
 *
 * Conflict Policy: For every annotation ID, the record with the newer [PdfAnnotation.updatedAt] wins.
 * Bookmarks are unioned by ID (or page if generated independently), preferring the newer entry.
 * The original PDF binary is never modified.
 */
class ResolveAnnotationConflictUseCase @Inject constructor() {

    data class MergedAnnotationState(
        val annotations: List<PdfAnnotation>,
        val bookmarks: List<Bookmark>,
        val hasLocalChangesToPush: Boolean,
        val hasRemoteUpdatesToPersist: Boolean
    )

    fun merge(
        fileId: String,
        localAnnotations: List<PdfAnnotation>,
        localBookmarks: List<Bookmark>,
        remoteBundle: AnnotationBundle?
    ): MergedAnnotationState {
        if (remoteBundle == null) {
            return MergedAnnotationState(
                annotations = localAnnotations,
                bookmarks = localBookmarks,
                hasLocalChangesToPush = localAnnotations.isNotEmpty() || localBookmarks.isNotEmpty(),
                hasRemoteUpdatesToPersist = false
            )
        }

        val localMap = localAnnotations.associateBy { it.id }
        val remoteMap = remoteBundle.annotations.associateBy { it.id }
        val allIds = localMap.keys + remoteMap.keys

        var pushNeeded = false
        var persistNeeded = false
        val mergedAnnotations = mutableListOf<PdfAnnotation>()

        for (id in allIds) {
            val local = localMap[id]
            val remote = remoteMap[id]
            when {
                local != null && remote == null -> {
                    mergedAnnotations += local
                    pushNeeded = true
                }
                local == null && remote != null -> {
                    mergedAnnotations += remote.copy(fileId = fileId, syncState = SyncState.SYNCED)
                    persistNeeded = true
                }
                local != null && remote != null -> {
                    if (local.updatedAt > remote.updatedAt) {
                        mergedAnnotations += local
                        pushNeeded = true
                    } else if (remote.updatedAt > local.updatedAt) {
                        mergedAnnotations += remote.copy(fileId = fileId, syncState = SyncState.SYNCED)
                        persistNeeded = true
                    } else {
                        mergedAnnotations += local.copy(syncState = SyncState.SYNCED)
                    }
                }
            }
        }

        val localBookmarkByPage = localBookmarks.associateBy { it.page }
        val remoteBookmarkByPage = remoteBundle.bookmarks.associateBy { it.page }
        val allPages = localBookmarkByPage.keys + remoteBookmarkByPage.keys
        val mergedBookmarks = mutableListOf<Bookmark>()

        for (page in allPages.sorted()) {
            val local = localBookmarkByPage[page]
            val remote = remoteBookmarkByPage[page]
            when {
                local != null && remote == null -> {
                    mergedBookmarks += local
                    pushNeeded = true
                }
                local == null && remote != null -> {
                    mergedBookmarks += remote.copy(fileId = fileId)
                    persistNeeded = true
                }
                local != null && remote != null -> {
                    if (local.createdAt >= remote.createdAt) {
                        mergedBookmarks += local
                    } else {
                        mergedBookmarks += remote.copy(fileId = fileId)
                        persistNeeded = true
                    }
                }
            }
        }

        return MergedAnnotationState(
            annotations = mergedAnnotations.sortedWith(compareBy({ it.page }, { it.createdAt })),
            bookmarks = mergedBookmarks.sortedBy { it.page },
            hasLocalChangesToPush = pushNeeded,
            hasRemoteUpdatesToPersist = persistNeeded
        )
    }
}
