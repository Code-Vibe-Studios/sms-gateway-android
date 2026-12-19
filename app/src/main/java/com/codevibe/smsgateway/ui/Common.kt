package com.codevibe.smsgateway.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codevibe.smsgateway.graph
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatTime(ms: Long): String = SimpleDateFormat("d MMM HH:mm:ss", Locale.getDefault()).format(Date(ms))

@Composable
fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
}

/** Lets the owner pick which SIM sends. [refresh] changes re-read the SIM list (e.g. after a permission grant). */
@Composable
fun SimPicker(selected: Int, refresh: Int, onSelect: (Int) -> Unit) {
    val g = LocalContext.current.graph
    val subs = androidx.compose.runtime.remember(refresh) { g.sim.activeSubscriptions() }
    Column {
        SimRow("Phone's default SIM", selected == -1) { onSelect(-1) }
        subs.forEach { s ->
            SimRow("SIM ${s.simSlotIndex + 1}: ${s.carrierName}", selected == s.subscriptionId) { onSelect(s.subscriptionId) }
        }
        if (subs.isEmpty()) {
            Text(
                "Grant the phone permission to list SIMs (dual-SIM phones).",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun SimRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label)
    }
}
