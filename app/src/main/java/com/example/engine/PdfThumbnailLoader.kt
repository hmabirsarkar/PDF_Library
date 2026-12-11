package com.example.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.domain.model.AppResult
import com.example.domain.model.PdfFile
import com.example.domain.repository.PdfRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * UI thumbnail loading states for PDF list and grid cards.
 */
sealed interface ThumbnailLoadState {
    data object Loading : ThumbnailLoadState
    data class Ready(val bitmap: Bitmap) : ThumbnailLoadState
    data object Failed : ThumbnailLoadState
}

/**
 * Loads page-1 JPEG thumbnails from LRU memory cache or disk cache, and lazily generates
 * missing thumbnails via [PdfRepository.generateThumbnail] on [Dispatchers.IO].
 */
@Singleton
class PdfThumbnailLoader @Inject constructor(
    private val cacheManager: CacheManager,
    private val pdfRepository: PdfRepository
) {
    suspend fun loadOrGenerate(file: PdfFile): ThumbnailLoadState = withContext(Dispatchers.IO) {
        if (file.isSecure || file.isEncrypted || file.hasPassword) {
            return@withContext ThumbnailLoadState.Failed
        }

        cacheManager.getThumbnailBitmap(file.id, file.updatedAt)?.let { cached ->
            return@withContext ThumbnailLoadState.Ready(cached)
        }

        val keyedFile = cacheManager.allocateThumbnailFile(file.id, file.updatedAt)
        val diskFile = when {
            keyedFile.exists() && keyedFile.length() > 0L -> keyedFile
            !file.thumbnailPath.isNullOrBlank() && File(file.thumbnailPath).let {
                it.exists() && it.length() > 0L && it.name.contains("${file.updatedAt}")
            } -> File(file.thumbnailPath)
            else -> null
        }

        if (diskFile != null) {
            val decoded = runCatching { BitmapFactory.decodeFile(diskFile.absolutePath) }.getOrNull()
            if (decoded != null) {
                cacheManager.putThumbnailBitmap(file.id, file.updatedAt, decoded)
                return@withContext ThumbnailLoadState.Ready(decoded)
            }
        }

        // Only lazily generate if a readable local/cached PDF file exists on disk
        val hasReadable = listOfNotNull(file.localPath, file.cachePath)
            .any { File(it).let { f -> f.exists() && f.length() > 0L } }
        if (!hasReadable) {
            return@withContext ThumbnailLoadState.Failed
        }

        when (val res = pdfRepository.generateThumbnail(file.id)) {
            is AppResult.Success -> {
                cacheManager.getThumbnailBitmap(file.id, file.updatedAt)?.let { cached ->
                    return@withContext ThumbnailLoadState.Ready(cached)
                }
                val generated = File(res.data)
                val decoded = if (generated.exists() && generated.length() > 0L) {
                    runCatching { BitmapFactory.decodeFile(generated.absolutePath) }.getOrNull()
                } else {
                    null
                }
                if (decoded != null) {
                    cacheManager.putThumbnailBitmap(file.id, file.updatedAt, decoded)
                    ThumbnailLoadState.Ready(decoded)
                } else {
                    ThumbnailLoadState.Failed
                }
            }
            is AppResult.Error -> ThumbnailLoadState.Failed
        }
    }
}
