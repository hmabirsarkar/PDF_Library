package com.example.presentation.screens

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.presentation.components.AppHeader
import com.example.presentation.components.EmptyState
import com.example.presentation.components.SectionCard
import com.example.presentation.viewmodel.AnnotatedEntry
import com.example.presentation.viewmodel.BookmarkEntry
import com.example.presentation.viewmodel.NotesBookmarksUiState

private sealed interface PendingDelete {
    data class Annotation(val entry: AnnotatedEntry) : PendingDelete
    data class BookmarkItem(val entry: BookmarkEntry) : PendingDelete
}

/**
 * Displays highlights, notes, and page bookmarks with 3 distinct tabs,
 * search across items, filter by file, delete confirmation, and one-tap jump to the exact page.
 */
@Composable
fun NotesBookmarksScreen(
    uiState: NotesBookmarksUiState,
    onBack: () -> Unit,
    onOpenAtPage: (fileId: String, page: Int) -> Unit,
    onDeleteAnnotation: (String) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onSearchQueryChanged: (String) -> Unit = {},
    onSelectFileFilter: (String?) -> Unit = {}
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var pendingDelete by remember { mutableStateOf<PendingDelete?>(null) }

    Scaffold(
        topBar = {
            AppHeader(
                title = stringResource(R.string.notes_bookmarks_title),
                showBack = true,
                onBackClick = onBack
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Search field
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchQueryChanged,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("search_notes_bookmarks_input"),
                placeholder = {
                    Text(
                        text = stringResource(R.string.search_notes_bookmarks_hint),
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChanged("") }) {
                            Icon(
                                imageVector = Icons.Filled.Clear,
                                contentDescription = stringResource(R.string.common_close)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            // File filter row (if library has files)
            if (uiState.files.isNotEmpty()) {
                val scrollState = rememberScrollState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(scrollState)
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = uiState.selectedFileId == null,
                        onClick = { onSelectFileFilter(null) },
                        label = { Text(stringResource(R.string.filter_all_files)) },
                        modifier = Modifier.testTag("filter_all_files_chip")
                    )
                    uiState.files.forEach { file ->
                        FilterChip(
                            selected = uiState.selectedFileId == file.id,
                            onClick = { onSelectFileFilter(file.id) },
                            label = {
                                Text(
                                    text = file.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.testTag("filter_file_${file.id}")
                        )
                    }
                }
            }

            // 3 Tabs: Highlights, Notes, Bookmarks
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.highlights_tab))
                            if (uiState.highlights.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Badge(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                                    Text(
                                        text = uiState.highlights.size.toString(),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.notes_only_tab))
                            if (uiState.notes.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Badge(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                                    Text(
                                        text = uiState.notes.size.toString(),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.bookmarks_tab))
                            if (uiState.bookmarks.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Badge(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                                    Text(
                                        text = uiState.bookmarks.size.toString(),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }
                )
            }

            // Tab Content
            when (selectedTab) {
                0 -> {
                    // Highlights Tab
                    if (uiState.highlights.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            EmptyState(
                                icon = Icons.Filled.BorderColor,
                                title = stringResource(R.string.empty_highlights_title),
                                message = stringResource(R.string.empty_highlights_desc),
                                actionLabel = stringResource(R.string.empty_notes_action),
                                onActionClick = onBack
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(uiState.highlights, key = { it.annotation.id }) { entry ->
                                SectionCard(
                                    onClick = {
                                        onOpenAtPage(entry.annotation.fileId, entry.annotation.page)
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.BorderColor,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(horizontal = 12.dp)
                                        ) {
                                            Text(
                                                text = entry.fileTitle,
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = "${entry.annotation.type.name} • ${stringResource(R.string.page_number_label, entry.annotation.page + 1)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(
                                            onClick = { pendingDelete = PendingDelete.Annotation(entry) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = stringResource(R.string.common_delete)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    // Notes Tab
                    if (uiState.notes.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            EmptyState(
                                icon = Icons.Filled.EditNote,
                                title = stringResource(R.string.empty_notes_title),
                                message = stringResource(R.string.empty_notes_desc),
                                actionLabel = stringResource(R.string.empty_notes_action),
                                onActionClick = onBack
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(uiState.notes, key = { it.annotation.id }) { entry ->
                                SectionCard(
                                    onClick = {
                                        onOpenAtPage(entry.annotation.fileId, entry.annotation.page)
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.EditNote,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(horizontal = 12.dp)
                                        ) {
                                            Text(
                                                text = entry.fileTitle,
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = stringResource(R.string.page_number_label, entry.annotation.page + 1),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (!entry.annotation.noteText.isNullOrBlank()) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = entry.annotation.noteText,
                                                    style = MaterialTheme.typography.bodyMedium
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { pendingDelete = PendingDelete.Annotation(entry) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = stringResource(R.string.common_delete)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    // Bookmarks Tab
                    if (uiState.bookmarks.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            EmptyState(
                                icon = Icons.Filled.Bookmark,
                                title = stringResource(R.string.empty_bookmarks_title),
                                message = stringResource(R.string.empty_bookmarks_desc),
                                actionLabel = stringResource(R.string.empty_notes_action),
                                onActionClick = onBack
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(uiState.bookmarks, key = { it.bookmark.id }) { entry ->
                                SectionCard(
                                    onClick = {
                                        onOpenAtPage(entry.bookmark.fileId, entry.bookmark.page)
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Bookmark,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(horizontal = 12.dp)
                                        ) {
                                            Text(
                                                text = entry.fileTitle,
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            val labelText = if (entry.bookmark.label.isNotBlank()) {
                                                "${entry.bookmark.label} • ${stringResource(R.string.page_number_label, entry.bookmark.page + 1)}"
                                            } else {
                                                stringResource(R.string.page_number_label, entry.bookmark.page + 1)
                                            }
                                            Text(
                                                text = labelText,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(
                                            onClick = { pendingDelete = PendingDelete.BookmarkItem(entry) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = stringResource(R.string.common_delete)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Delete Confirmation Dialog
    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = {
                Text(
                    text = when (target) {
                        is PendingDelete.Annotation -> stringResource(R.string.delete_annotation_confirm_title)
                        is PendingDelete.BookmarkItem -> stringResource(R.string.delete_bookmark_confirm_title)
                    }
                )
            },
            text = {
                Text(
                    text = when (target) {
                        is PendingDelete.Annotation -> stringResource(R.string.delete_annotation_confirm_message)
                        is PendingDelete.BookmarkItem -> stringResource(R.string.delete_bookmark_confirm_message)
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        when (target) {
                            is PendingDelete.Annotation -> onDeleteAnnotation(target.entry.annotation.id)
                            is PendingDelete.BookmarkItem -> onDeleteBookmark(target.entry.bookmark.id)
                        }
                        pendingDelete = null
                    }
                ) {
                    Text(
                        text = stringResource(R.string.common_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}
