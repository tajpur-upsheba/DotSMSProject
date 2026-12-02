package com.example.sms

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import com.example.data.local.SmsMessageEntity

sealed class DispatchOutcome {
    data class Dispatched(val partCount: Int) : DispatchOutcome()
    data class Failed(val errorCode: Int?, val reason: String) : DispatchOutcome()
}

class SmsDispatcher(
    private val context: Context,
    private val simManagerHelper: SimManagerHelper
) {
    fun hasSendSmsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun dispatchSms(entity: SmsMessageEntity): DispatchOutcome {
        if (!hasSendSmsPermission()) {
            return DispatchOutcome.Failed(null, "SEND_SMS permission not granted")
        }

        val simInventory = simManagerHelper.inspectActiveSims()
        if (!simInventory.hasTelephonyHardware) {
            return DispatchOutcome.Failed(null, "Device lacks telephony hardware for SMS")
        }
        if (simInventory.hasPhonePermission && simInventory.sims.isEmpty()) {
            return DispatchOutcome.Failed(null, "No active SIM card detected")
        }
        if (!simInventory.hasPhonePermission && !simManagerHelper.isSimReadyFallback()) {
            return DispatchOutcome.Failed(null, "SIM card is not ready")
        }

        val targetSubId = resolveSubscriptionId(entity.subscriptionId, simInventory)
        return try {
            val smsManager = resolveSmsManager(targetSubId)
            val parts = smsManager.divideMessage(entity.body)
            if (parts.isNullOrEmpty()) {
                return DispatchOutcome.Failed(null, "Empty message after segmentation")
            }

            if (parts.size == 1) {
                val sentPi = createCallbackPendingIntent(
                    action = SmsStatusReceiver.ACTION_SMS_SENT,
                    messageId = entity.messageId,
                    partIndex = 0
                )
                val deliveredPi = createCallbackPendingIntent(
                    action = SmsStatusReceiver.ACTION_SMS_DELIVERED,
                    messageId = entity.messageId,
                    partIndex = 0
                )
                smsManager.sendTextMessage(
                    entity.recipient,
                    null,
                    parts[0],
                    sentPi,
                    deliveredPi
                )
            } else {
                val sentIntents = ArrayList<PendingIntent>(parts.size)
                val deliveredIntents = ArrayList<PendingIntent>(parts.size)
                for (i in parts.indices) {
                    sentIntents.add(
                        createCallbackPendingIntent(
                            action = SmsStatusReceiver.ACTION_SMS_SENT,
                            messageId = entity.messageId,
                            partIndex = i
                        )
                    )
                    deliveredIntents.add(
                        createCallbackPendingIntent(
                            action = SmsStatusReceiver.ACTION_SMS_DELIVERED,
                            messageId = entity.messageId,
                            partIndex = i
                        )
                    )
                }
                smsManager.sendMultipartTextMessage(
                    entity.recipient,
                    null,
                    parts,
                    sentIntents,
                    deliveredIntents
                )
            }
            DispatchOutcome.Dispatched(parts.size)
        } catch (se: SecurityException) {
            DispatchOutcome.Failed(null, "SecurityException: ${se.message ?: "Permission denied"}")
        } catch (iae: IllegalArgumentException) {
            DispatchOutcome.Failed(null, "Invalid SMS argument: ${iae.message ?: "Bad parameters"}")
        } catch (t: Throwable) {
            DispatchOutcome.Failed(null, "Dispatch error: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    private fun resolveSubscriptionId(requestedSubId: Int, inventory: SimInventoryResult): Int {
        if (requestedSubId > 0) {
            if (!inventory.hasPhonePermission || inventory.sims.any { it.subscriptionId == requestedSubId }) {
                return requestedSubId
            }
        }
        return inventory.sims.firstOrNull { it.isDefaultSms }?.subscriptionId
            ?: inventory.sims.firstOrNull()?.subscriptionId
            ?: -1
    }

    private fun resolveSmsManager(subscriptionId: Int): SmsManager {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val base = context.getSystemService(SmsManager::class.java)
            if (subscriptionId > 0) base.createForSubscriptionId(subscriptionId) else base
        } else {
            @Suppress("DEPRECATION")
            if (subscriptionId > 0) {
                SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
            } else {
                SmsManager.getDefault()
            }
        }
    }

    private fun createCallbackPendingIntent(
        action: String,
        messageId: String,
        partIndex: Int
    ): PendingIntent {
        val intent = Intent(context, SmsStatusReceiver::class.java).apply {
            this.action = action
            this.data = Uri.parse("dotsms://callback/$action/$messageId/$partIndex")
            putExtra(SmsStatusReceiver.EXTRA_MESSAGE_ID, messageId)
            putExtra(SmsStatusReceiver.EXTRA_PART_INDEX, partIndex)
        }
        val requestCode = ("$action:$messageId:$partIndex").hashCode()
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
