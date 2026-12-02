package com.example.sms

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.SmsManager
import com.example.DotSmsApplication
import kotlinx.coroutines.launch

class SmsStatusReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val messageId = intent.getStringExtra(EXTRA_MESSAGE_ID) ?: return
        val partIndex = intent.getIntExtra(EXTRA_PART_INDEX, 0)
        val app = context.applicationContext as? DotSmsApplication ?: return
        val repository = app.container.gatewayRepository
        val result = resultCode
        val pendingResult = goAsync()

        app.container.appScope.launch {
            try {
                when (intent.action) {
                    ACTION_SMS_SENT -> {
                        if (result == Activity.RESULT_OK) {
                            repository.handleSmsPartSent(messageId, partIndex)
                        } else {
                            repository.handleSmsSendFailed(
                                messageId = messageId,
                                errorCode = result,
                                reason = mapSmsErrorReason(result)
                            )
                        }
                    }

                    ACTION_SMS_DELIVERED -> {
                        if (result == Activity.RESULT_OK) {
                            repository.handleSmsPartDelivered(messageId, partIndex)
                        } else {
                            // Never auto-resend when delivery status is uncertain or unconfirmed
                            repository.handleSmsDeliveryUncertain(messageId, partIndex, result)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun mapSmsErrorReason(code: Int): String = when (code) {
        SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "Carrier generic failure"
        SmsManager.RESULT_ERROR_NO_SERVICE -> "No cellular service"
        SmsManager.RESULT_ERROR_NULL_PDU -> "Null PDU encoding error"
        SmsManager.RESULT_ERROR_RADIO_OFF -> "Cellular radio is off / Airplane mode"
        SmsManager.RESULT_ERROR_LIMIT_EXCEEDED -> "Carrier/OS SMS rate limit exceeded"
        SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED -> "Short code blocked by OS"
        SmsManager.RESULT_ERROR_SHORT_CODE_NEVER_ALLOWED -> "Short code permanently blocked"
        else -> "Carrier error code $code"
    }

    companion object {
        const val ACTION_SMS_SENT = "com.example.sms.ACTION_SMS_SENT"
        const val ACTION_SMS_DELIVERED = "com.example.sms.ACTION_SMS_DELIVERED"
        const val EXTRA_MESSAGE_ID = "extra_message_id"
        const val EXTRA_PART_INDEX = "extra_part_index"
    }
}
