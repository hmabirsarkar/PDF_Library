package com.example.data.repository

import com.example.domain.model.AppFailure
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppResult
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
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-capable English <-> Bengali translator backed by Google ML Kit On-Device Translation.
 */
@Singleton
class TranslationRepositoryImpl @Inject constructor() : TranslationRepository {

    override suspend fun translate(
        text: String,
        source: AppLanguage,
        target: AppLanguage
    ): AppResult<TranslationResult> = withContext(Dispatchers.IO) {
        if (text.isBlank()) {
            return@withContext AppResult.Success(
                TranslationResult(
                    sourceText = text,
                    translatedText = "",
                    sourceLanguage = source,
                    targetLanguage = target
                )
            )
        }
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
            val translated = translator.translate(text).await()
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

    private fun toMlKitCode(language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH -> TranslateLanguage.ENGLISH
        AppLanguage.BENGALI -> TranslateLanguage.BENGALI
    }
}
