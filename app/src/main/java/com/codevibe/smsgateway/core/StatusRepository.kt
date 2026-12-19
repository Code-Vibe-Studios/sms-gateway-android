package com.codevibe.smsgateway.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class GatewayStatus(
    val serviceRunning: Boolean = false,
    /** null = not tried yet. */
    val serverReachable: Boolean? = null,
    val tokenRegistered: Boolean = false,
    val lastHeartbeatAt: Long? = null,
    val lastError: String? = null,
)

class StatusRepository {
    private val _state = MutableStateFlow(GatewayStatus())
    val state: StateFlow<GatewayStatus> = _state.asStateFlow()

    fun update(f: (GatewayStatus) -> GatewayStatus) = _state.update(f)
    fun reset() { _state.value = GatewayStatus() }
}
