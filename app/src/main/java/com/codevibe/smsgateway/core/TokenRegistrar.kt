package com.codevibe.smsgateway.core

import android.util.Log
import com.codevibe.smsgateway.data.ConfigStore
import com.codevibe.smsgateway.net.ApiProvider
import com.codevibe.smsgateway.net.RegisterRequest
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Registers the Firebase token with the server (first launch, every token refresh, and on retry). */
class TokenRegistrar(
    private val config: ConfigStore,
    private val apis: ApiProvider,
    private val status: StatusRepository,
) {
    suspend fun registerNow(): Boolean {
        val api = apis.api() ?: return false
        return try {
            val token = fetchToken()
            val resp = api.register(RegisterRequest(token))
            config.tokenRegistered = resp.isSuccessful
            status.update { it.copy(tokenRegistered = resp.isSuccessful) }
            if (!resp.isSuccessful) Log.w(TAG, "register failed: HTTP ${resp.code()}")
            resp.isSuccessful
        } catch (e: Exception) {
            // Includes Firebase not configured (no google-services.json) and network errors.
            Log.w(TAG, "register failed: ${e.javaClass.simpleName}: ${e.message}")
            config.tokenRegistered = false
            status.update { it.copy(tokenRegistered = false, lastError = "Push token: ${e.message}") }
            false
        }
    }

    private suspend fun fetchToken(): String = suspendCancellableCoroutine { cont ->
        FirebaseMessaging.getInstance().token.addOnCompleteListener { t ->
            if (t.isSuccessful) cont.resume(t.result) else cont.resumeWithException(t.exception ?: IllegalStateException("No token"))
        }
    }

    private companion object { const val TAG = "TokenRegistrar" }
}
