package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity representing an annotation (highlight, underline, or note) for a PDF page.
 */
@Entity(
    tableName = "annotations",
    foreignKeys = [
        ForeignKey(
            entity = PdfFileEntity::class,
            parentColumns = ["id"],
            childColumns = ["file_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["file_id", "page"])]
)
data class AnnotationEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "file_id")
    val fileId: String,
    @ColumnInfo(name = "page")
    val page: Int,
    @ColumnInfo(name = "type")
    val type: String,
    @ColumnInfo(name = "rects_json")
    val rectsJson: String,
    @ColumnInfo(name = "color")
    val color: Long,
    @ColumnInfo(name = "note_text")
    val noteText: String?,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    @ColumnInfo(name = "sync_state")
    val syncState: String
)
