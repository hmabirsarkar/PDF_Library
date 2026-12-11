package com.example.domain.usecase

import com.example.domain.model.AppResult
import com.example.domain.model.PdfFile
import com.example.domain.repository.PdfRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.repository.SyncRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Coordinates importing a PDF into app-private storage, applying cache limits, and scheduling sync.
 */
class ImportPdfUseCase @Inject constructor(
    private val pdfRepository: PdfRepository,
    private val syncRepository: SyncRepository,
    private val settingsRepository: SettingsRepository
) {
    suspend operator fun invoke(
        uriString: String,
        folderId: String? = null,
        encryptInSecureFolder: Boolean = false,
        allowDuplicate: Boolean = false
    ): AppResult<PdfFile> {
        val result = pdfRepository.importPdfFromUri(
            uriString = uriString,
            folderId = folderId,
            encryptInSecureFolder = encryptInSecureFolder,
            allowDuplicate = allowDuplicate
        )
        if (result is AppResult.Success) {
            pdfRepository.enforceCachePolicy()
            val settings = settingsRepository.observeSettings().first()
            if (settings.autoSyncEnabled && !encryptInSecureFolder) {
                syncRepository.scheduleSyncWork(settings.wifiOnlySync)
            }
        }
        return result
    }
}
