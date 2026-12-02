package com.example

import android.app.Application
import android.content.Context
import com.example.data.GatewayRepository
import com.example.data.local.DotGatewayDatabase
import com.example.data.prefs.SettingsStore
import com.example.data.remote.BackendClientFactory
import com.example.security.SecureTokenStorage
import com.example.sms.SimManagerHelper
import com.example.sms.SmsDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val database: DotGatewayDatabase = DotGatewayDatabase.build(context)
    val settingsStore = SettingsStore(context)
    val tokenStorage = SecureTokenStorage(context)
    val simManagerHelper = SimManagerHelper(context)
    val smsDispatcher = SmsDispatcher(context, simManagerHelper)

    private val backendClientFactory = BackendClientFactory(
        tokenProvider = { tokenStorage.getToken() },
        deviceIdProvider = {
            runBlocking { settingsStore.settingsFlow.first().deviceId }
        }
    )

    val gatewayRepository = GatewayRepository(
        context = context,
        smsQueueDao = database.smsQueueDao(),
        auditLogDao = database.auditLogDao(),
        settingsStore = settingsStore,
        tokenStorage = tokenStorage,
        backendClientFactory = backendClientFactory,
        simManagerHelper = simManagerHelper,
        smsDispatcher = smsDispatcher
    )
}

class DotSmsApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.appScope.launch {
            container.gatewayRepository.initialize()
        }
    }
}
