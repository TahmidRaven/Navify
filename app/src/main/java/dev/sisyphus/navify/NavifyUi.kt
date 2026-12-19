@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.sisyphus.navify

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import android.os.Build
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private val Ink = Color(0xFF0B0F12)
private val Surface = Color(0xFF151D22)
private val Mint = Color(0xFF2BE3A7)
private val Muted = Color(0xFF9BAAB0)
// Only the expanded Now Playing sheet is translucent; other screens stay opaque.
internal val NowPlayingSheetColor = Color(0xE0091112)
internal val NowPlayingPlayButtonColor = Color.White
internal val NavifyColors = darkColorScheme(primary = Mint, onPrimary = Ink, background = Ink,
    onBackground = Color.White, surface = Surface, onSurface = Color.White,
    surfaceVariant = Color(0xFF202C32), onSurfaceVariant = Muted, secondary = Color(0xFF9EA9FF))

@UnstableApi
@Composable
fun NavifyApp(onPlaybackRequested: () -> Unit = {}, model: MusicViewModel = viewModel(), openDownloadsRequest: Int = 0) {
    val library by model.library.collectAsStateWithLifecycle()
    val playback by model.playback.collectAsStateWithLifecycle()
    val offline by model.offline.collectAsStateWithLifecycle()
    val updates by model.updateState.collectAsStateWithLifecycle()
    var showUpdates by rememberSaveable { mutableStateOf(false) }
    var standaloneDownloads by rememberSaveable { mutableStateOf(false) }
    val requestNotifications by rememberUpdatedState(onPlaybackRequested)
    LaunchedEffect(model) { model.downloadEvents.collect { requestNotifications() } }
    LaunchedEffect(openDownloadsRequest) { if (openDownloadsRequest > 0) standaloneDownloads = true }
    LaunchedEffect(offline.loading) {
        if (!offline.loading && offline.entries.any { it.ready } && library.account == null) standaloneDownloads = true
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, model) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) { model.tickPosition(); delay(500) }
        }
    }
    MaterialTheme(colorScheme = NavifyColors) {
        androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = Ink) {
            Column {
                updates.release?.let { AppUpdateNotice(it.version) { showUpdates = true } }
                Box(Modifier.weight(1f)) {
                    if (standaloneDownloads) OfflineLibraryScreen(library, playback, offline, model, onPlaybackRequested) { standaloneDownloads = false }
                    else if (library.account == null) LoginScreen(library, model::connect, model::retrySavedLogin, model::logout,
                        onDownloads = { standaloneDownloads = true }, downloadedCount = offline.entries.count { it.ready },
                        onUpdates = { showUpdates = true })
                    else LibraryApp(library, playback, model, onPlaybackRequested)
                }
            }
            if (showUpdates) ModalBottomSheet(onDismissRequest = { showUpdates = false }, containerColor = Surface) {
                Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(24.dp)) {
                    AppUpdateSection(updates, model.appUpdates)
                }
            }
        }
    }
}

