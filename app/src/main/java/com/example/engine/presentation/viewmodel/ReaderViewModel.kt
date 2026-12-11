package com.example.presentation.viewmodel

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.example.R
import com.example.domain.model.AnnotationType
import com.example.domain.model.AppFailure
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppResult
import com.example.domain.model.Bookmark
import com.example.domain.model.ExtractedTextBlock
import com.example.domain.model.NormalizedRect
import com.example.domain.model.PdfAnnotation
import com.example.domain.model.PdfFile
import com.example.domain.model.SyncState
import com.example.domain.model.TranslationResult
import com.example.domain.repository.AnnotationRepository
import com.example.domain.repository.PdfRepository
import com.example.domain.usecase.SaveAnnotatedCopyUseCase
import com.example.domain.usecase.TranslateSelectionUseCase
import com.example.engine.CacheManager
import com.example.engine.PdfiumEngine
import com.example.presentation.navigation.NavRoute
import com.example.ui.theme.HighlightYellowArgb
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import javax.inject.Inject

enum class ReaderTool {
    NONE,
    HIGHLIGHT,
    UNDERLINE,
    NOTE
}

data class ReaderUiState(
    val pdfFile: PdfFile? = null,
    val readableFilePath: String? = null,
    val pageCount: Int = 0,
    val currentPage: Int = 0,
    val activeTool: ReaderTool = ReaderTool.NONE,
    val selectedColorArgb: Long = HighlightYellowArgb,
    val isLoading: Boolean = true,
    val offlineUnavailableError: Boolean = false,
    val errorMessage: String? = null,
    val annotations: List<PdfAnnotation> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    val pageTextBlocks: List<ExtractedTextBlock> = emptyList(),
    val selectedTextBlock: ExtractedTextBlock? = null,
    val translationResult: TranslationResult? = null,
    val isTranslating: Boolean = false,
    val translationSourceLang: AppLanguage = AppLanguage.ENGLISH,
    val translationTargetLang: AppLanguage = AppLanguage.BENGALI,
    val isSavingCopy: Boolean = false,
    val requiresPasswordPrompt: Boolean = false,
    val passwordError: String? = null
)

sealed interface ReaderEvent {
    data class ShowMessage(val message: String) : ReaderEvent
    data class SharePdfUri(val uri: Uri, val title: String) : ReaderEvent
    data class OpenNoteEditor(val initialRect: NormalizedRect?, val existingNote: PdfAnnotation?) : ReaderEvent
    data object OpenTranslationSheet : ReaderEvent
}

/**
 * ViewModel for the PDF Reader: lazy page rendering, thumbnails, text selection,
 * highlights/underlines/notes, ML Kit translation, bookmarks, and flattened copy export.
 */
