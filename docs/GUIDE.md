# Navify guide and verification history

[Back to the project overview](../README.md). This page retains the detailed
feature notes, setup instructions and historical verification records; the
project README keeps the essentials visible and groups the rest into foldouts.

A native Android client for a self-hosted **Navidrome** music library. Your server,
your music, a dark listening interface—without a browser handling playback.
Navify does not connect to Spotify.

## Why it exists

The original browser-based listening setup stopped advancing the queue after the
phone's screen turned off. Navify moves the complete queue into AndroidX Media3's
native player, owned by a foreground `MediaSessionService`, not the activity.
Closing the listening screen must not decide whether the next song plays.

That architecture addresses the browser/activity dependency; it is **not yet
physical-phone proof** of reliable locked-screen playback on every device.

## Where the music comes from

The creator's self-hosted setup separates acquisition, storage and listening:

```text
Music you own or have permission to download
  -> Downtify download workflow
  -> Sisyphus: the creator's own storage server holds the audio
  -> Navidrome: indexes the music library and streams it
  -> Navify: native Android browsing and listening
```

**Downtify** is the external upstream downloading tool described by the user, not
a Navify feature, dependency or API integration. Navify does not acquire music or
require that workflow; any compatible existing Navidrome library can be used.
Only download and store music you are permitted to use.

**Tailscale** provides private remote access to the server when away from home.
It is configured separately; Navify neither installs nor manages the VPN. Home
Wi-Fi can use a local server address instead. No public Navidrome port is needed.

## App and iteration status

**Current version: v0.6.1 (version code 13) — hold-to-seek.** Hold Next to
fast-forward, or Previous to rewind, in two-second steps every 200 ms after the
long-press threshold. Normal taps still skip tracks, and releasing a hold does not
skip. Works in Now Playing, expanded lyrics and mini-player Next for short/long
seekable streamed/downloaded audio. Play/pause is preserved; notification and
lock-screen button gestures are unchanged. The supplied app icon now appears in
launcher/adaptive/themed, notification and login branding. **76 JVM and 62 native
API-36 tests passed** against this combined build; reviewed native captures match
`test-evidence/player-navigation/20261219-153837.json`.

Timestamps use hours only when needed. Reopening restores the last queue, track and
position paused, with matching-login or completed-offline resolution. Phone
gestures and restart/resume still need acceptance. Compact lyrics,
the retained player overlay and immediate selected-song feedback are preserved.
Get the verified APK from GitHub Releases. Install over the existing app, without
uninstalling. Manual and optional daily update checking remain available.
Qualified listening reports and offline playback are preserved.
Your queue and icon + Download still share one row, with offline playback preserved.

The user's phone screenshot exposed differences missed by v0.1.2's interaction
tests: oversized square artwork, a thick default Material seek bar and readable
library text behind the popup. The correction uses compact artwork, a thin white
seek track with a round thumb, closer spacing/typography and a scoped backdrop
treatment. The real Android popup and login captures below have been inspected;
they are not HTML mockups. Settings now displays the actual build version.

- Playlists, albums, search, favorites and cover art.
- Native queue, play/pause, previous/next, shuffle and repeat.
- Foreground playback, media notification and lock-screen controls.
- Kotlin, Jetpack Compose, AndroidX Media3, OkHttp and Coil.
- Android 8.0+ (API 26+); package `dev.sisyphus.navify`.

**The Now Playing popup** keeps white transport controls, a white circular
play/pause button and a dark translucent background. The approved Tabler update
replaces 24 UI glyphs, including `repeat` / `repeat-once`, but preserves repeat
modes, tint, far-right position and playback behavior. Other screens remain opaque.
Version 0.6.1 refreshes app branding from the user's supplied artwork; Tabler
transport/action icons remain unchanged. The v0.2.0 offline feature builds on the
approved layout baseline.

The app bundles native Compose vectors generated from pinned Tabler 3.56.0 SVGs
(MIT), not an icon font, WebView or runtime download. See
[asset provenance and regeneration](../third_party/tabler/README.md).
Material supplies Compose components; the app logo now uses the supplied bitmap.