@Composable
internal fun LoginScreen(state: LibraryState, connect: (Account, Boolean) -> Unit, retrySaved: (String?) -> Unit,
    changeAccount: () -> Unit, homePreset: String = BuildConfig.HOME_SERVER, tailscalePreset: String = BuildConfig.TAILSCALE_SERVER,
    onDownloads: (() -> Unit)? = null, downloadedCount: Int = 0, onUpdates: (() -> Unit)? = null) {
    var server by rememberSaveable { mutableStateOf(tailscalePreset.ifBlank { homePreset }) }
    var username by rememberSaveable { mutableStateOf("") }
    // Deliberately not rememberSaveable: passwords must not enter Android saved-state bundles.
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var trustedNetwork by rememberSaveable { mutableStateOf(false) }
    var rememberLogin by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.savedLoginServer) {
        if (state.savedLoginServer.isNotBlank()) { server = state.savedLoginServer; trustedNetwork = false }
    }
    val insecure = isCleartextServer(server)
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Spacer(Modifier.height(24.dp))
        Image(painterResource(R.drawable.navify_logo), "Navify app icon",
            Modifier.size(72.dp).clip(RoundedCornerShape(24.dp)))
        Text("Navify", fontSize = 44.sp, fontWeight = FontWeight.Black, letterSpacing = (-1.5).sp)
        Text("Your server.\nYour soundtrack.", fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold)
        Text("“Look within. Within is the fountain of good.”", color = Muted, lineHeight = 23.sp)
        Text("— Marcus Aurelius · Meditations 7.59", color = Muted, fontSize = 12.sp)
        if (onDownloads != null) OutlinedButton(onClick = onDownloads, modifier = Modifier.fillMaxWidth()) {
            Icon(NavifyIcons.Download, null); Spacer(Modifier.width(8.dp)); Text("Downloads · $downloadedCount ready offline")
        }
        if (onUpdates != null) TextButton(onClick = onUpdates) { Text("App updates", fontSize = 12.sp) }
        if (state.savedLoginAvailable) {
            Text("Your encrypted login is saved", fontWeight = FontWeight.Bold)
            Text(state.savedLoginLabel, color = Muted, fontSize = 13.sp)
            Text("Connect to Wi-Fi or turn on Tailscale, then try again. You don't need to re-enter your password.", color = Muted, fontSize = 13.sp, lineHeight = 20.sp)
            ServerPresetButtons(homePreset, tailscalePreset, !state.connecting) { server = it; trustedNetwork = false }
            if (server != state.savedLoginServer) {
                Text("Connect saved login to: $server", color = Muted, fontSize = 12.sp)
                if (insecure) TrustedHttpConsent(trustedNetwork) { trustedNetwork = it }
            }
            state.error?.let { ErrorCard(it) }
            Button(onClick = { retrySaved(server) },
                enabled = !state.connecting && (server == state.savedLoginServer || !insecure || trustedNetwork),
                modifier = Modifier.fillMaxWidth().height(54.dp)) {
                if (state.connecting) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                else Text("Retry saved connection")
            }
            OutlinedButton(onClick = changeAccount, enabled = !state.connecting, modifier = Modifier.fillMaxWidth()) { Text("Remove saved login / use another account") }
            return@Column
        }
        ServerPresetButtons(homePreset, tailscalePreset, !state.connecting) { server = it; trustedNetwork = false }
        OutlinedTextField(server, { server = it; trustedNetwork = false }, Modifier.fillMaxWidth(), label = { Text("Navidrome server") },
            placeholder = { Text("http://192.168.0.100:4533") }, enabled = !state.connecting,
            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), shape = RoundedCornerShape(16.dp))
        OutlinedTextField(username, { username = it }, Modifier.fillMaxWidth(), label = { Text("Username") },
            singleLine = true, shape = RoundedCornerShape(16.dp))
        OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Password") }, singleLine = true,
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), shape = RoundedCornerShape(16.dp),
            trailingIcon = { IconButton(onClick = { visible = !visible }) { Icon(if (visible) NavifyIcons.EyeOff else NavifyIcons.Eye, if (visible) "Hide password" else "Show password") } })
        if (insecure) TrustedHttpConsent(trustedNetwork) { trustedNetwork = it }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Save login on this phone", fontWeight = FontWeight.SemiBold)
                Text("Encrypted with Android Keystore", color = Muted, fontSize = 12.sp)
            }
            Switch(checked = rememberLogin, onCheckedChange = { rememberLogin = it }, enabled = !state.connecting,
                modifier = Modifier.semantics { contentDescription = "Save login on this phone" })
        }
        state.error?.let { ErrorCard(it) }
        Button(onClick = { connect(Account(server, username, password), rememberLogin) },
            enabled = !state.connecting && server.isNotBlank() && username.isNotBlank() && password.isNotBlank() && (!insecure || trustedNetwork),
            modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(18.dp)) {
            if (state.connecting) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            else Text("Connect to my music", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        Text(if (rememberLogin) "Your encrypted login will reconnect on launch. No account with Navify, ads, or tracking."
            else "Session only. Your login will not be saved; sign in again after the app process ends.",
            color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun ServerPresetButtons(home: String, tailscale: String, enabled: Boolean, select: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AssistChip(onClick = { select(tailscale) }, enabled = enabled && tailscale.isNotBlank(), label = { Text("Tailscale") },
            leadingIcon = { Icon(NavifyIcons.Cloud, null, Modifier.size(16.dp)) })
        AssistChip(onClick = { select(home) }, enabled = enabled && home.isNotBlank(), label = { Text("Home Wi-Fi") },
            leadingIcon = { Icon(NavifyIcons.Wifi, null, Modifier.size(16.dp)) })
    }
}

@Composable
private fun TrustedHttpConsent(checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Checkbox(checked, change, modifier = Modifier.semantics { contentDescription = "Trust this HTTP network" })
        Text("This HTTP address is on my trusted LAN or Tailscale VPN. HTTP itself is not encrypted.",
            Modifier.padding(top = 10.dp), fontSize = 12.sp, color = Muted)
    }
}

@UnstableApi
@Composable
private fun LibraryApp(state: LibraryState, playback: PlaybackState, model: MusicViewModel, playbackRequested: () -> Unit) {
    val offline by model.offline.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf("home") }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    var showQueue by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val details = state.selectedPlaylist != null || state.selectedAlbum != null
    LaunchedEffect(state.error) { state.error?.let { snackbar.showSnackbar(it); model.clearError() } }
    BackHandler(enabled = details && !showPlayer && !showQueue && !showSettings) { model.closeDetails() }
    val play: (List<Song>, Int, Boolean) -> Unit = { songs, index, shuffle ->
        if (songs.isNotEmpty()) showPlayer = true
        playbackRequested(); model.play(songs, index, shuffle)
    }
    Scaffold(modifier = nowPlayingBackdropModifier(showPlayer && playback.song != null)
        .then(if (showPlayer && playback.song != null) Modifier.clearAndSetSemantics {} else Modifier),
        containerColor = Ink, snackbarHost = { SnackbarHost(snackbar) }, bottomBar = {
        Column {
            if (playback.song != null) MiniPlayer(playback, model.songCover(playback.song), { showPlayer = true }, model::togglePlay, model::next, model::seekBy)
            NavigationBar(containerColor = Ink, tonalElevation = 0.dp) {
                listOf(Triple("home", "Home", NavifyIcons.Home), Triple("search", "Search", NavifyIcons.Search),
                    Triple("library", "Library", NavifyIcons.Library), Triple("downloads", "Downloads", NavifyIcons.Download)).forEach { (id, label, icon) ->
                    NavigationBarItem(selected = tab == id, onClick = { tab = id; model.closeDetails() },
                        icon = { Icon(icon, label) }, label = { Text(label) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = Color(0xFF19382F), selectedIconColor = Mint, selectedTextColor = Mint))
                }
            }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (tab == "downloads") DownloadsScreen(offline, { songs, index -> play(songs, index, false) },
                model.offlineStore::pause, model.offlineStore::retry, model::removeDownload,
                model.offlineStore::removeCollection, { wifi, limit -> model.offlineStore.configure(wifi, limit) })
            else if (details) DetailPage(state, playback, model, play)
            else {
                Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("NAVIFY", color = Mint, letterSpacing = 3.sp, fontSize = 12.sp, fontWeight = FontWeight.Black)
                        Text(when (tab) { "search" -> "Find your sound"; "library" -> "Your library"; else -> "Made for your ears" },
                            fontSize = 27.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp)
                    }
                    IconButton(onClick = { showSettings = true }) { Icon(NavifyIcons.Settings, "Settings", tint = Muted) }
                }
                if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Mint)
                when (tab) {
                    "home" -> HomePage(state, model) { playbackRequested(); model.playMix() }
                    "search" -> SearchPage(state, playback, model, play)
                    else -> LibraryPage(state, playback, model, play)
                }
            }
        }
    }
    PlayerSheet(playbackForPlayer(playback), state, model, visible = showPlayer && playback.song != null, onDismiss = { showPlayer = false },
        onQueue = { showPlayer = false; showQueue = true })
    if (showQueue) QueueSheet(playback, model, onDismiss = { showQueue = false })
    if (showSettings) SettingsSheet(state, model, onDismiss = { showSettings = false })
}

