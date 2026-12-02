package com.example.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.data.remote.SimSlotPayload

data class SimSlotInfo(
    val subscriptionId: Int,
    val slotNumber: Int,
    val carrierName: String,
    val displayName: String,
    val countryIso: String,
    val mccMnc: String,
    val isDefaultSms: Boolean,
    val isAirtelBangladesh: Boolean
) {
    fun toPayload(): SimSlotPayload = SimSlotPayload(
        slotIndex = slotNumber,
        subscriptionId = subscriptionId,
        carrierName = carrierName,
        countryIso = countryIso
    )
}

data class SimInventoryResult(
    val hasPhonePermission: Boolean,
    val hasTelephonyHardware: Boolean,
    val sims: List<SimSlotInfo>
)

class SimManagerHelper(private val context: Context) {

    fun inspectActiveSims(): SimInventoryResult {
        val hasTelephony = context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPermission) {
            return SimInventoryResult(
                hasPhonePermission = false,
                hasTelephonyHardware = hasTelephony,
                sims = emptyList()
            )
        }

        val subManager = context.getSystemService(SubscriptionManager::class.java)
            ?: return SimInventoryResult(true, hasTelephony, emptyList())

        val defaultSmsSubId = SubscriptionManager.getDefaultSmsSubscriptionId()

        val activeList = try {
            @Suppress("MissingPermission")
            subManager.activeSubscriptionInfoList.orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        }

        val sims = activeList
            .sortedBy { it.simSlotIndex }
            .map { info ->
                val carrier = info.carrierName?.toString()?.trim().orEmpty()
                val display = info.displayName?.toString()?.trim().orEmpty()
                val mcc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    info.mccString.orEmpty()
                } else {
                    ""
                }
                val mnc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    info.mncString.orEmpty()
                } else {
                    ""
                }
                val mccMnc = if (mcc.isNotBlank() && mnc.isNotBlank()) "$mcc-$mnc" else ""
                val isAirtelBd = carrier.contains("airtel", ignoreCase = true) ||
                    display.contains("airtel", ignoreCase = true) ||
                    (mcc == "470" && mnc == "07")

                SimSlotInfo(
                    subscriptionId = info.subscriptionId,
                    slotNumber = info.simSlotIndex + 1,
                    carrierName = carrier.ifBlank { display.ifBlank { "SIM ${info.simSlotIndex + 1}" } },
                    displayName = display.ifBlank { carrier.ifBlank { "SIM ${info.simSlotIndex + 1}" } },
                    countryIso = info.countryIso?.uppercase().orEmpty(),
                    mccMnc = mccMnc,
                    isDefaultSms = info.subscriptionId == defaultSmsSubId,
                    isAirtelBangladesh = isAirtelBd
                )
            }

        return SimInventoryResult(
            hasPhonePermission = true,
            hasTelephonyHardware = hasTelephony,
            sims = sims
        )
    }

    fun isSimReadyFallback(): Boolean {
        val telephony = context.getSystemService(TelephonyManager::class.java) ?: return false
        return telephony.simState == TelephonyManager.SIM_STATE_READY
    }
}
