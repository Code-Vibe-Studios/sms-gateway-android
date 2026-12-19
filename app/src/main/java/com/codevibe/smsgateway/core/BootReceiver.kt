package com.codevibe.smsgateway.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.codevibe.smsgateway.graph

/** Restarts the service after a reboot, power cut or app update, without opening the app. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val g = context.applicationContext.graph
        if (!g.config.isPaired) return
        Watchdog.schedule(context)
        ServiceStarter.start(context)
    }
}
