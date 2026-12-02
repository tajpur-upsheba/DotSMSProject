package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.example.BuildConfig
import com.example.data.local.AuditLogDao
import com.example.data.local.AuditLogEntity
import com.example.data.local.LogSeverity
import com.example.data.local.SmsMessageEntity
import com.example.data.local.SmsQueueDao
import com.example.data.local.SmsStatus
import com.example.data.prefs.GatewaySettings
import com.example.data.prefs.SettingsStore
import com.example.data.remote.BackendClientFactory
import com.example.data.remote.DeviceAuthRequest
import com.example.data.remote.HeartbeatRequest
import com.example.data.remote.SmsResultRequest
import com.example.security.CredentialRedactor
import com.example.security.SecureTokenStorage
import com.example.sms.DispatchOutcome
import com.example.sms.SimInventoryResult
import com.example.sms.SimManagerHelper
import com.example.sms.SmsDispatcher
import com.example.sms.SmsEncodingUtil
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.Response
import java.io.IOException
import java.time.LocalDate
import java.util.UUID

enum class ServerConnectionStatus {
    NOT_CONFIGURED,
    DISCONNECTED,
    SYNCING,
    CONNECTED,
    AUTH_ERROR
}

data class ConnectionSnapshot(
    val status: ServerConnectionStatus = ServerConnectionStatus.NOT_CONFIGURED,
    val lastHeartbeatMillis: Long? = null,
    val lastError: String? = null
)

