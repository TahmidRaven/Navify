# Navify

**Your server. Your soundtrack.** A native Android music client for your
self-hosted [Navidrome](https://www.navidrome.org/) library—not a browser player.

**[Download v0.6.1 APK](https://github.com/TahmidRaven/Navify/releases/download/v0.6.1/Navify-0.6.1-debug.apk)**
· [Release notes](https://github.com/TahmidRaven/Navify/releases/tag/v0.6.1)
· [All releases](https://github.com/TahmidRaven/Navify/releases)

Android 8.0+ · Personal debug-signed prerelease · No Spotify connection

## Start listening

1. Download and install the APK. **Updating? Install over the old app—don't uninstall.**
2. Enter your Navidrome address and login. Use your home network or your separately
   configured Tailscale connection. Saving your login is optional.
3. Play your library or download music for offline listening. Find future updates
   under **Settings → App updates**; daily checking defaults off.

The personal APK includes convenience server-address presets, **not a username or
password**. You still need your own authorized account and network access.

<img src="docs/images/0.6.1/long-audio-native-20261219-153837.png" alt="Navify 0.6.1 paused player showing 1:00:00 elapsed of 2:00:00 with sample metadata" width="280">

Actual Android activity-overlay capture with sample metadata/lyrics, not a mockup.
[Capture details](docs/SCREENSHOTS.md). Physical-phone acceptance is still pending.

## Hold to seek & new app icon — 0.6.1

- **Hold Next** to fast-forward; **hold Previous** to rewind within the current audio.
  A normal tap still skips tracks. Holding must not also skip when released.
- Seek in two-second steps every 200 ms after the long-press threshold, for short
  or long seekable audio, streamed or downloaded. Release/cancel stops seeking.
- Available in Now Playing, expanded lyrics, and the mini-player's Next button.
  Existing progress-bar dragging, play/pause state and playback resume are preserved.
- Use the supplied app artwork for adaptive/round/themed launcher icons, the login
  logo and notification glyphs. [Original artwork and favicon assets](design/branding/README.md)
  are retained in the repo; playback/action icons remain Tabler.
- Version code 13, same signing identity. **76 JVM and 62 native API-36 tests passed**;
  physical-phone hold/release/background acceptance remains pending.

## Long audio & resume — 0.6.0

- Timestamps stay `m:ss` below an hour and switch to `h:mm:ss` at `1:00:00`.
- Reopening restores the last queue, selected track, position, shuffle and repeat,
  **paused**. Tap Play to resume. Active background playback is left alone.
- The audio service checkpoints every five seconds and on playback changes, even
  with the screen off. An abrupt kill can lose the latest few seconds.
- Online queues require the original saved login or signing in again. Fully
  downloaded queues can restore without login; unavailable queue items defer restore.
  Explicit Stop/sign-out clears the checkpoint. No credentials or signed URLs are
  added to playback storage.

Install over your existing app without uninstalling. Only playback saved by 0.6.0
or later can restore; older versions did not save checkpoints. Physical-phone
restart/resume still needs acceptance. **74 JVM and 53 native API-36 tests passed**;
the APK retains the v0.5.1 signing identity (0.6.0 / version code 12).

## Compact lyrics & faster player opening — historical 0.5.1

This build replaces the bottom lyrics card with **one current synced line
directly beneath the artwork**. Tap it to open the existing expanded lyrics view;
playback controls, queue and Download remain in the player. Long lines truncate
instead of wrapping. Plain lyrics are labelled rather than given invented timing;
loading/unavailable states also open the expanded view, where Retry remains.

The player stays precomposed in the existing activity window instead of creating
a new dialog on tap. Selecting a track opens the player and shows that selection
before audio-service/queue checks complete. Audio still needs to prepare/buffer.

Passed **70 JVM and 46 native API-36 tests**, including screen-off/offline playback.
The real-frame fixture measured **37 ms** from the mini-player callback to first
draw (historical window-per-tap negative control: **788 ms**). This is not OS input
latency, GPU presentation or a physical-phone guarantee. Install over your existing
app without uninstalling; 0.5.1 / code 11 retains the same signing identity.

## Lyrics & faster player navigation — historical 0.5.0

This build adds a native lyrics card and expanded, line-synced lyrics with
follow/manual scrolling and tap-to-seek. It calls your selected Navidrome server's
`getLyricsBySongId` endpoint; server-side plugins such as `nd-lyrics` participate
according to the server's lyrics priority. Navify does not contact lyric providers
directly, install server plugins, or edit music files.

[Animated design mockup](design/lyrics/navify-lyrics-mockup.gif) — illustrative
sample text, **not** an Android recording or a timing benchmark.

Existing local/embedded lyrics and plugin results work through the same API.
Plain lyrics are shown without invented synchronization; empty, loading, error
and retry states are supported. A bounded, account-scoped session cache avoids
re-fetching when reopening the player. Lyrics are not downloaded for durable
offline use. Downloaded tracks need their original server account for a new lookup.

The player window now dismisses without waiting for a bottom-sheet exit animation.
A native emulator regression reproduced the old >180 ms dismissal and passed
after the change. This does not establish end-to-end latency on your phone or
certify artwork, GPU blur or network buffering performance. The complete local
build passed **70 JVM tests and 43 native API-36 tests**, including screen-off and
offline playback. [Reviewed Android sample capture](design/lyrics/lyrics-native-20261210-124019.png).
Tests use mock servers, not a live account; phone acceptance and live provider
availability remain unverified. **0.5.0 is a personal debug-signed prerelease**;
install it over your existing app without uninstalling to retain app data.

## Explore

<details>
<summary><strong>Features</strong></summary>

- Browse playlists, albums, search, favorites and cover art.
- Server-provided synced/plain lyrics, auto-follow/manual scrolling and tap-to-seek.
- Native queue, shuffle, repeat, notification and lock-screen controls.
- Resume the last queue and position, paused; hour-aware long-audio timestamps.
- Hold Next/Previous to seek; tap to skip tracks.
- Download songs and collections; play completed downloads without a server login.
- Report qualified online/offline listens to Navidrome's existing counts/history.
- Check GitHub releases in-app and download updates when you choose.
- Dark Compose UI, Tabler action icons and user-supplied app branding.

Playback runs in a foreground Media3 service, not the activity or a WebView.
Closing the listening screen does not own queue advancement. This architecture
does not guarantee every phone's battery, lock-screen or VPN behavior.

</details>

<details>
<summary><strong>More screenshots — earlier 0.4.0 UI</strong></summary>

<img src="docs/images/0.4.0/downloads.png" alt="Native Downloads screen with sample tracks" width="240">
<img src="docs/images/0.4.0/updates.png" alt="Native update settings with an illustrative future release" width="240">
<img src="docs/images/0.4.0/listening.png" alt="Native listening settings with illustrative counters" width="240">
<img src="docs/images/0.4.0/login.png" alt="Native login with generic example address" width="240">

These are Android captures, not HTML mockups. Tracks, counters and the update
image's **0.5.0 available** state are illustrative; no personal account or server
appears. See [all captures and their limits](docs/SCREENSHOTS.md).

</details>

<details>
<summary><strong>Offline downloads & listening history</strong></summary>

### Downloads

- Download songs or loaded albums/playlists. Pause, retry or remove local copies.
- Open Downloads from login; play a song, all completed downloads or saved
  collection order. These collections do not create server playlists.
- Partial files cannot play, and completed offline audio has no network fallback.
- Unmetered-only downloads default on. Choose a 2/5/10/20 GB cap; default 5 GB.
- Signing out keeps local audio; uninstalling or clearing app data removes it.
- Session-only login requires signing in again after process death to retry
  unfinished downloads. Saved login remains Keystore-encrypted.

### Listening reports

Tracks at least **30 seconds** long count after **half their duration or four
minutes** of actual playback, whichever comes first. Pauses, buffering and seek
jumps do not add time. Each queue visit/repeat can qualify once.

Offline reports keep their original timestamps. Sync needs the original endpoint
URL and username; LAN/Tailscale aliases are not automatically merged. Reporting
defaults on, with toggle, counters, manual sync and confirmed clear-pending in
Settings. Disabling or signing out keeps pending records.

This feeds Navidrome's existing counts/history, **not an in-app statistics
dashboard**. No external scrobbler is enabled; existing server forwarding still
applies. A lost acknowledgement can cause a duplicate retry because the API has
no client idempotency key.

[Full feature and storage guide](docs/GUIDE.md)

</details>

<details>
<summary><strong>Updates, login & privacy</strong></summary>

- Install v0.4.0 manually once; older builds do not have the updater. Update
  settings are available from login, connection Settings and offline Downloads.
- Daily checks are **off by default**. Android can defer the approximate 24-hour
  schedule. Updates appear in-app; nothing downloads or installs automatically.
- APK size, SHA-256, package/version, newer version code, Android compatibility
  and current signing certificate are checked before installer handoff. Android
  performs its own final installation/signature checks.
- **Installing stops playback and restarts Navify.** Same-key upgrades keep login,
  music downloads and preferences. Version 0.6.0 adds paused queue restoration from
  checkpoints saved by 0.6.0 or later; updating from older versions starts without one.
- Save login is optional and defaults off. Saved credentials use Android Keystore;
  session-only login is not persisted. Backups are disabled.
- HTTP is not encrypted by Navify. Use HTTPS or a trusted LAN/encrypted VPN.
  Tailscale is configured separately, not managed by this app.
- GitHub checks use public HTTPS and reveal your normal network IP, but receive
  no Navidrome credentials, personal server address or device identifier.
- Compiled address presets are extractable, not secret storage. Never put
  passwords or tokens in presets or public source.

[Security and ownership boundaries](ARCHITECTURE.md) · [Detailed guide](docs/GUIDE.md)

</details>

<details>
<summary><strong>Build from source</strong></summary>

Native Kotlin · Jetpack Compose · AndroidX Media3 · OkHttp · Coil

```text
python tools/bootstrap_android.py
python tools/gradle.py testDebugUnitTest assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`. Android Studio can also open
the project. In this checkout, source lives at `T:\CODE\Navify`; SDK/JDK/Gradle
downloads and caches belong separately at `T:\NavifyBuildTools`.

Optional address presets come from an ignored `.env`, based on
[`.env.example`](.env.example). Missing presets leave manual entry available.
For a generic build that ignores local presets:

```text
python tools/gradle.py testDebugUnitTest assembleDebug -PnavifyGenericPresets=true
```

Keep local configuration, credentials and signing keys out of Git. Keep the same
signing key for in-place updates. This personal debug APK is not a Play Store build.

[Setup details](docs/GUIDE.md) · [Contributing](CONTRIBUTING.md)

</details>

<details>
<summary><strong>Testing, limitations & version history</strong></summary>

**v0.6.1: 76 JVM and 62 native API-36 tests passed.** Coverage includes repeated
holds, cancellation/hidden/lifecycle/track-change handling, mini-player and
accessibility actions, seeking on unprepared restored queues, adaptive/themed/
notification branding, resume and existing screen-off/offline playback.
[APK-bound evidence](test-evidence/player-navigation/20261219-153837.json).
Checksums and signature details accompany the [release](https://github.com/TahmidRaven/Navify/releases/tag/v0.6.1).

Native coverage includes screen-off queue advancement, airplane-mode downloaded
playback, listening-report retry/account isolation, update consent, APK identity
checks and scoped installer file sharing. Automated protocol tests use mock
servers, never the real Navidrome library.

**Still needs acceptance:** physical phones/OEM battery and VPN behavior, older
Android, full installer-based future-version replacement, a real 24-hour update
cycle, and storage/metered-network edge cases. The new paused queue
restoration also needs phone restart/force-stop acceptance. Emulator results are
not phone certification.

- [Device checklist and test commands](DEVICE_TESTING.md)
- [Changelog](CHANGELOG.md) and [roadmap](ROADMAP.md)
- [Architecture](ARCHITECTURE.md) and [screenshot evidence](docs/SCREENSHOTS.md)
- [Complete guide and historical verification records](docs/GUIDE.md)

</details>

---

UI icons: **[Tabler Icons](https://tabler.io/icons) 3.56.0 · MIT**.
[Original SVGs, hashes and license](third_party/tabler/README.md) are retained;
the notice is bundled in the APK. App branding uses the [user-supplied artwork](design/branding/README.md).
