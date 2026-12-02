package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.DotSmsApplication
import com.example.MainActivity
import com.example.R
import com.example.data.local.LogSeverity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class SmsGatewayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollingJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as DotSmsApplication
        val repo = app.container.gatewayRepository

        when (intent?.action) {
            ACTION_STOP_GATEWAY -> {
                serviceScope.launch {
                    repo.setGatewayUserActivated(false)
                    stopForegroundAndSelf()
                }
                return START_NOT_STICKY
            }

            ACTION_TRIGGER_SYNC -> {
                startForegroundWithNotification(0, 200, getString(R.string.gateway_status_syncing))
                serviceScope.launch {
                    val settings = repo.settingsFlow.first()
                    if (!settings.gatewayUserActivated) {
                        stopForegroundAndSelf()
                        return@launch
                    }
                    repo.runSyncAndDispatchCycle()
                    refreshNotification()
                }
                ensurePollingLoop()
                return START_STICKY
            }

            else -> {
                startForegroundWithNotification(0, 200, getString(R.string.gateway_status_online))
                ensurePollingLoop()
                return START_STICKY
            }
        }
    }

    private fun ensurePollingLoop() {
        if (pollingJob?.isActive == true) return
        val app = application as DotSmsApplication
        val repo = app.container.gatewayRepository

        pollingJob = serviceScope.launch {
            while (isActive) {
                val settings = repo.settingsFlow.first()
                if (!settings.gatewayUserActivated) {
                    stopForegroundAndSelf()
                    break
                }
                try {
                    repo.runSyncAndDispatchCycle()
                } catch (t: Throwable) {
                    repo.logEvent(
                        LogSeverity.ERROR,
                        "SERVICE",
                        "Gateway loop error: ${t.message ?: t.javaClass.simpleName}"
                    )
                }
                refreshNotification()
                delay(settings.pollIntervalSeconds * 1000L)
            }
        }
    }

    private suspend fun refreshNotification() {
        val app = application as DotSmsApplication
        val repo = app.container.gatewayRepository
        val settings = repo.settingsFlow.first()
        val sentToday = repo.observeSentTodayFlow().first()
        val statusText = repo.connectionState.value.status.name.lowercase()
            .replace('_', ' ')
            .replaceFirstChar { it.uppercase() }
        val manager = getSystemService(NotificationManager::class.java)
        manager?.notify(
            NOTIFICATION_ID,
            buildNotification(sentToday, settings.dailyLimit, statusText)
        )
    }

    private fun startForegroundWithNotification(sentToday: Int, dailyLimit: Int, statusText: String) {
        val notification = buildNotification(sentToday, dailyLimit, statusText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(sentToday: Int, dailyLimit: Int, statusText: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, SmsGatewayService::class.java).apply { action = ACTION_STOP_GATEWAY },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(getString(R.string.notif_title_active))
            .setContentText(getString(R.string.notif_body_active, sentToday, dailyLimit, statusText))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(0, getString(R.string.notif_action_stop), stopIntent)
            .build()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notif_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun stopForegroundAndSelf() {
        pollingJob?.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        pollingJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "dot_sms_gateway_channel"
        const val NOTIFICATION_ID = 7041
        const val ACTION_START_GATEWAY = "com.example.service.ACTION_START_GATEWAY"
        const val ACTION_STOP_GATEWAY = "com.example.service.ACTION_STOP_GATEWAY"
        const val ACTION_TRIGGER_SYNC = "com.example.service.ACTION_TRIGGER_SYNC"

        fun startGateway(context: Context) {
            val intent = Intent(context, SmsGatewayService::class.java).apply {
                action = ACTION_START_GATEWAY
            }
            context.startForegroundService(intent)
        }

        fun triggerSync(context: Context) {
            val intent = Intent(context, SmsGatewayService::class.java).apply {
                action = ACTION_TRIGGER_SYNC
            }
            context.startForegroundService(intent)
        }

        fun stopGateway(context: Context) {
            val intent = Intent(context, SmsGatewayService::class.java).apply {
                action = ACTION_STOP_GATEWAY
            }
            context.startService(intent)
        }
    }
}
