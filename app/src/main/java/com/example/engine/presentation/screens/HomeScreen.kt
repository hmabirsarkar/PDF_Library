package com.example.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.PdfFile
import com.example.domain.model.SortOrder
import com.example.engine.ThumbnailLoadState
import com.example.presentation.components.AppHeader
import com.example.presentation.components.DuplicatePdfDialog
import com.example.presentation.components.EmptyState
import com.example.presentation.components.MoveToFolderDialog
import com.example.presentation.components.OfflineBanner
import com.example.presentation.components.PdfFileDetailsBottomSheet
import com.example.presentation.components.PdfGridItemCard
import com.example.presentation.components.PdfListItemCard
import com.example.presentation.components.PdfThumbnailBox
import com.example.presentation.components.RenamePdfDialog
import com.example.presentation.components.SortOrderDropdownMenu
import com.example.presentation.viewmodel.HomeUiState
import com.example.ui.theme.SyncFailedRed
import com.example.ui.theme.SyncSuccessGreen

/**
 * Home dashboard with live filename/text search, offline banner, Drive sync status banner,
 * Quick Access tiles, Favorites, shared grid/list & sort controls, and recent PDFs.
 */
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    loadThumbnail: suspend (PdfFile) -> ThumbnailLoadState,
    onSearchQueryChange: (String) -> Unit,
    onToggleGridList: () -> Unit,
    onSetSortOrder: (SortOrder) -> Unit,
    onLocalImportClick: () -> Unit,
    onGoogleDriveClick: () -> Unit,
    onSyncNowClick: () -> Unit,
    onRetrySyncClick: () -> Unit,
    onOpenPdf: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onSetKeepOffline: (String, Boolean) -> Unit,
    onRenamePdf: (String, String) -> Unit,
    onMoveToFolder: (String, String?) -> Unit,
    onMoveToTrash: (String) -> Unit,
    onSharePdf: (PdfFile) -> Unit,
    onConfirmDuplicateImport: () -> Unit,
    onDismissDuplicateImport: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSortMenu by remember { mutableStateOf(false) }
    var actionFile by remember { mutableStateOf<PdfFile?>(null) }
    var renamingFile by remember { mutableStateOf<PdfFile?>(null) }
    var movingFile by remember { mutableStateOf<PdfFile?>(null) }

    Scaffold(
        modifier = modifier,
        topBar = {
            AppHeader(
                title = stringResource(R.string.nav_home),
                showBack = false,
                actions = {
                    Box {
                        IconButton(
                            onClick = { showSortMenu = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("home_sort_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = stringResource(R.string.library_sort_title)
                            )
                        }
                        SortOrderDropdownMenu(
                            expanded = showSortMenu,
                            currentOrder = uiState.sortOrder,
                            onDismiss = { showSortMenu = false },
                            onSelectOrder = onSetSortOrder
                        )
                    }
                    IconButton(
                        onClick = onToggleGridList,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("home_grid_list_toggle")
                    ) {
                        Icon(
                            imageVector = if (uiState.isGridView) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView,
                            contentDescription = stringResource(
                                if (uiState.isGridView) R.string.view_mode_list else R.string.view_mode_grid
                            )
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        val columns = if (uiState.isGridView) GridCells.Adaptive(150.dp) else GridCells.Fixed(1)

        LazyVerticalGrid(
            columns = columns,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!uiState.isOnline) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    OfflineBanner(modifier = Modifier.testTag("home_offline_banner"))
                }
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_search_field"),
                    placeholder = { Text(stringResource(R.string.home_search_hint)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = stringResource(R.string.home_search_hint)
                        )
                    },
                    trailingIcon = if (uiState.searchQuery.isNotBlank()) {
                        {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.common_close)
                                )
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp)
                )
            }

            if (uiState.searchQuery.isNotBlank()) {
                if (uiState.searchResults.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyState(
                            icon = Icons.Filled.Search,
                            title = stringResource(R.string.empty_search_title),
                            message = stringResource(R.string.empty_search_desc),
                            actionLabel = stringResource(R.string.common_clear),
                            onActionClick = { onSearchQueryChange("") }
                        )
                    }
                } else {
                    items(uiState.searchResults, key = { it.id }) { pdf ->
                        if (uiState.isGridView) {
                            PdfGridItemCard(
                                file = pdf,
                                loadThumbnail = loadThumbnail,
                                onClick = { onOpenPdf(pdf.id) },
                                onToggleFavorite = { onToggleFavorite(pdf.id) },
                                onMoreClick = { actionFile = pdf }
                            )
                        } else {
                            PdfListItemCard(
                                file = pdf,
                                loadThumbnail = loadThumbnail,
                                onClick = { onOpenPdf(pdf.id) },
                                onToggleFavorite = { onToggleFavorite(pdf.id) },
                                onMoreClick = { actionFile = pdf }
                            )
                        }
                    }
                }
            } else {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    SyncStatusBanner(
                        isConnected = uiState.account.isSignedIn && uiState.account.hasDriveAccess,
                        pendingCount = uiState.pendingSyncCount,
                        failedCount = uiState.failedSyncCount,
                        isSyncing = uiState.isSyncing,
                        onActionClick = {
                            when {
                                !(uiState.account.isSignedIn && uiState.account.hasDriveAccess) -> onGoogleDriveClick()
                                uiState.failedSyncCount > 0 -> onRetrySyncClick()
                                else -> onSyncNowClick()
                            }
                        }
                    )
                }

                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        Text(
                            text = stringResource(R.string.home_quick_access),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            QuickAccessTile(
                                title = stringResource(R.string.home_local_import),
                                icon = Icons.Filled.FolderOpen,
                                onClick = onLocalImportClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_local_import_card")
                            )
                            QuickAccessTile(
                                title = stringResource(R.string.home_google_drive),
                                icon = Icons.Filled.CloudDone,
                                onClick = onGoogleDriveClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_google_drive_card")
                            )
                        }
                    }
                }

                if (uiState.favoriteFiles.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column {
                            Text(
                                text = stringResource(R.string.home_favorites),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(uiState.favoriteFiles, key = { it.id }) { fav ->
                                    FavoriteChipCard(
                                        file = fav,
                                        loadThumbnail = loadThumbnail,
                                        onClick = { onOpenPdf(fav.id) }
                                    )
                                }
                            }
                        }
                    }
                }

                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = stringResource(R.string.home_recent_files),
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                if (uiState.allActiveFiles.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyState(
                            icon = Icons.Filled.PictureAsPdf,
                            title = stringResource(R.string.empty_no_pdfs_title),
                            message = stringResource(R.string.empty_no_pdfs_desc),
                            actionLabel = stringResource(R.string.empty_no_pdfs_action),
                            onActionClick = onLocalImportClick
                        )
                    }
                } else if (uiState.recentFiles.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyState(
                            icon = Icons.Filled.PictureAsPdf,
                            title = stringResource(R.string.empty_recent_title),
                            message = stringResource(R.string.empty_recent_desc),
                            actionLabel = stringResource(R.string.empty_no_pdfs_action),
                            onActionClick = onLocalImportClick
                        )
                    }
                } else {
                    items(uiState.recentFiles, key = { it.id }) { file ->
                        if (uiState.isGridView) {
                            PdfGridItemCard(
                                file = file,
                                loadThumbnail = loadThumbnail,
                                onClick = { onOpenPdf(file.id) },
                                onToggleFavorite = { onToggleFavorite(file.id) },
                                onMoreClick = { actionFile = file }
                            )
                        } else {
                            PdfListItemCard(
                                file = file,
                                loadThumbnail = loadThumbnail,
                                onClick = { onOpenPdf(file.id) },
                                onToggleFavorite = { onToggleFavorite(file.id) },
                                onMoreClick = { actionFile = file }
                            )
                        }
                    }
                }
            }
        }
    }

    actionFile?.let { file ->
        PdfFileDetailsBottomSheet(
            file = file,
            onDismiss = { actionFile = null },
            onRenameClick = { renamingFile = it },
            onToggleFavorite = onToggleFavorite,
            onSetKeepOffline = onSetKeepOffline,
            onMoveClick = { movingFile = it },
            onShareClick = onSharePdf,
            onDeleteClick = onMoveToTrash
        )
    }

    renamingFile?.let { file ->
        val siblingTitles = remember(uiState.allActiveFiles, file) {
            uiState.allActiveFiles
                .filter { it.folderId == file.folderId && it.id != file.id }
                .map { it.title.trim().lowercase() }
                .toSet()
        }
        RenamePdfDialog(
            initialTitle = file.title,
            existingSiblingTitles = siblingTitles,
            onDismiss = { renamingFile = null },
            onConfirm = { newTitle ->
                onRenamePdf(file.id, newTitle)
                renamingFile = null
            }
        )
    }

    movingFile?.let { file ->
        MoveToFolderDialog(
            folders = uiState.allFolders,
            onSelectFolder = { targetFolderId -> onMoveToFolder(file.id, targetFolderId) },
            onDismiss = { movingFile = null }
        )
    }

    uiState.pendingDuplicate?.let { dup ->
        DuplicatePdfDialog(
            existingTitle = dup.existingTitle,
            onImportAnyway = onConfirmDuplicateImport,
            onCancel = onDismissDuplicateImport
        )
    }
}

