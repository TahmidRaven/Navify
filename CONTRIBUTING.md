# Working on Navify

Keep changes in `T:\CODE\Navify`. Keep the isolated SDK/JDK/Gradle cache at
`T:\NavifyBuildTools` out of the repository. No real account credentials in tests,
screenshots, bug reports or source files.

## Boundaries

Navify is a native Kotlin/Compose client for Navidrome. Keep playback in the
Media3 `MediaSessionService`; do not replace it with a WebView, browser player or
activity-owned next-track loop. OkHttp and Coil handle protocol traffic and artwork.

Sisyphus storage, Navidrome administration, the external Downtify downloading
workflow and Tailscale configuration are outside the app. Do not add a dependency
or integration merely because a tool appears in the creator's personal workflow.
Never alter the real server, account, playlists or audio as part of tests.

## A small iteration

1. State the behavior being changed and the acceptance test.
2. Make a focused change in the relevant module (see `ARCHITECTURE.md`).
3. Run:

   ```text
   python tools/check_architecture.py
   python tools/gradle.py testDebugUnitTest assembleDebug assembleDebugAndroidTest
   ```

4. For playback changes, run the instrumented queue test on a test emulator/device
   and repeat the physical screen-off checklist in `DEVICE_TESTING.md`.
5. Update the development record in `ROADMAP.md` and document the result. Distinguish
   compilation, JVM tests, emulator tests and real-phone testing.

## Local connection configuration

Optional `.env` values `NAVIFY_HOME_URL` and `NAVIFY_TAILSCALE_URL` are
read by Gradle as build-time presets. Keep `.env` ignored and `.env.example` generic.
Without local presets, the app must still accept manual server entry and disable
empty preset buttons. Tests must not depend on a developer's `.env` or live routes.

Addresses compiled into APKs are extractable. They are not secret storage; never
put credentials in presets, defaults, fixtures, screenshots, logs or documentation.
Use Android Keystore for opt-in persisted credentials. Save login defaults off;
successful session-only login must clear stale saved login. Verify saved-endpoint
reconnect and any implemented manual retry independently. Do not imply automatic
dual-route failover or live queue migration in this iteration.

Before sharing source or source archives, check that `.env`, machine-local files,
tool caches, signing material and private account details are excluded. A personal
APK may contain its configured addresses even when the source archive does not.

## Deliveries and signing

The debug build is a personal test APK, not a Play Store release. Keep a stable
signing identity between updates. Do not replace an installed app with an APK
signed by a different key or recommend uninstalling without warning that it loses
the app's locally saved login/settings.

Do not put signing keystores or passwords in Git. A release signing key and update
workflow will be designed explicitly for a later iteration; do not improvise one
or publish an app on the user's behalf.

Do not report a source push, APK upload or release as complete without verifying
that operation. Historical v0.1.0 results (20 JVM tests, 2 emulator tests) do not
verify a later version. Record new results against the actual tested APK; physical-phone
acceptance remains separate from assembly and emulator evidence.

## Versioned visuals

Current version: **0.5.1**, version code **11**. Use `BuildConfig.VERSION_NAME`
for app-facing version text; increment
`versionCode` for installable updates. Update README,
CHANGELOG, release notes and current screenshot captions together. Keep historical
version numbers in changelog/test records rather than relabelling old evidence.

Commit actual sample-data Android captures under `docs/images/<version>/` and
describe the device, fixture and limits in `docs/SCREENSHOTS.md`. Keep HTML design
previews explicitly labelled as mockups. Native screenshot metadata must identify
the app version and tested APK hash. Do not put personal account/library information
or server addresses in public screenshots.

Distinguish full-display captures from dialog-window PixelCopy captures. Preserve
raw images and disclose crops/alpha mattes; do not present them as complete phone
frames or evidence of layers outside the captured window. A metadata field named
`published_images` records local export paths, not a verified Git push or release.
Recheck the screenshot APK hash after rebuilding; stale passes and reviewed images
do not certify a different APK. Finalize delivery claims only after the final tests
and actual remote publication have been verified.

## Server compatibility

Use Navidrome's Subsonic-compatible protocol and mock-server fixtures for tests.
Prefer compatibility over silently changing the user's server or playlists.
Preserve server playlist ordering and duplicate track entries. The queue must
contain every track URI before playback; the UI must not fetch and trigger the
next track on an `ended` callback.
