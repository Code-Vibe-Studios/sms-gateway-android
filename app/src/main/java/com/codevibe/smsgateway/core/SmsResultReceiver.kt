package com.codevibe.smsgateway.core

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.SmsManager
import com.codevibe.smsgateway.data.Status
import com.codevibe.smsgateway.graph
import kotlinx.coroutines.launch

/** Receives the "sent" and "delivered" callbacks from Android's SMS manager. */
class SmsResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.data?.lastPathSegment ?: return
        val code = resultCode
        val action = intent.action
        val g = context.applicationContext.graph
        val pending = goAsync()
        g.scope.launch {
            try {
                when (action) {
                    ACTION_SENT ->
                        if (code == Activity.RESULT_OK) g.engine.finish(id, Status.SENT, null)
                        else g.engine.finish(id, Status.FAILED, sentFailureReason(code))
                    ACTION_DELIVERED ->
                        if (code == Activity.RESULT_OK) g.engine.finish(id, Status.DELIVERED, null)
                        else g.engine.finish(id, Status.FAILED, "DELIVERY_FAILED")
                }
            } finally {
                pending.finish()
            }
        }
    }

    private fun sentFailureReason(code: Int) = when (code) {
        SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "GENERIC_FAILURE"
        SmsManager.RESULT_ERROR_NO_SERVICE -> "NO_SERVICE"
        SmsManager.RESULT_ERROR_NULL_PDU -> "NULL_PDU"
        SmsManager.RESULT_ERROR_RADIO_OFF -> "RADIO_OFF"
        else -> "ERROR_$code"
    }

    companion object {
        const val ACTION_SENT = "com.codevibe.smsgateway.SMS_SENT"
        const val ACTION_DELIVERED = "com.codevibe.smsgateway.SMS_DELIVERED"
    }
}
