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

- Playlists, albums, search, favorites and cover art.
- Native queue, play/pause, previous/next, shuffle and repeat.
- Foreground playback, media notification and lock-screen controls.
- Kotlin, Jetpack Compose, AndroidX Media3, OkHttp and Coil.
- Android 8.0+ (API 26+); package `dev.sisyphus.navify`.

**v0.1.2 updates the expanded Now Playing popup** with white rounded transport
controls and a dark translucent background. The repeat button, its far-right
position and all playback behavior are unchanged. Other screens remain opaque.
Verification: 25 JVM tests and all 10 API-36 emulator tests passed.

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

## Download and install

Get the APK from [GitHub Releases](https://github.com/TahmidRaven/Navify/releases).
The personal test APK includes the creator's convenience server addresses,
but **no Navidrome username or password**. Those addresses do not give access to
the private server; your device still needs the appropriate network and account.
For your own server, edit the address manually or build with your own presets.

On Android, download the APK, open it, and confirm installation. Android may ask
you to allow **Install unknown apps** for your browser. Enable Tailscale for the
remote route, or use the home LAN route. Enter your existing Navidrome credentials;
enable **Save login on this phone** only if you want them retained.

Download v0.1.2 from a terminal:

```powershell
curl.exe -fL -o Navify.apk https://github.com/TahmidRaven/Navify/releases/download/v0.1.2/Navify-0.1.2-debug.apk
```

On Linux/macOS use `curl` instead of `curl.exe`. Curl downloads the file; Android
still handles installation and confirmation. There is no `curl | sh` installer.
The release includes `SHA256SUMS.txt` and signature details. Keep the signing key
consistent for updates; this debug-signed personal build is not a Play Store release.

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

For v0.1.1 personal builds, copy the tracked `.env.example` to an ignored `.env`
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
visual rendering. These results do not certify v0.1.1.

To use the isolated emulator tooling:

```text
python tools/setup_test_emulator.py
python tools/run_test_emulator.py
python tools/device_test.py
```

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