class GatewayRepository(
    private val context: Context,
    private val smsQueueDao: SmsQueueDao,
    private val auditLogDao: AuditLogDao,
    private val settingsStore: SettingsStore,
    private val tokenStorage: SecureTokenStorage,
    private val backendClientFactory: BackendClientFactory,
    private val simManagerHelper: SimManagerHelper,
    private val smsDispatcher: SmsDispatcher
) {
    private val dispatchMutex = Mutex()
    private val syncMutex = Mutex()

    private val _connectionState = MutableStateFlow(ConnectionSnapshot())
    val connectionState: StateFlow<ConnectionSnapshot> = _connectionState.asStateFlow()

    private val _simInventory = MutableStateFlow(simManagerHelper.inspectActiveSims())
    val simInventory: StateFlow<SimInventoryResult> = _simInventory.asStateFlow()

    val settingsFlow: Flow<GatewaySettings> = settingsStore.settingsFlow
    val queueFlow: Flow<List<SmsMessageEntity>> = smsQueueDao.observeAll()
    val logsFlow: Flow<List<AuditLogEntity>> = auditLogDao.observeRecentLogs()
    val totalSentFlow: Flow<Int> = smsQueueDao.observeTotalSentCount()
    val deliveredCountFlow: Flow<Int> = smsQueueDao.observeDeliveredCount()
    val failedCountFlow: Flow<Int> = smsQueueDao.observeFailedCount()
    val pendingCountFlow: Flow<Int> = smsQueueDao.observePendingCount()

    fun observeSentTodayFlow(): Flow<Int> = smsQueueDao.observeSentTodayCount(todayKey())

    suspend fun initialize() {
        val deviceId = settingsStore.ensureDeviceId()
        refreshSimInventory()
        val settings = settingsStore.settingsFlow.first()
        val configured = settings.isHttpsBaseUrlValid && tokenStorage.hasToken()
        _connectionState.value = ConnectionSnapshot(
            status = if (configured) ServerConnectionStatus.DISCONNECTED else ServerConnectionStatus.NOT_CONFIGURED
        )
        logEvent(
            LogSeverity.INFO,
            "SYSTEM",
            "Dot SMS Gateway ready (Device ID: $deviceId)"
        )
    }

    fun hasApiToken(): Boolean = tokenStorage.hasToken()

    fun refreshSimInventory(): SimInventoryResult {
        val latest = simManagerHelper.inspectActiveSims()
        _simInventory.value = latest
        return latest
    }

    suspend fun setLanguage(code: String) {
        settingsStore.setLanguageCode(code)
    }

    suspend fun setPreferredSim(subscriptionId: Int) {
        settingsStore.setPreferredSubscriptionId(subscriptionId)
        logEvent(LogSeverity.INFO, "SIM", "Updated preferred SIM subscription ID to $subscriptionId")
    }

    suspend fun saveConfiguration(
        baseUrl: String,
        deviceId: String,
        newToken: String?,
        dailyLimit: Int,
        sendDelaySeconds: Int,
        pollIntervalSeconds: Int
    ): Result<Unit> {
        val cleanUrl = baseUrl.trim()
        if (cleanUrl.isNotEmpty()) {
            val validated = BackendClientFactory.normalizeAndValidateHttpsUrl(cleanUrl)
            if (validated == null) {
                logEvent(
                    LogSeverity.SECURITY,
                    "SECURITY",
                    "Rejected non-HTTPS or invalid backend URL"
                )
                return Result.failure(IllegalArgumentException("Only valid HTTPS URLs are permitted"))
            }
        }
        val effectiveDeviceId = deviceId.trim().ifBlank { settingsStore.ensureDeviceId() }
        settingsStore.updateBackendConfig(
            baseUrl = cleanUrl,
            deviceId = effectiveDeviceId,
            dailyLimit = dailyLimit,
            sendDelaySeconds = sendDelaySeconds,
            pollIntervalSeconds = pollIntervalSeconds
        )
        if (!newToken.isNullOrBlank()) {
            tokenStorage.saveToken(newToken)
            logEvent(LogSeverity.SECURITY, "AUTH", "Updated Keystore-encrypted API token")
        }
        val updatedSettings = settingsStore.settingsFlow.first()
        val configured = updatedSettings.isHttpsBaseUrlValid && tokenStorage.hasToken()
        _connectionState.value = _connectionState.value.copy(
            status = if (configured) ServerConnectionStatus.DISCONNECTED else ServerConnectionStatus.NOT_CONFIGURED,
            lastError = null
        )
        logEvent(LogSeverity.INFO, "CONFIG", "Saved gateway configuration (limit=$dailyLimit, delay=${sendDelaySeconds}s)")
        return Result.success(Unit)
    }

    suspend fun clearApiToken() {
        tokenStorage.clearToken()
        setGatewayUserActivated(false)
        _connectionState.value = ConnectionSnapshot(status = ServerConnectionStatus.NOT_CONFIGURED)
        logEvent(LogSeverity.SECURITY, "AUTH", "Cleared stored API token from Keystore vault")
    }

    suspend fun setGatewayUserActivated(active: Boolean) {
        settingsStore.setGatewayUserActivated(active)
        if (!active) {
            val settings = settingsStore.settingsFlow.first()
            val configured = settings.isHttpsBaseUrlValid && tokenStorage.hasToken()
            _connectionState.value = _connectionState.value.copy(
                status = if (configured) ServerConnectionStatus.DISCONNECTED else ServerConnectionStatus.NOT_CONFIGURED
            )
            logEvent(LogSeverity.INFO, "SERVICE", "Gateway deactivated by user")
        } else {
            logEvent(LogSeverity.INFO, "SERVICE", "Gateway explicitly activated by user")
        }
    }

    suspend fun testBackendConnection(): Result<String> {
        val settings = settingsStore.settingsFlow.first()
        if (!settings.isHttpsBaseUrlValid || !tokenStorage.hasToken()) {
            _connectionState.value = ConnectionSnapshot(ServerConnectionStatus.NOT_CONFIGURED)
            return Result.failure(IllegalStateException("Configure HTTPS Base URL and API Token first"))
        }
        if (!isNetworkAvailable()) {
            _connectionState.value = _connectionState.value.copy(
                status = ServerConnectionStatus.DISCONNECTED,
                lastError = "No internet connectivity"
            )
            return Result.failure(IOException("No internet connectivity"))
        }

        val api = backendClientFactory.createService(settings.baseUrl).getOrElse {
            return Result.failure(it)
        }
        _connectionState.value = _connectionState.value.copy(status = ServerConnectionStatus.SYNCING)

        val simPayload = refreshSimInventory().sims.map { it.toPayload() }
        val req = DeviceAuthRequest(
            deviceId = settings.deviceId.ifBlank { settingsStore.ensureDeviceId() },
            appVersion = BuildConfig.VERSION_NAME,
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidVersion = Build.VERSION.SDK_INT,
            simSlots = simPayload
        )

        return try {
            val response = retrySafeNetworkCall { api.authenticateDevice(req) }
            if (response.isSuccessful) {
                val body = response.body()
                if (body?.authenticated == true) {
                    val now = System.currentTimeMillis()
                    _connectionState.value = ConnectionSnapshot(
                        status = ServerConnectionStatus.CONNECTED,
                        lastHeartbeatMillis = now,
                        lastError = null
                    )
                    val msg = body.message ?: "Authenticated over HTTPS"
                    logEvent(LogSeverity.INFO, "AUTH", "Device authentication succeeded: $msg")
                    Result.success(msg)
                } else {
                    val reason = body?.message ?: "Backend rejected device credentials"
                    _connectionState.value = _connectionState.value.copy(
                        status = ServerConnectionStatus.AUTH_ERROR,
                        lastError = reason
                    )
                    logEvent(LogSeverity.SECURITY, "AUTH", "Device auth denied: $reason")
                    Result.failure(SecurityException(reason))
                }
            } else {
                val errStatus = if (response.code() in listOf(401, 403)) {
                    ServerConnectionStatus.AUTH_ERROR
                } else {
                    ServerConnectionStatus.DISCONNECTED
                }
                val reason = "HTTP ${response.code()}"
                _connectionState.value = _connectionState.value.copy(
                    status = errStatus,
                    lastError = reason
                )
                logEvent(LogSeverity.ERROR, "AUTH", "Device auth failed ($reason)")
                Result.failure(IOException(reason))
            }
        } catch (t: Throwable) {
            val safeError = CredentialRedactor.redact(t.message ?: t.javaClass.simpleName)
            _connectionState.value = _connectionState.value.copy(
                status = ServerConnectionStatus.DISCONNECTED,
                lastError = safeError
            )
            logEvent(LogSeverity.ERROR, "AUTH", "HTTPS auth error: $safeError")
            Result.failure(IOException(safeError))
        }
    }

    suspend fun runSyncAndDispatchCycle() {
        syncMutex.withLock {
            val settings = settingsStore.settingsFlow.first()
            if (!settings.gatewayUserActivated) return

            if (settings.isHttpsBaseUrlValid && tokenStorage.hasToken() && isNetworkAvailable()) {
                syncWithBackend(settings)
            } else if (!settings.isHttpsBaseUrlValid || !tokenStorage.hasToken()) {
                _connectionState.value = ConnectionSnapshot(ServerConnectionStatus.NOT_CONFIGURED)
            } else {
                _connectionState.value = _connectionState.value.copy(
                    status = ServerConnectionStatus.DISCONNECTED,
                    lastError = "No internet connectivity"
                )
            }
        }
        drainPendingQueue()
        // Report any freshly completed results back to PHP
        val settings = settingsStore.settingsFlow.first()
        if (settings.isHttpsBaseUrlValid && tokenStorage.hasToken() && isNetworkAvailable()) {
            pushUnreportedResults(settings)
        }
    }

    suspend fun triggerManualSync(): Result<Int> {
        val settings = settingsStore.settingsFlow.first()
        if (!settings.isHttpsBaseUrlValid || !tokenStorage.hasToken()) {
            return Result.failure(IllegalStateException("Backend API not configured"))
        }
        if (!isNetworkAvailable()) {
            return Result.failure(IOException("No internet connectivity"))
        }
        return syncMutex.withLock {
            val imported = syncWithBackend(settings)
            Result.success(imported)
        }
    }

    private suspend fun syncWithBackend(settings: GatewaySettings): Int {
        val api = backendClientFactory.createService(settings.baseUrl).getOrElse { return 0 }
        _connectionState.value = _connectionState.value.copy(status = ServerConnectionStatus.SYNCING)
        val deviceId = settings.deviceId.ifBlank { settingsStore.ensureDeviceId() }
        val sims = refreshSimInventory().sims
        val today = todayKey()
        val sentToday = smsQueueDao.getSentTodayCount(today)
        val pendingCount = smsQueueDao.getPendingCountSync()

        // 1. Heartbeat
        try {
            val hbRes = retrySafeNetworkCall {
                api.sendHeartbeat(
                    HeartbeatRequest(
                        deviceId = deviceId,
                        gatewayActive = settings.gatewayUserActivated,
                        sentToday = sentToday,
                        dailyLimit = settings.dailyLimit,
                        queuedCount = pendingCount,
                        simSlots = sims.map { it.toPayload() }
                    )
                )
            }
            if (!hbRes.isSuccessful || hbRes.body()?.ok != true) {
                val status = if (hbRes.code() in listOf(401, 403)) {
                    ServerConnectionStatus.AUTH_ERROR
                } else {
                    ServerConnectionStatus.DISCONNECTED
                }
                val err = "Heartbeat HTTP ${hbRes.code()}"
                _connectionState.value = _connectionState.value.copy(status = status, lastError = err)
                logEvent(LogSeverity.WARNING, "SYNC", err)
                return 0
            }
            _connectionState.value = ConnectionSnapshot(
                status = ServerConnectionStatus.CONNECTED,
                lastHeartbeatMillis = System.currentTimeMillis(),
                lastError = null
            )
        } catch (t: Throwable) {
            val safe = CredentialRedactor.redact(t.message ?: t.javaClass.simpleName)
            _connectionState.value = _connectionState.value.copy(
                status = ServerConnectionStatus.DISCONNECTED,
                lastError = safe
            )
            logEvent(LogSeverity.ERROR, "SYNC", "Heartbeat failed: $safe")
            return 0
        }

        // 2. Push unreported SMS statuses first
        pushUnreportedResults(settings)

        // 3. Fetch pending jobs only if daily quota allows
        val remainingQuota = (settings.dailyLimit - sentToday).coerceAtLeast(0)
        if (remainingQuota <= 0) {
            logEvent(LogSeverity.WARNING, "LIMIT", "Daily SMS limit (${settings.dailyLimit}) reached; skipping job fetch")
            return 0
        }

        return try {
            val fetchLimit = remainingQuota.coerceAtMost(20)
            val jobsRes = retrySafeNetworkCall { api.fetchPendingJobs(deviceId, fetchLimit) }
            if (!jobsRes.isSuccessful) {
                logEvent(LogSeverity.WARNING, "SYNC", "Fetch pending HTTP ${jobsRes.code()}")
                return 0
            }
            val jobs = jobsRes.body()?.jobs.orEmpty()
            if (jobs.isEmpty()) return 0

            val validEntities = mutableListOf<SmsMessageEntity>()
            for (job in jobs) {
                val cleanId = job.messageId.trim()
                val normalizedRecipient = SmsEncodingUtil.normalizeRecipient(job.recipient)
                val cleanBody = job.message.trim()
                if (cleanId.isEmpty() || normalizedRecipient == null || cleanBody.isEmpty()) {
                    logEvent(
                        LogSeverity.SECURITY,
                        "SECURITY",
                        "Rejected malformed remote SMS job (${cleanId.ifBlank { "no-id" }})"
                    )
                    continue
                }
                val resolvedSim = resolvePreferredSim(job.preferredSlot, settings.preferredSubscriptionId, sims)
                val analysis = SmsEncodingUtil.analyzeMessage(cleanBody)
                validEntities.add(
                    SmsMessageEntity(
                        messageId = cleanId,
                        recipient = normalizedRecipient,
                        body = cleanBody,
                        status = SmsStatus.PENDING,
                        source = "API",
                        subscriptionId = resolvedSim.first,
                        simLabel = resolvedSim.second,
                        isUnicode = analysis.isUnicode,
                        totalParts = analysis.partCount.coerceAtLeast(1),
                        dayKey = today
                    )
                )
            }

            if (validEntities.isEmpty()) return 0
            val insertedIds = smsQueueDao.insertIgnore(validEntities)
            val newlyAdded = insertedIds.count { it != -1L }
            val duplicatesSkipped = validEntities.size - newlyAdded
            if (duplicatesSkipped > 0) {
                logEvent(
                    LogSeverity.SECURITY,
                    "DEDUP",
                    "Prevented $duplicatesSkipped duplicate SMS job(s) already in queue"
                )
            }
            if (newlyAdded > 0) {
                logEvent(LogSeverity.INFO, "SYNC", "Fetched and queued $newlyAdded SMS job(s) from backend")
            }
            newlyAdded
        } catch (t: Throwable) {
            val safe = CredentialRedactor.redact(t.message ?: t.javaClass.simpleName)
            logEvent(LogSeverity.ERROR, "SYNC", "Pending fetch failed: $safe")
            0
        }
    }

    private suspend fun pushUnreportedResults(settings: GatewaySettings) {
        val api = backendClientFactory.createService(settings.baseUrl).getOrNull() ?: return
        val deviceId = settings.deviceId.ifBlank { settingsStore.ensureDeviceId() }
        val pendingReports = smsQueueDao.getUnreportedResults()
        for (item in pendingReports) {
            try {
                val res = retrySafeNetworkCall {
                    api.submitSmsResult(
                        SmsResultRequest(
                            deviceId = deviceId,
                            messageId = item.messageId,
                            status = item.status.name.lowercase(),
                            simSlot = item.simLabel,
                            parts = item.totalParts,
                            errorCode = item.errorCode,
                            errorMessage = item.errorMessage,
                            timestamp = item.updatedAt
                        )
                    )
                }
                if (res.isSuccessful && (res.body()?.ok == true || res.body()?.acknowledged == true)) {
                    smsQueueDao.markReported(item.messageId, System.currentTimeMillis())
                } else {
                    smsQueueDao.incrementReportAttempts(item.messageId, System.currentTimeMillis())
                }
            } catch (_: Throwable) {
                smsQueueDao.incrementReportAttempts(item.messageId, System.currentTimeMillis())
            }
        }
    }

    suspend fun enqueueManualSms(
        rawRecipients: String,
        rawBody: String,
        selectedSubscriptionId: Int?
    ): Result<Int> {
        val recipients = SmsEncodingUtil.parseRecipients(rawRecipients)
        if (recipients.isEmpty()) {
            return Result.failure(IllegalArgumentException("No valid phone numbers found"))
        }
        val body = rawBody.trim()
        if (body.isEmpty()) {
            return Result.failure(IllegalArgumentException("Message body cannot be empty"))
        }

        val settings = settingsStore.settingsFlow.first()
        val today = todayKey()
        val usedToday = smsQueueDao.getSentTodayCount(today)
        if (usedToday + recipients.size > settings.dailyLimit) {
            logEvent(
                LogSeverity.WARNING,
                "LIMIT",
                "Blocked manual batch: would exceed daily limit (${settings.dailyLimit})"
            )
            return Result.failure(IllegalStateException("Daily SMS limit (${settings.dailyLimit}) exceeded"))
        }

        val sims = refreshSimInventory().sims
        val targetSub = selectedSubscriptionId ?: settings.preferredSubscriptionId
        val resolvedSim = resolvePreferredSim(null, targetSub, sims)
        val analysis = SmsEncodingUtil.analyzeMessage(body)
        val now = System.currentTimeMillis()

        val entities = recipients.mapIndexed { idx, number ->
            SmsMessageEntity(
                messageId = "local-${UUID.randomUUID()}",
                recipient = number,
                body = body,
                status = SmsStatus.PENDING,
                source = "MANUAL",
                subscriptionId = resolvedSim.first,
                simLabel = resolvedSim.second,
                isUnicode = analysis.isUnicode,
                totalParts = analysis.partCount.coerceAtLeast(1),
                dayKey = today,
                createdAt = now + idx,
                updatedAt = now + idx
            )
        }
        smsQueueDao.insertIgnore(entities)
        logEvent(
            LogSeverity.INFO,
            "SMS",
            "Queued ${entities.size} manual SMS (${if (analysis.isUnicode) "Unicode" else "GSM-7"}, ${analysis.partCount} part(s))"
        )
        return Result.success(entities.size)
    }

    suspend fun drainPendingQueue(allowWhenGatewayPausedForManual: Boolean = false) {
        dispatchMutex.withLock {
            while (true) {
                val settings = settingsStore.settingsFlow.first()
                if (!settings.gatewayUserActivated && !allowWhenGatewayPausedForManual) {
                    break
                }
                if (!smsDispatcher.hasSendSmsPermission()) {
                    logEvent(LogSeverity.ERROR, "PERMISSION", "SEND_SMS permission missing; paused dispatch")
                    break
                }
                val today = todayKey()
                val usedToday = smsQueueDao.getSentTodayCount(today)
                if (usedToday >= settings.dailyLimit) {
                    logEvent(LogSeverity.WARNING, "LIMIT", "Daily limit (${settings.dailyLimit}) reached; stopping queue")
                    break
                }

                val next = smsQueueDao.claimNextPending(System.currentTimeMillis()) ?: break
                if (!settings.gatewayUserActivated && next.source != "MANUAL") {
                    // Revert if gateway turned off mid-loop for API jobs
                    smsQueueDao.markFailed(next.messageId, null, "Gateway stopped before dispatch", System.currentTimeMillis())
                    break
                }

                when (val outcome = smsDispatcher.dispatchSms(next)) {
                    is DispatchOutcome.Dispatched -> {
                        logEvent(
                            LogSeverity.INFO,
                            "SMS",
                            "Dispatched ${next.messageId.take(12)} to ${maskPhone(next.recipient)} (${outcome.partCount} part(s), ${next.simLabel})"
                        )
                    }

                    is DispatchOutcome.Failed -> {
                        smsQueueDao.markFailed(
                            messageId = next.messageId,
                            errorCode = outcome.errorCode,
                            errorMessage = outcome.reason,
                            now = System.currentTimeMillis()
                        )
                        logEvent(
                            LogSeverity.ERROR,
                            "SMS",
                            "Dispatch failed for ${next.messageId.take(12)}: ${outcome.reason}"
                        )
                    }
                }

                // Respect configurable delay between consecutive SMS dispatches
                delay(settings.sendDelaySeconds * 1000L)
            }
        }
    }

    suspend fun handleSmsPartSent(messageId: String, partIndex: Int) {
        smsQueueDao.recordPartSentSuccess(messageId, System.currentTimeMillis())
        val updated = smsQueueDao.getById(messageId)
        if (updated?.status == SmsStatus.SENT) {
            logEvent(
                LogSeverity.INFO,
                "CALLBACK",
                "Carrier accepted SMS ${messageId.take(12)} (${updated.sentParts}/${updated.totalParts} parts)"
            )
            pushSingleResultIfConfigured(updated)
        }
    }

    suspend fun handleSmsPartDelivered(messageId: String, partIndex: Int) {
        smsQueueDao.recordPartDeliveredSuccess(messageId, System.currentTimeMillis())
        val updated = smsQueueDao.getById(messageId)
        if (updated?.status == SmsStatus.DELIVERED) {
            logEvent(
                LogSeverity.INFO,
                "CALLBACK",
                "Delivery confirmed for ${messageId.take(12)}"
            )
            pushSingleResultIfConfigured(updated)
        }
    }

    suspend fun handleSmsDeliveryUncertain(messageId: String, partIndex: Int, code: Int) {
        logEvent(
            LogSeverity.WARNING,
            "CALLBACK",
            "Delivery report unconfirmed for ${messageId.take(12)} part ${partIndex + 1} (code=$code); auto-resend skipped"
        )
    }

    suspend fun handleSmsSendFailed(messageId: String, errorCode: Int, reason: String) {
        smsQueueDao.markFailed(messageId, errorCode, reason, System.currentTimeMillis())
        logEvent(
            LogSeverity.ERROR,
            "CALLBACK",
            "SMS ${messageId.take(12)} failed ($errorCode): $reason"
        )
        smsQueueDao.getById(messageId)?.let { pushSingleResultIfConfigured(it) }
    }

    private suspend fun pushSingleResultIfConfigured(entity: SmsMessageEntity) {
        if (entity.source != "API") return
        val settings = settingsStore.settingsFlow.first()
        if (!settings.isHttpsBaseUrlValid || !tokenStorage.hasToken() || !isNetworkAvailable()) return
        pushUnreportedResults(settings)
    }

    suspend fun retryFailedMessage(messageId: String): Boolean {
        val rows = smsQueueDao.resetFailedForManualRetry(messageId, System.currentTimeMillis())
        if (rows > 0) {
            logEvent(LogSeverity.INFO, "QUEUE", "Re-queued failed SMS ${messageId.take(12)} manually")
            return true
        }
        return false
    }

    suspend fun cancelPendingMessage(messageId: String) {
        val rows = smsQueueDao.cancelPending(messageId, System.currentTimeMillis())
        if (rows > 0) {
            logEvent(LogSeverity.INFO, "QUEUE", "Cancelled pending SMS ${messageId.take(12)}")
        }
    }

    suspend fun clearFinishedQueue() {
        smsQueueDao.clearFinished()
        logEvent(LogSeverity.INFO, "QUEUE", "Cleared finished items from SMS queue")
    }

    suspend fun clearLogs() {
        auditLogDao.clearAll()
    }

    suspend fun logEvent(severity: LogSeverity, category: String, message: String) {
        auditLogDao.insert(
            AuditLogEntity(
                severity = severity,
                category = category,
                message = CredentialRedactor.redact(message)
            )
        )
    }

    private fun resolvePreferredSim(
        jobSlot: Int?,
        preferredSubId: Int,
        sims: List<com.example.sms.SimSlotInfo>
    ): Pair<Int, String> {
        if (jobSlot != null && jobSlot > 0) {
            sims.firstOrNull { it.slotNumber == jobSlot }?.let {
                return it.subscriptionId to "SIM ${it.slotNumber} · ${it.carrierName}"
            }
        }
        if (preferredSubId > 0) {
            sims.firstOrNull { it.subscriptionId == preferredSubId }?.let {
                return it.subscriptionId to "SIM ${it.slotNumber} · ${it.carrierName}"
            }
        }
        val defaultSim = sims.firstOrNull { it.isDefaultSms } ?: sims.firstOrNull()
        return if (defaultSim != null) {
            defaultSim.subscriptionId to "SIM ${defaultSim.slotNumber} · ${defaultSim.carrierName}"
        } else {
            -1 to "System Default"
        }
    }

    private suspend fun <T> retrySafeNetworkCall(
        maxAttempts: Int = 3,
        initialDelayMs: Long = 800L,
        block: suspend () -> Response<T>
    ): Response<T> {
        var attempt = 0
        var backoff = initialDelayMs
        while (true) {
            try {
                val response = block()
                if (response.code() in 500..599 && attempt < maxAttempts - 1) {
                    attempt++
                    delay(backoff)
                    backoff *= 2
                    continue
                }
                return response
            } catch (io: IOException) {
                if (attempt >= maxAttempts - 1) throw io
                attempt++
                delay(backoff)
                backoff *= 2
            }
        }
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun maskPhone(phone: String): String {
        return if (phone.length <= 6) phone
        else "${phone.take(5)}****${phone.takeLast(2)}"
    }

    private fun todayKey(): String = LocalDate.now().toString()
}
