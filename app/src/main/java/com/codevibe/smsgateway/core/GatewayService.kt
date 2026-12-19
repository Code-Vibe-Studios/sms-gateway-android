package com.codevibe.smsgateway.core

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
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.codevibe.smsgateway.BuildConfig
import com.codevibe.smsgateway.Graph
import com.codevibe.smsgateway.MainActivity
import com.codevibe.smsgateway.R
import com.codevibe.smsgateway.graph
import com.codevibe.smsgateway.net.HeartbeatRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException
import java.text.DateFormat
import java.util.Date

/** Foreground service: keeps the process alive and sends the heartbeat every [heartbeatSeconds]. */
class GatewayService : Service() {
    private var loop: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val g = applicationContext.graph
        if (!g.config.isPaired) {
            stopSelf()
            return START_NOT_STICKY
        }
        val n = notification("Starting…")
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, n)
        }
        g.status.update { it.copy(serviceRunning = true) }
        if (loop?.isActive != true) {
            loop = g.scope.launch { runLoop(g) }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        loop?.cancel()
        applicationContext.graph.status.update { it.copy(serviceRunning = false) }
        super.onDestroy()
    }

    private suspend fun runLoop(g: Graph) {
        while (currentCoroutineContext().isActive) {
            try {
                heartbeatOnce(g)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "heartbeat loop error: ${e.javaClass.simpleName}")
            }
            delay(g.config.heartbeatSeconds * 1000L)
        }
    }

    private suspend fun heartbeatOnce(g: Graph) {
        if (!g.config.tokenRegistered) g.registrar.registerNow()
        val api = g.apis.api() ?: return
        val snap = g.device.snapshot()
        val now = System.currentTimeMillis()
        try {
            val resp = api.heartbeat(
                HeartbeatRequest(snap.battery, snap.charging, snap.signal, snap.simState, BuildConfig.VERSION_NAME, now),
            )
            if (resp.isSuccessful) {
                g.status.update { it.copy(serverReachable = true, lastHeartbeatAt = now, lastError = null) }
                updateNotification("Last heartbeat " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(now)))
                // The reply lists messages whose pushes may have been delayed or lost.
                for (id in resp.body()?.pendingMessageIds.orEmpty()) g.engine.handlePush(id)
            } else {
                g.status.update { it.copy(serverReachable = true, lastError = "Server answered HTTP ${resp.code()}") }
            }
        } catch (e: IOException) {
            g.status.update { it.copy(serverReachable = false, lastError = e.message) }
        }
        g.engine.drainQueued()
        if (g.status.state.value.serverReachable == true) g.uploader.flush()
    }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(text))
    }

    private fun notification(text: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Gateway service", NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("SMS Gateway is running")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .build()
    }

    companion object {
        private const val TAG = "GatewayService"
        private const val CHANNEL_ID = "gateway"
        private const val NOTIFICATION_ID = 1
    }
}

object ServiceStarter {
    /** Starts the service; quietly gives up if Android forbids it right now (the watchdog or next push retries). */
    fun start(ctx: Context) {
        try {
            ContextCompat.startForegroundService(ctx, Intent(ctx, GatewayService::class.java))
        } catch (e: Exception) {
            Log.w("ServiceStarter", "cannot start service now: ${e.javaClass.simpleName}")
        }
    }

    fun stop(ctx: Context) {
        ctx.stopService(Intent(ctx, GatewayService::class.java))
    }
}
