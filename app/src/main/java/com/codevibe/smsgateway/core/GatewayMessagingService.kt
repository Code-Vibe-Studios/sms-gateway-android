package com.codevibe.smsgateway.core

import com.codevibe.smsgateway.graph
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.launch

/** Receives the high-priority data push that carries only a message id. */
class GatewayMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        val g = applicationContext.graph
        g.config.tokenRegistered = false
        g.status.update { it.copy(tokenRegistered = false) }
        if (g.config.isPaired) g.scope.launch { g.registrar.registerNow() }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val g = applicationContext.graph
        if (!g.config.isPaired) return
        // Only the id is trusted from the push; everything else is fetched from the server.
        val id = message.data["messageId"]?.takeIf { it.isNotBlank() } ?: return
        ServiceStarter.start(applicationContext) // the push wakes us even if the service was stopped
        g.scope.launch { g.engine.handlePush(id) }
    }
}
