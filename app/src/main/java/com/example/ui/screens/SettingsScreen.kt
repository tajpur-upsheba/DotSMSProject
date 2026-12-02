package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Https
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.prefs.GatewaySettings
import com.example.ui.LocalStrings
import com.example.ui.theme.LocalGatewayStatusColors

@Composable
fun SettingsScreen(
    settings: GatewaySettings,
    hasSavedToken: Boolean,
    isTestingConnection: Boolean,
    onSaveConfig: (
        baseUrl: String,
        deviceId: String,
        newToken: String?,
        dailyLimit: Int,
        sendDelaySeconds: Int,
        pollIntervalSeconds: Int
    ) -> Unit,
    onClearToken: () -> Unit,
    onTestConnection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val str = LocalStrings.current
    val statusColors = LocalGatewayStatusColors.current

    var baseUrl by rememberSaveable { mutableStateOf(settings.baseUrl) }
    var deviceId by rememberSaveable { mutableStateOf(settings.deviceId) }
    var newTokenInput by rememberSaveable { mutableStateOf("") }
    var showTokenChars by remember { mutableStateOf(false) }
    var dailyLimitText by rememberSaveable { mutableStateOf(settings.dailyLimit.toString()) }
    var sendDelayText by rememberSaveable { mutableStateOf(settings.sendDelaySeconds.toString()) }
    var pollIntervalText by rememberSaveable { mutableStateOf(settings.pollIntervalSeconds.toString()) }
    var showPhpGuide by remember { mutableStateOf(false) }

    LaunchedEffect(settings.baseUrl, settings.deviceId) {
        if (baseUrl.isEmpty() && settings.baseUrl.isNotEmpty()) baseUrl = settings.baseUrl
        if (deviceId.isEmpty() && settings.deviceId.isNotEmpty()) deviceId = settings.deviceId
    }

    val isUrlInvalid = baseUrl.isNotBlank() &&
        !baseUrl.trim().startsWith("https://", ignoreCase = true)

    if (showPhpGuide) {
        AlertDialog(
            onDismissRequest = { showPhpGuide = false },
            title = { Text(str.get(R.string.settings_php_guide_title)) },
            text = {
                Text(
                    text = """
                        All requests include:
                        • Authorization: Bearer <DEVICE_TOKEN>
                        • X-Device-Id: <DEVICE_ID>

                        1. POST /device/auth
                        Response: {"authenticated": true, "message": "OK"}

                        2. POST /device/heartbeat
                        Body: {"device_id","gateway_active","sent_today","daily_limit","queued_count","sim_slots"}
                        Response: {"ok": true}

                        3. GET /sms/pending?device_id=...&limit=20
                        Response: {"ok": true, "jobs": [{"message_id":"uuid","recipient":"+88016...","message":"Text","preferred_slot":1}]}

                        4. POST /sms/result
                        Body: {"device_id","message_id","status","sim_slot","parts","error_code","error_message","timestamp"}
                        Response: {"ok": true, "acknowledged": true}
                    """.trimIndent(),
                    style = MaterialTheme.typography.labelSmall
                )
            },
            confirmButton = {
                TextButton(onClick = { showPhpGuide = false }) {
                    Text(str.get(R.string.close))
                }
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = str.get(R.string.settings_title),
                style = MaterialTheme.typography.titleLarge
            )
        }

        // Backend HTTPS Config Card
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Https,
                            contentDescription = null,
                            tint = statusColors.connected
                        )
                        Text(
                            text = str.get(R.string.settings_backend_card),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text(str.get(R.string.settings_base_url_label)) },
                        placeholder = { Text(str.get(R.string.settings_base_url_hint)) },
                        isError = isUrlInvalid,
                        supportingText = if (isUrlInvalid) {
                            { Text(str.get(R.string.settings_https_error)) }
                        } else null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_base_url_input")
                    )

                    OutlinedTextField(
                        value = deviceId,
                        onValueChange = { deviceId = it },
                        label = { Text(str.get(R.string.settings_device_id_label)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_device_id_input")
                    )

                    if (hasSavedToken) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = statusColors.connectedContainer
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Key,
                                        contentDescription = null,
                                        tint = statusColors.onConnectedContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = str.get(R.string.settings_token_saved_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = statusColors.onConnectedContainer
                                    )
                                }
                                TextButton(onClick = onClearToken) {
                                    Text(str.get(R.string.settings_token_clear))
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = newTokenInput,
                        onValueChange = { newTokenInput = it },
                        label = { Text(str.get(R.string.settings_token_label)) },
                        placeholder = { Text(str.get(R.string.settings_token_enter_hint)) },
                        singleLine = true,
                        visualTransformation = if (showTokenChars) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = { showTokenChars = !showTokenChars }) {
                                Icon(
                                    imageVector = if (showTokenChars) {
                                        Icons.Filled.VisibilityOff
                                    } else {
                                        Icons.Filled.Visibility
                                    },
                                    contentDescription = "Toggle token visibility"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_token_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onTestConnection,
                            enabled = !isTestingConnection,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("test_connection_button")
                        ) {
                            if (isTestingConnection) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.NetworkCheck,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(str.get(R.string.settings_test_connection))
                        }
                    }
                }
            }
        }

        // Sending Limits & Timing Card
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Speed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = str.get(R.string.settings_limits_card),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    OutlinedTextField(
                        value = dailyLimitText,
                        onValueChange = { dailyLimitText = it.filter(Char::isDigit) },
                        label = { Text(str.get(R.string.settings_daily_limit_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_daily_limit_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = sendDelayText,
                            onValueChange = { sendDelayText = it.filter(Char::isDigit) },
                            label = { Text(str.get(R.string.settings_send_delay_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_send_delay_input")
                        )
                        OutlinedTextField(
                            value = pollIntervalText,
                            onValueChange = { pollIntervalText = it.filter(Char::isDigit) },
                            label = { Text(str.get(R.string.settings_poll_interval_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_poll_interval_input")
                        )
                    }

                    Button(
                        onClick = {
                            onSaveConfig(
                                baseUrl,
                                deviceId,
                                newTokenInput.takeIf { it.isNotBlank() },
                                dailyLimitText.toIntOrNull() ?: 200,
                                sendDelayText.toIntOrNull() ?: 5,
                                pollIntervalText.toIntOrNull() ?: 20
                            )
                            newTokenInput = ""
                        },
                        enabled = !isUrlInvalid,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Save,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(str.get(R.string.settings_save_config))
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = { showPhpGuide = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("view_php_contract_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Code,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(str.get(R.string.settings_php_guide_button))
            }
        }
    }
}
