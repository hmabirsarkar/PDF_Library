package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity

/**
 * Room entity caching on-device translation results.
 * Table: translations_cache (source_text_hash, source_language, target_language, result)
 */
@Entity(
    tableName = "translations_cache",
    primaryKeys = ["source_text_hash", "source_language", "target_language"]
)
data class TranslationCacheEntity(
    @ColumnInfo(name = "source_text_hash")
    val sourceTextHash: String,
    @ColumnInfo(name = "source_language")
    val sourceLanguage: String,
    @ColumnInfo(name = "target_language")
    val targetLanguage: String,
    @ColumnInfo(name = "result")
    val result: String
)