The connection/login scope carried forward from v0.1.1 is:

- **Home Wi-Fi** and **Tailscale** buttons autofill one editable server field from
  optional local build presets; they do not lock the user to those addresses.
- **Save login** is optional and **off by default**. Saved credentials are
  encrypted using Android Keystore. A successful session-only login clears any
  stale saved login rather than silently retaining an earlier account.
- A saved login reconnects to its chosen endpoint on launch. If it cannot connect,
  use the preset buttons on the retry screen to select another configured route
  without re-entering the password. Changing to HTTP requires fresh trust consent.
- No automatic dual-endpoint failover or live queue migration between routes.

See [ROADMAP.md](../ROADMAP.md) for scope and [ARCHITECTURE.md](../ARCHITECTURE.md) for
ownership and security boundaries. Offline downloads are included in v0.2.0;
versions through v0.5.1 do not restore the previous playback queue after process death.

### v0.6.0 playback resume

Navify checkpoints the last queue, track, position, shuffle and
repeat inside the audio service, every five seconds and on playback changes. On
reopening, the queue restores **paused**; press Play to continue. Existing live
playback is not interrupted. Recent progress can be lost on abrupt process death.
Online audio needs the original saved login or a fresh matching sign-in. Completed
downloads restore offline without a login; missing items defer the complete queue
rather than silently skip songs. Stop/sign-out clears the checkpoint. Only track
metadata and opaque owner IDs are stored, not authenticated URLs or credentials.
Timestamps now use `h:mm:ss` from one hour onward, retaining `m:ss` below an hour.
Only 0.6.0 and later save these checkpoints; earlier versions have nothing to migrate.
Physical-phone acceptance remains pending.

## Offline downloads — v0.2.0

- Download individual songs from their row/Now Playing, or a loaded playlist/album
  with **Download collection**. Only download music you may use.
- **Downloads** shows progress, paused/failed/completed tracks and pause/retry/remove
  actions. Removing a local copy never modifies the server library.
- Play one completed song with its play icon, tap its title to start there in the
  downloaded queue, or use **Play all downloaded**. All work offline. These local
  collections do not create or modify any Navidrome server playlist.
- Completed audio plays through the existing native media service; its cache-only
  data source has **no network fallback**. Partial downloads are not playable.
- Downloads can be opened from login without a server connection. When completed
  audio exists at startup, saved login is not automatically pinged. Use **Connect
  to server → Retry saved connection** for the online library.
- Collections preserve downloaded playlist/album order, including repeated tracks.
  A partial collection plays only completed tracks in saved order, clearly labelled.
- **Wi-Fi / unmetered only** defaults on. Tailscale is needed to download from a
  private remote endpoint, but not to play completed local audio.
- Audio/artwork have a **2/5/10/20 GB** cap (default 5 GB) plus a low-disk reserve.
  Raising the limit requires retrying failed tracks. Lowering it does not silently
  delete music already stored.
- Audio/artwork are app-private, not exported to a public music folder. Uninstall
  or clearing app data removes them. Sign out stops unfinished downloads and clears
  credentials but **keeps local audio**; remove tracks in Downloads when needed.
- Session-only credentials stay in memory. After process death, sign in again and
  retry unfinished downloads. Optional saved credentials remain Keystore-encrypted.
- Media3's SQLite DownloadIndex stores sanitized song metadata and opaque
  account-scoped IDs, not passwords or signed URLs. A small SQLite catalog stores
  collection order; artwork is copied locally when available.

The HTML design in `design/offline-downloads.html` is a mockup, not an Android
capture. Mock-server download/resume/reopen/remove and airplane-mode playback
tests pass; actual Android captures are reviewed below. Phone acceptance is separate.

## Listening reports — v0.3.0

- Report qualified listens to your existing Navidrome play counts/history via
  Subsonic `scrobble`. This is **not an in-app statistics dashboard**; available
  history views depend on your Navidrome version (native listen history: 0.59+).
- Tracks must be at least **30 seconds** long. A listen qualifies after **half the
  duration or four minutes** of actual playback, whichever comes first. Pauses,
  buffering and seek-position jumps do not add time. Each queue visit/repeat can
  report once. Counting belongs to the playback service, not the activity ticker.