@UnstableApi
@Composable
private fun OfflineLibraryScreen(library: LibraryState, playback: PlaybackState, offline: OfflineState,
    model: MusicViewModel, playbackRequested: () -> Unit, exit: () -> Unit) {
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    var showQueue by rememberSaveable { mutableStateOf(false) }
    var showListening by rememberSaveable { mutableStateOf(false) }
    val listening by model.listeningState.collectAsStateWithLifecycle()
    val updates by model.updateState.collectAsStateWithLifecycle()
    BackHandler(!showPlayer && !showQueue && !showListening, exit)
    Scaffold(modifier = nowPlayingBackdropModifier(showPlayer && playback.song != null)
        .then(if (showPlayer && playback.song != null) Modifier.clearAndSetSemantics {} else Modifier), containerColor = Ink, bottomBar = {
        if (playback.song != null) MiniPlayer(playback, model.songCover(playback.song), { showPlayer = true }, model::togglePlay, model::next, model::seekBy)
    }) { padding ->
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(padding)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = exit, modifier = Modifier.weight(1f)) { Icon(NavifyIcons.Back, null); Spacer(Modifier.width(8.dp)); Text(if (library.account == null) "Connect to server" else "Back to library") }
                IconButton(onClick = { showListening = true }) { Icon(NavifyIcons.Settings, "Offline settings") }
            }
            playback.error?.let { Text(it, color = Mint, modifier = Modifier.padding(horizontal = 22.dp)) }
            DownloadsScreen(offline, { songs, index -> if (songs.isNotEmpty()) showPlayer = true; playbackRequested(); model.play(songs, index) },
                model.offlineStore::pause, model.offlineStore::retry, model::removeDownload,
                model.offlineStore::removeCollection, { wifi, limit -> model.offlineStore.configure(wifi, limit) })
        }
    }
    PlayerSheet(playbackForPlayer(playback), library, model, visible = showPlayer && playback.song != null, { showPlayer = false }) { showPlayer = false; showQueue = true }
    if (showQueue) QueueSheet(playback, model) { showQueue = false }
    if (showListening) ModalBottomSheet(onDismissRequest = { showListening = false }, containerColor = Surface) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(24.dp)) {
            ListeningReportingSettings(listening, model.listeningReports::setEnabled, model.listeningReports::requestSync, model.listeningReports::clearPending)
            HorizontalDivider(Modifier.padding(vertical = 20.dp), color = Color(0xFF2B383F))
            AppUpdateSection(updates, model.appUpdates)
        }
    }
}

