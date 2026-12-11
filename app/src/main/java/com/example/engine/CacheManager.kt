package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages app-private PDF directories, ephemeral decrypted files, export files,
 * and an in-memory Bitmap LRU cache for lazy page rendering.
 */
@Singleton
class CacheManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    val importedDir: File by lazy {
        File(context.filesDir, "pdfs").apply { mkdirs() }
    }

    val secureDir: File by lazy {
        File(context.filesDir, "secure_pdfs").apply { mkdirs() }
    }

    val cacheDir: File by lazy {
        File(context.cacheDir, "pdf_cache").apply { mkdirs() }
    }

    val thumbnailsDir: File by lazy {
        File(context.cacheDir, "thumbnails").apply { mkdirs() }
    }

    val exportsDir: File by lazy {
        File(context.cacheDir, "exports").apply { mkdirs() }
    }

    val secureTempDir: File by lazy {
        File(context.cacheDir, "secure_tmp").apply { mkdirs() }
    }

    private val bitmapCache: LruCache<String, Bitmap> by lazy {
        val maxKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
        val cacheSizeKb = (maxKb / 8).coerceAtLeast(16 * 1024)
        object : LruCache<String, Bitmap>(cacheSizeKb) {
            override fun sizeOf(key: String, value: Bitmap): Int {
                return value.byteCount / 1024
            }
        }
    }

    fun getBitmap(key: String): Bitmap? = bitmapCache.get(key)

    fun putBitmap(key: String, bitmap: Bitmap) {
        if (!bitmap.isRecycled) {
            bitmapCache.put(key, bitmap)
        }
    }

    fun getThumbnailBitmap(fileId: String, updatedAt: Long): Bitmap? =
        bitmapCache.get(thumbnailCacheKey(fileId, updatedAt))?.takeUnless { it.isRecycled }

    fun putThumbnailBitmap(fileId: String, updatedAt: Long, bitmap: Bitmap) {
        if (!bitmap.isRecycled) {
            bitmapCache.put(thumbnailCacheKey(fileId, updatedAt), bitmap)
        }
    }

    fun evictBitmapsForFile(fileId: String) {
        val snapshot = bitmapCache.snapshot()
        snapshot.keys.filter {
            it.startsWith("${fileId}_") || it.startsWith("thumb_${fileId}_")
        }.forEach {
            bitmapCache.remove(it)
        }
    }

    fun deleteThumbnailsForFile(fileId: String) {
        evictBitmapsForFile(fileId)
        thumbnailsDir.listFiles()?.forEach { file ->
            if (file.name.startsWith("${fileId}_")) {
                runCatching { file.delete() }
            }
        }
    }

    private fun thumbnailCacheKey(fileId: String, updatedAt: Long): String =
        "thumb_${fileId}_${updatedAt}"

    fun allocateImportedFile(id: String = UUID.randomUUID().toString()): File {
        return File(importedDir, "$id.pdf")
    }

    fun allocateSecureFile(id: String): File {
        return File(secureDir, "$id.enc")
    }

    fun allocateCacheFile(id: String): File {
        return File(cacheDir, "$id.pdf")
    }

    fun allocateThumbnailFile(id: String, updatedAt: Long = 0L): File {
        return File(thumbnailsDir, "${id}_${updatedAt}.jpg")
    }

    fun allocateExportFile(name: String): File {
        val sanitized = name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val finalName = if (sanitized.endsWith(".pdf", ignoreCase = true)) sanitized else "$sanitized.pdf"
        return File(exportsDir, finalName)
    }

    fun allocateSecureTempFile(id: String): File {
        return File(secureTempDir, "${id}_${System.currentTimeMillis()}.pdf")
    }

    fun clearSecureTempFiles() {
        secureTempDir.listFiles()?.forEach { file ->
            runCatching { file.delete() }
        }
    }

    fun directorySizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    /**
     * Removes evictable cached PDFs and thumbnails.
     * Guaranteed never to delete any file in [importedDir] or [secureDir].
     * Preserves files whose paths are in [protectedCachePaths] (e.g. Keep Offline files).
     */
    fun clearEvictableFiles(protectedCachePaths: Set<String> = emptySet()): Long {
        var reclaimed = 0L
        cacheDir.listFiles()?.forEach { file ->
            if (file.absolutePath !in protectedCachePaths) {
                val len = file.length()
                if (file.delete()) {
                    reclaimed += len
                }
            }
        }
        thumbnailsDir.listFiles()?.forEach { file ->
            val len = file.length()
            if (file.delete()) {
                reclaimed += len
            }
        }
        bitmapCache.evictAll()
        return reclaimed
    }
}
