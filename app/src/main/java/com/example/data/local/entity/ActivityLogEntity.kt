package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity representing an event in the 30-day activity log.
 */
@Entity(
    tableName = "activity_log",
    indices = [
        Index(value = ["created_at"]),
        Index(value = ["type"])
    ]
)
data class ActivityLogEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "type")
    val type: String,
    @ColumnInfo(name = "message_key")
    val messageKey: String,
    @ColumnInfo(name = "file_id")
    val fileId: String?,
    @ColumnInfo(name = "created_at")
    val createdAt: Long
)
