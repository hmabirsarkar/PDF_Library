package com.example.domain.model

/**
 * Supported annotation types overlaid onto PDF pages without mutating the source file.
 */
enum class AnnotationType {
    HIGHLIGHT,
    UNDERLINE,
    NOTE
}

/**
 * Normalized page-relative bounding box (0f..1f) so overlays scale across zoom levels and devices.
 */
data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

/**
 * Domain model representing a highlight, underline, or text note attached to a PDF page.
 */
data class PdfAnnotation(
    val id: String,
    val fileId: String,
    val page: Int,
    val type: AnnotationType,
    val rects: List<NormalizedRect>,
    val colorArgb: Long,
    val noteText: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val syncState: SyncState
)

/**
 * Domain model representing a page bookmark inside a PDF document.
 */
data class Bookmark(
    val id: String,
    val fileId: String,
    val page: Int,
    val label: String,
    val createdAt: Long
)

/**
 * Portable sidecar JSON representation synced per PDF to Google Drive.
 */
data class AnnotationBundle(
    val fileId: String,
    val annotations: List<PdfAnnotation>,
    val bookmarks: List<Bookmark>,
    val updatedAt: Long
)
