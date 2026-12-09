package com.example.domain

import com.example.domain.model.PdfFile
import com.example.domain.model.SyncState
import com.example.domain.usecase.EvictCacheUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying LRU cache eviction preserves Keep Offline, pending uploads,
 * and prioritizes least-recently-used non-favorite files.
 */
class CacheEvictionPolicyTest {

    private val useCase = EvictCacheUseCase()

    @Test
    fun `never evicts keep-offline or unsynced pending uploads`() {
        val keepOffline = pdf(id = "keep", size = 300L, isOffline = true, syncState = SyncState.SYNCED, lastOpened = 10L)
        val pendingUpload = pdf(id = "pending", size = 300L, driveId = null, syncState = SyncState.PENDING, lastOpened = 15L)
        val evictableOld = pdf(id = "old", size = 250L, isOffline = false, syncState = SyncState.SYNCED, lastOpened = 20L)
        val evictableNew = pdf(id = "new", size = 250L, isOffline = false, syncState = SyncState.SYNCED, lastOpened = 200L)

        val candidates = useCase.selectCandidatesForEviction(
            files = listOf(keepOffline, pendingUpload, evictableOld, evictableNew),
            cacheLimitBytes = 850L,
            recentAutoCacheCount = 1
        )

        val candidateIds = candidates.map { it.id }
        assertFalse(candidateIds.contains("keep"))
        assertFalse(candidateIds.contains("pending"))
        assertTrue(candidateIds.contains("old"))
        assertEquals(listOf("old"), candidateIds)
    }

    @Test
    fun `evicts non-favorite oldest files before favorites when over limit`() {
        val favOld = pdf(id = "fav_old", size = 100L, isFavorite = true, lastOpened = 5L)
        val regularOld = pdf(id = "reg_old", size = 100L, isFavorite = false, lastOpened = 10L)
        val regularRecent = pdf(id = "reg_recent", size = 100L, isFavorite = false, lastOpened = 500L)

        val candidates = useCase.selectCandidatesForEviction(
            files = listOf(favOld, regularOld, regularRecent),
            cacheLimitBytes = 200L,
            recentAutoCacheCount = 1
        )

        assertEquals(listOf("reg_old"), candidates.map { it.id })
    }

    private fun pdf(
        id: String,
        size: Long,
        driveId: String? = "drive_$id",
        isOffline: Boolean = false,
        isFavorite: Boolean = false,
        syncState: SyncState = SyncState.SYNCED,
        lastOpened: Long? = 100L
    ): PdfFile = PdfFile(
        id = id,
        title = "$id.pdf",
        driveId = driveId,
        localPath = null,
        cachePath = "/cache/$id.pdf",
        sizeBytes = size,
        pageCount = 5,
        folderId = null,
        isFavorite = isFavorite,
        isOffline = isOffline,
        isEncrypted = false,
        syncState = syncState,
        lastOpenedAt = lastOpened,
        lastReadPage = 0,
        createdAt = 1L,
        updatedAt = lastOpened ?: 1L,
        deletedAt = null
    )
}
