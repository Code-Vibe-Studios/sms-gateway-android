package com.codevibe.smsgateway.ui

import android.Manifest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codevibe.smsgateway.core.DeviceSnapshot
import com.codevibe.smsgateway.core.ServiceStarter
import com.codevibe.smsgateway.core.has
import com.codevibe.smsgateway.graph
import kotlinx.coroutines.delay
import java.util.Calendar

@Composable
fun StatusScreen(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val g = ctx.graph
    val st by g.status.state.collectAsState()

    val startOfDay = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val sentToday by g.db.jobs().observeSentSince(startOfDay).collectAsState(initial = 0)

    // Battery, SIM and clock are polled while the screen is open.
    val snap by produceState(g.device.snapshot()) {
        while (true) { value = g.device.snapshot(); delay(5_000) }
    }
    val now by produceState(System.currentTimeMillis()) {
        while (true) { value = System.currentTimeMillis(); delay(5_000) }
    }

    val problems = buildList {
        if (!st.serviceRunning) add("The gateway service is stopped.")
        if (!ctx.has(Manifest.permission.SEND_SMS)) add("SMS permission is missing.")
        if (!snap.charging) add("The phone is not charging.")
        if (snap.battery in 0..19) add("Battery is low (${snap.battery}%).")
        if (snap.simState != "READY") add("SIM is missing or locked (${snap.simState.lowercase()}).")
        if (st.serverReachable == false) add("The server is unreachable.")
        else st.lastError?.let { add("Server problem: $it") }
        if (!st.tokenRegistered) add("Push token is not registered with the server.")
        val last = st.lastHeartbeatAt
        if (st.serviceRunning && last != null && now - last > g.config.heartbeatSeconds * 3_000L) {
            add("No heartbeat accepted for over ${(now - last) / 60_000} min.")
        }
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Status", style = MaterialTheme.typography.headlineSmall)
        if (problems.isEmpty()) {
            Text("Everything looks healthy.", color = Color(0xFF2E7D32), style = MaterialTheme.typography.titleMedium)
        } else {
            problems.forEach { Text("⚠ $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleSmall) }
        }
        if (!st.serviceRunning) Button(onClick = { ServiceStarter.start(ctx) }) { Text("Start service") }

        SectionTitle("Details")
        Line("Service", if (st.serviceRunning) "Running" else "Stopped")
        Line("Server", when (st.serverReachable) { true -> "Reachable"; false -> "Unreachable"; null -> "Not checked yet" })
        Line("Push token", if (st.tokenRegistered) "Registered" else "Not registered")
        Line("Last heartbeat", st.lastHeartbeatAt?.let { formatTime(it) } ?: "None yet")
        Line("Battery", batteryText(snap))
        Line("SIM", snap.simState)
        Line("Messages sent today", sentToday.toString())
    }
}

private fun batteryText(s: DeviceSnapshot) =
    (if (s.battery >= 0) "${s.battery}%" else "unknown") + if (s.charging) ", charging" else ", not charging"

@Composable
private fun Line(label: String, value: String) {
    Text(buildString { append(label); append(": "); append(value) })
}