@HiltViewModel
class ReaderViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    savedStateHandle: SavedStateHandle,
    private val pdfRepository: PdfRepository,
    private val annotationRepository: AnnotationRepository,
    private val pdfiumEngine: PdfiumEngine,
    private val cacheManager: CacheManager,
    private val saveAnnotatedCopyUseCase: SaveAnnotatedCopyUseCase,
    private val translateSelectionUseCase: TranslateSelectionUseCase
) : ViewModel() {

    private val route = savedStateHandle.toRoute<NavRoute.Reader>()
    private val fileId: String = route.fileId
    private val requestedInitialPage: Int = route.initialPage

    private val _readablePath = MutableStateFlow<String?>(null)
    private val _pageCount = MutableStateFlow(0)
    private val _currentPage = MutableStateFlow(0)
    private val _activeTool = MutableStateFlow(ReaderTool.NONE)
    private val _selectedColor = MutableStateFlow(HighlightYellowArgb)
    private val _isLoading = MutableStateFlow(true)
    private val _offlineError = MutableStateFlow(false)
    private val _errorMsg = MutableStateFlow<String?>(null)
    private val _textBlocks = MutableStateFlow<List<ExtractedTextBlock>>(emptyList())
    private val _selectedTextBlock = MutableStateFlow<ExtractedTextBlock?>(null)
    private val _translationResult = MutableStateFlow<TranslationResult?>(null)
    private val _isTranslating = MutableStateFlow(false)
    private val _sourceLang = MutableStateFlow(AppLanguage.ENGLISH)
    private val _targetLang = MutableStateFlow(AppLanguage.BENGALI)
    private val _isSavingCopy = MutableStateFlow(false)
    private val _requiresPasswordPrompt = MutableStateFlow(false)
    private val _passwordError = MutableStateFlow<String?>(null)
    // Kept strictly in memory for the current Reader session; never persisted.
    private var sessionPassword: String? = null
    private var loadedPdfFile: PdfFile? = null

    private val _events = MutableSharedFlow<ReaderEvent>()
    val events: SharedFlow<ReaderEvent> = _events.asSharedFlow()

    val uiState: StateFlow<ReaderUiState> = combine(
        pdfRepository.observePdf(fileId),
        _readablePath,
        _pageCount,
        _currentPage,
        _activeTool,
        _selectedColor,
        _isLoading,
        _offlineError,
        _errorMsg,
        annotationRepository.observeAnnotations(fileId),
        annotationRepository.observeBookmarks(fileId),
        _textBlocks,
        _selectedTextBlock,
        _translationResult,
        _isTranslating,
        _sourceLang,
        _targetLang,
        _isSavingCopy,
        _requiresPasswordPrompt,
        _passwordError
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        ReaderUiState(
            pdfFile = values[0] as PdfFile?,
            readableFilePath = values[1] as String?,
            pageCount = values[2] as Int,
            currentPage = values[3] as Int,
            activeTool = values[4] as ReaderTool,
            selectedColorArgb = values[5] as Long,
            isLoading = values[6] as Boolean,
            offlineUnavailableError = values[7] as Boolean,
            errorMessage = values[8] as String?,
            annotations = values[9] as List<PdfAnnotation>,
            bookmarks = values[10] as List<Bookmark>,
            pageTextBlocks = values[11] as List<ExtractedTextBlock>,
            selectedTextBlock = values[12] as ExtractedTextBlock?,
            translationResult = values[13] as TranslationResult?,
            isTranslating = values[14] as Boolean,
            translationSourceLang = values[15] as AppLanguage,
            translationTargetLang = values[16] as AppLanguage,
            isSavingCopy = values[17] as Boolean,
            requiresPasswordPrompt = values[18] as Boolean,
            passwordError = values[19] as String?
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ReaderUiState()
    )

    init {
        loadDocument()
    }

    fun loadDocument(passwordAttempt: String? = sessionPassword) {
        viewModelScope.launch {
            _isLoading.value = true
            _offlineError.value = false
            _errorMsg.value = null

            val pdf = pdfRepository.getPdf(fileId)
            loadedPdfFile = pdf
            when (val pathRes = pdfRepository.ensureReadablePath(fileId)) {
                is AppResult.Success -> {
                    val file = File(pathRes.data)
                    _readablePath.value = pathRes.data
                    when (val countRes = pdfiumEngine.getPageCount(file, passwordAttempt)) {
                        is AppResult.Error -> {
                            if (countRes.failure is AppFailure.PasswordRequired) {
                                _requiresPasswordPrompt.value = true
                                _passwordError.value = if (passwordAttempt != null) {
                                    context.getString(R.string.pdf_password_incorrect)
                                } else {
                                    null
                                }
                                _isLoading.value = false
                                return@launch
                            } else {
                                _errorMsg.value = countRes.failure.message
                            }
                        }
                        is AppResult.Success -> {
                            sessionPassword = passwordAttempt
                            _requiresPasswordPrompt.value = false
                            _passwordError.value = null
                            val count = countRes.data
                            _pageCount.value = count
                            val initial = if (requestedInitialPage >= 0) {
                                requestedInitialPage.coerceIn(0, (count - 1).coerceAtLeast(0))
                            } else {
                                (pdf?.lastReadPage ?: 0).coerceIn(0, (count - 1).coerceAtLeast(0))
                            }
                            _currentPage.value = initial
                            pdfRepository.updateReadingProgress(fileId, initial)
                            loadTextBlocksForPage(file, initial)
                        }
                    }
                }
                is AppResult.Error -> {
                    if (pathRes.failure is AppFailure.OfflineUnavailable) {
                        _offlineError.value = true
                        _errorMsg.value = pathRes.failure.message
                    } else {
                        _errorMsg.value = pathRes.failure.message
                    }
                }
            }
            _isLoading.value = false
        }
    }

    fun submitPassword(password: String) {
        loadDocument(passwordAttempt = password)
    }

    suspend fun renderPageBitmap(pageIndex: Int, targetWidthPx: Int): Bitmap? {
        val path = _readablePath.value ?: return null
        return pdfiumEngine.renderPage(fileId, File(path), pageIndex, targetWidthPx, sessionPassword).getOrNull()
    }

    suspend fun renderThumbnailBitmap(pageIndex: Int): Bitmap? {
        val path = _readablePath.value ?: return null
        return pdfiumEngine.renderThumbnail(fileId, File(path), pageIndex, sessionPassword).getOrNull()
    }

    fun goToPage(pageIndex: Int) {
        val maxPage = (_pageCount.value - 1).coerceAtLeast(0)
        val clamped = pageIndex.coerceIn(0, maxPage)
        if (_currentPage.value == clamped) return
        _currentPage.value = clamped
        _selectedTextBlock.value = null
        viewModelScope.launch {
            pdfRepository.updateReadingProgress(fileId, clamped)
            _readablePath.value?.let { loadTextBlocksForPage(File(it), clamped) }
        }
    }

    private suspend fun loadTextBlocksForPage(file: File, pageIndex: Int) {
        val blocks = pdfiumEngine.extractPageTextBlocks(file, pageIndex, sessionPassword).getOrNull().orEmpty()
        _textBlocks.value = blocks
    }

    fun setActiveTool(tool: ReaderTool) {
        _activeTool.value = if (_activeTool.value == tool) ReaderTool.NONE else tool
    }

    fun setSelectedColor(colorArgb: Long) {
        _selectedColor.value = colorArgb
    }

    fun selectTextBlock(block: ExtractedTextBlock?) {
        _selectedTextBlock.value = block
    }

    fun selectBlockAtPoint(normX: Float, normY: Float): Boolean {
        val match = _textBlocks.value.firstOrNull { block ->
            block.rects.any { r ->
                normX in (r.left - 0.02f)..(r.right + 0.02f) &&
                    normY in (r.top - 0.02f)..(r.bottom + 0.02f)
            }
        }
        _selectedTextBlock.value = match
        return match != null
    }

    fun applySelectionHighlight() {
        val block = _selectedTextBlock.value ?: return
        addAnnotation(AnnotationType.HIGHLIGHT, block.rects, null)
        _selectedTextBlock.value = null
    }

    fun applySelectionUnderline() {
        val block = _selectedTextBlock.value ?: return
        addAnnotation(AnnotationType.UNDERLINE, block.rects, null)
        _selectedTextBlock.value = null
    }

    fun addAnnotation(
        type: AnnotationType,
        rects: List<NormalizedRect>,
        noteText: String?
    ) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val annotation = PdfAnnotation(
                id = UUID.randomUUID().toString(),
                fileId = fileId,
                page = _currentPage.value,
                type = type,
                rects = rects,
                colorArgb = _selectedColor.value,
                noteText = noteText,
                createdAt = now,
                updatedAt = now,
                syncState = SyncState.PENDING
            )
            annotationRepository.saveAnnotation(annotation)
        }
    }

    fun updateNoteText(existing: PdfAnnotation?, rect: NormalizedRect?, text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val updated = existing?.copy(
                noteText = text.trim(),
                updatedAt = now,
                syncState = SyncState.PENDING
            ) ?: PdfAnnotation(
                id = UUID.randomUUID().toString(),
                fileId = fileId,
                page = _currentPage.value,
                type = AnnotationType.NOTE,
                rects = listOf(rect ?: NormalizedRect(0.15f, 0.15f, 0.25f, 0.2f)),
                colorArgb = _selectedColor.value,
                noteText = text.trim(),
                createdAt = now,
                updatedAt = now,
                syncState = SyncState.PENDING
            )
            annotationRepository.saveAnnotation(updated)
            _selectedTextBlock.value = null
        }
    }

    fun deleteAnnotation(annotationId: String) {
        viewModelScope.launch {
            annotationRepository.deleteAnnotation(annotationId)
        }
    }

    fun toggleBookmarkCurrentPage() {
        viewModelScope.launch {
            val page = _currentPage.value
            when (val res = annotationRepository.toggleBookmark(fileId, page, "Page ${page + 1}")) {
                is AppResult.Success -> {
                    val msg = if (res.data) "Bookmark added (Page ${page + 1})" else "Bookmark removed"
                    _events.emit(ReaderEvent.ShowMessage(msg))
                }
                is AppResult.Error -> _events.emit(ReaderEvent.ShowMessage(res.failure.message))
            }
        }
    }

    fun copySelectedText() {
        val text = _selectedTextBlock.value?.text ?: return
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("PDF Text", text))
        viewModelScope.launch {
            _events.emit(ReaderEvent.ShowMessage("Copied to clipboard"))
        }
        _selectedTextBlock.value = null
    }

    fun translateSelectedText(
        source: AppLanguage = _sourceLang.value,
        target: AppLanguage = _targetLang.value
    ) {
        val text = _selectedTextBlock.value?.text ?: return
        _sourceLang.value = source
        _targetLang.value = target
        viewModelScope.launch {
            _isTranslating.value = true
            _events.emit(ReaderEvent.OpenTranslationSheet)
            when (val res = translateSelectionUseCase(text, source, target)) {
                is AppResult.Success -> _translationResult.value = res.data
                is AppResult.Error -> _events.emit(ReaderEvent.ShowMessage(res.failure.message))
            }
            _isTranslating.value = false
        }
    }

    fun swapTranslationLanguages() {
        val oldSrc = _sourceLang.value
        val oldDst = _targetLang.value
        _sourceLang.value = oldDst
        _targetLang.value = oldSrc
        translateSelectedText(oldDst, oldSrc)
    }

    fun saveAnnotatedCopy() {
        viewModelScope.launch {
            _isSavingCopy.value = true
            when (val res = saveAnnotatedCopyUseCase(fileId)) {
                is AppResult.Success -> _events.emit(
                    ReaderEvent.ShowMessage("Saved new copy: ${res.data.title}")
                )
                is AppResult.Error -> _events.emit(ReaderEvent.ShowMessage(res.failure.message))
            }
            _isSavingCopy.value = false
        }
    }

    fun shareCurrentPdf() {
        val path = _readablePath.value ?: return
        val title = uiState.value.pdfFile?.title ?: "document.pdf"
        viewModelScope.launch {
            val exportFile = cacheManager.allocateExportFile(title)
            runCatching { File(path).copyTo(exportFile, overwrite = true) }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                exportFile
            )
            _events.emit(ReaderEvent.SharePdfUri(uri, title))
        }
    }

    override fun onCleared() {
        sessionPassword = null
        cacheManager.clearSecureTempFiles()
        val file = loadedPdfFile ?: uiState.value.pdfFile
        if (file?.hasPassword == true || file?.isSecure == true || file?.isEncrypted == true) {
            cacheManager.evictBitmapsForFile(fileId)
        }
        super.onCleared()
    }
}
