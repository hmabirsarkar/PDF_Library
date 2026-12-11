package com.example.domain.repository

import com.example.domain.model.AppLanguage
import com.example.domain.model.AppResult
import com.example.domain.model.TranslationModelStatus
import com.example.domain.model.TranslationResult

/**
 * Contract for on-device English <-> Bengali translation and language model management.
 */
interface TranslationRepository {
    suspend fun translate(
        text: String,
        source: AppLanguage,
        target: AppLanguage
    ): AppResult<TranslationResult>

    suspend fun isModelDownloaded(language: AppLanguage): AppResult<Boolean>
    suspend fun getModelStatus(language: AppLanguage): AppResult<TranslationModelStatus>
    suspend fun downloadModel(language: AppLanguage, wifiOnly: Boolean = false): AppResult<Unit>
    suspend fun deleteModel(language: AppLanguage): AppResult<Unit>
}