@Composable
private fun SyncStatusBanner(
    isConnected: Boolean,
    pendingCount: Int,
    failedCount: Int,
    isSyncing: Boolean,
    onActionClick: () -> Unit
) {
    val isFailed = isConnected && !isSyncing && failedCount > 0
    val isDone = isConnected && !isSyncing && failedCount == 0 && pendingCount == 0

    val bannerBg = if (isFailed) {
        Brush.horizontalGradient(
            listOf(
                MaterialTheme.colorScheme.errorContainer,
                MaterialTheme.colorScheme.surfaceContainerHigh
            )
        )
    } else {
        Brush.horizontalGradient(
            listOf(
                MaterialTheme.colorScheme.primaryContainer,
                MaterialTheme.colorScheme.secondaryContainer
            )
        )
    }

    val statusIcon = when {
        !isConnected -> Icons.Filled.CloudOff
        isFailed -> Icons.Filled.ErrorOutline
        else -> Icons.Filled.CloudDone
    }

    val statusTint = when {
        isFailed -> SyncFailedRed
        isDone -> SyncSuccessGreen
        else -> MaterialTheme.colorScheme.primary
    }

    val statusText = when {
        !isConnected -> stringResource(R.string.home_sync_banner_disconnected)
        isSyncing -> stringResource(R.string.home_sync_banner_syncing)
        isFailed -> stringResource(R.string.home_sync_banner_failed, failedCount)
        isDone -> stringResource(R.string.home_sync_banner_done)
        else -> stringResource(R.string.home_sync_banner_connected, pendingCount)
    }

    val buttonText = when {
        !isConnected -> stringResource(R.string.home_google_drive)
        isFailed -> stringResource(R.string.home_sync_retry)
        else -> stringResource(R.string.home_sync_now)
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        tonalElevation = 2.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(bannerBg)
                .then(if (isFailed) Modifier.clickable(onClick = onActionClick) else Modifier)
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = null,
                        tint = statusTint,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isFailed) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                FilledTonalButton(
                    onClick = onActionClick,
                    enabled = !isSyncing,
                    modifier = Modifier.testTag("home_sync_banner_button")
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Sync,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = buttonText)
                }
            }
        }
    }
}

@Composable
private fun QuickAccessTile(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .height(92.dp)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FavoriteChipCard(
    file: PdfFile,
    loadThumbnail: suspend (PdfFile) -> ThumbnailLoadState,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .width(168.dp)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PdfThumbnailBox(
                file = file,
                loadThumbnail = loadThumbnail,
                fallbackIconSize = 20.dp,
                modifier = Modifier
                    .width(38.dp)
                    .height(50.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.page_number_label, file.lastReadPage + 1),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
