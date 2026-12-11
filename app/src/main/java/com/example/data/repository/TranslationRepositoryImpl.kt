package com.example.data.repository

import com.example.data.local.dao.TranslationCacheDao
import com.example.data.local.entity.TranslationCacheEntity
import com.example.domain.model.AppFailure
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppResult
import com.example.domain.model.TranslationModelStatus
import com.example.domain.model.TranslationResult
import com.example.domain.repository.TranslationRepository
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-capable English <-> Bengali translator backed by Google ML Kit On-Device Translation
 * with persistent Room caching via `translations_cache`.
 */
@Singleton
class TranslationRepositoryImpl @Inject constructor(
    private val translationCacheDao: TranslationCacheDao
) : TranslationRepository {

    override suspend fun translate(
        text: String,
        source: AppLanguage,
        target: AppLanguage
    ): AppResult<TranslationResult> = withContext(Dispatchers.IO) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return@withContext AppResult.Success(
                TranslationResult(
                    sourceText = text,
                    translatedText = "",
                    sourceLanguage = source,
                    targetLanguage = target
                )
            )
        }

        val textHash = computeSha256(trimmed)
        // 1. Check persistent Room cache
        val cached = translationCacheDao.getCachedResult(
            hash = textHash,
            sourceLang = source.name,
            targetLang = target.name
        )
        if (cached != null) {
            return@withContext AppResult.Success(
                TranslationResult(
                    sourceText = text,
                    translatedText = cached,
                    sourceLanguage = source,
                    targetLanguage = target
                )
            )
        }

        // 2. Fall back to on-device ML Kit
        val sourceCode = toMlKitCode(source)
        val targetCode = toMlKitCode(target)
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(sourceCode)
            .setTargetLanguage(targetCode)
            .build()
        val translator = Translation.getClient(options)

        return@withContext try {
            val conditions = DownloadConditions.Builder().build()
            translator.downloadModelIfNeeded(conditions).await()
            val translated = translator.translate(trimmed).await()

            // Save result in Room translations_cache table
            translationCacheDao.insertTranslation(
                TranslationCacheEntity(
                    sourceTextHash = textHash,
                    sourceLanguage = source.name,
                    targetLanguage = target.name,
                    result = translated
                )
            )

            AppResult.Success(
                TranslationResult(
                    sourceText = text,
                    translatedText = translated,
                    sourceLanguage = source,
                    targetLanguage = target
                )
            )
        } catch (e: Exception) {
            AppResult.Error(
                AppFailure.Translation(
                    "Unable to translate text. Connect to internet once to download the offline language model.",
                    e
                )
            )
        } finally {
            runCatching { translator.close() }
        }
    }

    override suspend fun isModelDownloaded(language: AppLanguage): AppResult<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                val model = TranslateRemoteModel.Builder(toMlKitCode(language)).build()
                RemoteModelManager.getInstance().isModelDownloaded(model).await()
            }.fold(
                onSuccess = { AppResult.Success(it) },
                onFailure = { AppResult.Error(AppFailure.Translation("Model check failed", it)) }
            )
        }

    override suspend fun getModelStatus(language: AppLanguage): AppResult<TranslationModelStatus> =
        withContext(Dispatchers.IO) {
            runCatching {
                val model = TranslateRemoteModel.Builder(toMlKitCode(language)).build()
                val isDownloaded = RemoteModelManager.getInstance().isModelDownloaded(model).await()
                if (isDownloaded) TranslationModelStatus.READY else TranslationModelStatus.NOT_DOWNLOADED
            }.fold(
                onSuccess = { AppResult.Success(it) },
                onFailure = { AppResult.Error(AppFailure.Translation("Failed checking model status", it)) }
            )
        }

    override suspend fun downloadModel(
        language: AppLanguage,
        wifiOnly: Boolean
    ): AppResult<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val model = TranslateRemoteModel.Builder(toMlKitCode(language)).build()
            val conditions = DownloadConditions.Builder().apply {
                if (wifiOnly) requireWifi()
            }.build()
            RemoteModelManager.getInstance().download(model, conditions).await()
            Unit
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error(AppFailure.Translation("Failed downloading translation model", it)) }
        )
    }

    override suspend fun deleteModel(language: AppLanguage): AppResult<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val model = TranslateRemoteModel.Builder(toMlKitCode(language)).build()
                RemoteModelManager.getInstance().deleteDownloadedModel(model).await()
                Unit
            }.fold(
                onSuccess = { AppResult.Success(Unit) },
                onFailure = { AppResult.Error(AppFailure.Translation("Failed deleting translation model", it)) }
            )
        }

    private fun computeSha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun toMlKitCode(language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH -> TranslateLanguage.ENGLISH
        AppLanguage.BENGALI -> TranslateLanguage.BENGALI
    }
}