- Qualified offline listens are stored locally with their original start time and
  retried after connectivity returns. SQLite stores UUIDs, opaque account hashes,
  song IDs and timestamps, **not passwords, usernames or server URLs**. Acknowledged
  IDs remain locally to prevent normal resends; the reported counter is phone-local.
- Reporting defaults on. Connection Settings and standalone Downloads' settings
  expose its toggle, pending/reported counts, manual sync and confirmed clear-pending.
  Disabling reporting or signing out retains pending records. Clearing pending
  never changes counts already on the server.
- Sync resolves credentials from memory or the existing Keystore-encrypted saved
  login. Session-only login requires signing back in after process death. Records
  belong to the **original endpoint URL and username**; changing between LAN and
  Tailscale URLs does not automatically migrate them, even for the same server.
- Navify enables **no external service**. If your Navidrome already forwards
  scrobbles, its existing forwarding configuration still applies.
- The endpoint has no client idempotency key: losing an acknowledgement after the
  server accepted a play can cause a duplicate on retry. Cancellation cannot undo
  a request already received by the server. Exact-once reporting is not promised.

`design/listening-reporting.html` is the preview mockup, not an Android capture.

## App updates — v0.4.0

- Open **App updates** from login, connection Settings or standalone Downloads'
  settings. **Check for updates** works without a Navidrome account and includes
  published GitHub prereleases from `TahmidRaven/Navify`, not just GitHub's
  stable-only `/latest` endpoint. Semantic version comparison ignores older/equal
  releases; the actual APK must also have a higher Android version code.
- **Check daily defaults off.** Opting in schedules a network-constrained
  WorkManager check about every 24 hours. Android can defer it for battery/Doze or
  connectivity; it is not an exact-time alarm. Available updates appear in-app,
  including a notice at login/library/Downloads. No notification permission is
  needed, and no background APK download or automatic installation happens.
- Review release notes or open the official GitHub release, then explicitly tap
  **Download update**. Keep Navify open until the download finishes. Progress and
  cancellation apply only to the app-update APK, never your downloaded music.
  Interrupted APK downloads restart; they do not resume byte ranges.
- Downloads use trusted HTTPS GitHub/CDN URLs only, a 150 MB limit, expected asset
  size and SHA-256 (GitHub asset digest, or the exact `SHA256SUMS.txt` entry for
  older releases). Before offering installation, Navify also checks the APK's
  package, version name/code, Android compatibility and current signing certificate.
  Android performs its own signature verification during installation.
- Tap **Install update**, confirm the playback/restart warning, and approve in
  Android's installer. Android may first ask you to allow updates from Navify;
  return and tap Install again after granting permission. Nothing installs silently.
- Same-package/same-key upgrades keep encrypted login, downloaded music and app
  preferences. **Installing stops playback and restarts the app**. Version 0.6.0
  adds paused restoration from checkpoints saved by 0.6.0 or later; older versions
  have no checkpoint to migrate. Do not uninstall the old app to update it.
- The updater never uses Navidrome credentials. GitHub receives a normal public
  HTTPS request (including your network IP); no token, personal server URL, account
  details or device identifier is attached. Anonymous GitHub rate limits apply;
  failed/offline checks are not reported as “up to date.”
- APKs live in a replaceable private update cache, separate from music storage.
  Only its verified-ready directory can be temporarily shared read-only with the
  installer through FileProvider. Changing the signing key requires a separately
  planned migration; certificate rotation is not accepted by this updater.

`design/app-updates.html` is the design preview, not a native screenshot. v0.3.0
does not contain this feature: install the new build manually once to bootstrap
in-app checking. v0.4.0 will report up to date until a newer release is published.

## Native Android screenshots — v0.4.0

Actual update/listening settings, Downloads, popup and login composables captured on the API-36 visual emulator using local
sample data. No real account or personal endpoints appear in these images.

