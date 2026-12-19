package com.codevibe.smsgateway.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.codevibe.smsgateway.core.ServiceStarter
import com.codevibe.smsgateway.core.Watchdog
import com.codevibe.smsgateway.graph
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(modifier: Modifier = Modifier, onRepair: () -> Unit, onUnpaired: () -> Unit) {
    val ctx = LocalContext.current
    val g = ctx.graph
    val scope = rememberCoroutineScope()

    var simId by remember { mutableIntStateOf(g.config.simSubscriptionId) }
    var heartbeat by remember { mutableStateOf(g.config.heartbeatSeconds.toString()) }
    var cap by remember { mutableStateOf(g.config.sendCap.toString()) }
    var saved by remember { mutableStateOf(false) }
    var confirmUnpair by remember { mutableStateOf(false) }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall)

        SectionTitle("Which SIM sends")
        SimPicker(selected = simId, refresh = 0) { simId = it; saved = false }

        SectionTitle("Heartbeat and send cap")
        OutlinedTextField(
            heartbeat, { heartbeat = it.filter(Char::isDigit); saved = false },
            label = { Text("Heartbeat interval (seconds, 15–600)") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            cap, { cap = it.filter(Char::isDigit); saved = false },
            label = { Text("Max messages per 30 minutes (1–500)") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
        )
        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                g.config.simSubscriptionId = simId
                heartbeat.toIntOrNull()?.let { g.config.heartbeatSeconds = it }
                cap.toIntOrNull()?.let { g.config.sendCap = it }
                heartbeat = g.config.heartbeatSeconds.toString()
                cap = g.config.sendCap.toString()
                saved = true
            },
        ) { Text(if (saved) "Saved" else "Save") }

        SectionTitle("Pairing")
        Text("Server: ${g.config.serverUrl}\nDevice id: ${g.config.deviceId}", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = onRepair, modifier = Modifier.fillMaxWidth()) { Text("Re-pair") }
        OutlinedButton(onClick = { confirmUnpair = true }, modifier = Modifier.fillMaxWidth()) { Text("Unpair") }
    }

    if (confirmUnpair) {
        AlertDialog(
            onDismissRequest = { confirmUnpair = false },
            title = { Text("Unpair this phone?") },
            text = { Text("The service stops and the saved server address, device id and secret are erased. No messages will be sent until it is set up again.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmUnpair = false
                    scope.launch {
                        ServiceStarter.stop(ctx)
                        Watchdog.cancel(ctx)
                        g.config.clear()
                        g.db.jobs().clear()
                        g.db.results().clear()
                        g.status.reset()
                        onUnpaired()
                    }
                }) { Text("Unpair") }
            },
            dismissButton = { TextButton(onClick = { confirmUnpair = false }) { Text("Cancel") } },
        )
    }
}
