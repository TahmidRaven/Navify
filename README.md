# Navify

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

**Current version: v0.1.4 (version code 5) — Tabler icon update.**
Get the versioned APK from the GitHub Release linked below. Source, icon credits
and actual Android screenshots are maintained together for this iteration.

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
Navify's brand mark is unchanged. This is an icon-asset change, not a download or
offline-playback implementation.

The app bundles native Compose vectors generated from pinned Tabler 3.56.0 SVGs
(MIT), not an icon font, WebView or runtime download. See
[asset provenance and regeneration](third_party/tabler/README.md).
Material remains only for the original brand glyph and Compose components.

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

See [ROADMAP.md](ROADMAP.md) for scope and [ARCHITECTURE.md](ARCHITECTURE.md) for
ownership and security boundaries. Offline downloads and durable queue restoration
are not implemented.

## Native Android screenshots — v0.1.4

Actual popup/login composables captured on the API-36 visual emulator using local
sample data. No real account or personal endpoints appear in these images.

<img src="docs/images/0.1.4/now-playing.png" alt="Navify 0.1.4 native Now Playing popup with Tabler icons" width="320">
<img src="docs/images/0.1.4/login.png" alt="Navify 0.1.4 native login screen with example addresses" width="320">

The popup preview is cropped from its native Android dialog window and placed on
a dark matte for viewing; the unmodified RGBA window capture is retained too.
It is not a full-phone frame or proof of the background blur. The login image is
a full-display Android capture. See
[capture details and limits](docs/SCREENSHOTS.md).

## Download and install

Get **v0.1.4** from
[GitHub Releases](https://github.com/TahmidRaven/Navify/releases/tag/v0.1.4).
The personal test APK includes the creator's convenience server addresses,
but **no Navidrome username or password**. Those addresses do not give access to
the private server; your device still needs the appropriate network and account.
For your own server, edit the address manually or build with your own presets.

On Android, download the APK, open it, and confirm installation. Android may ask
you to allow **Install unknown apps** for your browser. Enable Tailscale for the
remote route, or use the home LAN route. Enter your existing Navidrome credentials;
enable **Save login on this phone** only if you want them retained.

Download v0.1.4 from a terminal:

```powershell
curl.exe -fL -o Navify.apk https://github.com/TahmidRaven/Navify/releases/download/v0.1.4/Navify-0.1.4-debug.apk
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

**v0.1.4:** 28 JVM tests, all 15 API-36 native emulator tests and all 5 focused
appearance tests passed, including
display-off queue advancement, repeat modes/rightmost position and native seeking.
The actual popup and example-address login captures were reviewed. Capture and
test evidence match APK SHA-256
`9834a1148bcd43220766b0a5886ad64cb94b8cfe9cfb8897718057ba5d84fd63`.
Run `python tools/tabler_icons.py --check` to verify the 24 vendored SVG hashes,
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
Current `test-evidence/appearance-result.json` identifies the new 0.1.4 capture;
evidence must not be silently reused for a rebuilt APK with a different hash.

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
[DEVICE_TESTING.md](DEVICE_TESTING.md); OEM battery and VPN behavior need real tests.

After successful verification, `python tools/package_apk.py` creates a versioned
personal-test APK, source ZIP and checksums under `releases/`. Keep local config
and signing keys out of shared source. Packaging is not publication or a production
release. Server delivery is a separate, explicitly authorized operation; app tests
must never change the real Navidrome server, playlists or audio files.

Contributions: [CONTRIBUTING.md](CONTRIBUTING.md).

## Icon credits

Navify's UI icons come from **[Tabler Icons](https://tabler.io/icons)** by the
[Tabler Icons contributors](https://github.com/tabler/tabler-icons), version
**3.56.0**, licensed under **MIT**. We use 24 selected outline/filled SVGs,
converted into bundled native Compose vectors; no runtime download is required.
The original Navify equalizer brand glyph remains from Material Icons.

Original SVGs, SHA-256 manifest and the full MIT notice are retained in
[`third_party/tabler/`](third_party/tabler/README.md). The notice is also shipped
inside the APK as `assets/tabler-LICENSE.txt`.
