package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SmsMessageEntity
import com.example.data.local.SmsStatus
import com.example.ui.LocalStrings
import com.example.ui.QueueFilter
import com.example.ui.theme.LocalGatewayStatusColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun QueueScreen(
    items: List<SmsMessageEntity>,
    activeFilter: QueueFilter,
    onFilterChange: (QueueFilter) -> Unit,
    onSyncNow: () -> Unit,
    onClearFinished: () -> Unit,
    onRetryFailed: (String) -> Unit,
    onCancelPending: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val str = LocalStrings.current
    val statusColors = LocalGatewayStatusColors.current

    Column(modifier = modifier.fillMaxSize()) {
        // Header Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = str.get(R.string.queue_title),
                style = MaterialTheme.typography.titleLarge
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onSyncNow,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("queue_sync_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Sync,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(str.get(R.string.queue_sync_now))
                }
                TextButton(
                    onClick = onClearFinished,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("queue_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteSweep,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val filters = listOf(
                QueueFilter.ALL to R.string.queue_filter_all,
                QueueFilter.PENDING to R.string.queue_filter_pending,
                QueueFilter.SENT to R.string.queue_filter_sent,
                QueueFilter.DELIVERED to R.string.queue_filter_delivered,
                QueueFilter.FAILED to R.string.queue_filter_failed
            )
            filters.forEach { (filter, labelRes) ->
                FilterChip(
                    selected = activeFilter == filter,
                    onClick = { onFilterChange(filter) },
                    label = { Text(str.get(labelRes)) },
                    modifier = Modifier.testTag("queue_filter_${filter.name.lowercase()}")
                )
            }
        }

        if (items.isEmpty()) {
            BoxEmptyState(
                icon = Icons.Filled.Inbox,
                title = str.get(R.string.queue_empty_title),
                subtitle = str.get(R.string.queue_empty_subtitle)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(items, key = { it.messageId }) { item ->
                    SmsQueueItemCard(
                        item = item,
                        cardBorder = statusColors.cardBorder,
                        onRetry = { onRetryFailed(item.messageId) },
                        onCancel = { onCancelPending(item.messageId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SmsQueueItemCard(
    item: SmsMessageEntity,
    cardBorder: Color,
    onRetry: () -> Unit,
    onCancel: () -> Unit
) {
    val str = LocalStrings.current
    val statusColors = LocalGatewayStatusColors.current
    val timeText = remember(item.updatedAt) {
        SimpleDateFormat("dd MMM HH:mm:ss", Locale.getDefault()).format(Date(item.updatedAt))
    }

    val (badgeBg, badgeFg) = when (item.status) {
        SmsStatus.DELIVERED -> statusColors.connected to Color.White
        SmsStatus.SENT -> statusColors.connectedContainer to statusColors.onConnectedContainer
        SmsStatus.FAILED -> statusColors.disconnectedContainer to statusColors.onDisconnectedContainer
        SmsStatus.PENDING,
        SmsStatus.SENDING -> statusColors.warningContainer to statusColors.onWarningContainer
        SmsStatus.CANCELLED -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.recipient,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${item.source} · ${item.simLabel} · $timeText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeBg
                ) {
                    Text(
                        text = item.status.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = item.body,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ID: ${item.messageId.take(14)} · ${if (item.isUnicode) "Unicode" else "GSM-7"} (${item.sentParts}/${item.totalParts})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (item.source == "API" && item.status in setOf(SmsStatus.SENT, SmsStatus.DELIVERED, SmsStatus.FAILED)) {
                    Text(
                        text = if (item.reportedToServer) "Synced" else "Report pending",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.reportedToServer) statusColors.connected else statusColors.warning
                    )
                }
            }

            if (item.status == SmsStatus.SENT) {
                Text(
                    text = str.get(R.string.queue_uncertain_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!item.errorMessage.isNullOrBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = statusColors.disconnectedContainer.copy(alpha = 0.6f)
                ) {
                    Text(
                        text = item.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = statusColors.onDisconnectedContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (item.status == SmsStatus.FAILED) {
                Button(
                    onClick = onRetry,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("retry_sms_${item.messageId}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(str.get(R.string.queue_retry_manual))
                }
            } else if (item.status == SmsStatus.PENDING) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("cancel_sms_${item.messageId}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Cancel,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(str.get(R.string.queue_cancel_item))
                }
            }
        }
    }
}

@Composable
fun BoxEmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(68.dp)
        ) {
            androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
        Spacer(modifier = Modifier.size(16.dp))
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.size(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
