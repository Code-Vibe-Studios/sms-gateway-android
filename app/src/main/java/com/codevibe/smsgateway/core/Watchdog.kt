package com.codevibe.smsgateway.core

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.codevibe.smsgateway.graph
import java.util.concurrent.TimeUnit

/** Every 15 minutes: restart the service if it is not running, and retry anything left over. */
class WatchdogWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val g = applicationContext.graph
        if (!g.config.isPaired) return Result.success()
        if (!g.status.state.value.serviceRunning) ServiceStarter.start(applicationContext)
        try {
            g.engine.drainQueued()
            g.uploader.flush()
        } catch (e: Exception) {
            // best effort; the next run tries again
        }
        return Result.success()
    }
}

object Watchdog {
    private const val NAME = "watchdog"

    fun schedule(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<WatchdogWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun cancel(ctx: Context) {
        WorkManager.getInstance(ctx).cancelUniqueWork(NAME)
    }
}
