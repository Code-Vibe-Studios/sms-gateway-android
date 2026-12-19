package com.codevibe.smsgateway.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.codevibe.smsgateway.graph

@Composable
fun AppRoot() {
    val g = LocalContext.current.graph
    var paired by remember { mutableStateOf(g.config.isPaired) }
    var repairing by remember { mutableStateOf(false) }

    if (!paired || repairing) {
        SetupScreen(
            onDone = { paired = true; repairing = false },
            onCancel = if (repairing) ({ repairing = false }) else null,
        )
    } else {
        MainTabs(onRepair = { repairing = true }, onUnpaired = { paired = false })
    }
}

@Composable
private fun MainTabs(onRepair: () -> Unit, onUnpaired: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val titles = listOf("Status", "Log", "Settings")
    Scaffold(
        bottomBar = {
            NavigationBar {
                titles.forEachIndexed { i, t ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = {}, label = { Text(t) })
                }
            }
        },
    ) { inner ->
        val m = Modifier.padding(inner)
        when (tab) {
            0 -> StatusScreen(m)
            1 -> LogScreen(m)
            else -> SettingsScreen(m, onRepair = onRepair, onUnpaired = onUnpaired)
        }
    }
}
