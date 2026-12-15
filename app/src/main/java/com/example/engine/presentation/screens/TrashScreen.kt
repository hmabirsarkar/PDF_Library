package com.example.presentation.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.presentation.components.AppHeader
import com.example.presentation.components.EmptyState
import com.example.presentation.components.SectionCard
import com.example.presentation.components.formatFileSize
import com.example.presentation.viewmodel.TrashUiState
import kotlin.math.max

/**
 * Trash screen showing soft-deleted files with 30-day remaining retention and Restore/Purge actions.
 */
@Composable
fun TrashScreen(
    uiState: TrashUiState,
    onBack: () -> Unit,
    onRestore: (String) -> Unit,
    onDeleteForever: (String) -> Unit
) {
    Scaffold(
        topBar = {
            AppHeader(
                title = stringResource(R.string.trash_title),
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
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                Text(
                    text = stringResource(R.string.trash_retention_banner),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(14.dp)
                )
            }

            if (uiState.trashedFiles.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        icon = Icons.Filled.DeleteSweep,
                        title = stringResource(R.string.empty_trash_title),
                        message = stringResource(R.string.empty_trash_desc),
                        actionLabel = stringResource(R.string.empty_trash_action),
                        onActionClick = onBack
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(uiState.trashedFiles, key = { it.id }) { file ->
                        val elapsedDays = ((System.currentTimeMillis() - (file.deletedAt ?: 0L)) / 86_400_000L).toInt()
                        val daysLeft = max(0, 30 - elapsedDays)
                        SectionCard {
                            Text(text = file.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${formatFileSize(file.sizeBytes)} • ${stringResource(R.string.trash_days_left, daysLeft)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                FilledTonalButton(onClick = { onRestore(file.id) }) {
                                    Icon(Icons.Filled.RestoreFromTrash, contentDescription = null)
                                    Text(
                                        text = stringResource(R.string.trash_restore),
                                        modifier = Modifier.padding(start = 6.dp)
                                    )
                                }
                                OutlinedButton(onClick = { onDeleteForever(file.id) }) {
                                    Icon(
                                        Icons.Filled.DeleteForever,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                    Text(
                                        text = stringResource(R.string.trash_delete_forever),
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.padding(start = 6.dp)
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
