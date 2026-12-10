package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity representing a page bookmark inside a PDF file.
 */
@Entity(
    tableName = "bookmarks",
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
data class BookmarkEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "file_id")
    val fileId: String,
    @ColumnInfo(name = "page")
    val page: Int,
    @ColumnInfo(name = "label", defaultValue = "''")
    val label: String = "",
    @ColumnInfo(name = "created_at")
    val createdAt: Long
)
