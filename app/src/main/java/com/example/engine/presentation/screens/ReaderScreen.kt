package com.example.presentation.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SaveAs
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AnnotationType
import com.example.domain.model.NormalizedRect
import com.example.domain.model.PdfAnnotation
import com.example.presentation.components.AppHeader
import com.example.presentation.components.SectionCard
import com.example.presentation.security.SecureScreenEffect
import com.example.presentation.viewmodel.ReaderTool
import com.example.presentation.viewmodel.ReaderUiState
import com.example.ui.theme.HighlightLavenderArgb
import com.example.ui.theme.HighlightMintArgb
import com.example.ui.theme.HighlightPinkArgb
import com.example.ui.theme.HighlightYellowArgb

/**
 * Full-featured PDF Reader with pinch zoom, lazy page + thumbnail rendering,
 * Compose Canvas annotation overlays, text selection actions, ML Kit translation sheet,
 * note editor, and FLAG_SECURE screenshot protection.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    uiState: ReaderUiState,
    renderPageBitmap: suspend (pageIndex: Int, targetWidthPx: Int) -> Bitmap?,
    renderThumbnailBitmap: suspend (pageIndex: Int) -> Bitmap?,
    onBack: () -> Unit,
    onGoToPage: (Int) -> Unit,
    onSetActiveTool: (ReaderTool) -> Unit,
    onSetSelectedColor: (Long) -> Unit,
    onTapPageNormalized: (normX: Float, normY: Float) -> Unit,
    onHighlightSelection: () -> Unit,
    onUnderlineSelection: () -> Unit,
    onCopySelection: () -> Unit,
    onTranslateSelection: () -> Unit,
    onSwapTranslationLanguages: () -> Unit,
    onSaveNote: (existing: PdfAnnotation?, rect: NormalizedRect?, text: String) -> Unit,
    onDeleteAnnotation: (String) -> Unit,
    onToggleBookmark: () -> Unit,
    onSaveNewCopy: () -> Unit,
    onSharePdf: () -> Unit,
    onSubmitPassword: (String) -> Unit,
    showTranslationSheet: Boolean,
    onDismissTranslationSheet: () -> Unit
) {
    // Block screenshots & screen capture on Reader for secure files
    val isSecureReader = uiState.pdfFile?.let { it.isSecure || it.isEncrypted } ?: true
    SecureScreenEffect(enabled = isSecureReader)

    var showMoreMenu by remember { mutableStateOf(false) }
    var showZoomMenu by remember { mutableStateOf(false) }
    var showEditSheet by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<Pair<PdfAnnotation?, NormalizedRect?>?>(null) }
    var showColorPicker by remember { mutableStateOf(false) }
    var scale by remember(uiState.currentPage) { mutableFloatStateOf(1f) }
    var offsetX by remember(uiState.currentPage) { mutableFloatStateOf(0f) }
    var offsetY by remember(uiState.currentPage) { mutableFloatStateOf(0f) }

    val currentAnnotations = remember(uiState.annotations, uiState.currentPage) {
        uiState.annotations.filter { it.page == uiState.currentPage }
    }
    val isCurrentPageBookmarked = remember(uiState.bookmarks, uiState.currentPage) {
        uiState.bookmarks.any { it.page == uiState.currentPage }
    }

    Scaffold(
        topBar = {
            AppHeader(
                title = uiState.pdfFile?.title ?: stringResource(R.string.app_name),
                subtitle = if (uiState.pageCount > 0) {
                    stringResource(
                        R.string.reader_page_indicator,
                        uiState.currentPage + 1,
                        uiState.pageCount
                    )
                } else null,
                showBack = true,
                onBackClick = onBack,
                actions = {
                    Box {
                        IconButton(
                            onClick = { showZoomMenu = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("reader_zoom_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ZoomIn,
                                contentDescription = stringResource(R.string.reader_zoom_action)
                            )
                        }
                        DropdownMenu(
                            expanded = showZoomMenu,
                            onDismissRequest = { showZoomMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.reader_zoom_in)) },
                                leadingIcon = { Icon(Icons.Filled.ZoomIn, contentDescription = null) },
                                onClick = {
                                    showZoomMenu = false
                                    scale = (scale + 0.5f).coerceIn(1f, 4f)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.reader_zoom_out)) },
                                leadingIcon = { Icon(Icons.Filled.ZoomOut, contentDescription = null) },
                                onClick = {
                                    showZoomMenu = false
                                    scale = (scale - 0.5f).coerceIn(1f, 4f)
                                    if (scale <= 1f) {
                                        offsetX = 0f
                                        offsetY = 0f
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.reader_zoom_reset)) },
                                leadingIcon = { Icon(Icons.Filled.FitScreen, contentDescription = null) },
                                onClick = {
                                    showZoomMenu = false
                                    scale = 1f
                                    offsetX = 0f
                                    offsetY = 0f
                                }
                            )
                        }
                    }
                    IconButton(
                        onClick = onToggleBookmark,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("reader_bookmark_btn")
                    ) {
                        Icon(
                            imageVector = if (isCurrentPageBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            contentDescription = stringResource(R.string.reader_action_bookmark),
                            tint = if (isCurrentPageBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { showMoreMenu = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("reader_more_menu_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.reader_tool_more)
                            )
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.reader_save_new_copy)) },
                                leadingIcon = { Icon(Icons.Filled.SaveAs, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    onSaveNewCopy()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.reader_export_share)) },
                                leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    onSharePdf()
                                }
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            Column(modifier = Modifier.navigationBarsPadding()) {
                if (uiState.pageCount > 1 && !uiState.offlineUnavailableError) {
                    ThumbnailStrip(
                        pageCount = uiState.pageCount,
                        currentPage = uiState.currentPage,
                        renderThumbnailBitmap = renderThumbnailBitmap,
                        onPageSelected = onGoToPage
                    )
                }
                BottomAppBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    NavigationBarItem(
                        selected = uiState.activeTool == ReaderTool.UNDERLINE,
                        onClick = { onSetActiveTool(ReaderTool.UNDERLINE) },
                        icon = { Icon(Icons.Filled.Draw, contentDescription = null) },
                        label = { Text(stringResource(R.string.reader_tool_annotate), maxLines = 1) }
                    )
                    NavigationBarItem(
                        selected = uiState.activeTool == ReaderTool.HIGHLIGHT,
                        onClick = { onSetActiveTool(ReaderTool.HIGHLIGHT) },
                        icon = { Icon(Icons.Filled.BorderColor, contentDescription = null) },
                        label = { Text(stringResource(R.string.reader_tool_highlight), maxLines = 1) }
                    )
                    NavigationBarItem(
                        selected = uiState.activeTool == ReaderTool.NOTE,
                        onClick = {
                            onSetActiveTool(ReaderTool.NOTE)
                            editingNote = null to NormalizedRect(0.2f, 0.2f, 0.3f, 0.25f)
                        },
                        icon = { Icon(Icons.Filled.EditNote, contentDescription = null) },
                        label = { Text(stringResource(R.string.reader_tool_note), maxLines = 1) }
                    )
                    NavigationBarItem(
                        selected = showEditSheet,
                        onClick = { showEditSheet = true },
                        icon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                        label = { Text(stringResource(R.string.reader_tool_edit), maxLines = 1) }
                    )
                    NavigationBarItem(
                        selected = showColorPicker,
                        onClick = { showColorPicker = !showColorPicker },
                        icon = { Icon(Icons.Filled.ColorLens, contentDescription = null) },
                        label = { Text(stringResource(R.string.reader_tool_more), maxLines = 1) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
        ) {
            when {
                uiState.isLoading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                uiState.offlineUnavailableError -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WifiOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = stringResource(R.string.reader_offline_unavailable),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
                uiState.errorMessage != null -> {
                    Text(
                        text = uiState.errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp)
                    )
                }
                else -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        AnimatedVisibility(visible = showColorPicker) {
                            ColorSelectorStrip(
                                selectedColor = uiState.selectedColorArgb,
                                onSelectColor = {
                                    onSetSelectedColor(it)
                                    showColorPicker = false
                                }
                            )
                        }

                        BoxWithConstraints(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val containerMaxWidth = maxWidth
                            val containerMaxHeight = maxHeight
                            val targetWidthPx = with(LocalDensity.current) {
                                containerMaxWidth.roundToPx().coerceIn(480, 1800)
                            }
                            val pageBitmap by produceState<Bitmap?>(
                                initialValue = null,
                                key1 = uiState.currentPage,
                                key2 = uiState.readableFilePath,
                                key3 = targetWidthPx
                            ) {
                                value = renderPageBitmap(uiState.currentPage, targetWidthPx)
                            }

                            val bmp = pageBitmap
                            if (bmp == null) {
                                CircularProgressIndicator()
                            } else {
                                val aspect = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
                                val pageWidth = minOf(containerMaxWidth, containerMaxHeight * aspect)
                                val pageHeight = pageWidth / aspect
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(uiState.currentPage) {
                                            detectTransformGestures { _, pan, zoom, _ ->
                                                val newScale = (scale * zoom).coerceIn(1f, 4f)
                                                scale = newScale
                                                if (newScale > 1f) {
                                                    offsetX += pan.x
                                                    offsetY += pan.y
                                                } else {
                                                    offsetX = 0f
                                                    offsetY = 0f
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .graphicsLayer(
                                                scaleX = scale,
                                                scaleY = scale,
                                                translationX = offsetX,
                                                translationY = offsetY
                                            )
                                            .width(pageWidth)
                                            .height(pageHeight)
                                            .clip(RoundedCornerShape(6.dp))
                                            .pointerInput(uiState.currentPage, uiState.activeTool) {
                                                detectTapGestures { tapOffset ->
                                                    val normX = (tapOffset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                                    val normY = (tapOffset.y / size.height.toFloat()).coerceIn(0f, 1f)
                                                    if (uiState.activeTool == ReaderTool.NOTE) {
                                                        editingNote = null to NormalizedRect(
                                                            normX,
                                                            normY,
                                                            (normX + 0.08f).coerceAtMost(1f),
                                                            (normY + 0.05f).coerceAtMost(1f)
                                                        )
                                                    } else {
                                                        onTapPageNormalized(normX, normY)
                                                    }
                                                }
                                            }
                                    ) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = stringResource(
                                                R.string.reader_page_indicator,
                                                uiState.currentPage + 1,
                                                uiState.pageCount
                                            ),
                                            contentScale = ContentScale.FillBounds,
                                            modifier = Modifier.fillMaxSize()
                                        )

                                        val primarySelectionColor = MaterialTheme.colorScheme.primary
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            for (ann in currentAnnotations) {
                                                val baseColor = Color(ann.colorArgb.toInt())
                                                when (ann.type) {
                                                    AnnotationType.HIGHLIGHT -> {
                                                        for (rect in ann.rects) {
                                                            drawRect(
                                                                color = baseColor.copy(alpha = 0.36f),
                                                                topLeft = Offset(
                                                                    rect.left * size.width,
                                                                    rect.top * size.height
                                                                ),
                                                                size = Size(
                                                                    (rect.right - rect.left) * size.width,
                                                                    (rect.bottom - rect.top) * size.height
                                                                )
                                                            )
                                                        }
                                                    }
                                                    AnnotationType.UNDERLINE -> {
                                                        for (rect in ann.rects) {
                                                            val y = rect.bottom * size.height
                                                            drawLine(
                                                                color = baseColor.copy(alpha = 0.92f),
                                                                start = Offset(rect.left * size.width, y),
                                                                end = Offset(rect.right * size.width, y),
                                                                strokeWidth = 5f
                                                            )
                                                        }
                                                    }
                                                    AnnotationType.NOTE -> {
                                                        val anchor = ann.rects.firstOrNull()
                                                        val cx = (anchor?.left ?: 0.1f) * size.width
                                                        val cy = (anchor?.top ?: 0.1f) * size.height
                                                        drawCircle(
                                                            color = primarySelectionColor,
                                                            radius = 18f,
                                                            center = Offset(cx, cy)
                                                        )
                                                    }
                                                }
                                            }

                                            uiState.selectedTextBlock?.rects?.forEach { rect ->
                                                drawRect(
                                                    color = primarySelectionColor.copy(alpha = 0.25f),
                                                    topLeft = Offset(rect.left * size.width, rect.top * size.height),
                                                    size = Size(
                                                        (rect.right - rect.left) * size.width,
                                                        (rect.bottom - rect.top) * size.height
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (uiState.currentPage > 0) {
                                IconButton(
                                    onClick = { onGoToPage(uiState.currentPage - 1) },
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .background(
                                            MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                                            CircleShape
                                        )
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        contentDescription = null
                                    )
                                }
                            }
                            if (uiState.currentPage < uiState.pageCount - 1) {
                                IconButton(
                                    onClick = { onGoToPage(uiState.currentPage + 1) },
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .background(
                                            MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                                            CircleShape
                                        )
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null
                                    )
                                }
                            }
                            if (uiState.pageCount > 0) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 8.dp)
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.reader_page_indicator,
                                            uiState.currentPage + 1,
                                            uiState.pageCount
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        // Text selection action bar (Highlight, Underline, Note, Translate, Copy)
                        AnimatedVisibility(visible = uiState.selectedTextBlock != null) {
                            SelectionActionBar(
                                selectedText = uiState.selectedTextBlock?.text.orEmpty(),
                                onHighlight = onHighlightSelection,
                                onUnderline = onUnderlineSelection,
                                onNote = {
                                    editingNote = null to uiState.selectedTextBlock?.rects?.firstOrNull()
                                },
                                onTranslate = onTranslateSelection,
                                onCopy = onCopySelection
                            )
                        }
                    }

                    if (uiState.isSavingCopy) {
                        Surface(
                            modifier = Modifier.align(Alignment.Center),
                            shape = MaterialTheme.shapes.medium,
                            tonalElevation = 6.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp))
                                Text(stringResource(R.string.reader_save_new_copy))
                            }
                        }
                    }
                }
            }
        }
    }

    editingNote?.let { (existing, rect) ->
        NoteEditorBottomSheet(
            initialText = existing?.noteText.orEmpty(),
            onDismiss = { editingNote = null },
            onSave = { text ->
                onSaveNote(existing, rect, text)
                editingNote = null
            }
        )
    }

    if (showTranslationSheet) {
        TranslationBottomSheet(
            uiState = uiState,
            onSwapLanguages = onSwapTranslationLanguages,
            onDismiss = onDismissTranslationSheet
        )
    }

    if (showEditSheet) {
        EditActionBottomSheet(
            onDismiss = { showEditSheet = false },
            onSaveNewCopy = onSaveNewCopy,
            onSharePdf = onSharePdf,
            onToggleColorPicker = { showColorPicker = !showColorPicker }
        )
    }

    if (uiState.requiresPasswordPrompt) {
        PdfPasswordDialog(
            fileTitle = uiState.pdfFile?.title.orEmpty(),
            errorMessage = uiState.passwordError,
            onConfirm = onSubmitPassword,
            onCancel = onBack
        )
    }
}

@Composable
private fun PdfPasswordDialog(
    fileTitle: String,
    errorMessage: String?,
    onConfirm: (String) -> Unit,
    onCancel: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.pdf_password_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.pdf_password_message, fileTitle),
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.pdf_password_hint)) },
                    singleLine = true,
                    isError = !errorMessage.isNullOrBlank(),
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
                                imageVector = if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = null
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reader_password_input")
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(password) },
                enabled = password.isNotEmpty(),
                modifier = Modifier.testTag("reader_password_unlock_btn")
            ) {
                Text(stringResource(R.string.pdf_password_unlock))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.testTag("reader_password_cancel_btn")
            ) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}

@Composable
private fun SelectionActionBar(
    selectedText: String,
    onHighlight: () -> Unit,
    onUnderline: () -> Unit,
    onNote: () -> Unit,
    onTranslate: () -> Unit,
    onCopy: () -> Unit
) {
    Surface(
        tonalElevation = 4.dp,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                text = selectedText,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    AssistChip(
                        onClick = onHighlight,
                        label = { Text(stringResource(R.string.reader_tool_highlight)) },
                        leadingIcon = { Icon(Icons.Filled.BorderColor, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
                item {
                    AssistChip(
                        onClick = onUnderline,
                        label = { Text(stringResource(R.string.reader_tool_underline)) },
                        leadingIcon = { Icon(Icons.Filled.FormatUnderlined, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
                item {
                    AssistChip(
                        onClick = onNote,
                        label = { Text(stringResource(R.string.reader_tool_note)) },
                        leadingIcon = { Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
                item {
                    AssistChip(
                        onClick = onTranslate,
                        label = { Text(stringResource(R.string.reader_action_translate)) },
                        leadingIcon = { Icon(Icons.Filled.Translate, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
                item {
                    AssistChip(
                        onClick = onCopy,
                        label = { Text(stringResource(R.string.reader_action_copy)) },
                        leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorSelectorStrip(
    selectedColor: Long,
    onSelectColor: (Long) -> Unit
) {
    val palette = listOf(
        HighlightYellowArgb,
        HighlightMintArgb,
        HighlightLavenderArgb,
        HighlightPinkArgb
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        palette.forEach { argb ->
            val selected = argb == selectedColor
            Box(
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(argb.toInt()))
                    .border(
                        width = if (selected) 3.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    )
                    .clickable { onSelectColor(argb) }
            )
        }
    }
}

@Composable
private fun ThumbnailStrip(
    pageCount: Int,
    currentPage: Int,
    renderThumbnailBitmap: suspend (Int) -> Bitmap?,
    onPageSelected: (Int) -> Unit
) {
    val pages = remember(pageCount) { (0 until pageCount).toList() }
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
    ) {
        items(pages, key = { it }) { pageIdx ->
            val thumb by produceState<Bitmap?>(initialValue = null, key1 = pageIdx) {
                value = renderThumbnailBitmap(pageIdx)
            }
            val selected = pageIdx == currentPage
            Box(
                modifier = Modifier
                    .width(42.dp)
                    .height(54.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(6.dp)
                    )
                    .clickable { onPageSelected(pageIdx) },
                contentAlignment = Alignment.Center
            ) {
                val b = thumb
                if (b != null) {
                    Image(
                        bitmap = b.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = "${pageIdx + 1}",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteEditorBottomSheet(
    initialText: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialText) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.reader_note_title),
                style = MaterialTheme.typography.titleLarge
            )
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(stringResource(R.string.reader_note_hint)) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.reader_cancel))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(onClick = { onSave(text) }) {
                    Text(stringResource(R.string.reader_save))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TranslationBottomSheet(
    uiState: ReaderUiState,
    onSwapLanguages: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.reader_translate_title),
                    style = MaterialTheme.typography.titleLarge
                )
                FilledTonalButton(onClick = onSwapLanguages) {
                    Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("${uiState.translationSourceLang.tag.uppercase()} → ${uiState.translationTargetLang.tag.uppercase()}")
                }
            }

            uiState.selectedTextBlock?.let { block ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = block.text,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (uiState.isTranslating) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp))
                    Text(stringResource(R.string.reader_translating))
                }
            } else {
                uiState.translationResult?.let { result ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = result.translatedText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.common_close))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditActionBottomSheet(
    onDismiss: () -> Unit,
    onSaveNewCopy: () -> Unit,
    onSharePdf: () -> Unit,
    onToggleColorPicker: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.reader_edit_sheet_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 6.dp)
            )

            // Save as new copy
            SectionCard(
                onClick = {
                    onDismiss()
                    onSaveNewCopy()
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.SaveAs,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.reader_save_new_copy),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Embed annotations into a new library PDF copy",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Export & Share
            SectionCard(
                onClick = {
                    onDismiss()
                    onSharePdf()
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.reader_export_share),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Export and share via Android system share sheet",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Toggle annotation colors
            SectionCard(
                onClick = {
                    onDismiss()
                    onToggleColorPicker()
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ColorLens,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.reader_tool_more),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Select annotation color palette",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
