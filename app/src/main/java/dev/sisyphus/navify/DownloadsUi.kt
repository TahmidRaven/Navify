package dev.sisyphus.navify

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** UI is independent of authentication; only complete entries can be selected for playback. */
@Composable
internal fun DownloadsScreen(state: OfflineState, play: (List<Song>, Int) -> Unit,
    pause: (String) -> Unit, retry: (String) -> Unit, remove: (String) -> Unit,
    removeCollection: (String) -> Unit, configure: (Boolean, Long) -> Unit) {
    var deleting by remember { mutableStateOf<OfflineEntry?>(null) }
    val ready = state.entries.filter { it.ready }
    LazyColumn(contentPadding = PaddingValues(horizontal = 22.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Your downloads", fontSize = 27.sp, fontWeight = FontWeight.Bold)
            Text("Play without Wi-Fi, Tailscale or your server.", color = Color(0xFF9BAAB0), fontSize = 13.sp)
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Wi-Fi / unmetered only", Modifier.weight(1f))
                Switch(state.wifiOnly, { configure(it, state.limitBytes) })
            }
            Text("${formatBytes(state.usedBytes)} used · ${formatBytes(state.limitBytes)} limit", fontSize = 12.sp, color = Color(0xFF9BAAB0))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(2L, 5L, 10L, 20L).forEach { gb ->
                    val bytes = gb * 1024 * 1024 * 1024
                    FilterChip(state.limitBytes == bytes, { configure(state.wifiOnly, bytes) }, label = { Text("$gb GB", fontSize = 12.sp) })
                }
            }
            Text("Raising the limit or changing networks: tap retry on waiting/failed tracks. Paused tracks stay paused. Downloads are kept on sign out; remove them here.",
                color = Color(0xFF9BAAB0), fontSize = 11.sp, lineHeight = 17.sp)
        }
        if (state.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        state.error?.let { message -> item { Text(message, color = Color(0xFF2BE3A7)) } }
        if (ready.isNotEmpty()) item {
            TextButton(onClick = { play(ready.map { it.track.song }, 0) }) {
                Icon(NavifyIcons.Play, null); Spacer(Modifier.width(8.dp)); Text("Play all downloaded · ${ready.size}")
            }
        }
        items(state.collections, key = { "collection-" + it.key }) { collection ->
            val tracks = collection.trackKeys.mapNotNull { key -> ready.find { it.track.key == key }?.track?.song }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(collection.title, fontWeight = FontWeight.Bold)
                    Text("${tracks.size} of ${collection.trackKeys.size} tracks downloaded · saved order", fontSize = 11.sp, color = Color(0xFF9BAAB0))
                    TextButton(onClick = { play(tracks, 0) }, enabled = tracks.isNotEmpty()) { Text("Play downloaded tracks") }
                }
                IconButton(onClick = { removeCollection(collection.key) }) { Icon(NavifyIcons.Close, "Remove saved collection; keep its tracks") }
            }
        }
        if (!state.loading && state.entries.isEmpty()) item {
            Text("Nothing downloaded yet", fontWeight = FontWeight.Bold)
            Text("Connect to your server, then use the download arrow on a song or Download collection on a playlist/album.", color = Color(0xFF9BAAB0))
        }
        items(state.entries, key = { it.track.key }) { entry ->
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable(enabled = entry.ready) {
                        play(ready.map { it.track.song }, ready.indexOf(entry).coerceAtLeast(0))
                    }.padding(vertical = 10.dp)) {
                        Text(entry.track.song.title, fontWeight = FontWeight.SemiBold)
                        Text(entry.track.song.artist, color = Color(0xFF9BAAB0), fontSize = 12.sp)
                        Text(entry.status + if (entry.active) " · ${entry.percent.toInt()}%" else "", fontSize = 11.sp,
                            color = if (entry.ready) Color(0xFF2BE3A7) else Color(0xFF9BAAB0))
                    }
                    if (entry.ready) IconButton(onClick = { play(listOf(entry.track.song), 0) }) { Icon(NavifyIcons.Play, "Play downloaded ${entry.track.song.title}") }
                    else IconButton(onClick = { if (entry.active) pause(entry.track.key) else retry(entry.track.key) }) {
                        Icon(if (entry.active) NavifyIcons.Pause else NavifyIcons.Refresh, if (entry.active) "Pause download" else "Retry download")
                    }
                    IconButton(onClick = { deleting = entry }) { Icon(NavifyIcons.Trash, "Remove download ${entry.track.song.title}") }
                }
                if (entry.active) LinearProgressIndicator(progress = { entry.percent / 100f }, modifier = Modifier.fillMaxWidth())
                HorizontalDivider(color = Color(0xFF27342F))
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
    deleting?.let { entry -> AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Remove download?") },
        text = { Text("Remove ${entry.track.song.title} from this phone only. Your server library is not changed.") },
        confirmButton = { TextButton(onClick = { remove(entry.track.key); deleting = null }) { Text("Remove") } },
        dismissButton = { TextButton(onClick = { deleting = null }) { Text("Keep") } }) }
}

internal fun formatBytes(bytes: Long): String = if (bytes >= 1024L * 1024 * 1024)
    String.format(java.util.Locale.ROOT, "%.1f GB", bytes / (1024.0 * 1024 * 1024))
else "${bytes / (1024 * 1024)} MB"
