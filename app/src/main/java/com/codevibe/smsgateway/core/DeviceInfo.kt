package com.codevibe.smsgateway.core

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.telephony.TelephonyManager

data class DeviceSnapshot(
    val battery: Int,
    val charging: Boolean,
    /** 0..4, or -1 when unknown. */
    val signal: Int,
    val simState: String,
)

class DeviceInfo(private val ctx: Context, private val sim: SimHelper) {
    fun snapshot(): DeviceSnapshot {
        val b: Intent? = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = b?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = b?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) level * 100 / scale else -1
        val plugged = (b?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        return DeviceSnapshot(pct, plugged, signal(), sim.simState())
    }

    private fun signal(): Int = try {
        if (Build.VERSION.SDK_INT >= 28) {
            ctx.getSystemService(TelephonyManager::class.java)?.signalStrength?.level ?: -1
        } else -1
    } catch (e: SecurityException) {
        -1
    }
}
