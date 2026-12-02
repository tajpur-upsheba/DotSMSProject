package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AuditLogEntity
import com.example.data.local.LogSeverity
import com.example.ui.LocalStrings
import com.example.ui.LogFilter
import com.example.ui.theme.LocalGatewayStatusColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LogsScreen(
    logs: List<AuditLogEntity>,
    activeFilter: LogFilter,
    onFilterChange: (LogFilter) -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val str = LocalStrings.current
    val statusColors = LocalGatewayStatusColors.current

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = str.get(R.string.logs_title),
                style = MaterialTheme.typography.titleLarge
            )
            TextButton(
                onClick = onClearLogs,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("clear_logs_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = str.get(R.string.logs_clear),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val filters = listOf(
                LogFilter.ALL to R.string.logs_filter_all,
                LogFilter.INFO to R.string.logs_filter_info,
                LogFilter.WARNING to R.string.logs_filter_warning,
                LogFilter.ERROR to R.string.logs_filter_error,
                LogFilter.SECURITY to R.string.logs_filter_security
            )
            filters.forEach { (filter, labelRes) ->
                FilterChip(
                    selected = activeFilter == filter,
                    onClick = { onFilterChange(filter) },
                    label = { Text(str.get(labelRes)) },
                    modifier = Modifier.testTag("log_filter_${filter.name.lowercase()}")
                )
            }
        }

        if (logs.isEmpty()) {
            BoxEmptyState(
                icon = Icons.Filled.ReceiptLong,
                title = str.get(R.string.logs_empty_title),
                subtitle = str.get(R.string.logs_empty_subtitle)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(logs, key = { it.id }) { entry ->
                    AuditLogRow(entry = entry, cardBorder = statusColors.cardBorder)
                }
            }
        }
    }
}

@Composable
private fun AuditLogRow(
    entry: AuditLogEntity,
    cardBorder: androidx.compose.ui.graphics.Color
) {
    val statusColors = LocalGatewayStatusColors.current
    val timeText = remember(entry.timestamp) {
        SimpleDateFormat("dd MMM HH:mm:ss", Locale.getDefault()).format(Date(entry.timestamp))
    }
    val (bg, fg) = when (entry.severity) {
        LogSeverity.INFO -> statusColors.connectedContainer to statusColors.onConnectedContainer
        LogSeverity.WARNING -> statusColors.warningContainer to statusColors.onWarningContainer
        LogSeverity.ERROR -> statusColors.disconnectedContainer to statusColors.onDisconnectedContainer
        LogSeverity.SECURITY -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(shape = RoundedCornerShape(6.dp), color = bg) {
                        Text(
                            text = entry.severity.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = fg,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = entry.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = entry.message,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
