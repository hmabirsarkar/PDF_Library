package com.example.presentation.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.Folder
import com.example.domain.model.PdfFile
import com.example.presentation.components.AppHeader
import com.example.presentation.components.EmptyState
import com.example.presentation.components.PdfGridItemCard
import com.example.presentation.components.PdfListItemCard
import com.example.presentation.components.SectionCard
import com.example.presentation.viewmodel.LibraryTab
import com.example.presentation.viewmodel.LibraryUiState

/**
 * My PDFs library screen with All/Offline/Drive-only tabs, nested folders,
 * one locked Secure Folder entry row, grid/list toggle, and Quick Import FAB.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    uiState: LibraryUiState,
    onSelectTab: (LibraryTab) -> Unit,
    onToggleGridList: () -> Unit,
    onToggleFavoritesFilter: () -> Unit,
    onOpenFolder: (String?) -> Unit,
    onOpenSecureFolder: () -> Unit,
    onCreateFolder: (String) -> Unit,
    onRenameFolder: (String, String) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onOpenPdf: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onSetKeepOffline: (String, Boolean) -> Unit,
    onMoveToFolder: (String, String?) -> Unit,
    onMoveToTrash: (String) -> Unit,
    onSharePdf: (PdfFile) -> Unit,
    onQuickImportClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var renamingFolder by remember { mutableStateOf<Folder?>(null) }
    var actionFile by remember { mutableStateOf<PdfFile?>(null) }
    var movingFile by remember { mutableStateOf<PdfFile?>(null) }

    val showSecureFolderRow = uiState.currentFolderId == null &&
        uiState.searchQuery.isBlank() &&
        !uiState.showFavoritesOnly &&
        uiState.selectedTab == LibraryTab.ALL

    Scaffold(
        modifier = modifier,
        topBar = {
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
                    IconButton(
                        onClick = onToggleGridList,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("library_grid_list_toggle")
                    ) {
                        Icon(
                            imageVector = if (uiState.isGridView) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView,
                            contentDescription = null
                        )
                    }
                }
            )
        },
        floatingActionButton = {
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

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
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
                    EmptyState(
                        icon = Icons.Filled.PictureAsPdf,
                        title = stringResource(R.string.empty_state_default_title),
                        message = stringResource(R.string.library_empty)
                    )
                }
            } else if (uiState.isGridView) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(160.dp),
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
                            onDelete = { onDeleteFolder(folder.id) }
                        )
                    }
                    items(uiState.files, key = { it.id }) { file ->
                        PdfGridItemCard(
                            file = file,
                            onClick = { onOpenPdf(file.id) },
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
                            onDelete = { onDeleteFolder(folder.id) }
                        )
                    }
                    items(uiState.files, key = { it.id }) { file ->
                        PdfListItemCard(
                            file = file,
                            onClick = { onOpenPdf(file.id) },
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
            onDismiss = { renamingFolder = null },
            onConfirm = { name ->
                onRenameFolder(folder.id, name)
                renamingFolder = null
            }
        )
    }

    actionFile?.let { file ->
        ModalBottomSheet(onDismissRequest = { actionFile = null }) {
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                Text(
                    text = file.title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.library_keep_offline)) },
                    leadingContent = { Icon(Icons.Filled.OfflinePin, contentDescription = null) },
                    trailingContent = {
                        Switch(
                            checked = file.isOffline,
                            onCheckedChange = { checked ->
                                onSetKeepOffline(file.id, checked)
                                actionFile = null
                            }
                        )
                    }
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.library_move)) },
                    leadingContent = { Icon(Icons.Filled.DriveFileMove, contentDescription = null) },
                    modifier = Modifier.clickable {
                        movingFile = file
                        actionFile = null
                    }
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.library_share)) },
                    leadingContent = { Icon(Icons.Filled.Share, contentDescription = null) },
                    modifier = Modifier.clickable {
                        onSharePdf(file)
                        actionFile = null
                    }
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.library_move_to_trash)) },
                    leadingContent = {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    modifier = Modifier.clickable {
                        onMoveToTrash(file.id)
                        actionFile = null
                    }
                )
            }
        }
    }

    movingFile?.let { file ->
        AlertDialog(
            onDismissRequest = { movingFile = null },
            title = { Text(stringResource(R.string.library_move)) },
            text = {
                Column {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.library_root_folder)) },
                        leadingContent = { Icon(Icons.Filled.Folder, contentDescription = null) },
                        modifier = Modifier.clickable {
                            onMoveToFolder(file.id, null)
                            movingFile = null
                        }
                    )
                    uiState.allFolders.forEach { folder ->
                        ListItem(
                            headlineContent = { Text(folder.name) },
                            leadingContent = { Icon(Icons.Filled.Folder, contentDescription = null) },
                            modifier = Modifier.clickable {
                                onMoveToFolder(file.id, folder.id)
                                movingFile = null
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { movingFile = null }) {
                    Text(stringResource(R.string.common_close))
                }
            }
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
                Text(stringResource(R.string.library_create))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}
