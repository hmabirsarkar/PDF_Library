package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity representing a nested folder in the PDF library.
 */
@Entity(
    tableName = "folders",
    indices = [Index(value = ["parent_id"])]
)
data class FolderEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "parent_id")
    val parentId: String?,
    @ColumnInfo(name = "is_personal_category")
    val isPersonalCategory: Boolean,
    @ColumnInfo(name = "created_at")
    val createdAt: Long
)
