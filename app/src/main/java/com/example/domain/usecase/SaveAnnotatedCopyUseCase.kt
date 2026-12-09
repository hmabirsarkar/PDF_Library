package com.example.domain.usecase

import com.example.domain.model.AppResult
import com.example.domain.model.PdfFile
import com.example.domain.repository.PdfRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.repository.SyncRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Generates a new PDF containing baked-in annotations and queues it for Drive upload without modifying the source PDF.
 */
class SaveAnnotatedCopyUseCase @Inject constructor(
    private val pdfRepository: PdfRepository,
    private val syncRepository: SyncRepository,
    private val settingsRepository: SettingsRepository
) {
    suspend operator fun invoke(fileId: String, customTitle: String? = null): AppResult<PdfFile> {
        val result = pdfRepository.saveAnnotatedCopy(fileId, customTitle)
        if (result is AppResult.Success) {
            val settings = settingsRepository.observeSettings().first()
            if (settings.autoSyncEnabled) {
                syncRepository.scheduleSyncWork(settings.wifiOnlySync)
            }
        }
        return result
    }
}