@UnstableApi
@Composable
private fun HomePage(state: LibraryState, model: MusicViewModel, mix: () -> Unit) {
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        item {
            Column(Modifier.padding(horizontal = 22.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF174A3C), Color(0xFF192B3B)))).padding(22.dp)) {
                Text("NO ALGORITHMS. JUST YOU.", color = Mint, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                Spacer(Modifier.height(10.dp))
                Text("Let your library\ntake the lead.", fontSize = 30.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp)
                Spacer(Modifier.height(16.dp))
                FilledTonalButton(onClick = mix, colors = ButtonDefaults.filledTonalButtonColors(containerColor = Mint, contentColor = Ink)) {
                    Icon(NavifyIcons.Shuffle, null, Modifier.size(19.dp)); Spacer(Modifier.width(8.dp)); Text("Play a quick mix", fontWeight = FontWeight.Bold)
                }
            }
        }
        item { SectionTitle("Your playlists", "${state.playlists.size} collections, straight from Navidrome") }
        if (state.playlists.isEmpty() && !state.loading) item { EmptyMessage("No playlists yet", "Import an M3U into Navidrome, then refresh your library.") }
        items(state.playlists.chunked(2), key = { it.joinToString { p -> p.id } }) { pair ->
            Row(Modifier.padding(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                pair.forEach { playlist -> PlaylistCard(playlist, model.cover(playlist.coverArt), Modifier.weight(1f)) { model.openPlaylist(playlist) } }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (state.albums.isNotEmpty()) {
            item { SectionTitle("Fresh on your server", "Recently added albums") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(state.albums, key = { it.id }) { album ->
                        Column(Modifier.width(144.dp).clickable { model.openAlbum(album) }) {
                            Cover(model.cover(album.coverArt), album.name, Modifier.fillMaxWidth().aspectRatio(1f), radius = 16)
                            Text(album.name, Modifier.padding(top = 8.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                            Text(album.artist, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        item { TextButton(onClick = model::refresh, modifier = Modifier.padding(horizontal = 14.dp)) { Icon(NavifyIcons.Refresh, null); Spacer(Modifier.width(8.dp)); Text("Refresh library") } }
    }
}

@Composable
private fun PlaylistCard(playlist: MusicPlaylist, cover: String?, modifier: Modifier = Modifier, open: () -> Unit) {
    Column(modifier.clickable(onClick = open)) {
        Cover(cover, playlist.name, Modifier.fillMaxWidth().aspectRatio(1f), radius = 18)
        Text(playlist.name, Modifier.padding(top = 10.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text("${playlist.count} songs", color = Muted, fontSize = 12.sp)
    }
}

@UnstableApi
@Composable
private fun SearchPage(state: LibraryState, playback: PlaybackState, model: MusicViewModel, play: (List<Song>, Int, Boolean) -> Unit) {
    Column {
        OutlinedTextField(state.searchQuery, model::search, Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp),
            singleLine = true, placeholder = { Text("Songs, artists, albums…") }, shape = RoundedCornerShape(18.dp),
            leadingIcon = { Icon(NavifyIcons.Search, null) },
            trailingIcon = { if (state.searchQuery.isNotEmpty()) IconButton(onClick = { model.search("") }) { Icon(NavifyIcons.Close, "Clear search") } })
        if (state.searching) LoadingMessage()
        else if (state.searchQuery.isBlank()) EmptyMessage("Your music, one search away", "Search the tracks on your own Navidrome server.", NavifyIcons.Search)
        else if (state.searchResults.isEmpty()) EmptyMessage("No matching songs", "Try a shorter title or an artist's name.")
        else SongList(state.searchResults, playback, model) { index -> play(state.searchResults, index, false) }
    }
}

@UnstableApi
@Composable
private fun LibraryPage(state: LibraryState, playback: PlaybackState, model: MusicViewModel, play: (List<Song>, Int, Boolean) -> Unit) {
    var favorites by rememberSaveable { mutableStateOf(false) }
    Column {
        Row(Modifier.padding(horizontal = 22.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!favorites, { favorites = false }, label = { Text("Playlists") })
            FilterChip(favorites, { favorites = true }, label = { Text("Favorites") }, leadingIcon = { Icon(NavifyIcons.HeartFilled, null, Modifier.size(16.dp)) })
        }
        if (favorites) {
            if (state.favorites.isEmpty()) EmptyMessage("Keep your favorites close", "Tap the heart in Now Playing to save a song.", NavifyIcons.Heart)
            else SongList(state.favorites, playback, model) { play(state.favorites, it, false) }
        } else LazyColumn(contentPadding = PaddingValues(bottom = 20.dp)) {
            items(state.playlists, key = { it.id }) { playlist ->
                Row(Modifier.fillMaxWidth().clickable { model.openPlaylist(playlist) }.padding(horizontal = 22.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cover(model.cover(playlist.coverArt), playlist.name, Modifier.size(64.dp), radius = 12)
                    Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                        Text(playlist.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("Playlist · ${playlist.count} songs", color = Muted, fontSize = 12.sp)
                    }
                    Icon(NavifyIcons.ChevronRight, null, tint = Muted)
                }
            }
        }
    }
}

@UnstableApi
@Composable
private fun DetailPage(state: LibraryState, playback: PlaybackState, model: MusicViewModel, play: (List<Song>, Int, Boolean) -> Unit) {
    val title = state.selectedPlaylist?.name ?: state.selectedAlbum?.name.orEmpty()
    val art = state.selectedPlaylist?.coverArt ?: state.selectedAlbum?.coverArt
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF183830), Ink))).padding(horizontal = 22.dp)) {
                IconButton(onClick = model::closeDetails, modifier = Modifier.offset(x = (-12).dp)) { Icon(NavifyIcons.Back, "Back") }
                Cover(model.cover(art), title, Modifier.size(204.dp).align(Alignment.CenterHorizontally), radius = 20)
                Spacer(Modifier.height(24.dp))
                Text(if (state.selectedPlaylist != null) "YOUR PLAYLIST" else "ALBUM", color = Mint, fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                Text(title, Modifier.padding(top = 6.dp), fontSize = 29.sp, fontWeight = FontWeight.Bold, lineHeight = 35.sp)
                Text("${state.detailSongs.size} songs" + (state.selectedAlbum?.artist?.let { " · $it" } ?: " · On your server"), Modifier.padding(top = 6.dp), color = Muted, fontSize = 13.sp)
                Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { play(state.detailSongs, 0, false) }, enabled = state.detailSongs.isNotEmpty(), modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(16.dp)) {
                        Icon(NavifyIcons.Play, null); Spacer(Modifier.width(6.dp)); Text("Play", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = { play(state.detailSongs, 0, true) }, enabled = state.detailSongs.isNotEmpty(), modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Color(0xFF40504C))) {
                        Icon(NavifyIcons.Shuffle, null); Spacer(Modifier.width(6.dp)); Text("Shuffle")
                    }
                }
                TextButton(onClick = { model.downloadSongs(state.detailSongs,
                    state.selectedPlaylist?.id ?: state.selectedAlbum?.id?.let { "album:$it" }, title) },
                    enabled = state.detailSongs.isNotEmpty() && !state.detailLoading) {
                    Icon(NavifyIcons.Download, null); Spacer(Modifier.width(8.dp)); Text("Download collection")
                }
            }
        }
        if (state.detailLoading) item { LoadingMessage() }
        else if (state.detailSongs.isEmpty()) item { EmptyMessage("Nothing to play yet", "This collection is empty or could not be loaded.") }
        itemsIndexed(state.detailSongs, key = { index, song -> "$index-${song.id}" }) { index, song ->
            SongRow(song, model.songCover(song), song.id == playback.song?.id, index + 1,
                download = { model.downloadSongs(listOf(song)) }) { play(state.detailSongs, index, false) }
        }
    }
}

@UnstableApi
@Composable
private fun SongList(songs: List<Song>, playback: PlaybackState, model: MusicViewModel, onClick: (Int) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(bottom = 18.dp)) {
        itemsIndexed(songs, key = { index, song -> "$index-${song.id}" }) { index, song ->
            SongRow(song, model.songCover(song), song.id == playback.song?.id, download = { model.downloadSongs(listOf(song)) }) { onClick(index) }
        }
    }
}

@Composable
private fun SongRow(song: Song, cover: String?, active: Boolean, number: Int? = null, download: (() -> Unit)? = null, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = click).padding(horizontal = 22.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        if (number != null) Text(number.toString(), Modifier.width(28.dp), color = if (active) Mint else Muted, fontSize = 12.sp)
        Cover(cover, song.title, Modifier.size(48.dp), radius = 9)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(song.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (active) Mint else Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(song.artist, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (active) Icon(NavifyIcons.Wave, "Current track", Modifier.size(18.dp), tint = Mint)
        else Text(formatDuration(song.duration.toLong()), color = Muted, fontSize = 11.sp)
        if (download != null) IconButton(onClick = download) { Icon(NavifyIcons.Download, "Download ${song.title}", Modifier.size(20.dp)) }
    }
}

@Composable
internal fun MiniPlayer(playback: PlaybackState, cover: String?, expand: () -> Unit, toggle: () -> Unit, next: () -> Unit,
    seekBy: ((Long) -> Unit)? = null) {
    val song = playback.song ?: return
    Column(Modifier.padding(horizontal = 10.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF23332E)).clickable(onClick = expand)) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 7.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(cover, song.title, Modifier.size(42.dp), radius = 9)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(song.title, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (playback.error != null) "Connection interrupted · tap to retry" else song.artist, color = Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = toggle, modifier = Modifier.semantics { contentDescription = if (playback.wantsPlayback) "Pause" else "Play" }) {
                if (playback.buffering) CircularProgressIndicator(Modifier.size(24.dp).padding(3.dp), strokeWidth = 2.dp)
                else Icon(if (playback.wantsPlayback) NavifyIcons.Pause else NavifyIcons.Play, null)
            }
            key(song.id, song.offlineKey, playback.queueIndex) {
                HoldSeekButton(NavifyIcons.Next, "Next", next, seekBy?.let { { it(HOLD_SEEK_STEP_MS) } },
                    "Fast-forward 2 seconds", enabled = playback.queue.isNotEmpty(), iconSize = 24.dp)
            }
        }
        LinearProgressIndicator(progress = { (playback.positionMs.toFloat() / playback.durationMs.coerceAtLeast(1)).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(2.dp), color = Mint, trackColor = Color.Transparent)
    }
}

