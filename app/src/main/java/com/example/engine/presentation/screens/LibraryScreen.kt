package com.example.presentation.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.Folder
import com.example.domain.model.PdfFile
import com.example.domain.model.SortOrder
import com.example.engine.ThumbnailLoadState
import com.example.presentation.components.AppHeader
import com.example.presentation.components.DuplicatePdfDialog
import com.example.presentation.components.EmptyState
import com.example.presentation.components.MoveToFolderDialog
import com.example.presentation.components.PdfFileDetailsBottomSheet
import com.example.presentation.components.PdfGridItemCard
import com.example.presentation.components.PdfListItemCard
import com.example.presentation.components.RenamePdfDialog
import com.example.presentation.components.SectionCard
import com.example.presentation.components.SortOrderDropdownMenu
import com.example.presentation.viewmodel.LibraryTab
import com.example.presentation.viewmodel.LibraryUiState

/**
 * My PDFs library screen with All/Offline/Drive-only tabs, search, sort menu,
 * grid/list toggle, locked Secure Folder row, multi-select batch bar, and file details.
 */
@Composable
fun LibraryScreen(
    uiState: LibraryUiState,
    loadThumbnail: suspend (PdfFile) -> ThumbnailLoadState,
    onSelectTab: (LibraryTab) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleGridList: () -> Unit,
    onSetSortOrder: (SortOrder) -> Unit,
    onToggleFavoritesFilter: () -> Unit,
    onOpenFolder: (String?) -> Unit,
    onOpenSecureFolder: () -> Unit,
    onCreateFolder: (String) -> Unit,
    onRenameFolder: (String, String) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onOpenPdf: (String) -> Unit,
    onRenamePdf: (String, String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onSetKeepOffline: (String, Boolean) -> Unit,
    onMoveToFolder: (String, String?) -> Unit,
    onMoveToTrash: (String) -> Unit,
    onSharePdf: (PdfFile) -> Unit,
    onEnterSelection: (String) -> Unit,
    onToggleFileSelection: (String) -> Unit,
    onSelectAllVisible: () -> Unit,
    onClearSelection: () -> Unit,
    onMoveSelectedToTrash: () -> Unit,
    onMoveSelectedToFolder: (String?) -> Unit,
    onSetSelectedKeepOffline: (Boolean) -> Unit,
    onShareSelectedPdfs: () -> Unit,
    onConfirmDuplicateImport: () -> Unit,
    onDismissDuplicateImport: () -> Unit,
    onQuickImportClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var renamingFolder by remember { mutableStateOf<Folder?>(null) }
    var deletingFolder by remember { mutableStateOf<Folder?>(null) }
    var actionFile by remember { mutableStateOf<PdfFile?>(null) }
    var renamingFile by remember { mutableStateOf<PdfFile?>(null) }
    var movingFile by remember { mutableStateOf<PdfFile?>(null) }
    var movingSelectedBatch by remember { mutableStateOf(false) }

    BackHandler(enabled = uiState.isSelectionMode) {
        onClearSelection()
    }

    val showSecureFolderRow = uiState.currentFolderId == null &&
        uiState.searchQuery.isBlank() &&
        !uiState.showFavoritesOnly &&
        uiState.selectedTab == LibraryTab.ALL &&
        !uiState.isSelectionMode

    Scaffold(
        modifier = modifier,
        topBar = {
            if (uiState.isSelectionMode) {
                AppHeader(
                    title = stringResource(R.string.library_selected_count, uiState.selectedFileIds.size),
                    showBack = false,
                    actions = {
                        IconButton(
                            onClick = onSelectAllVisible,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("library_select_all_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SelectAll,
                                contentDescription = stringResource(R.string.library_select_all)
                            )
                        }
                        IconButton(
                            onClick = onClearSelection,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("library_clear_selection_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.library_clear_selection)
                            )
                        }
                    }
                )
            } else {
                AppHeader(
                    title = stringResource(R.string.library_title),
                    showBack = false,
                    actions = {
                        IconButton(
                            onClick = { showNewFolderDialog = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("library_new_folder_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CreateNewFolder,
                                contentDescription = stringResource(R.string.library_new_folder)
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { showSortMenu = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("library_sort_btn")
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
                                .testTag("library_grid_list_toggle")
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
        },
        floatingActionButton = {
            if (!uiState.isSelectionMode) {
                FloatingActionButton(
                    onClick = onQuickImportClick,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("library_quick_import_fab")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.library_quick_import)
                    )
                }
            }
        },
        bottomBar = {
            AnimatedVisibility(visible = uiState.isSelectionMode) {
                MultiSelectBottomActionBar(
                    onKeepOffline = { onSetSelectedKeepOffline(true) },
                    onMove = { movingSelectedBatch = true },
                    onShare = onShareSelectedPdfs,
                    onDelete = onMoveSelectedToTrash
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(selectedTabIndex = uiState.selectedTab.ordinal) {
                Tab(
                    selected = uiState.selectedTab == LibraryTab.ALL,
                    onClick = { onSelectTab(LibraryTab.ALL) },
                    text = { Text(stringResource(R.string.library_tab_all)) },
                    modifier = Modifier.testTag("library_tab_all")
                )
                Tab(
                    selected = uiState.selectedTab == LibraryTab.OFFLINE,
                    onClick = { onSelectTab(LibraryTab.OFFLINE) },
                    text = { Text(stringResource(R.string.library_tab_offline)) },
                    modifier = Modifier.testTag("library_tab_offline")
                )
                Tab(
                    selected = uiState.selectedTab == LibraryTab.DRIVE_ONLY,
                    onClick = { onSelectTab(LibraryTab.DRIVE_ONLY) },
                    text = { Text(stringResource(R.string.library_tab_drive_only)) },
                    modifier = Modifier.testTag("library_tab_drive_only")
                )
            }

            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("library_search_field"),
                placeholder = { Text(stringResource(R.string.library_search_hint)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = stringResource(R.string.library_search_hint)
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
                shape = RoundedCornerShape(16.dp)
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    FilterChip(
                        selected = uiState.showFavoritesOnly,
                        onClick = onToggleFavoritesFilter,
                        label = { Text(stringResource(R.string.library_favorites_filter)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Favorite,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
                if (uiState.currentFolderId != null) {
                    item {
                        AssistChip(
                            onClick = { onOpenFolder(null) },
                            label = { Text(stringResource(R.string.library_root_folder)) }
                        )
                    }
                    items(uiState.folderBreadcrumbs, key = { it.id }) { crumb ->
                        AssistChip(
                            onClick = { onOpenFolder(crumb.id) },
                            label = { Text(crumb.name) }
                        )
                    }
                }
            }

            val isCompletelyEmpty = !showSecureFolderRow && uiState.folders.isEmpty() && uiState.files.isEmpty()
            if (isCompletelyEmpty) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    val isFolder = uiState.currentFolderId != null
                    val isFavs = uiState.showFavoritesOnly
                    val isSearch = uiState.searchQuery.isNotBlank()

                    when {
                        isSearch -> {
                            EmptyState(
                                icon = Icons.Filled.Search,
                                title = stringResource(R.string.empty_search_title),
                                message = stringResource(R.string.empty_search_desc),
                                actionLabel = stringResource(R.string.common_clear),
                                onActionClick = { onSearchQueryChange("") }
                            )
                        }
                        isFavs -> {
                            EmptyState(
                                icon = Icons.Filled.StarBorder,
                                title = stringResource(R.string.empty_favorites_title),
                                message = stringResource(R.string.empty_favorites_desc),
                                actionLabel = stringResource(R.string.empty_browse_library),
                                onActionClick = onToggleFavoritesFilter
                            )
                        }
                        isFolder -> {
                            EmptyState(
                                icon = Icons.Filled.FolderOpen,
                                title = stringResource(R.string.empty_folder_title),
                                message = stringResource(R.string.empty_folder_desc),
                                actionLabel = stringResource(R.string.library_import_to_folder),
                                onActionClick = onQuickImportClick
                            )
                        }
                        else -> {
                            EmptyState(
                                icon = Icons.Filled.PictureAsPdf,
                                title = stringResource(R.string.empty_no_pdfs_title),
                                message = stringResource(R.string.empty_no_pdfs_desc),
                                actionLabel = stringResource(R.string.empty_no_pdfs_action),
                                onActionClick = onQuickImportClick
                            )
                        }
                    }
                }
            } else if (uiState.isGridView) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(150.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (showSecureFolderRow) {
                        item(key = "secure_folder_row", span = { GridItemSpan(maxLineSpan) }) {
                            SecureFolderLibraryRow(
                                fileCount = uiState.secureFileCount,
                                onClick = onOpenSecureFolder
                            )
                        }
                    }
                    items(uiState.folders, key = { "f_${it.id}" }) { folder ->
                        FolderRowCard(
                            folder = folder,
                            onClick = { onOpenFolder(folder.id) },
                            onRename = { renamingFolder = folder },
                            onDelete = { deletingFolder = folder }
                        )
                    }
                    items(uiState.files, key = { it.id }) { file ->
                        val isSelected = file.id in uiState.selectedFileIds
                        PdfGridItemCard(
                            file = file,
                            loadThumbnail = loadThumbnail,
                            isSelected = isSelected,
                            selectionMode = uiState.isSelectionMode,
                            onClick = {
                                if (uiState.isSelectionMode) {
                                    onToggleFileSelection(file.id)
                                } else {
                                    onOpenPdf(file.id)
                                }
                            },
                            onLongClick = { onEnterSelection(file.id) },
                            onToggleFavorite = { onToggleFavorite(file.id) },
                            onMoreClick = { actionFile = file }
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (showSecureFolderRow) {
                        item(key = "secure_folder_row") {
                            SecureFolderLibraryRow(
                                fileCount = uiState.secureFileCount,
                                onClick = onOpenSecureFolder
                            )
                        }
                    }
                    items(uiState.folders, key = { "f_${it.id}" }) { folder ->
                        FolderRowCard(
                            folder = folder,
                            onClick = { onOpenFolder(folder.id) },
                            onRename = { renamingFolder = folder },
                            onDelete = { deletingFolder = folder }
                        )
                    }
                    items(uiState.files, key = { it.id }) { file ->
                        val isSelected = file.id in uiState.selectedFileIds
                        PdfListItemCard(
                            file = file,
                            loadThumbnail = loadThumbnail,
                            isSelected = isSelected,
                            selectionMode = uiState.isSelectionMode,
                            onClick = {
                                if (uiState.isSelectionMode) {
                                    onToggleFileSelection(file.id)
                                } else {
                                    onOpenPdf(file.id)
                                }
                            },
                            onLongClick = { onEnterSelection(file.id) },
                            onToggleFavorite = { onToggleFavorite(file.id) },
                            onMoreClick = { actionFile = file }
                        )
                    }
                }
            }
        }
    }

    if (showNewFolderDialog) {
        FolderNameDialog(
            title = stringResource(R.string.library_new_folder),
            initialName = "",
            confirmLabel = stringResource(R.string.library_create),
            onDismiss = { showNewFolderDialog = false },
            onConfirm = { name ->
                onCreateFolder(name)
                showNewFolderDialog = false
            }
        )
    }

    renamingFolder?.let { folder ->
        FolderNameDialog(
            title = stringResource(R.string.library_rename),
            initialName = folder.name,
            confirmLabel = stringResource(R.string.reader_save),
            onDismiss = { renamingFolder = null },
            onConfirm = { name ->
                onRenameFolder(folder.id, name)
                renamingFolder = null
            }
        )
    }

    deletingFolder?.let { folder ->
        AlertDialog(
            onDismissRequest = { deletingFolder = null },
            title = { Text(stringResource(R.string.folder_delete_title)) },
            text = { Text(stringResource(R.string.folder_delete_message, folder.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteFolder(folder.id)
                        deletingFolder = null
                    }
                ) {
                    Text(
                        text = stringResource(R.string.common_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingFolder = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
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

    if (movingSelectedBatch) {
        MoveToFolderDialog(
            folders = uiState.allFolders,
            onSelectFolder = { targetFolderId -> onMoveSelectedToFolder(targetFolderId) },
            onDismiss = { movingSelectedBatch = false }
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
private fun MultiSelectBottomActionBar(
    onKeepOffline: () -> Unit,
    onMove: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        tonalElevation = 6.dp,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("library_multi_select_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MultiSelectActionItem(
                icon = Icons.Filled.OfflinePin,
                label = stringResource(R.string.library_keep_offline),
                onClick = onKeepOffline
            )
            MultiSelectActionItem(
                icon = Icons.Filled.DriveFileMove,
                label = stringResource(R.string.library_move),
                onClick = onMove
            )
            MultiSelectActionItem(
                icon = Icons.Filled.Share,
                label = stringResource(R.string.library_share),
                onClick = onShare
            )
            MultiSelectActionItem(
                icon = Icons.Filled.DeleteOutline,
                label = stringResource(R.string.common_delete),
                tint = MaterialTheme.colorScheme.error,
                onClick = onDelete
            )
        }
    }
}

@Composable
private fun MultiSelectActionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SecureFolderLibraryRow(
    fileCount: Int,
    onClick: () -> Unit
) {
    SectionCard(
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        modifier = Modifier.testTag("library_secure_folder_row")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = stringResource(R.string.secure_folder_row_title),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = stringResource(R.string.secure_folder_row_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = stringResource(R.string.secure_folder_file_count, fileCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FolderRowCard(
    folder: Folder,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Folder,
                contentDescription = folder.name,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = folder.name,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onRename) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = stringResource(R.string.library_rename)
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = stringResource(R.string.library_delete)
                )
            }
        }
    }
}

@Composable
private fun FolderNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.library_folder_name_hint)) },
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) onConfirm(name) }) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}
