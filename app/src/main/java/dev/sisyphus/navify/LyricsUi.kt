package dev.sisyphus.navify

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val LyricsSurface = Color(0xFF173D32)

@Composable
internal fun LyricsCard(state: LyricsState, positionMs: Long, expand: () -> Unit, retry: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(LyricsSurface).padding(18.dp)
        .testTag("lyrics-card")) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Lyrics", Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 18.sp)
            TextButton(onClick = expand, modifier = Modifier.semantics { contentDescription = "Expand lyrics" }) { Text("Expand ↗") }
        }
        when {
            state.loading -> {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 12.dp), color = MaterialTheme.colorScheme.primary)
                Text("Looking up lyrics…", fontSize = 14.sp, color = Color.White.copy(alpha = 0.7f))
            }
            state.message != null -> LyricsMessage(state.message, retry)
            state.lyrics == null -> Text("No lyrics found for this song.", color = Color.White.copy(alpha = 0.75f), modifier = Modifier.padding(vertical = 14.dp))
            else -> {
                val lyrics = state.lyrics
                val active = lyrics.activeLineAt(positionMs)
                val start = maxOf(0, active - 1)
                lyrics.lines.drop(start).take(3).forEachIndexed { index, line ->
                    Text(line.text.ifBlank { "♪" }, fontSize = 22.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 3.dp),
                        color = Color.White.copy(alpha = if (!lyrics.synced || start + index == active) 1f else 0.48f))
                }
                Text(if (lyrics.synced) "Synced · via Navidrome" else "Plain lyrics · via Navidrome",
                    fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(top = 12.dp))
            }
        }
    }
}

@Composable
private fun LyricsMessage(message: String, retry: () -> Unit) {
    Text(message, color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp, lineHeight = 20.sp)
    TextButton(onClick = retry) { Text("Retry lyrics") }
}

/** Line timing is supplied by the server; plain lyrics never pretend to be synchronized. */
@Composable
internal fun LyricsScreen(playback: PlaybackState, state: LyricsState, close: () -> Unit, seek: (Long) -> Unit,
    retry: () -> Unit, modifier: Modifier = Modifier, controls: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().background(LyricsSurface).navigationBarsPadding().padding(horizontal = 20.dp)
        .testTag("lyrics-screen")) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = close) { Icon(NavifyIcons.Back, "Back to player") }
            Column(Modifier.weight(1f)) {
                Text(playback.song?.title.orEmpty(), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(playback.song?.artist.orEmpty(), fontSize = 12.sp, color = Color.White.copy(alpha = 0.65f), maxLines = 1)
            }
        }
        val lyrics = state.lyrics
        val active = lyrics?.activeLineAt(playback.positionMs) ?: -1
        val list = rememberLazyListState()
        var following by rememberSaveable(state.songId) { mutableStateOf(true) }
        // A manual drag suspends following until the user explicitly resumes it.
        val dragging by list.interactionSource.collectIsDraggedAsState()
        LaunchedEffect(dragging) { if (dragging) following = false }
        LaunchedEffect(state.songId, active, following) {
            if (following && active >= 0 && lyrics != null) list.animateScrollToItem(maxOf(0, active - 1))
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 42.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Lyrics", Modifier.weight(1f), fontWeight = FontWeight.Bold)
            Text(when { state.loading -> "Loading…"; lyrics == null -> "Unavailable"; lyrics.synced -> "Synced · tap a line to seek"; else -> "Plain lyrics" },
                fontSize = 11.sp, color = Color.White.copy(alpha = 0.65f))
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.loading -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(Modifier.size(28.dp), color = MaterialTheme.colorScheme.primary)
                    Text("Looking up lyrics…", Modifier.padding(top = 16.dp))
                }
                state.message != null -> Column(Modifier.align(Alignment.Center)) { LyricsMessage(state.message, retry) }
                lyrics == null -> Text("No lyrics found for this song.", Modifier.align(Alignment.Center), color = Color.White.copy(alpha = 0.7f))
                else -> LazyColumn(state = list, modifier = Modifier.fillMaxSize().testTag("lyrics-lines"),
                    contentPadding = PaddingValues(top = 28.dp, bottom = 100.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
                    itemsIndexed(lyrics.lines, key = { index, _ -> index }) { index, line ->
                        Text(line.text.ifBlank { "♪" }, fontSize = 29.sp, lineHeight = 37.sp, fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = if (!lyrics.synced || index == active) 1f else if (index < active) 0.55f else 0.38f),
                            modifier = Modifier.fillMaxWidth().testTag("lyric-line-$index")
                                .semantics { selected = lyrics.synced && index == active }
                                .then(if (lyrics.synced && line.startMs != null) Modifier.clickable {
                                    following = true
                                    seek(if (playback.durationMs > 0) line.startMs.coerceIn(0, playback.durationMs) else line.startMs)
                                } else Modifier))
                    }
                }
            }
            if (lyrics != null && !state.loading && state.message == null) {
                Box(Modifier.fillMaxWidth().height(24.dp).align(Alignment.TopCenter)
                    .background(Brush.verticalGradient(listOf(LyricsSurface, Color.Transparent))))
            }
        }
        Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Via Navidrome", Modifier.weight(1f), fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f))
            if (lyrics?.synced == true) {
                if (following) Text("Following lyrics", fontSize = 11.sp, color = Color.White.copy(alpha = 0.65f))
                else TextButton(onClick = { following = true }) { Text("Follow lyrics") }
            }
        }
        var scrubbing by remember(state.songId) { mutableStateOf<Float?>(null) }
        NowPlayingSeekBar(scrubbing ?: playback.positionMs.toFloat(), { scrubbing = it },
            { scrubbing?.let { seek(it.toLong()) }; scrubbing = null }, 0f..playback.durationMs.coerceAtLeast(1).toFloat(), Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatDuration((scrubbing?.toLong() ?: playback.positionMs) / 1000), fontSize = 11.sp, color = Color.White.copy(alpha = 0.65f))
            Text(formatDuration(playback.durationMs / 1000), fontSize = 11.sp, color = Color.White.copy(alpha = 0.65f))
        }
        controls()
    }
}