@UnstableApi
@Composable
private fun PlayerSheet(playback: PlaybackState, library: LibraryState, model: MusicViewModel, visible: Boolean, onDismiss: () -> Unit, onQueue: () -> Unit) {
    val song = playback.song ?: return
    val lyrics by model.lyrics.collectAsStateWithLifecycle()
    var expandedLyrics by rememberSaveable(song.id, song.offlineKey) { mutableStateOf(false) }
    LaunchedEffect(song.id, song.offlineKey, library.account, visible) {
        if (visible) model.loadLyrics(song) else model.hideLyrics()
    }
    DisposableEffect(model) { onDispose { model.hideLyrics() } }
    val currentLyrics = if (lyrics.songId == song.id) lyrics else LyricsState(song.id, loading = true)
    val retry = { model.loadLyrics(song, retry = true) }
    NowPlayingOverlay(onDismiss = { if (expandedLyrics) expandedLyrics = false else onDismiss() }, expanded = expandedLyrics, visible = visible) {
        if (expandedLyrics) {
            LyricsScreen(playback, currentLyrics, { expandedLyrics = false }, model::seekTo, retry,
                modifier = Modifier.weight(1f)) {
                PlayerControls(playback, model::toggleShuffle, model::previous, model::togglePlay, model::next, model::cycleRepeat,
                    seekBy = model::seekBy, seekEnabled = visible)
            }
        } else {
            NowPlayingContent(playback, model.songCover(song), library.favorites.any { it.id == song.id },
                { model.toggleStar(song) }, model::seekTo, onQueue,
                onDownload = if (library.account != null && song.offlineKey == null) ({ model.downloadSongs(listOf(song)) }) else null,
                lyrics = currentLyrics, onExpandLyrics = { expandedLyrics = true }) {
                PlayerControls(playback, model::toggleShuffle, model::previous, model::togglePlay, model::next, model::cycleRepeat,
                    seekBy = model::seekBy, seekEnabled = visible)
            }
        }
    }
}

