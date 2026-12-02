package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ConnectionSnapshot
import com.example.data.ServerConnectionStatus
import com.example.data.prefs.GatewaySettings
import com.example.sms.SimInventoryResult
import com.example.sms.SimSlotInfo
import com.example.sms.SmsEncodingUtil
import com.example.ui.DashboardStats
import com.example.ui.LocalStrings
import com.example.ui.theme.LocalGatewayStatusColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    settings: GatewaySettings,
    connection: ConnectionSnapshot,
    stats: DashboardStats,
    simInventory: SimInventoryResult,
    hasSmsPermission: Boolean,
    hasPhonePermission: Boolean,
    hasNotificationPermission: Boolean,
    needsNotificationPermission: Boolean,
    onRequestSmsPermission: () -> Unit,
    onRequestPhonePermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onActivateGateway: () -> Unit,
    onDeactivateGateway: () -> Unit,
    onSyncNow: () -> Unit,
    onRefreshSims: () -> Unit,
    onSelectSim: (Int) -> Unit,
    onSendManualSms: (recipients: String, body: String, subId: Int?) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val str = LocalStrings.current
    val statusColors = LocalGatewayStatusColors.current

    var showActivationDialog by remember { mutableStateOf(false) }
    var recipientInput by rememberSaveable { mutableStateOf("") }
    var messageInput by rememberSaveable { mutableStateOf("") }
    var selectedManualSubId by rememberSaveable { mutableStateOf<Int?>(null) }

    val segmentAnalysis = remember(messageInput) {
        SmsEncodingUtil.analyzeMessage(messageInput)
    }

    if (showActivationDialog) {
        AlertDialog(
            onDismissRequest = { showActivationDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.PowerSettingsNew,
                    contentDescription = null,
                    tint = statusColors.connected
                )
            },
            title = { Text(str.get(R.string.gateway_activation_title)) },
            text = { Text(str.get(R.string.gateway_activation_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showActivationDialog = false
                        onActivateGateway()
                    },
                    modifier = Modifier.testTag("confirm_activate_gateway_button")
                ) {
                    Text(str.get(R.string.gateway_activation_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showActivationDialog = false }) {
                    Text(str.get(R.string.cancel))
                }
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Hero Gateway Control & Server Status Card
        item {
            GatewayHeroCard(
                settings = settings,
                connection = connection,
                hasSmsPermission = hasSmsPermission,
                onRequestActivation = {
                    if (!hasSmsPermission) {
                        onRequestSmsPermission()
                    } else {
                        showActivationDialog = true
                    }
                },
                onDeactivate = onDeactivateGateway,
                onSyncNow = onSyncNow,
                onOpenSettings = onOpenSettings
            )
        }

        // 2. Permission Readiness Card (only shown when any required permission is missing)
        val missingAnyPerm = !hasSmsPermission || !hasPhonePermission ||
            (needsNotificationPermission && !hasNotificationPermission)
        if (missingAnyPerm) {
            item {
                PermissionSetupCard(
                    hasSmsPermission = hasSmsPermission,
                    hasPhonePermission = hasPhonePermission,
                    hasNotificationPermission = hasNotificationPermission,
                    needsNotificationPermission = needsNotificationPermission,
                    onRequestSmsPermission = onRequestSmsPermission,
                    onRequestPhonePermission = onRequestPhonePermission,
                    onRequestNotificationPermission = onRequestNotificationPermission
                )
            }
        }

        // 3. Daily Quota & Live SMS Statistics
        item {
            StatsOverviewCard(
                stats = stats,
                dailyLimit = settings.dailyLimit
            )
        }

        // 4. SIM & Carrier Detection Card
        item {
            SimInventoryCard(
                simInventory = simInventory,
                preferredSubId = settings.preferredSubscriptionId,
                onGrantPhonePermission = onRequestPhonePermission,
                onRefreshSims = onRefreshSims,
                onSelectSim = onSelectSim
            )
        }

        // 5. Quick Send SMS (Single or Multiple, GSM-7 / Bangla Unicode)
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, statusColors.cardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = str.get(R.string.quick_send_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = str.get(R.string.quick_send_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedTextField(
                        value = recipientInput,
                        onValueChange = { recipientInput = it },
                        label = { Text(str.get(R.string.quick_send_recipients_label)) },
                        placeholder = { Text(str.get(R.string.quick_send_recipients_hint)) },
                        minLines = 1,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manual_recipients_input")
                    )

                    OutlinedTextField(
                        value = messageInput,
                        onValueChange = { messageInput = it },
                        label = { Text(str.get(R.string.quick_send_message_label)) },
                        placeholder = { Text(str.get(R.string.quick_send_message_hint)) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manual_message_input")
                    )

                    // Encoding & Segment Indicator Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val encLabel = if (segmentAnalysis.isUnicode) {
                            str.get(R.string.quick_send_encoding_unicode)
                        } else {
                            str.get(R.string.quick_send_encoding_gsm)
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (segmentAnalysis.isUnicode) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            }
                        ) {
                            Text(
                                text = encLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (segmentAnalysis.isUnicode) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            text = str.get(
                                R.string.quick_send_segments,
                                segmentAnalysis.characterCount,
                                segmentAnalysis.partCount
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Multi-SIM route selector if multiple SIMs present
                    if (simInventory.sims.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val effectiveSubId = selectedManualSubId ?: settings.preferredSubscriptionId
                            simInventory.sims.forEach { sim ->
                                val selected = effectiveSubId == sim.subscriptionId ||
                                    (effectiveSubId <= 0 && sim.isDefaultSms)
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedManualSubId = sim.subscriptionId },
                                    label = {
                                        Text("SIM ${sim.slotNumber} · ${sim.carrierName}")
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.SimCard,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            if (!hasSmsPermission) {
                                onRequestSmsPermission()
                            } else {
                                onSendManualSms(recipientInput, messageInput, selectedManualSubId)
                                recipientInput = ""
                                messageInput = ""
                            }
                        },
                        enabled = recipientInput.isNotBlank() && messageInput.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("send_sms_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(str.get(R.string.quick_send_button))
                    }
                }
            }
        }
    }
}

@Composable
private fun GatewayHeroCard(
    settings: GatewaySettings,
    connection: ConnectionSnapshot,
    hasSmsPermission: Boolean,
    onRequestActivation: () -> Unit,
    onDeactivate: () -> Unit,
    onSyncNow: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val str = LocalStrings.current
    val statusColors = LocalGatewayStatusColors.current
    val isActive = settings.gatewayUserActivated

    val indicatorColor by animateColorAsState(
        targetValue = when {
            isActive && connection.status == ServerConnectionStatus.CONNECTED -> statusColors.connected
            isActive && connection.status == ServerConnectionStatus.SYNCING -> statusColors.warning
            isActive -> statusColors.connected
            else -> statusColors.disconnected
        },
        label = "gateway_indicator"
    )

    val pulseTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isActive) 1.35f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val serverLabel = when (connection.status) {
        ServerConnectionStatus.CONNECTED -> str.get(R.string.server_connected)
        ServerConnectionStatus.SYNCING -> str.get(R.string.gateway_status_syncing)
        ServerConnectionStatus.AUTH_ERROR -> str.get(R.string.gateway_status_error)
        ServerConnectionStatus.NOT_CONFIGURED -> str.get(R.string.server_not_configured)
        ServerConnectionStatus.DISCONNECTED -> str.get(R.string.server_disconnected)
    }

    val serverBadgeColor = when (connection.status) {
        ServerConnectionStatus.CONNECTED -> statusColors.connected
        ServerConnectionStatus.SYNCING -> statusColors.warning
        ServerConnectionStatus.NOT_CONFIGURED -> Color(0xFF94A3B8)
        ServerConnectionStatus.DISCONNECTED,
        ServerConnectionStatus.AUTH_ERROR -> statusColors.disconnected
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(
                Brush.linearGradient(
                    colors = listOf(statusColors.heroStart, statusColors.heroEnd)
                )
            )
            .padding(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(20.dp)) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .scale(pulseScale)
                                .clip(CircleShape)
                                .background(indicatorColor.copy(alpha = 0.28f))
                        )
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(indicatorColor)
                        )
                    }
                    Text(
                        text = if (isActive) {
                            str.get(R.string.gateway_status_online)
                        } else {
                            str.get(R.string.gateway_status_offline)
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White
                    )
                }

                // Server Connection Pill (Explicit Green Connected / Red Disconnected)
                Surface(
                    shape = RoundedCornerShape(50),
                    color = serverBadgeColor.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, serverBadgeColor.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (connection.status == ServerConnectionStatus.CONNECTED) {
                                Icons.Filled.CloudDone
                            } else {
                                Icons.Filled.CloudOff
                            },
                            contentDescription = serverLabel,
                            tint = serverBadgeColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = serverLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Heartbeat / Device info line
            val heartbeatFormatted = connection.lastHeartbeatMillis?.let {
                SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(it))
            } ?: str.get(R.string.server_never_synced)

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = str.get(R.string.server_last_heartbeat, heartbeatFormatted),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFCBD5E1)
                )
                if (settings.deviceId.isNotBlank()) {
                    Text(
                        text = "ID: ${settings.deviceId}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8)
                    )
                }
                AnimatedVisibility(visible = !connection.lastError.isNullOrBlank()) {
                    Text(
                        text = connection.lastError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = statusColors.disconnected
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isActive) {
                    Button(
                        onClick = onDeactivate,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = statusColors.disconnected,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("gateway_toggle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PowerSettingsNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(str.get(R.string.gateway_deactivate))
                    }
                } else {
                    Button(
                        onClick = onRequestActivation,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = statusColors.connected,
                            contentColor = Color(0xFF042F2E)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("gateway_toggle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PowerSettingsNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (hasSmsPermission) {
                                str.get(R.string.gateway_activate)
                            } else {
                                str.get(R.string.sim_grant_permission)
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (settings.isHttpsBaseUrlValid) {
                    OutlinedButton(
                        onClick = onSyncNow,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("hero_sync_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Sync,
                            contentDescription = str.get(R.string.queue_sync_now),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = onOpenSettings,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("hero_configure_api_button")
                    ) {
                        Text(str.get(R.string.nav_settings))
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionSetupCard(
    hasSmsPermission: Boolean,
    hasPhonePermission: Boolean,
    hasNotificationPermission: Boolean,
    needsNotificationPermission: Boolean,
    onRequestSmsPermission: () -> Unit,
    onRequestPhonePermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit
) {
    val str = LocalStrings.current
    val statusColors = LocalGatewayStatusColors.current

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = statusColors.warningContainer.copy(alpha = 0.45f)),
        border = BorderStroke(1.dp, statusColors.warning.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Security,
                    contentDescription = null,
                    tint = statusColors.warning
                )
                Text(
                    text = str.get(R.string.perm_card_title),
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (!hasSmsPermission) {
                PermissionRow(
                    icon = Icons.Filled.Sms,
                    title = str.get(R.string.perm_sms_title),
                    rationale = str.get(R.string.perm_sms_rationale),
                    buttonLabel = str.get(R.string.sim_grant_permission),
                    onClick = onRequestSmsPermission,
                    tag = "grant_sms_perm_button"
                )
            }
            if (!hasPhonePermission) {
                PermissionRow(
                    icon = Icons.Filled.PhoneAndroid,
                    title = str.get(R.string.perm_phone_title),
                    rationale = str.get(R.string.perm_phone_rationale),
                    buttonLabel = str.get(R.string.sim_grant_permission),
                    onClick = onRequestPhonePermission,
                    tag = "grant_phone_perm_button"
                )
            }
            if (needsNotificationPermission && !hasNotificationPermission) {
                PermissionRow(
                    icon = Icons.Filled.Notifications,
                    title = str.get(R.string.perm_notif_title),
                    rationale = str.get(R.string.perm_notif_rationale),
                    buttonLabel = str.get(R.string.sim_grant_permission),
                    onClick = onRequestNotificationPermission,
                    tag = "grant_notif_perm_button"
                )
            }
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    rationale: String,
    buttonLabel: String,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(text = title, style = MaterialTheme.typography.titleSmall)
            }
            Text(
                text = rationale,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
                onClick = onClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag(tag)
            ) {
                Text(buttonLabel)
            }
        }
    }
}

@Composable
private fun StatsOverviewCard(
    stats: DashboardStats,
    dailyLimit: Int
) {
    val str = LocalStrings.current
    val statusColors = LocalGatewayStatusColors.current
    val progress = if (dailyLimit > 0) (stats.sentToday.toFloat() / dailyLimit).coerceIn(0f, 1f) else 0f

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, statusColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = str.get(R.string.stats_daily_quota),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = str.get(R.string.stats_daily_used, stats.sentToday, dailyLimit),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (progress >= 0.9f) statusColors.disconnected else MaterialTheme.colorScheme.primary
                )
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = if (progress >= 0.9f) statusColors.disconnected else statusColors.connected,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatTile(
                    label = str.get(R.string.stats_sent),
                    value = stats.totalSent.toString(),
                    accent = statusColors.connected,
                    icon = Icons.Filled.CheckCircle,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    label = str.get(R.string.stats_delivered),
                    value = stats.delivered.toString(),
                    accent = MaterialTheme.colorScheme.primary,
                    icon = Icons.Filled.MarkEmailRead,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    label = str.get(R.string.stats_failed),
                    value = stats.failed.toString(),
                    accent = statusColors.disconnected,
                    icon = Icons.Filled.ErrorOutline,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    label = str.get(R.string.stats_pending),
                    value = stats.pending.toString(),
                    accent = statusColors.warning,
                    icon = Icons.Filled.Schedule,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    accent: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SimInventoryCard(
    simInventory: SimInventoryResult,
    preferredSubId: Int,
    onGrantPhonePermission: () -> Unit,
    onRefreshSims: () -> Unit,
    onSelectSim: (Int) -> Unit
) {
    val str = LocalStrings.current
    val statusColors = LocalGatewayStatusColors.current

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, statusColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.SimCard,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = str.get(R.string.sim_section_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                IconButton(
                    onClick = onRefreshSims,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("refresh_sims_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = str.get(R.string.sim_refresh)
                    )
                }
            }

            when {
                !simInventory.hasPhonePermission -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = str.get(R.string.sim_no_permission),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onGrantPhonePermission,
                            modifier = Modifier.testTag("sim_grant_permission_button")
                        ) {
                            Text(str.get(R.string.sim_grant_permission))
                        }
                    }
                }

                simInventory.sims.isEmpty() -> {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = statusColors.disconnectedContainer.copy(alpha = 0.5f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = statusColors.disconnected
                            )
                            Text(
                                text = str.get(R.string.sim_none_detected),
                                style = MaterialTheme.typography.bodyMedium,
                                color = statusColors.onDisconnectedContainer
                            )
                        }
                    }
                }

                else -> {
                    simInventory.sims.forEach { sim ->
                        val isSelected = preferredSubId == sim.subscriptionId ||
                            (preferredSubId <= 0 && sim.isDefaultSms)
                        SimSlotRow(
                            sim = sim,
                            isSelected = isSelected,
                            onSelect = { onSelectSim(sim.subscriptionId) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SimSlotRow(
    sim: SimSlotInfo,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    val str = LocalStrings.current
    val statusColors = LocalGatewayStatusColors.current
    val borderColor = if (isSelected) statusColors.connected else statusColors.cardBorder

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (isSelected) {
            statusColors.connectedContainer.copy(alpha = 0.25f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        },
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, borderColor, MaterialTheme.shapes.medium)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onSelect)
            .minimumInteractiveComponentSize()
            .testTag("sim_slot_${sim.slotNumber}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${str.get(R.string.sim_slot_label, sim.slotNumber)} · ${sim.carrierName}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    if (sim.isAirtelBangladesh) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = statusColors.disconnectedContainer
                        ) {
                            Text(
                                text = "Airtel BD",
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColors.onDisconnectedContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = buildString {
                        append(str.get(R.string.sim_sub_id, sim.subscriptionId))
                        if (sim.countryIso.isNotBlank()) append(" · ${sim.countryIso}")
                        if (sim.mccMnc.isNotBlank()) append(" · ${sim.mccMnc}")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isSelected) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = statusColors.connected
                ) {
                    Text(
                        text = str.get(R.string.sim_active_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
