package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.TranslationCacheEntity

@Dao
interface TranslationCacheDao {

    @Query(
        """
        SELECT result FROM translations_cache 
        WHERE source_text_hash = :hash 
          AND source_language = :sourceLang 
          AND target_language = :targetLang 
        LIMIT 1
        """
    )
    suspend fun getCachedResult(
        hash: String,
        sourceLang: String,
        targetLang: String
    ): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTranslation(entity: TranslationCacheEntity)

    @Query("DELETE FROM translations_cache")
    suspend fun clearAll()
}