/** Warm the closed player even before the first selection, without loading lyrics. */
private fun playbackForPlayer(playback: PlaybackState): PlaybackState =
    if (playback.song != null) playback else playback.copy(song = Song("", "Nothing playing", ""))

/** The actual popup body, also used by the isolated native appearance fixture. */
@Composable
internal fun NowPlayingContent(playback: PlaybackState, coverUrl: String?, favorite: Boolean,
    toggleFavorite: () -> Unit, seek: (Long) -> Unit, onQueue: () -> Unit, onDownload: (() -> Unit)? = null,
    lyrics: LyricsState? = null, onExpandLyrics: (() -> Unit)? = null,
    controls: @Composable () -> Unit) {
    val song = playback.song ?: return
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("NAVIFY · NOW PLAYING", color = Muted, letterSpacing = 2.sp, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(24.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val artworkHeight = minOf(240.dp, maxWidth * (240f / 352f))
            Cover(coverUrl, song.album.ifBlank { song.title },
                Modifier.fillMaxWidth().height(artworkHeight).testTag("now-playing-artwork"), radius = 18)
        }
        if (lyrics != null && onExpandLyrics != null) {
            CurrentLyricLine(lyrics, playback.positionMs, onExpandLyrics)
        }
        Row(Modifier.fillMaxWidth().padding(top = if (lyrics != null && onExpandLyrics != null) 8.dp else 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(song.title, fontSize = 23.sp, fontWeight = FontWeight.Medium, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, lineHeight = 28.sp)
                Text(song.artist, color = Muted, modifier = Modifier.padding(top = 5.dp), fontSize = 13.sp,
                    lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = toggleFavorite) { Icon(if (favorite) NavifyIcons.HeartFilled else NavifyIcons.Heart,
                "Toggle favorite", Modifier.size(22.dp), tint = Mint) }
        }
        var scrubbing by remember(song.id) { mutableStateOf<Float?>(null) }
        NowPlayingSeekBar(value = scrubbing ?: playback.positionMs.toFloat().coerceIn(0f, playback.durationMs.coerceAtLeast(1).toFloat()),
            onValueChange = { scrubbing = it }, onValueChangeFinished = { scrubbing?.let { seek(it.toLong()) }; scrubbing = null },
            valueRange = 0f..playback.durationMs.coerceAtLeast(1).toFloat(), modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatDuration((scrubbing?.toLong() ?: playback.positionMs) / 1000), color = Muted, fontSize = 11.sp)
            Text(formatDuration(playback.durationMs / 1000), color = Muted, fontSize = 11.sp)
        }
        controls()
        Text(when (playback.repeatMode) { Player.REPEAT_MODE_ONE -> "Repeat one"; Player.REPEAT_MODE_ALL -> "Repeat all"; else -> "Repeat off" },
            color = Muted, fontSize = 11.sp, modifier = Modifier.padding(bottom = 12.dp))
        playback.error?.let { ErrorCard(it) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onQueue, modifier = Modifier.semantics { contentDescription = "Your queue · ${playback.queue.size} tracks" }) {
                Icon(NavifyIcons.Queue, null, Modifier.size(19.dp))
                Spacer(Modifier.width(8.dp)); Text("Your queue", fontSize = 13.sp, fontWeight = FontWeight.Normal)
            }
            if (onDownload != null) TextButton(onClick = onDownload,
                modifier = Modifier.semantics { contentDescription = "Download song" }) {
                Icon(NavifyIcons.Download, null, Modifier.size(19.dp))
                Spacer(Modifier.width(8.dp)); Text("Download", fontSize = 13.sp, fontWeight = FontWeight.Normal)
            }
        }
    }
}

/** Blur only the obscured library while the popup is present; older Android uses a denser sheet. */
internal fun nowPlayingBackdropModifier(visible: Boolean): Modifier =
    if (visible && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(14.dp) else Modifier

internal fun nowPlayingSheetSurfaceForApi(api: Int): Color =
    if (api >= Build.VERSION_CODES.S) NowPlayingSheetColor else NowPlayingSheetColor.copy(alpha = 0.97f)

/** Native Slider gestures/accessibility with the approved thin track and round thumb. */
@Composable
internal fun NowPlayingSeekBar(value: Float, onValueChange: (Float) -> Unit, onValueChangeFinished: () -> Unit,
    valueRange: ClosedFloatingPointRange<Float>, modifier: Modifier = Modifier) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Slider(value = value, onValueChange = onValueChange, onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange, modifier = modifier.testTag("now-playing-seekbar").semantics { contentDescription = "Playback position" },
        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White,
            inactiveTrackColor = Color.White.copy(alpha = 0.25f)),
        thumb = { Box(Modifier.size(14.dp).testTag("now-playing-seek-thumb").background(Color.White, CircleShape)) },
        track = { state ->
            Canvas(Modifier.fillMaxWidth().height(3.dp).testTag("now-playing-seek-track")) {
                val span = state.valueRange.endInclusive - state.valueRange.start
                val fraction = if (span > 0f) ((state.value - state.valueRange.start) / span).coerceIn(0f, 1f) else 0f
                val start = Offset(if (rtl) size.width else 0f, size.height / 2)
                val end = Offset(if (rtl) 0f else size.width, size.height / 2)
                drawLine(Color.White.copy(alpha = 0.25f), start, end, strokeWidth = size.height, cap = StrokeCap.Round)
                if (fraction > 0f) drawLine(Color.White, start,
                    Offset(if (rtl) size.width * (1 - fraction) else size.width * fraction, size.height / 2),
                    strokeWidth = size.height, cap = StrokeCap.Round)
            }
        })
}

