package com.example.domain.usecase

import com.example.domain.model.PdfFile
import com.example.domain.model.SyncState
import javax.inject.Inject

/**
 * Pure domain policy deciding which cached PDFs can be evicted to stay within [cacheLimitBytes].
 *
 * Guarantees:
 * - Files marked [PdfFile.isOffline] ("Keep Offline") are never evicted.
 * - Files not yet safely backed up to Drive (`driveId == null` or `syncState != SyncState.SYNCED`)
 *   are never evicted so user data is never lost.
 * - Top [recentAutoCacheCount] most recently opened files and favorites are preserved whenever possible,
 *   while least-recently-used eligible cache entries are evicted first until total cache fits.
 */
class EvictCacheUseCase @Inject constructor() {

    /**
     * Returns the ordered list of [PdfFile] records whose cached local copy should be evicted
     * so total cached bytes fall at or below [cacheLimitBytes].
     */
    fun selectCandidatesForEviction(
        files: List<PdfFile>,
        cacheLimitBytes: Long,
        recentAutoCacheCount: Int = 10
    ): List<PdfFile> {
        val cachedFiles = files.filter { !it.cachePath.isNullOrBlank() && it.deletedAt == null }
        val totalCacheBytes = cachedFiles.sumOf { it.sizeBytes }
        if (totalCacheBytes <= cacheLimitBytes) return emptyList()

        val recentProtectedIds = files
            .filter { it.deletedAt == null && it.lastOpenedAt != null }
            .sortedByDescending { it.lastOpenedAt ?: 0L }
            .take(recentAutoCacheCount)
            .map { it.id }
            .toSet()

        // Eviction priority:
        // Tier 1: Not Keep Offline, safely uploaded, not favorite, not in top 10 recent
        // Tier 2: Only if still over limit and not Keep Offline / not pending upload, evict oldest recent/favorite cache
        val evictable = cachedFiles.filter { file ->
            !file.isOffline && file.isSafelyUploaded
        }

        val tierOne = evictable
            .filter { !it.isFavorite && it.id !in recentProtectedIds }
            .sortedBy { it.lastOpenedAt ?: it.updatedAt }

        val tierTwo = evictable
            .filter { it.isFavorite || it.id in recentProtectedIds }
            .sortedBy { it.lastOpenedAt ?: it.updatedAt }

        val orderedCandidates = tierOne + tierTwo
        var remainingBytes = totalCacheBytes
        val selected = mutableListOf<PdfFile>()

        for (candidate in orderedCandidates) {
            if (remainingBytes <= cacheLimitBytes) break
            selected += candidate
            remainingBytes -= candidate.sizeBytes
        }
        return selected
    }
}
