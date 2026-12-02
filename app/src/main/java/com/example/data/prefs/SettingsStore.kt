package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.gatewayDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "dot_gateway_settings"
)

data class GatewaySettings(
    val baseUrl: String = "",
    val deviceId: String = "",
    val dailyLimit: Int = 200,
    val sendDelaySeconds: Int = 5,
    val pollIntervalSeconds: Int = 20,
    val preferredSubscriptionId: Int = -1,
    val languageCode: String = "en",
    val gatewayUserActivated: Boolean = false
) {
    val isHttpsBaseUrlValid: Boolean
        get() = baseUrl.trim().startsWith("https://", ignoreCase = true) &&
            baseUrl.trim().length > "https://".length
}

class SettingsStore(private val context: Context) {

    private object Keys {
        val BASE_URL = stringPreferencesKey("base_url")
        val DEVICE_ID = stringPreferencesKey("device_id")
        val DAILY_LIMIT = intPreferencesKey("daily_limit")
        val SEND_DELAY_SEC = intPreferencesKey("send_delay_sec")
        val POLL_INTERVAL_SEC = intPreferencesKey("poll_interval_sec")
        val PREFERRED_SUB_ID = intPreferencesKey("preferred_sub_id")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val GATEWAY_ACTIVE = booleanPreferencesKey("gateway_user_activated")
    }

    val settingsFlow: Flow<GatewaySettings> = context.gatewayDataStore.data.map { prefs ->
        GatewaySettings(
            baseUrl = prefs[Keys.BASE_URL] ?: "",
            deviceId = prefs[Keys.DEVICE_ID] ?: "",
            dailyLimit = (prefs[Keys.DAILY_LIMIT] ?: 200).coerceIn(1, 2000),
            sendDelaySeconds = (prefs[Keys.SEND_DELAY_SEC] ?: 5).coerceIn(2, 60),
            pollIntervalSeconds = (prefs[Keys.POLL_INTERVAL_SEC] ?: 20).coerceIn(10, 300),
            preferredSubscriptionId = prefs[Keys.PREFERRED_SUB_ID] ?: -1,
            languageCode = prefs[Keys.LANGUAGE_CODE] ?: "en",
            gatewayUserActivated = prefs[Keys.GATEWAY_ACTIVE] ?: false
        )
    }

    suspend fun ensureDeviceId(): String {
        val current = settingsFlow.first().deviceId
        if (current.isNotBlank()) return current
        val generated = "dot-gw-${UUID.randomUUID().toString().take(8)}"
        context.gatewayDataStore.edit { prefs ->
            if (prefs[Keys.DEVICE_ID].isNullOrBlank()) {
                prefs[Keys.DEVICE_ID] = generated
            }
        }
        return settingsFlow.first().deviceId.ifBlank { generated }
    }

    suspend fun updateBackendConfig(
        baseUrl: String,
        deviceId: String,
        dailyLimit: Int,
        sendDelaySeconds: Int,
        pollIntervalSeconds: Int
    ) {
        val normalizedUrl = baseUrl.trim().let { raw ->
            if (raw.isNotEmpty() && !raw.endsWith("/")) "$raw/" else raw
        }
        context.gatewayDataStore.edit { prefs ->
            prefs[Keys.BASE_URL] = normalizedUrl
            prefs[Keys.DEVICE_ID] = deviceId.trim()
            prefs[Keys.DAILY_LIMIT] = dailyLimit.coerceIn(1, 2000)
            prefs[Keys.SEND_DELAY_SEC] = sendDelaySeconds.coerceIn(2, 60)
            prefs[Keys.POLL_INTERVAL_SEC] = pollIntervalSeconds.coerceIn(10, 300)
        }
    }

    suspend fun setPreferredSubscriptionId(subId: Int) {
        context.gatewayDataStore.edit { prefs ->
            prefs[Keys.PREFERRED_SUB_ID] = subId
        }
    }

    suspend fun setLanguageCode(code: String) {
        val safeCode = if (code == "bn") "bn" else "en"
        context.gatewayDataStore.edit { prefs ->
            prefs[Keys.LANGUAGE_CODE] = safeCode
        }
    }

    suspend fun setGatewayUserActivated(active: Boolean) {
        context.gatewayDataStore.edit { prefs ->
            prefs[Keys.GATEWAY_ACTIVE] = active
        }
    }
}