@Composable
internal fun NowPlayingOverlay(onDismiss: () -> Unit, expanded: Boolean = false, visible: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    // Stay in the activity's existing window: constructing a separate Dialog window
    // on tap delays its first frame even when window animations are disabled.
    val height = LocalConfiguration.current.screenHeightDp.dp * 0.94f
    val threshold = with(LocalDensity.current) { 48.dp.toPx() }
    val dismissNow by rememberUpdatedState(onDismiss)
    BackHandler(enabled = visible, onBack = onDismiss)
    Layout(modifier = Modifier.fillMaxSize().then(if (visible) Modifier else Modifier.clearAndSetSemantics {}), content = {
        Box(Modifier.fillMaxSize().testTag("now-playing-overlay").semantics { paneTitle = "Now playing" }) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f))
                .clickable { dismissNow() }.semantics { contentDescription = "Close player" })
            androidx.compose.material3.Surface(
                modifier = Modifier.align(Alignment.BottomCenter).widthIn(max = if (expanded) 600.dp else 400.dp).fillMaxWidth()
                    .then(if (expanded) Modifier.fillMaxHeight(0.96f) else Modifier.heightIn(max = height)).testTag("now-playing-sheet")
                    .semantics { dismiss { dismissNow(); true } },
                color = if (expanded) LyricsSurface else nowPlayingSheetSurfaceForApi(Build.VERSION.SDK_INT), contentColor = Color.White,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), tonalElevation = 0.dp) {
                Column(if (expanded) Modifier.fillMaxSize() else Modifier.navigationBarsPadding()) {
                    Box(Modifier.fillMaxWidth().height(32.dp).pointerInput(threshold) {
                        var dragged = 0f
                        detectVerticalDragGestures(onDragStart = { dragged = 0f },
                            onDragEnd = { if (dragged > threshold) dismissNow() },
                            onVerticalDrag = { change, amount -> change.consume(); dragged += amount })
                    }, contentAlignment = Alignment.Center) {
                        Box(Modifier.width(32.dp).height(4.dp).clip(CircleShape).background(Muted))
                    }
                    content()
                }
            }
        }
    }) { measurables, constraints ->
        val player = measurables.single().measure(constraints)
        layout(player.width, player.height) {
            // Precompose and measure while closed, but do not draw, expose semantics
            // or receive touches until requested. Opening only places cached content.
            if (visible) player.placeRelative(0, 0)
        }
    }
}

@Composable
internal fun PlayerControls(playback: PlaybackState, toggleShuffle: () -> Unit, previous: () -> Unit,
    togglePlay: () -> Unit, next: () -> Unit, cycleRepeat: () -> Unit,
    seekBy: ((Long) -> Unit)? = null, seekEnabled: Boolean = true) {
    Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        IconToggleButton(checked = playback.shuffle, onCheckedChange = { toggleShuffle() }, modifier = Modifier.semantics { stateDescription = if (playback.shuffle) "Shuffle on" else "Shuffle off" }) { Icon(NavifyIcons.Shuffle, "Shuffle", tint = if (playback.shuffle) Mint else Color.White) }
        key(playback.song?.id, playback.song?.offlineKey, playback.queueIndex) {
            HoldSeekButton(NavifyIcons.Previous, "Previous", previous, seekBy?.let { { it(-HOLD_SEEK_STEP_MS) } },
                "Rewind 2 seconds", enabled = seekEnabled)
        }
        FilledIconButton(onClick = togglePlay, modifier = Modifier.size(72.dp).semantics { contentDescription = if (playback.wantsPlayback) "Pause" else "Play" }, shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = NowPlayingPlayButtonColor, contentColor = Ink)) {
            if (playback.buffering) CircularProgressIndicator(Modifier.size(30.dp), color = Ink, strokeWidth = 3.dp)
            else Icon(if (playback.wantsPlayback) NavifyIcons.Pause else NavifyIcons.Play, null, Modifier.size(32.dp))
        }
        key(playback.song?.id, playback.song?.offlineKey, playback.queueIndex) {
            HoldSeekButton(NavifyIcons.Next, "Next", next, seekBy?.let { { it(HOLD_SEEK_STEP_MS) } },
                "Fast-forward 2 seconds", enabled = seekEnabled)
        }
        IconButton(onClick = cycleRepeat, modifier = Modifier.semantics { stateDescription = when (playback.repeatMode) { Player.REPEAT_MODE_ONE -> "Repeat one"; Player.REPEAT_MODE_ALL -> "Repeat all"; else -> "Repeat off" } }) { Icon(if (playback.repeatMode == Player.REPEAT_MODE_ONE) NavifyIcons.RepeatOne else NavifyIcons.Repeat, "Cycle repeat mode", tint = if (playback.repeatMode != Player.REPEAT_MODE_OFF) Mint else Muted) }
    }
}

