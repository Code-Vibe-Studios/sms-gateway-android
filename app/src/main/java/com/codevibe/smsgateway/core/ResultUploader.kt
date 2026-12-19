package com.codevibe.smsgateway.core

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.codevibe.smsgateway.data.PendingResult
import com.codevibe.smsgateway.data.ResultDao
import com.codevibe.smsgateway.graph
import com.codevibe.smsgateway.net.ApiProvider
import com.codevibe.smsgateway.net.ResultRequest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Results are written to the local database first, then sent. Anything that cannot be
 * delivered stays stored and is retried with growing delays (WorkManager exponential backoff).
 */
class ResultUploader(
    private val ctx: Context,
    private val apis: ApiProvider,
    private val dao: ResultDao,
) {
    private val mutex = Mutex()

    suspend fun enqueue(messageId: String, status: String, reason: String?, at: Long) {
        dao.insert(PendingResult(messageId = messageId, status = status, reason = reason, at = at))
        if (!flush()) scheduleRetry()
    }

    /** Sends stored results in order. Returns true when nothing is left waiting. */
    suspend fun flush(): Boolean = mutex.withLock {
        val api = apis.api() ?: return true
        for (r in dao.all()) {
            try {
                val resp = api.result(r.messageId, ResultRequest(r.status, r.reason, r.at))
                val code = resp.code()
                val keep = !resp.isSuccessful && (code >= 500 || code == 401 || code == 403 || code == 408 || code == 429)
                if (keep) return false
                dao.delete(r.id) // delivered, or permanently rejected (e.g. 404/409): no point retrying
            } catch (e: IOException) {
                return false
            }
        }
        true
    }

    fun scheduleRetry() {
        val req = OneTimeWorkRequestBuilder<ResultUploadWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("result-upload", ExistingWorkPolicy.KEEP, req)
    }
}

class ResultUploadWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ok = try { applicationContext.graph.uploader.flush() } catch (e: Exception) {
            Log.w("ResultUploadWorker", "flush failed: ${e.javaClass.simpleName}")
            false
        }
        return if (ok) Result.success() else Result.retry()
    }
}
