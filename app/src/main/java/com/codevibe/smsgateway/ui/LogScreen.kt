package com.codevibe.smsgateway.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codevibe.smsgateway.core.Validators
import com.codevibe.smsgateway.graph

@Composable
fun LogScreen(modifier: Modifier = Modifier) {
    val g = LocalContext.current.graph
    val rows by g.db.jobs().observeRecent().collectAsState(initial = emptyList())
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text("Log (last 200 jobs)", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(vertical = 16.dp))
        if (rows.isEmpty()) Text("No messages yet.")
        LazyColumn {
            items(rows, key = { it.messageId }) { r ->
                Column(Modifier.padding(vertical = 8.dp)) {
                    Text("${Validators.mask(r.last4)}  ·  ${r.status}" + (r.reason?.let { "  ($it)" } ?: ""))
                    Text(
                        formatTime(r.createdAt) + "  ·  " + r.messageId,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                HorizontalDivider()
            }
        }
    }
}
