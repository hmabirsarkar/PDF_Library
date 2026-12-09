package com.example.engine

import com.example.domain.model.AnnotationType
import com.example.domain.model.AppFailure
import com.example.domain.model.AppResult
import com.example.domain.model.PdfAnnotation
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Renders highlights, underlines, and text notes into a brand-new PDF copy using PdfBox-Android
 * without ever modifying the original PDF document.
 */
@Singleton
class AnnotationPdfExporter @Inject constructor() {

    suspend fun exportAnnotatedCopy(
        sourceFile: File,
        destinationFile: File,
        annotations: List<PdfAnnotation>
    ): AppResult<File> = withContext(Dispatchers.IO) {
        if (!sourceFile.exists()) {
            return@withContext AppResult.Error(AppFailure.NotFound("Source PDF missing for export"))
        }
        runCatching {
            destinationFile.parentFile?.mkdirs()
            PDDocument.load(sourceFile).use { document ->
                val byPage = annotations.groupBy { it.page }
                for ((pageIndex, pageAnnotations) in byPage) {
                    if (pageIndex !in 0 until document.numberOfPages) continue
                    val page = document.getPage(pageIndex)
                    val mediaBox = page.mediaBox
                    val pageWidth = mediaBox.width
                    val pageHeight = mediaBox.height

                    PDPageContentStream(
                        document,
                        page,
                        PDPageContentStream.AppendMode.APPEND,
                        true,
                        true
                    ).use { content ->
                        for (annotation in pageAnnotations) {
                            val r = ((annotation.colorArgb shr 16) and 0xFF).toInt()
                            val g = ((annotation.colorArgb shr 8) and 0xFF).toInt()
                            val b = (annotation.colorArgb and 0xFF).toInt()

                            when (annotation.type) {
                                AnnotationType.HIGHLIGHT -> {
                                    val gs = PDExtendedGraphicsState().apply {
                                        nonStrokingAlphaConstant = 0.35f
                                    }
                                    content.setGraphicsStateParameters(gs)
                                    content.setNonStrokingColor(r, g, b)
                                    for (rect in annotation.rects) {
                                        val x = mediaBox.lowerLeftX + rect.left * pageWidth
                                        val w = (rect.right - rect.left) * pageWidth
                                        val h = (rect.bottom - rect.top) * pageHeight
                                        val y = mediaBox.lowerLeftY + (1f - rect.bottom) * pageHeight
                                        content.addRect(x, y, w.coerceAtLeast(2f), h.coerceAtLeast(2f))
                                        content.fill()
                                    }
                                }
                                AnnotationType.UNDERLINE -> {
                                    val gs = PDExtendedGraphicsState().apply {
                                        strokingAlphaConstant = 0.9f
                                    }
                                    content.setGraphicsStateParameters(gs)
                                    content.setStrokingColor(r, g, b)
                                    content.setLineWidth(2f)
                                    for (rect in annotation.rects) {
                                        val x1 = mediaBox.lowerLeftX + rect.left * pageWidth
                                        val x2 = mediaBox.lowerLeftX + rect.right * pageWidth
                                        val y = mediaBox.lowerLeftY + (1f - rect.bottom) * pageHeight
                                        content.moveTo(x1, y)
                                        content.lineTo(x2, y)
                                        content.stroke()
                                    }
                                }
                                AnnotationType.NOTE -> {
                                    val anchor = annotation.rects.firstOrNull()
                                    val x = mediaBox.lowerLeftX + ((anchor?.left ?: 0.08f) * pageWidth)
                                    val y = mediaBox.lowerLeftY + ((1f - (anchor?.top ?: 0.1f)) * pageHeight)
                                    val gs = PDExtendedGraphicsState().apply {
                                        nonStrokingAlphaConstant = 0.9f
                                    }
                                    content.setGraphicsStateParameters(gs)
                                    content.setNonStrokingColor(61, 43, 196)
                                    content.addRect(x, (y - 18f).coerceAtLeast(mediaBox.lowerLeftY + 8f), 140f, 18f)
                                    content.fill()

                                    val notePreview = annotation.noteText.orEmpty()
                                        .replace(Regex("[^\\x20-\\x7E]"), " ")
                                        .take(28)
                                    if (notePreview.isNotBlank()) {
                                        content.beginText()
                                        content.setNonStrokingColor(255, 255, 255)
                                        content.setFont(PDType1Font.HELVETICA_BOLD, 8f)
                                        content.newLineAtOffset(x + 4f, (y - 12f).coerceAtLeast(mediaBox.lowerLeftY + 12f))
                                        content.showText(notePreview)
                                        content.endText()
                                    }
                                }
                            }
                        }
                    }
                }
                document.save(destinationFile)
            }
            destinationFile
        }.fold(
            onSuccess = { AppResult.Success(it) },
            onFailure = { AppResult.Error(AppFailure.PdfProcessing("Failed to export annotated PDF", it)) }
        )
    }
}
