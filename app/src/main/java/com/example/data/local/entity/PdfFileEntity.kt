package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity representing a PDF document in the library.
 */
@Entity(
    tableName = "pdf_files",
    indices = [
        Index(value = ["drive_id"]),
        Index(value = ["folder_id"]),
        Index(value = ["deleted_at"]),
        Index(value = ["last_opened_at"]),
        Index(value = ["is_secure"]),
        Index(value = ["is_favorite"])
    ]
)
data class PdfFileEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "drive_id")
    val driveId: String?,
    @ColumnInfo(name = "local_path")
    val localPath: String?,
    @ColumnInfo(name = "cache_path")
    val cachePath: String?,
    @ColumnInfo(name = "thumbnail_path")
    val thumbnailPath: String? = null,
    @ColumnInfo(name = "size_bytes")
    val sizeBytes: Long,
    @ColumnInfo(name = "page_count")
    val pageCount: Int,
    @ColumnInfo(name = "folder_id")
    val folderId: String?,
    @ColumnInfo(name = "is_favorite")
    val isFavorite: Boolean,
    @ColumnInfo(name = "is_offline")
    val isOffline: Boolean,
    @ColumnInfo(name = "is_secure", defaultValue = "0")
    val isSecure: Boolean = false,
    @ColumnInfo(name = "is_encrypted", defaultValue = "0")
    val isEncrypted: Boolean = false,
    @ColumnInfo(name = "has_password", defaultValue = "0")
    val hasPassword: Boolean = false,
    @ColumnInfo(name = "sync_state")
    val syncState: String,
    @ColumnInfo(name = "last_opened_at")
    val lastOpenedAt: Long?,
    @ColumnInfo(name = "last_read_page")
    val lastReadPage: Int,
    @ColumnInfo(name = "content_hash")
    val contentHash: String? = null,
    @ColumnInfo(name = "extracted_text")
    val extractedText: String? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    @ColumnInfo(name = "deleted_at")
    val deletedAt: Long?
)
