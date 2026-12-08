package dev.sisyphus.navify

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import java.text.DateFormat
import java.util.Date

@Composable
internal fun AppUpdateSettings(state: AppUpdateState, setDaily: (Boolean) -> Unit,
    check: () -> Unit, download: () -> Unit, cancel: () -> Unit, install: () -> Unit, view: () -> Unit,
    installedVersion: String = BuildConfig.VERSION_NAME) {
    var notes by remember { mutableStateOf(false) }
    var confirmInstall by remember { mutableStateOf(false) }
    val muted = Color(0xFF9BAAB0)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("App updates", fontWeight = FontWeight.Bold)
        Text("Installed · Navify $installedVersion", color = muted, fontSize = 12.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Check daily", Modifier.weight(1f), fontSize = 14.sp)
            Switch(state.dailyChecks, setDaily, modifier = Modifier.semantics { contentDescription = "Check for app updates daily" })
        }
        Text("Optional. Checks GitHub about once a day while connected, including Navify prereleases. Shows available updates here; never downloads or installs automatically.",
            color = muted, fontSize = 12.sp, lineHeight = 18.sp)
        OutlinedButton(onClick = check, enabled = !state.checking && !state.downloading) {
            if (state.checking) { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
            Text(if (state.checking) "Checking GitHub…" else "Check for updates", fontSize = 12.sp)
        }
        if (state.lastCheckedAtMs > 0) Text("Last checked · ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(state.lastCheckedAtMs))}", color = muted, fontSize = 11.sp)
        state.message?.let { Text(it, fontSize = 12.sp, lineHeight = 18.sp) }
        state.release?.let { release ->
            Text("Navify ${release.version} is available", fontWeight = FontWeight.Bold)
            Text("APK · ${release.apkBytes / (1024 * 1024)} MB", color = muted, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { notes = true }) { Text("Release notes", fontSize = 12.sp) }
                TextButton(onClick = view) { Text("View release", fontSize = 12.sp) }
            }
            when {
                state.downloading -> {
                    LinearProgressIndicator(progress = { (state.downloadedBytes.toFloat() / release.apkBytes).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    Text("Downloading · ${(state.downloadedBytes * 100 / release.apkBytes).coerceIn(0, 100)}%", color = muted, fontSize = 12.sp)
                    TextButton(onClick = cancel) { Text("Cancel update download", fontSize = 12.sp) }
                }
                state.ready -> Button(onClick = { confirmInstall = true }) { Text("Install update", fontSize = 12.sp) }
                else -> Button(onClick = download, enabled = !state.checking) { Text("Download update", fontSize = 12.sp) }
            }
        }
        if (state.release == null) TextButton(onClick = view) { Text("View GitHub releases", fontSize = 12.sp) }
        Text("Downloads only when you ask. Keep Navify open until verified. APK size, checksum, package, newer version code and signing certificate are checked. Android asks for install approval. Installing restarts Navify and stops playback; login and downloaded music are kept.",
            color = muted, fontSize = 11.sp, lineHeight = 17.sp)
    }
    if (notes) AlertDialog(onDismissRequest = { notes = false }, title = { Text("Navify ${state.release?.version.orEmpty()}") },
        text = { Text(state.release?.notes?.ifBlank { "No release notes were included. View the official GitHub release for details." }.orEmpty(),
            Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()), fontSize = 13.sp) },
        confirmButton = { TextButton(onClick = { notes = false }) { Text("Close") } })
    if (confirmInstall) AlertDialog(onDismissRequest = { confirmInstall = false }, title = { Text("Install Navify update?") },
        text = { Text("Installing restarts Navify and stops playback. Your login and downloaded music are kept. Android may first ask you to allow updates from Navify; return here and tap Install update again afterwards. You can cancel Android's installer.") },
        confirmButton = { TextButton(onClick = { confirmInstall = false; install() }) { Text("Continue to Android") } },
        dismissButton = { TextButton(onClick = { confirmInstall = false }) { Text("Not now") } })
}

@Composable
internal fun AppUpdateNotice(version: String, open: () -> Unit) {
    TextButton(onClick = open, modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
        Text("Navify $version is available · View update", fontSize = 12.sp)
    }
}

@Composable
internal fun AppUpdateSection(state: AppUpdateState, updates: AppUpdates) {
    AppUpdateSettings(state, updates::setDailyChecks, updates::checkNow, updates::download,
        updates::cancelDownload, updates::install, updates::viewRelease)
}
