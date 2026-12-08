package dev.sisyphus.navify

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun ListeningReportingSettings(state: ListeningReportState, setEnabled: (Boolean) -> Unit,
    sync: () -> Unit, clear: () -> Unit) {
    var confirmClear by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Listening history", fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Report plays to Navidrome", Modifier.weight(1f), fontSize = 14.sp)
            Switch(state.enabled, setEnabled, modifier = Modifier.semantics { contentDescription = "Report plays to Navidrome" })
        }
        Text("Tracks 30 seconds or longer count after half the track or 4 minutes of actual playback. Pauses, buffering and seek jumps do not add listening time.",
            color = Color(0xFF9BAAB0), fontSize = 12.sp, lineHeight = 18.sp)
        Text("${state.pending} plays waiting to sync · ${state.submitted} reported from this phone", fontSize = 12.sp)
        if (!state.enabled) Text("Reporting paused. Queued plays are kept until enabled or cleared.", color = Color(0xFF9BAAB0), fontSize = 12.sp)
        state.message?.let { Text(it, color = Color(0xFF9BAAB0), fontSize = 12.sp) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = sync, enabled = state.enabled && state.pending > 0) { Text("Sync pending plays", fontSize = 12.sp) }
            TextButton(onClick = { confirmClear = true }, enabled = state.pending > 0) { Text("Clear pending", fontSize = 12.sp) }
        }
        Text("Offline listens keep their original timestamps. Sign in to their original server/account to sync. Uses your server's existing scrobbling settings; no external service is enabled by Navify.",
            color = Color(0xFF9BAAB0), fontSize = 11.sp, lineHeight = 17.sp)
    }
    if (confirmClear) AlertDialog(onDismissRequest = { confirmClear = false }, title = { Text("Clear queued plays?") },
        text = { Text("Remove only unsent listening records from this phone. Play counts already on Navidrome are not changed.") },
        confirmButton = { TextButton(onClick = { clear(); confirmClear = false }) { Text("Clear") } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Keep") } })
}
