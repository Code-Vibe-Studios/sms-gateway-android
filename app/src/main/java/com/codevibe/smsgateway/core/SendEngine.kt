package com.codevibe.smsgateway.core

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.telephony.SmsManager
import android.util.Log
import com.codevibe.smsgateway.data.ConfigStore
import com.codevibe.smsgateway.data.JobDao
import com.codevibe.smsgateway.data.JobEntity
import com.codevibe.smsgateway.data.Status
import com.codevibe.smsgateway.net.ApiProvider
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/**
 * Turns a message id into a sent SMS: dedupe, rate cap, fetch, validate, send, report.
 * The OTP text lives only in memory for the duration of the send; it is never stored or logged.
 */
class SendEngine(
    private val ctx: Context,
    private val config: ConfigStore,
    private val apis: ApiProvider,
    private val jobs: JobDao,
    private val sim: SimHelper,
    private val uploader: ResultUploader,
) {
    private val mutex = Mutex()

    /** Entry point for a push or a heartbeat-listed id. */
    suspend fun handlePush(messageId: String) {
        val api = apis.api() ?: return
        try { api.ack(messageId) } catch (e: IOException) { /* ack is best effort */ }
        mutex.withLock { process(messageId) }
    }

    /** Retries ids that were seen but not sent (rate cap reached, or the fetch failed). */
    suspend fun drainQueued() {
        for (id in jobs.queuedIds()) mutex.withLock { process(id) }
    }

    private suspend fun process(id: String) {
        val api = apis.api() ?: return
        val now = System.currentTimeMillis()

        val existing = jobs.get(id)
        if (existing != null && existing.status != Status.QUEUED) {
            // Duplicate push: never send twice, report what happened the first time.
            if (existing.status != Status.SENDING) uploader.enqueue(id, existing.status, existing.reason, now)
            return
        }
        if (existing == null) {
            jobs.insert(JobEntity(id, "----", Status.QUEUED, null, now, null))
            jobs.trim()
        }

        // Self-imposed rate cap keeps Android's "too many messages" dialog from ever appearing.
        if (jobs.countSentSince(now - ConfigStore.SEND_CAP_WINDOW_MS) >= config.sendCap) return

        val job = try {
            val resp = api.job(id)
            if (!resp.isSuccessful) {
                if (resp.code() == 404 || resp.code() == 410) finish(id, Status.FAILED, "JOB_NOT_FOUND")
                return // other errors: stay QUEUED and retry on a later heartbeat
            }
            resp.body() ?: return
        } catch (e: IOException) {
            return
        }

        if (job.expiresAt <= System.currentTimeMillis()) return finish(id, Status.EXPIRED, null)
        if (!Validators.isE164(job.to)) return finish(id, Status.FAILED, "INVALID_NUMBER")
        jobs.setLast4(id, Validators.last4(job.to))
        if (job.body.isBlank()) return finish(id, Status.FAILED, "EMPTY_BODY")
        if (!ctx.has(Manifest.permission.SEND_SMS)) return finish(id, Status.FAILED, "NO_PERMISSION")
        val sms = sim.smsManager() ?: return finish(id, Status.FAILED, "SIM_ABSENT")

        record(id, Status.SENDING, null, System.currentTimeMillis())
        val wl = ctx.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "smsgateway:send")
        wl.setReferenceCounted(false)
        wl.acquire(30_000) // only while this message is being handed to the radio
        try {
            send(sms, id, job.to, job.body)
        } catch (e: Exception) {
            Log.w(TAG, "send failed: ${e.javaClass.simpleName}")
            finish(id, Status.FAILED, "SEND_EXCEPTION")
        } finally {
            if (wl.isHeld) wl.release()
        }
    }

    /** Moves a job forward only (never SENT -> SENDING, never DELIVERED -> FAILED). */
    private suspend fun record(id: String, status: String, reason: String?, sentAt: Long? = null): Boolean {
        val cur = jobs.get(id) ?: return false
        if (Status.rank(status) <= Status.rank(cur.status)) return false
        jobs.update(id, status, reason, sentAt)
        return true
    }

    /** Records the outcome and reports it to the server (once per transition). */
    suspend fun finish(id: String, status: String, reason: String?) {
        if (record(id, status, reason)) {
            uploader.enqueue(id, status, reason, System.currentTimeMillis())
        }
    }

    private fun send(sms: SmsManager, id: String, to: String, body: String) {
        val sentPi = callback(id, SmsResultReceiver.ACTION_SENT)
        val deliveredPi = callback(id, SmsResultReceiver.ACTION_DELIVERED)
        val parts = sms.divideMessage(body)
        if (parts.size <= 1) {
            sms.sendTextMessage(to, null, body, sentPi, deliveredPi)
        } else {
            sms.sendMultipartTextMessage(
                to, null, parts,
                ArrayList(parts.map { sentPi }), ArrayList(parts.map { deliveredPi }),
            )
        }
    }

    private fun callback(id: String, action: String): PendingIntent {
        val intent = Intent(ctx, SmsResultReceiver::class.java)
            .setAction(action)
            .setData(Uri.parse("smsgateway://job/" + Uri.encode(id)))
        return PendingIntent.getBroadcast(
            ctx, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private companion object { const val TAG = "SendEngine" }
}