<img src="images/0.4.0/updates.png" alt="Navify 0.4.0 native update settings with illustrative future-version state" width="320">
<img src="images/0.4.0/listening.png" alt="Navify 0.4.0 native listening settings with illustrative counts" width="320">
<img src="images/0.4.0/downloads.png" alt="Navify 0.4.0 native Downloads with sample state" width="320">
<img src="images/0.4.0/now-playing.png" alt="Navify 0.4.0 native Now Playing preserves queue and Download beside each other" width="320">
<img src="images/0.4.0/login.png" alt="Navify 0.4.0 native generic login with App updates entry" width="320">

The popup preview is cropped from its native Android dialog window and placed on
a dark matte for viewing; the unmodified RGBA window capture is retained too.
It is not a full-phone frame or proof of the background blur. The login image is
a full-display Android capture. Downloads is a native Compose-root capture with
illustrative local progress, not a full-display frame or a live server download. See
[capture details and limits](SCREENSHOTS.md).
Listening settings is also a Compose-root capture; its counters are illustrative
fixture data, not the creator's listening history.
The update image's 0.5.0 candidate is illustrative, not a published-release claim.

## Download and install

Get **v0.4.0** from
[GitHub Releases](https://github.com/TahmidRaven/Navify/releases/tag/v0.4.0).
The personal test APK includes the creator's convenience server addresses,
but **no Navidrome username or password**. Those addresses do not give access to
the private server; your device still needs the appropriate network and account.
For your own server, edit the address manually or build with your own presets.

On Android, download the APK, open it, and confirm installation. Android may ask
you to allow **Install unknown apps** for your browser. Enable Tailscale for the
remote route, or use the home LAN route. Enter your existing Navidrome credentials;
enable **Save login on this phone** only if you want them retained.

Download v0.4.0 from a terminal:

```powershell
curl.exe -fL -o Navify.apk https://github.com/TahmidRaven/Navify/releases/download/v0.4.0/Navify-0.4.0-debug.apk
```

On Linux/macOS use `curl` instead of `curl.exe`. Curl downloads the file; Android
still handles installation and confirmation. There is no `curl | sh` installer.
Published release assets include `SHA256SUMS.txt` and signature details. Keep the
signing key consistent for updates; this debug-signed personal build is not a
Play Store release.

## Build and optional address presets

The development checkout is `T:\CODE\Navify`; isolated SDK/JDK/Gradle downloads and
caches belong in `T:\NavifyBuildTools`, outside source control.

```text
python tools/bootstrap_android.py
python tools/gradle.py testDebugUnitTest assembleDebug
```

The APK is `app/build/outputs/apk/debug/app-debug.apk`. Machine-local
`toolchain.local.json` and `local.properties` are ignored. Android Studio can also
open the Gradle project.

For personal builds, copy the tracked `.env.example` to an ignored `.env`
and set optional presets. Generic placeholders only:

```dotenv
NAVIFY_HOME_URL=http://<home-server>:4533
NAVIFY_TAILSCALE_URL=http://<tailscale-server>:4533
```

Gradle reads these values at build time. Without `.env`, preset values are empty
and the corresponding buttons are disabled; manual server entry remains available.
Public source is generic unless a builder adds local configuration.
To ignore a local `.env` for a generic build, append
`-PnavifyGenericPresets=true` to the Gradle runner command.

**Compiled addresses are extractable from a personal APK.** These presets are
convenience addresses, never secret storage. Never put passwords, tokens or other
credentials in `.env`, APK defaults, source, logs or test fixtures.

HTTP is supported for trusted LAN/VPN setups, but the app does not encrypt HTTP.
Use HTTPS or a trusted encrypted VPN such as Tailscale for remote listening.
Persistent account storage uses Keystore encryption; application backups are disabled.

## Verification and delivery

**v0.4.0:** **60 JVM, 38 native API-36 and 8 focused appearance
tests passed**. Mock GitHub tests cover version/prerelease ordering, canonical
repository links, legacy checksums, redirect rejection, download SHA/progress and
public rate-limit errors. Native tests cover default-off/persistent daily consent,
manual checks without login, safe failures, explicit download/install callbacks,
APK package/version/current-certificate validation and the scoped read-only
installer URI. Existing service/offline/reporting tests also passed. Reviewed
update/login/listening/Downloads/player captures match APK SHA-256
`1739e049259f4791c3c3b701132142c893db3350ab5c2dfd45a2a348bca1ccc7`.
Tests do not replace the app through Android's installer or wait through a real
24-hour worker cycle. Phone/OEM/older-Android installation and actual future-version
replacement remain acceptance work. No automatic download, silent install or
real Navidrome server test was performed.

**v0.3.0:** **44 JVM, 28 native API-36 and 7 focused appearance tests passed**.
The actual playback service qualified a local 34-second listen with its activity
stopped/display off, retained the report through a mock-server outage and retried
with the original timestamp after recovery. Separate tests reopen the outbox,
reject wrong-account/logout submission, verify persistent disabling and confirmed
clearing, and preserve downloaded-track ownership after reopen. All network tests
use mock servers, never the real Navidrome library.
Reviewed listening-settings/Downloads/player/login captures and test evidence match
APK SHA-256 `3e012e0d33828be9b9d6ced19ae0e586b33038c5a9da03e28323908b398db7f2`.
The existing airplane-mode/downloaded service queue tests also passed. This does
not prove physical-phone behavior, reboot scheduling or exact-once server delivery.

**v0.2.1:** **32 JVM, 21 native API-36 and 6 focused appearance tests passed**.
The actual player action row is verified at 320dp for shared vertical alignment,
non-overlap and both click callbacks. Download remains hidden when unavailable.
Existing offline/airplane-mode, service, repeat, seeking and credential tests pass.
Reviewed native Downloads/player/login captures and tests match APK SHA-256
`a333229710aa40309699ca7bf26ef03433db3bf03a3dfb5e3db9e6918f3fa750`.
Physical-phone acceptance remains pending.

**v0.2.0:** **32 JVM tests, 21 API-36 native tests and 6 focused appearance tests
passed**. Download/reopen-without-login, removal, resumable byte ranges, saved
playlist order, incomplete-file rejection and the real foreground download-service
enqueue path are covered. With the mock server stopped, airplane mode enabled,
activity stopped and display off, downloaded playback advanced twice through the
actual media service. Startup ViewModel recreation also skips the server ping
when complete local audio exists. Full process-death playback queue restoration
is not implemented.

The native Downloads, popup and generic-login captures were reviewed. Test/capture
evidence matches APK SHA-256
`226af6265e674d86ee4426ef26d0c8b8f39716b63656acd83832a17a5e583125`.
Initial debugging-transport and screenshot-race failures were not treated as passes;
the runner uses a verified loopback connection and Downloads uses root PixelCopy.
Real-phone, low-disk/metered transitions, long-running data-sync quota and older
Android restart scheduling still need device acceptance.

**v0.1.4:** 28 JVM tests, all 15 API-36 native emulator tests and all 5 focused
appearance tests passed, including
display-off queue advancement, repeat modes/rightmost position and native seeking.
The actual popup and example-address login captures were reviewed. Capture and
test evidence match APK SHA-256
`9834a1148bcd43220766b0a5886ad64cb94b8cfe9cfb8897718057ba5d84fd63`.
Run `python tools/tabler_icons.py --check` to verify the 27 vendored SVG hashes,
generated Compose vectors and bundled MIT license offline. New JVM coverage checks
all vectors, filled/outline styles, repeat variants and RTL mirroring policy.

**v0.1.3 verification:** 25 JVM tests, all 15 API-36 ATD tests after a fresh cold boot,
and all 5 focused appearance tests on the full Android visual emulator passed.
An earlier repeat timed out after a guest emulator stall. ATD screenshot calls
were removed, failed retries now invalidate stale evidence, and the final run passed.
The initial artwork test failed with a 1.0 square ratio before the compact-layout
fix, then passed.
The seek-bar test verifies a 3dp track, a 14dp round thumb and native SetProgress
seeking. Historical 0.1.3 captures belong to APK SHA-256
`ec0106cdd332f0d0319044976b86040f374483ff9df7dc28de78d1dfeaf41ca2`.
Historical tags retain their capture metadata; current evidence identifies v0.4.0.
Evidence must not be silently reused for a rebuilt APK with a different hash.

Only one emulator's rendering has been reviewed. Runtime RTL gestures, real-art
cropping, older-Android appearance and physical-phone blur/performance still need
device acceptance. This is not a claim of pixel-identical rendering on every phone.

**v0.1.2 verification:** 25 JVM tests and all 10 API-36 emulator tests passed.
The four new tests check transport callbacks, accessible pause while buffering,
repeat mode cycling/rightmost placement at narrow widths, and the expanded popup's
dark alpha surface/opaque white play-control configuration. These are interaction
and configuration checks, not rendered-pixel or physical-phone appearance proof.
The existing login, Keystore and display-off playback tests also passed again.
Static review reported no actionable findings. The APK uses the same signing
certificate as v0.1.1 and a higher version code for an in-place update.

**v0.1.1 verification:** 25 JVM tests and all 6 API-36 emulator tests passed:

- Subsonic protocol, request cancellation, URL/HTTP classification, credential
  revocation and opt-in/session-only persistence policy.
- Native sequential/shuffle track transitions while the activity is stopped and
  the emulator display is off.
- Preset-button autofill, optional saving and HTTP-consent reset in the real
  Compose login screen with injected example endpoints (no production ViewModel).
- Android Keystore encryption round-trip, logout and session-only revocation in
  an isolated test installation.

Static review reported no actionable findings. Saved-route retry and ViewModel
cancellation/logout races were reviewed but do not have dedicated end-to-end tests.

**Historical v0.1.0 evidence:** 20 JVM tests and 2 native emulator tests passed.
The emulator tests exercised sequential and shuffled native queue advancement
with the test activity stopped and display off. The login controls were verified
in the UI hierarchy, but a black automated-test-device screenshot did not verify
visual rendering. These results do not certify later builds.

To use the isolated emulator tooling:

```text
python tools/setup_test_emulator.py
python tools/run_test_emulator.py
python tools/device_test.py
```

For the focused native appearance regression loop:

```text
python tools/now_playing_check.py
```

The standard ATD image checks layout and interactions but cannot provide reliable
rendered screenshots. Optional `tools/setup_visual_emulator.py` and
`tools/run_visual_emulator.py` prepare a separate full Android image under the same
isolated build-tools directory. Once it is ready, run:

```text
python tools/now_playing_check.py --serial emulator-5582
```

This uses the actual popup composables with local sample state, no production
ViewModel or server account. It exports a native capture under `design/preview/`.
It is not an HTML mockup, real-account login or physical-phone acceptance test.

The runner targets its owned emulator explicitly, not a connected physical phone.
Tests use mock protocol responses or locally generated audio, not the real server.
Native evidence under `test-evidence/` is tied to the tested APK's checksum.

**Physical-phone acceptance remains pending:** play at least three tracks, lock
the phone and confirm two automatic transitions plus notification/lock-screen
controls. Repeat on the intended Home Wi-Fi and Tailscale routes. See
[DEVICE_TESTING.md](../DEVICE_TESTING.md); OEM battery and VPN behavior need real tests.

After successful verification, `python tools/package_apk.py` creates a versioned
personal-test APK, source ZIP and checksums under `releases/`. Keep local config
and signing keys out of shared source. Packaging is not publication or a production
release. Server delivery is a separate, explicitly authorized operation; app tests
must never change the real Navidrome server, playlists or audio files.

Contributions: [CONTRIBUTING.md](../CONTRIBUTING.md).

## Icon credits

Navify's UI icons come from **[Tabler Icons](https://tabler.io/icons)** by the
[Tabler Icons contributors](https://github.com/tabler/tabler-icons), version
**3.56.0**, licensed under **MIT**. We use 27 selected outline/filled SVGs,
converted into bundled native Compose vectors; no runtime download is required.
The original Navify equalizer brand glyph remains from Material Icons.

Original SVGs, SHA-256 manifest and the full MIT notice are retained in
[`third_party/tabler/`](../third_party/tabler/README.md). The notice is also shipped
inside the APK as `assets/tabler-LICENSE.txt`.
