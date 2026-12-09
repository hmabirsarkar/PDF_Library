package com.example.domain.usecase

import com.example.domain.model.AppLanguage
import com.example.domain.model.AppResult
import com.example.domain.model.TranslationResult
import com.example.domain.repository.TranslationRepository
import javax.inject.Inject

/**
 * Translates selected PDF text between English and Bengali using ML Kit on-device models.
 */
class TranslateSelectionUseCase @Inject constructor(
    private val translationRepository: TranslationRepository
) {
    suspend operator fun invoke(
        text: String,
        source: AppLanguage,
        target: AppLanguage
    ): AppResult<TranslationResult> {
        return translationRepository.translate(text, source, target)
    }
}
