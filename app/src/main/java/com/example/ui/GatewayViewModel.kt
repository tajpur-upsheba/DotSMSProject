package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.DotSmsApplication
import com.example.data.ConnectionSnapshot
import com.example.data.local.AuditLogEntity
import com.example.data.local.LogSeverity
import com.example.data.local.SmsMessageEntity
import com.example.data.local.SmsStatus
import com.example.data.prefs.GatewaySettings
import com.example.service.SmsGatewayService
import com.example.sms.SimInventoryResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class QueueFilter { ALL, PENDING, SENT, DELIVERED, FAILED }
enum class LogFilter { ALL, INFO, WARNING, ERROR, SECURITY }

data class DashboardStats(
    val sentToday: Int = 0,
    val totalSent: Int = 0,
    val delivered: Int = 0,
    val failed: Int = 0,
    val pending: Int = 0
)

class GatewayViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as DotSmsApplication
    private val repo = app.container.gatewayRepository

    val settings: StateFlow<GatewaySettings> = repo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = GatewaySettings()
    )

    val connectionState: StateFlow<ConnectionSnapshot> = repo.connectionState
    val simInventory: StateFlow<SimInventoryResult> = repo.simInventory

    val stats: StateFlow<DashboardStats> = combine(
        repo.observeSentTodayFlow(),
        repo.totalSentFlow,
        repo.deliveredCountFlow,
        repo.failedCountFlow,
        repo.pendingCountFlow
    ) { sentToday, totalSent, delivered, failed, pending ->
        DashboardStats(
            sentToday = sentToday,
            totalSent = totalSent,
            delivered = delivered,
            failed = failed,
            pending = pending
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DashboardStats()
    )

    private val _queueFilter = MutableStateFlow(QueueFilter.ALL)
    val queueFilter: StateFlow<QueueFilter> = _queueFilter.asStateFlow()

    val filteredQueue: StateFlow<List<SmsMessageEntity>> = combine(
        repo.queueFlow,
        _queueFilter
    ) { items, filter ->
        when (filter) {
            QueueFilter.ALL -> items
            QueueFilter.PENDING -> items.filter { it.status == SmsStatus.PENDING || it.status == SmsStatus.SENDING }
            QueueFilter.SENT -> items.filter { it.status == SmsStatus.SENT }
            QueueFilter.DELIVERED -> items.filter { it.status == SmsStatus.DELIVERED }
            QueueFilter.FAILED -> items.filter { it.status == SmsStatus.FAILED }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _logFilter = MutableStateFlow(LogFilter.ALL)
    val logFilter: StateFlow<LogFilter> = _logFilter.asStateFlow()

    val filteredLogs: StateFlow<List<AuditLogEntity>> = combine(
        repo.logsFlow,
        _logFilter
    ) { logs, filter ->
        when (filter) {
            LogFilter.ALL -> logs
            LogFilter.INFO -> logs.filter { it.severity == LogSeverity.INFO }
            LogFilter.WARNING -> logs.filter { it.severity == LogSeverity.WARNING }
            LogFilter.ERROR -> logs.filter { it.severity == LogSeverity.ERROR }
            LogFilter.SECURITY -> logs.filter { it.severity == LogSeverity.SECURITY }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _uiBannerMessage = MutableStateFlow<String?>(null)
    val uiBannerMessage: StateFlow<String?> = _uiBannerMessage.asStateFlow()

    private val _isTestingConnection = MutableStateFlow(false)
    val isTestingConnection: StateFlow<Boolean> = _isTestingConnection.asStateFlow()

    private val _hasSavedToken = MutableStateFlow(repo.hasApiToken())
    val hasSavedToken: StateFlow<Boolean> = _hasSavedToken.asStateFlow()

    fun clearBanner() {
        _uiBannerMessage.value = null
    }

    fun refreshSims() {
        repo.refreshSimInventory()
    }

    fun toggleLanguage(code: String) {
        viewModelScope.launch {
            repo.setLanguage(code)
        }
    }

    fun selectPreferredSim(subId: Int) {
        viewModelScope.launch {
            repo.setPreferredSim(subId)
        }
    }

    fun setQueueFilter(filter: QueueFilter) {
        _queueFilter.value = filter
    }

    fun setLogFilter(filter: LogFilter) {
        _logFilter.value = filter
    }

    fun activateGateway() {
        viewModelScope.launch {
            repo.setGatewayUserActivated(true)
            SmsGatewayService.startGateway(app)
        }
    }

    fun deactivateGateway() {
        viewModelScope.launch {
            repo.setGatewayUserActivated(false)
            SmsGatewayService.stopGateway(app)
        }
    }

    fun syncBackendNow() {
        viewModelScope.launch(Dispatchers.IO) {
            val result = repo.triggerManualSync()
            result.onSuccess { count ->
                _uiBannerMessage.value = if (count > 0) {
                    "Synced $count new SMS job(s) from backend"
                } else {
                    "Backend synced — no new pending jobs"
                }
                if (settings.value.gatewayUserActivated) {
                    SmsGatewayService.triggerSync(app)
                }
            }.onFailure { err ->
                _uiBannerMessage.value = err.message ?: "Sync failed"
            }
        }
    }

    fun enqueueAndSendManualSms(
        rawRecipients: String,
        body: String,
        selectedSubscriptionId: Int?
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = repo.enqueueManualSms(rawRecipients, body, selectedSubscriptionId)
            res.onSuccess { count ->
                _uiBannerMessage.value = "$count SMS queued for dispatch"
                repo.drainPendingQueue(allowWhenGatewayPausedForManual = true)
            }.onFailure { err ->
                _uiBannerMessage.value = err.message ?: "Unable to queue SMS"
            }
        }
    }

    fun retryFailedMessage(messageId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            if (repo.retryFailedMessage(messageId)) {
                _uiBannerMessage.value = "Re-queued failed message"
                repo.drainPendingQueue(allowWhenGatewayPausedForManual = true)
            }
        }
    }

    fun cancelPendingMessage(messageId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.cancelPendingMessage(messageId)
        }
    }

    fun clearFinishedQueue() {
        viewModelScope.launch(Dispatchers.IO) {
            repo.clearFinishedQueue()
        }
    }

    fun clearLogs() {
        viewModelScope.launch(Dispatchers.IO) {
            repo.clearLogs()
        }
    }

    fun saveSettings(
        baseUrl: String,
        deviceId: String,
        newToken: String?,
        dailyLimit: Int,
        sendDelaySeconds: Int,
        pollIntervalSeconds: Int
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = repo.saveConfiguration(
                baseUrl = baseUrl,
                deviceId = deviceId,
                newToken = newToken,
                dailyLimit = dailyLimit,
                sendDelaySeconds = sendDelaySeconds,
                pollIntervalSeconds = pollIntervalSeconds
            )
            _hasSavedToken.value = repo.hasApiToken()
            result.onSuccess {
                _uiBannerMessage.value = "Settings saved securely"
            }.onFailure { err ->
                _uiBannerMessage.value = err.message ?: "Invalid configuration"
            }
        }
    }

    fun clearStoredToken() {
        viewModelScope.launch(Dispatchers.IO) {
            repo.clearApiToken()
            SmsGatewayService.stopGateway(app)
            _hasSavedToken.value = false
            _uiBannerMessage.value = "API token cleared from Keystore"
        }
    }

    fun testConnection() {
        viewModelScope.launch(Dispatchers.IO) {
            _isTestingConnection.value = true
            val res = repo.testBackendConnection()
            _isTestingConnection.value = false
            _uiBannerMessage.value = res.fold(
                onSuccess = { "Connected: $it" },
                onFailure = { "Connection failed: ${it.message ?: "Unknown error"}" }
            )
        }
    }
}
