package com.example.presentation.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.ActivityLogCategoryFilter
import com.example.domain.model.ActivityLogEntry
import com.example.domain.model.ActivityLogType
import com.example.domain.model.AppLanguage
import com.example.presentation.components.AppHeader
import com.example.presentation.components.SectionCard
import com.example.presentation.components.formatActivityMessage
import com.example.ui.theme.SyncFailedRed
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun ActivityLogScreen(
    logs: List<ActivityLogEntry>,
    language: AppLanguage,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedFilter by remember { mutableStateOf(ActivityLogCategoryFilter.ALL) }

    val filteredLogs = remember(logs, selectedFilter) {
        logs.filter { entry ->
            when (selectedFilter) {
                ActivityLogCategoryFilter.ALL -> true
                ActivityLogCategoryFilter.SYNC -> entry.type == ActivityLogType.SYNC_STARTED || entry.type == ActivityLogType.SYNC_FINISHED
                ActivityLogCategoryFilter.UPLOADS -> entry.type == ActivityLogType.UPLOAD_SUCCESS || entry.type == ActivityLogType.UPLOAD_FAILED
                ActivityLogCategoryFilter.DELETIONS -> entry.type == ActivityLogType.DELETION_FROM_DRIVE
                ActivityLogCategoryFilter.ACCOUNT -> entry.type == ActivityLogType.SIGN_IN ||
                    entry.type == ActivityLogType.SIGN_OUT ||
                    entry.type == ActivityLogType.DISCONNECT ||
                    entry.type == ActivityLogType.TOKEN_EXPIRED ||
                    entry.type == ActivityLogType.CACHE_CLEARED
            }
        }
    }

    // Group logs by day (Today, Yesterday, Date)
    val groupedLogs = remember(filteredLogs, language) {
        groupLogsByDay(filteredLogs, language)
    }

    Scaffold(
        modifier = modifier.testTag("activity_log_screen"),
        topBar = {
            AppHeader(
                title = stringResource(R.string.cloud_activity_title),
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
            // Filter chips: All, Sync, Uploads, Deletions, Account
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(ActivityLogCategoryFilter.entries) { filter ->
                    val label = when (filter) {
                        ActivityLogCategoryFilter.ALL -> stringResource(R.string.activity_filter_all)
                        ActivityLogCategoryFilter.SYNC -> stringResource(R.string.activity_filter_sync)
                        ActivityLogCategoryFilter.UPLOADS -> stringResource(R.string.activity_filter_uploads)
                        ActivityLogCategoryFilter.DELETIONS -> stringResource(R.string.activity_filter_deletions)
                        ActivityLogCategoryFilter.ACCOUNT -> stringResource(R.string.activity_filter_account)
                    }
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }

            if (filteredLogs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.size(12.dp))
                        Text(
                            text = stringResource(R.string.cloud_activity_empty_30_days),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    groupedLogs.forEach { (header, entries) ->
                        item {
                            Text(
                                text = header,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                            )
                        }

                        items(entries, key = { it.id }) { entry ->
                            ActivityLogItemCard(entry = entry, language = language)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityLogItemCard(
    entry: ActivityLogEntry,
    language: AppLanguage
) {
    SectionCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = when (entry.type) {
                    ActivityLogType.UPLOAD_SUCCESS -> Icons.Filled.CloudDone
                    ActivityLogType.UPLOAD_FAILED -> Icons.Filled.ErrorOutline
                    ActivityLogType.DELETION_FROM_DRIVE -> Icons.Filled.Delete
                    ActivityLogType.SYNC_STARTED, ActivityLogType.SYNC_FINISHED -> Icons.Filled.Sync
                    ActivityLogType.SIGN_IN, ActivityLogType.SIGN_OUT, ActivityLogType.DISCONNECT -> Icons.Filled.Person
                    else -> Icons.Filled.History
                },
                contentDescription = null,
                tint = if (entry.type == ActivityLogType.UPLOAD_FAILED) {
                    SyncFailedRed
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(24.dp)
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = formatActivityMessage(entry),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!entry.details.isNullOrBlank()) {
                    Text(
                        text = entry.details,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = formatEntryTime(entry.createdAt, language),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatEntryTime(timestamp: Long, language: AppLanguage): String {
    val locale = if (language == AppLanguage.BENGALI) Locale("bn") else Locale.ENGLISH
    val fmt = SimpleDateFormat("hh:mm a", locale)
    return fmt.format(Date(timestamp))
}

private fun groupLogsByDay(
    logs: List<ActivityLogEntry>,
    language: AppLanguage
): Map<String, List<ActivityLogEntry>> {
    val result = LinkedHashMap<String, MutableList<ActivityLogEntry>>()
    val now = Calendar.getInstance()
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val entryCal = Calendar.getInstance()

    val locale = if (language == AppLanguage.BENGALI) Locale("bn") else Locale.ENGLISH
    val dateFmt = SimpleDateFormat("dd MMMM yyyy", locale)

    for (entry in logs) {
        entryCal.timeInMillis = entry.createdAt
        val isToday = now.get(Calendar.YEAR) == entryCal.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == entryCal.get(Calendar.DAY_OF_YEAR)
        val isYesterday = yesterday.get(Calendar.YEAR) == entryCal.get(Calendar.YEAR) &&
            yesterday.get(Calendar.DAY_OF_YEAR) == entryCal.get(Calendar.DAY_OF_YEAR)

        val header = when {
            isToday -> if (language == AppLanguage.BENGALI) "আজ" else "Today"
            isYesterday -> if (language == AppLanguage.BENGALI) "গতকাল" else "Yesterday"
            else -> dateFmt.format(Date(entry.createdAt))
        }

        result.getOrPut(header) { mutableListOf() }.add(entry)
    }
    return result
}
