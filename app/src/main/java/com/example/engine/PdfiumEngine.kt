package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.ParcelFileDescriptor
import com.example.domain.model.AppFailure
import com.example.domain.model.AppResult
import com.example.domain.model.ExtractedTextBlock
import com.example.domain.model.NormalizedRect
import dagger.hilt.android.qualifiers.ApplicationContext
import io.legere.pdfiumandroid.PdfiumCore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Thread-safe PDFium rendering and text extraction wrapper backed by [CacheManager]'s Bitmap LRU cache.
 */
@Singleton
class PdfiumEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cacheManager: CacheManager
) {
    private val pdfiumCore: PdfiumCore by lazy { PdfiumCore(context) }
    private val renderMutex = Mutex()

    private fun isPasswordException(t: Throwable): Boolean {
        var cur: Throwable? = t
        while (cur != null) {
            val name = cur.javaClass.simpleName
            val msg = cur.message.orEmpty()
            if (name.contains("Password", ignoreCase = true) ||
                msg.contains("password", ignoreCase = true)
            ) {
                return true
            }
            cur = cur.cause
        }
        return false
    }

    private fun openPdfDocument(pfd: ParcelFileDescriptor, password: String?) =
        if (password != null) {
            pdfiumCore.newDocument(pfd, password)
        } else {
            pdfiumCore.newDocument(pfd)
        }

    suspend fun getPageCount(file: File, password: String? = null): AppResult<Int> = withContext(Dispatchers.IO) {
        if (!file.exists()) {
            return@withContext AppResult.Error(AppFailure.NotFound("PDF file missing: ${file.name}"))
        }
        renderMutex.withLock {
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    openPdfDocument(pfd, password).use { doc ->
                        doc.getPageCount()
                    }
                }
            }.fold(
                onSuccess = { AppResult.Success(it) },
                onFailure = { err ->
                    if (isPasswordException(err)) {
                        AppResult.Error(AppFailure.PasswordRequired("Password required to open PDF", err))
                    } else {
                        AppResult.Error(AppFailure.PdfProcessing("Failed to inspect PDF pages", err))
                    }
                }
            )
        }
    }

    suspend fun renderPage(
        fileId: String,
        file: File,
        pageIndex: Int,
        targetWidthPx: Int,
        password: String? = null
    ): AppResult<Bitmap> = withContext(Dispatchers.IO) {
        val safeWidth = targetWidthPx.coerceIn(180, 2200)
        val cacheKey = "${fileId}_p${pageIndex}_w${safeWidth}"
        cacheManager.getBitmap(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return@withContext AppResult.Success(cached)
        }
        if (!file.exists()) {
            return@withContext AppResult.Error(AppFailure.NotFound("PDF file missing on disk"))
        }

        renderMutex.withLock {
            cacheManager.getBitmap(cacheKey)?.let { cached ->
                if (!cached.isRecycled) return@withContext AppResult.Success(cached)
            }
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    openPdfDocument(pfd, password).use { doc ->
                        val count = doc.getPageCount()
                        require(pageIndex in 0 until count) { "Page $pageIndex out of bounds ($count)" }
                        doc.openPage(pageIndex).use { page ->
                            val ptW = page.getPageWidthPoint().coerceAtLeast(1)
                            val ptH = page.getPageHeightPoint().coerceAtLeast(1)
                            val aspect = ptH.toFloat() / ptW.toFloat()
                            val targetHeight = (safeWidth * aspect).toInt().coerceAtLeast(1)
                            val bitmap = Bitmap.createBitmap(safeWidth, targetHeight, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(Color.WHITE)
                            page.renderPageBitmap(bitmap, 0, 0, safeWidth, targetHeight, renderAnnot = true)
                            cacheManager.putBitmap(cacheKey, bitmap)
                            bitmap
                        }
                    }
                }
            }.fold(
                onSuccess = { AppResult.Success(it) },
                onFailure = { err ->
                    if (isPasswordException(err)) {
                        AppResult.Error(AppFailure.PasswordRequired("Password required to render page", err))
                    } else {
                        AppResult.Error(AppFailure.PdfProcessing("Failed to render page ${pageIndex + 1}", err))
                    }
                }
            )
        }
    }

    suspend fun renderThumbnail(
        fileId: String,
        file: File,
        pageIndex: Int,
        password: String? = null
    ): AppResult<Bitmap> = renderPage(fileId, file, pageIndex, targetWidthPx = 300, password = password)

    suspend fun renderAndSavePage1Thumbnail(
        fileId: String,
        file: File,
        updatedAt: Long,
        destFile: File,
        targetWidthPx: Int = 300
    ): AppResult<Bitmap> = withContext(Dispatchers.IO) {
        cacheManager.getThumbnailBitmap(fileId, updatedAt)?.let { cached ->
            if (!cached.isRecycled) return@withContext AppResult.Success(cached)
        }
        if (!file.exists()) {
            return@withContext AppResult.Error(AppFailure.NotFound("PDF file missing on disk"))
        }
        if (destFile.exists() && destFile.length() > 0L) {
            val decoded = android.graphics.BitmapFactory.decodeFile(destFile.absolutePath)
            if (decoded != null) {
                cacheManager.putThumbnailBitmap(fileId, updatedAt, decoded)
                return@withContext AppResult.Success(decoded)
            }
        }

        val safeWidth = targetWidthPx.coerceIn(180, 600)
        renderMutex.withLock {
            cacheManager.getThumbnailBitmap(fileId, updatedAt)?.let { cached ->
                if (!cached.isRecycled) return@withContext AppResult.Success(cached)
            }
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    pdfiumCore.newDocument(pfd).use { doc ->
                        val count = doc.getPageCount()
                        require(count > 0) { "PDF has zero pages" }
                        doc.openPage(0).use { page ->
                            val ptW = page.getPageWidthPoint().coerceAtLeast(1)
                            val ptH = page.getPageHeightPoint().coerceAtLeast(1)
                            val aspect = ptH.toFloat() / ptW.toFloat()
                            val targetHeight = (safeWidth * aspect).toInt().coerceAtLeast(1)
                            val bitmap = Bitmap.createBitmap(safeWidth, targetHeight, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(Color.WHITE)
                            page.renderPageBitmap(bitmap, 0, 0, safeWidth, targetHeight, renderAnnot = true)

                            cacheManager.deleteThumbnailsForFile(fileId)
                            destFile.parentFile?.mkdirs()
                            java.io.FileOutputStream(destFile).use { out ->
                                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
                            }
                            cacheManager.putThumbnailBitmap(fileId, updatedAt, bitmap)
                            bitmap
                        }
                    }
                }
            }.fold(
                onSuccess = { AppResult.Success(it) },
                onFailure = { err ->
                    if (isPasswordException(err)) {
                        AppResult.Error(AppFailure.PasswordRequired("Password protected PDF", err))
                    } else {
                        AppResult.Error(AppFailure.PdfProcessing("Failed to generate thumbnail", err))
                    }
                }
            )
        }
    }

    suspend fun extractSearchableText(
        file: File,
        maxChars: Int = 25_000,
        password: String? = null
    ): AppResult<String> =
        withContext(Dispatchers.IO) {
            if (!file.exists()) {
                return@withContext AppResult.Error(AppFailure.NotFound("PDF missing for text indexing"))
            }
            renderMutex.withLock {
                runCatching {
                    val builder = StringBuilder()
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        openPdfDocument(pfd, password).use { doc ->
                            val count = doc.getPageCount().coerceAtMost(40)
                            for (pageIndex in 0 until count) {
                                if (builder.length >= maxChars) break
                                doc.openPage(pageIndex).use { page ->
                                    page.openTextPage().use { textPage ->
                                        val charCount = textPage.textPageCountChars()
                                        if (charCount > 0) {
                                            val pageText = textPage.textPageGetText(0, charCount).orEmpty()
                                            if (pageText.isNotBlank()) {
                                                builder.append(pageText).append('\n')
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    builder.toString().take(maxChars).trim()
                }.fold(
                    onSuccess = { AppResult.Success(it) },
                    onFailure = { AppResult.Error(AppFailure.PdfProcessing("Failed to extract PDF text", it)) }
                )
            }
        }

    suspend fun extractPageTextBlocks(
        file: File,
        pageIndex: Int,
        password: String? = null
    ): AppResult<List<ExtractedTextBlock>> = withContext(Dispatchers.IO) {
        if (!file.exists()) {
            return@withContext AppResult.Error(AppFailure.NotFound("PDF missing for text selection"))
        }
        renderMutex.withLock {
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    openPdfDocument(pfd, password).use { doc ->
                        val count = doc.getPageCount()
                        if (pageIndex !in 0 until count) return@use emptyList()
                        doc.openPage(pageIndex).use { page ->
                            val ptW = page.getPageWidthPoint().toFloat().coerceAtLeast(1f)
                            val ptH = page.getPageHeightPoint().toFloat().coerceAtLeast(1f)
                            page.openTextPage().use { textPage ->
                                val charCount = textPage.textPageCountChars()
                                if (charCount <= 0) return@use emptyList()
                                val fullText = textPage.textPageGetText(0, charCount).orEmpty()
                                val rectCount = textPage.textPageCountRects(0, charCount)
                                val blocks = mutableListOf<ExtractedTextBlock>()
                                for (idx in 0 until rectCount) {
                                    val rect = textPage.textPageGetRect(idx) ?: continue
                                    val snippet = textPage.textPageGetBoundedText(rect, 512)?.trim().orEmpty()
                                    if (snippet.isBlank()) continue
                                    val normLeft = (rect.left / ptW).coerceIn(0f, 1f)
                                    val normRight = (rect.right / ptW).coerceIn(0f, 1f)
                                    val normTop = ((ptH - rect.top) / ptH).coerceIn(0f, 1f)
                                    val normBottom = ((ptH - rect.bottom) / ptH).coerceIn(0f, 1f)
                                    val topMin = minOf(normTop, normBottom)
                                    val bottomMax = maxOf(normTop, normBottom)
                                    if (normRight > normLeft && bottomMax > topMin) {
                                        blocks += ExtractedTextBlock(
                                            text = snippet,
                                            rects = listOf(NormalizedRect(normLeft, topMin, normRight, bottomMax))
                                        )
                                    }
                                }
                                if (blocks.isEmpty() && fullText.isNotBlank()) {
                                    // Fallback chunked text lines when rect bounding API returns empty on scanned/unusual fonts
                                    val lines = fullText.lines().map { it.trim() }.filter { it.isNotBlank() }.take(20)
                                    val step = 0.8f / lines.size.coerceAtLeast(1)
                                    lines.mapIndexed { i, line ->
                                        ExtractedTextBlock(
                                            text = line,
                                            rects = listOf(
                                                NormalizedRect(
                                                    left = 0.08f,
                                                    top = 0.08f + i * step,
                                                    right = 0.92f,
                                                    bottom = (0.08f + (i + 0.7f) * step).coerceAtMost(0.96f)
                                                )
                                            )
                                        )
                                    }
                                } else {
                                    blocks
                                }
                            }
                        }
                    }
                }
            }.fold(
                onSuccess = { AppResult.Success(it) },
                onFailure = { AppResult.Error(AppFailure.PdfProcessing("Failed to extract text blocks", it)) }
            )
        }
    }
}
