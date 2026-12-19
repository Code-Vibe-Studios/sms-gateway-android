package com.codevibe.smsgateway.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.codevibe.smsgateway.core.ServiceStarter
import com.codevibe.smsgateway.core.Validators
import com.codevibe.smsgateway.core.Watchdog
import com.codevibe.smsgateway.core.has
import com.codevibe.smsgateway.graph
import com.codevibe.smsgateway.net.AppJson
import com.codevibe.smsgateway.net.PairingPayload
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.launch

@Composable
fun SetupScreen(onDone: () -> Unit, onCancel: (() -> Unit)?) {
    val ctx = LocalContext.current
    val g = ctx.graph
    val scope = rememberCoroutineScope()

    var server by remember { mutableStateOf(g.config.serverUrl ?: "https://") }
    var deviceId by remember { mutableStateOf(g.config.deviceId ?: "") }
    var secret by remember { mutableStateOf(g.config.deviceSecret ?: "") }
    var simId by remember { mutableIntStateOf(g.config.simSubscriptionId) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    // Re-check permission / battery state whenever the user comes back from a system screen.
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    val smsOk = remember(tick) { ctx.has(Manifest.permission.SEND_SMS) }
    val phoneOk = remember(tick) { ctx.has(Manifest.permission.READ_PHONE_STATE) }
    val notifOk = remember(tick) { Build.VERSION.SDK_INT < 33 || ctx.has(Manifest.permission.POST_NOTIFICATIONS) }
    val batteryOk = remember(tick) {
        ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
    }
    val detailsOk = server.length > "https://".length && deviceId.isNotBlank() && secret.isNotBlank()

    fun scanQr() {
        val opts = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        GmsBarcodeScanning.getClient(ctx, opts).startScan()
            .addOnSuccessListener { code ->
                try {
                    val p = AppJson.decodeFromString<PairingPayload>(code.rawValue.orEmpty())
                    server = p.server; deviceId = p.deviceId; secret = p.secret; error = null
                } catch (e: Exception) {
                    error = "That QR code is not a gateway pairing code."
                }
            }
            .addOnFailureListener { error = "Could not scan: ${it.message}" }
    }

    Scaffold { inner ->
        Column(
            Modifier.padding(inner).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Set up this gateway phone", style = MaterialTheme.typography.headlineSmall)
            Text("Create the device on the admin page, then enter its details here or scan its QR code.")

            OutlinedButton(onClick = ::scanQr, modifier = Modifier.fillMaxWidth()) { Text("Scan pairing QR code") }
            OutlinedTextField(
                server, { server = it }, label = { Text("Server address (https://…)") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
            OutlinedTextField(deviceId, { deviceId = it }, label = { Text("Device id") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                secret, { secret = it }, label = { Text("Device secret") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
            )

            SectionTitle("Permissions and battery")
            StepRow("SMS permission (required)", smsOk) {
                permLauncher.launch(arrayOf(Manifest.permission.SEND_SMS))
            }
            StepRow("Phone state (lists SIMs, reports SIM state)", phoneOk) {
                permLauncher.launch(arrayOf(Manifest.permission.READ_PHONE_STATE))
            }
            StepRow("Notifications (service notification)", notifOk) {
                if (Build.VERSION.SDK_INT >= 33) permLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            }
            StepRow("Ignore battery optimisation", batteryOk) {
                ctx.startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")),
                )
            }

            SectionTitle("Which SIM sends")
            SimPicker(selected = simId, refresh = tick) { simId = it }

            Text(
                "Also: keep the phone plugged in, keep data or Wi-Fi on, and on Xiaomi, Oppo, Vivo or Samsung " +
                    "set this app to unrestricted battery use and allow auto-start in the system settings.",
                style = MaterialTheme.typography.bodySmall,
            )

            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Button(
                enabled = detailsOk && smsOk && !busy,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val url = Validators.normalizeServerUrl(server)
                    if (url == null) {
                        error = "The server address must be a valid https:// address."
                        return@Button
                    }
                    error = null
                    busy = true
                    g.config.serverUrl = url
                    g.config.deviceId = deviceId.trim()
                    g.config.deviceSecret = secret.trim()
                    g.config.simSubscriptionId = simId
                    g.config.tokenRegistered = false
                    scope.launch {
                        g.registrar.registerNow() // if it fails, the service keeps retrying; Status shows why
                        ServiceStarter.start(ctx)
                        Watchdog.schedule(ctx)
                        busy = false
                        onDone()
                    }
                },
            ) { Text(if (busy) "Setting up…" else "Finish setup and start") }

            onCancel?.let { OutlinedButton(onClick = it, modifier = Modifier.fillMaxWidth()) { Text("Cancel") } }
        }
    }
}

@Composable
private fun StepRow(label: String, done: Boolean, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text((if (done) "✓  " else "○  ") + label, modifier = Modifier.weight(1f))
        if (!done) OutlinedButton(onClick = onFix) { Text("Allow") }
    }
}