@UnstableApi
@Composable
private fun QueueSheet(playback: PlaybackState, model: MusicViewModel, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Ink) {
        Text("Your queue", Modifier.padding(horizontal = 22.dp, vertical = 10.dp), fontSize = 25.sp, fontWeight = FontWeight.Bold)
        if (playback.shuffle) Text("Playlist order shown · shuffle is on", Modifier.padding(horizontal = 22.dp, vertical = 4.dp), color = Muted, fontSize = 12.sp)
        if (playback.queue.isEmpty()) EmptyMessage("Your queue is empty", "Play a playlist or an album to get started.")
        else LazyColumn(Modifier.fillMaxWidth().heightIn(max = 540.dp), contentPadding = PaddingValues(bottom = 32.dp)) {
            itemsIndexed(playback.queue, key = { index, song -> "$index-${song.id}" }) { index, song ->
                    SongRow(song, model.songCover(song), index == playback.queueIndex, index + 1) { model.playQueueIndex(index) }
            }
        }
    }
}

@UnstableApi
@Composable
private fun SettingsSheet(library: LibraryState, model: MusicViewModel, onDismiss: () -> Unit) {
    val listening by model.listeningState.collectAsStateWithLifecycle()
    val updates by model.updateState.collectAsStateWithLifecycle()
    var confirmLogout by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 26.dp).padding(bottom = 36.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Your connection", fontSize = 27.sp, fontWeight = FontWeight.Bold)
            Text(library.account?.server.orEmpty(), color = Mint)
            Text("Signed in as ${library.account?.username.orEmpty()}", color = Muted)
            HorizontalDivider(color = Color(0xFF2B383F))
            ListeningReportingSettings(listening, model.listeningReports::setEnabled, model.listeningReports::requestSync, model.listeningReports::clearPending)
            HorizontalDivider(color = Color(0xFF2B383F))
            AppUpdateSection(updates, model.appUpdates)
            HorizontalDivider(color = Color(0xFF2B383F))
            Text("A real Android music player", fontWeight = FontWeight.Bold)
            Text("The queue lives in an Android media service, not a browser tab. Start playback once and use your lock-screen or notification controls.", color = Muted, fontSize = 13.sp, lineHeight = 20.sp)
            Text("When away from home, keep Tailscale connected. Your phone's battery settings can still affect network access.", color = Muted, fontSize = 13.sp, lineHeight = 20.sp)
            OutlinedButton(onClick = { model.refresh(); onDismiss() }, modifier = Modifier.fillMaxWidth()) { Icon(NavifyIcons.Refresh, null); Spacer(Modifier.width(8.dp)); Text("Refresh library") }
            TextButton(onClick = { confirmLogout = true }) { Icon(NavifyIcons.Logout, null); Spacer(Modifier.width(8.dp)); Text("Sign out and remove saved login") }
            Text("Navify ${BuildConfig.VERSION_NAME} · Built for your own music", color = Muted, fontSize = 11.sp)
        }
    }
    if (confirmLogout) AlertDialog(onDismissRequest = { confirmLogout = false }, title = { Text("Sign out?") },
        text = { Text("Playback and unfinished downloads will stop and your encrypted login will be removed. Downloaded audio stays on this phone; remove it from Downloads if needed.") },
        confirmButton = { TextButton(onClick = { model.logout(); onDismiss() }) { Text("Sign out") } },
        dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Cancel") } })
}

@Composable
private fun Cover(url: String?, label: String, modifier: Modifier = Modifier, radius: Int = 12) {
    val palettes = listOf(Color(0xFF14463D) to Color(0xFF244B6E), Color(0xFF3B275B) to Color(0xFF193F58),
        Color(0xFF594422) to Color(0xFF283B38), Color(0xFF493049) to Color(0xFF1C384D))
    val palette = palettes[(label.hashCode().toLong().let { if (it < 0) -it else it } % palettes.size).toInt()]
    Box(modifier.clip(RoundedCornerShape(radius.dp)).background(Brush.linearGradient(listOf(palette.first, palette.second))), contentAlignment = Alignment.Center) {
        Icon(NavifyIcons.Wave, null, Modifier.fillMaxSize(.40f), tint = Color.White.copy(alpha = .45f))
        if (url != null) AsyncImage(model = url, contentDescription = label, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String) {
    Column(Modifier.padding(horizontal = 22.dp)) {
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.5).sp)
        Text(subtitle, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun EmptyMessage(title: String, subtitle: String, icon: ImageVector = NavifyIcons.Library) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 42.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, Modifier.size(42.dp), tint = Mint)
        Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text(subtitle, color = Muted, fontSize = 13.sp, lineHeight = 20.sp)
    }
}

@Composable
private fun LoadingMessage() {
    Box(Modifier.fillMaxWidth().padding(36.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(30.dp), strokeWidth = 2.dp) }
}

@Composable
private fun ErrorCard(message: String) {
    Text(message, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF41282C)).padding(14.dp), color = Color(0xFFFFB9C2), fontSize = 13.sp, lineHeight = 19.sp)
}
