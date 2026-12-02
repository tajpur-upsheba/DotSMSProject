package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class SimSlotPayload(
    @Json(name = "slot_index") val slotIndex: Int,
    @Json(name = "subscription_id") val subscriptionId: Int,
    @Json(name = "carrier_name") val carrierName: String,
    @Json(name = "country_iso") val countryIso: String
)

@JsonClass(generateAdapter = true)
data class DeviceAuthRequest(
    @Json(name = "device_id") val deviceId: String,
    @Json(name = "app_version") val appVersion: String,
    @Json(name = "device_model") val deviceModel: String,
    @Json(name = "android_version") val androidVersion: Int,
    @Json(name = "sim_slots") val simSlots: List<SimSlotPayload>
)

@JsonClass(generateAdapter = true)
data class DeviceAuthResponse(
    @Json(name = "authenticated") val authenticated: Boolean = false,
    @Json(name = "message") val message: String? = null,
    @Json(name = "server_time") val serverTime: String? = null,
    @Json(name = "daily_limit") val dailyLimit: Int? = null
)

@JsonClass(generateAdapter = true)
data class HeartbeatRequest(
    @Json(name = "device_id") val deviceId: String,
    @Json(name = "gateway_active") val gatewayActive: Boolean,
    @Json(name = "sent_today") val sentToday: Int,
    @Json(name = "daily_limit") val dailyLimit: Int,
    @Json(name = "queued_count") val queuedCount: Int,
    @Json(name = "sim_slots") val simSlots: List<SimSlotPayload>
)

@JsonClass(generateAdapter = true)
data class HeartbeatResponse(
    @Json(name = "ok") val ok: Boolean = false,
    @Json(name = "pending_count") val pendingCount: Int? = null,
    @Json(name = "message") val message: String? = null
)

@JsonClass(generateAdapter = true)
data class RemoteSmsJob(
    @Json(name = "message_id") val messageId: String,
    @Json(name = "recipient") val recipient: String,
    @Json(name = "message") val message: String,
    @Json(name = "preferred_slot") val preferredSlot: Int? = null
)

@JsonClass(generateAdapter = true)
data class PendingJobsResponse(
    @Json(name = "ok") val ok: Boolean = false,
    @Json(name = "jobs") val jobs: List<RemoteSmsJob> = emptyList(),
    @Json(name = "message") val message: String? = null
)

@JsonClass(generateAdapter = true)
data class SmsResultRequest(
    @Json(name = "device_id") val deviceId: String,
    @Json(name = "message_id") val messageId: String,
    @Json(name = "status") val status: String,
    @Json(name = "sim_slot") val simSlot: String,
    @Json(name = "parts") val parts: Int,
    @Json(name = "error_code") val errorCode: Int? = null,
    @Json(name = "error_message") val errorMessage: String? = null,
    @Json(name = "timestamp") val timestamp: Long
)

@JsonClass(generateAdapter = true)
data class SmsResultResponse(
    @Json(name = "ok") val ok: Boolean = false,
    @Json(name = "acknowledged") val acknowledged: Boolean = false,
    @Json(name = "message") val message: String? = null
)
