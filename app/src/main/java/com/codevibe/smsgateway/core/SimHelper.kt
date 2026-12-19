package com.codevibe.smsgateway.core

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.codevibe.smsgateway.data.ConfigStore

fun Context.has(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

class SimHelper(private val ctx: Context, private val config: ConfigStore) {
    private val telephony get() = ctx.getSystemService(TelephonyManager::class.java)

    @SuppressLint("MissingPermission")
    fun activeSubscriptions(): List<SubscriptionInfo> {
        if (!ctx.has(Manifest.permission.READ_PHONE_STATE)) return emptyList()
        val sm = ctx.getSystemService(SubscriptionManager::class.java) ?: return emptyList()
        return try { sm.activeSubscriptionInfoList.orEmpty() } catch (e: SecurityException) { emptyList() }
    }

    /** SmsManager for the chosen SIM, or null when that SIM is missing or not ready. */
    fun smsManager(): SmsManager? {
        val selected = config.simSubscriptionId
        if (selected != -1) {
            if (activeSubscriptions().none { it.subscriptionId == selected }) return null
            if (simStateFor(selected) != "READY") return null
            return if (Build.VERSION.SDK_INT >= 31) {
                ctx.getSystemService(SmsManager::class.java)?.createForSubscriptionId(selected)
            } else {
                @Suppress("DEPRECATION") SmsManager.getSmsManagerForSubscriptionId(selected)
            }
        }
        if (simStateFor(-1) != "READY") return null
        return if (Build.VERSION.SDK_INT >= 31) {
            ctx.getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION") SmsManager.getDefault()
        }
    }

    /** READY, ABSENT, LOCKED or UNKNOWN for the chosen SIM (or the default one). */
    fun simState(): String = simStateFor(config.simSubscriptionId)

    private fun simStateFor(subId: Int): String {
        val tm = telephony ?: return "UNKNOWN"
        val t = if (subId != -1) tm.createForSubscriptionId(subId) else tm
        return when (t.simState) {
            TelephonyManager.SIM_STATE_READY -> "READY"
            TelephonyManager.SIM_STATE_ABSENT -> "ABSENT"
            TelephonyManager.SIM_STATE_PIN_REQUIRED,
            TelephonyManager.SIM_STATE_PUK_REQUIRED,
            TelephonyManager.SIM_STATE_NETWORK_LOCKED -> "LOCKED"
            else -> "UNKNOWN"
        }
    }
}
