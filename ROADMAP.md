# Navify iterations

Current version: **v0.6.1 / code 13**. Hold Next/Previous to seek and tap to skip.
Hour-aware timestamps, paused queue restoration, native playback, compact lyrics,
downloads, reporting and opt-in app updates are preserved. Passed 76 JVM and 62
native API-36 tests against the combined branding/hold-to-seek build, with reviewed
APK-bound captures. Phone gestures/restart/resume and live-provider acceptance remain pending.
Historical iteration test counts below must not be used to certify this build.

## v0.6.1 — hold to seek

- Repeated seeks on long press, without changing short-tap track navigation.
- Live-controller position, bounds/overflow safety, cancellation and accessibility.
- Same controls in Now Playing/expanded lyrics and mini-player Next.
- User-supplied launcher/adaptive/themed/notification/login artwork and favicon
  assets, with the original and reproducible generator retained in the repository.
- Keep published v0.6.0 immutable and deliver a newer same-key update.

## v0.6.0 — long audio and paused resume

- Hour-aware timestamps, preserving `m:ss` below an hour.
- Service-owned metadata checkpoints and paused queue/track/position restoration,
  including shuffle/repeat settings, matching-login and completed-offline resolution.
- Never persist signed URLs/credentials or replace a live/newly selected queue.
- Stop/sign-out clears resumption; phone process-death/reboot acceptance pending.

## v0.1.0 — Native streaming foundation

- Secure server login using the Subsonic-compatible Navidrome API.
- Playlists, playlist details, search, favorites and album browsing.
- Native queue, play/pause, previous/next, shuffle and repeat.
- Foreground media service, audio focus and headphone-disconnect handling.
- Media notification and lock-screen controls independent of the app screen.
- Dark, Spotify-inspired interface with cover art and a persistent mini-player.
- Mock-server protocol tests, APK assembly and physical-phone acceptance checklist.

Historical verification: **20 JVM tests and 2 native emulator tests passed** for
v0.1.0. The emulator exercised sequential and shuffle advancement with the test
activity stopped and display off. Physical-phone acceptance remains pending.

## v0.1.1 — Connection presets and optional saved login

- Restore Home Wi-Fi/Tailscale buttons that autofill one editable server field.
- Read optional preset URLs from ignored `.env` through Gradle; keep tracked
  `.env.example` generic. Missing presets leave buttons disabled, not preconfigured
  with personal addresses. APK-embedded addresses are extractable, never secrets.
- Default Save login to off; persist opted-in accounts encrypted with Keystore.
- Clear stale saved login after a successful session-only login.
- Reconnect a saved login to its chosen endpoint on launch.
- Manual saved-route retry buttons with fresh consent for a changed HTTP endpoint.
- Document the self-hosted flow: permitted music, external Downtify workflow,
  Sisyphus storage, Navidrome library, Navify listening and private Tailscale access.

**Verification:** 25 JVM tests and 6 API-36 emulator tests passed for v0.1.1.
The emulator covers display-off native queues, Compose presets/optional saving,
HTTP-consent reset and Keystore round-trip/revocation. Real-phone login, locked-screen
advancement, opt-in persistence and intended network routes still need acceptance.
Source push and APK publication are separate delivery steps, not implied by this
roadmap or by a successful build.

Out of scope: automatic dual-endpoint failover, live migration of an active queue,
built-in downloading/Downtify integration, or changes to the real server/library.

## v0.1.2 — Now Playing popup styling

- White rounded transport icons and white circular play/pause control.
- A dark translucent surface only on the expanded Now Playing popup; the main app
  remains opaque. Repeat's icon, tint, modes and position are unchanged.
- Preserve native playback, optional saved login and existing connection presets.
- Add isolated Compose regression tests without contacting the real music server.
- Verified: 25 JVM tests and all 10 API-36 emulator tests passed. Incremented the
  Android version code and verified the existing signing certificate so this APK
  updates the installation without an uninstall. Physical-phone acceptance pending.

## v0.1.3 — Native visual parity and versioned screenshots

- Correct the gap between the HTML mockup and v0.1.2's actual popup: compact artwork,
  thin white track/round thumb, typography/spacing and a scoped backdrop treatment.
- Preserve repeat placement/modes and all native playback/credential behavior.
- Replace the hardcoded Settings version with `BuildConfig.VERSION_NAME`.
- Capture the actual popup on a full Android emulator using sample data; prepare
  versioned screenshots for the repository, distinct from HTML mockups.
- Native layout/seek tests were observed failing before their fixes and passing
  afterward. Final verification passed 25 JVM tests, 15 ATD tests after a fresh
  cold boot, and 5 full-Android appearance tests. A prior emulator stall prompted
  ATD capture removal and stricter stale-evidence/package guards.
- Reviewed native popup/login captures are present locally with versioned images
  and APK/hash-bound metadata. The popup is a raw dialog-window PixelCopy plus a
  crop/dark-matte preview; login is a full-display capture with generic examples.
  Physical-phone acceptance remains pending.

## v0.1.4 — Approved Tabler icon migration

- Bundle 24 Tabler 3.56.0 native vectors, including repeat all/off and repeat one.
- Preserve original branding, player layout, white circle, tint, hit targets,
  accessibility descriptions, repeat position/modes and service-owned playback.
- Keep original MIT SVGs/checksums and ship the license with the APK.
- Verify assets, native callbacks, screen-off playback and actual Android captures.
- Passed 28 JVM, 15 API-36 ATD and 5 focused appearance tests; reviewed and retained
  native popup/login screenshots. Credit Tabler in README/source/release notes.
- Offline song/playlist downloads remain a separate future iteration.

## v0.2.0 — Explicit offline downloads

- Song and playlist/album downloads; progress, pause/retry/remove, saved order.
- Media3 data-sync service, non-evicting app-private cache, SQLite metadata/catalog.
- Completed local playback without server/login; no upstream for offline media.
- Default unmetered network requirements, storage cap/reserve and local artwork.
- Account-scoped keys and fresh in-memory auth; no signed URLs in the download DB.
- Sign out revokes credentials/stops pending jobs but keeps removable local audio.
- Mock-server resume/reopen/remove, airplane-mode service playback and UI coverage.
- Passed 32 JVM, 21 API-36 native and 6 focused appearance tests. Real service
  downloaded mock tracks and advanced its offline queue in airplane mode with the
  activity stopped/display off. Reviewed Downloads/player/login captures retained.

## v0.2.1 — Compact player actions

- Queue and icon + Download share one row, preserving native offline behavior.
- Passed 32 JVM, 21 native and 6 appearance tests, with reviewed Android captures.

## v0.3.0 — Navidrome listening reports

- Count actual service playback, including screen-off/offline listens; exclude
  pauses, buffering, seek jumps and tracks under 30 seconds.
- Qualify after half a track or four minutes; one event per queue visit/repeat.
- Persist account-scoped records with original timestamps and retry via
  WorkManager/direct sync using in-memory or existing encrypted credentials.
- Expose reporting toggle, pending/reported counts, sync and confirmed clearing
  in connection Settings and standalone Downloads. Retain records on logout.
- No external service setup, server changes or full in-app statistics dashboard.
  Existing server forwarding applies; lost acknowledgements can duplicate retries.
- Exact endpoint URL/username defines ownership; no automatic LAN/Tailscale mapping.
- Passed 44 JVM, 28 native and 7 focused appearance tests with reviewed Android
  captures. Actual-service screen-off reporting retries original timestamps after
  a mock-server outage. Phone acceptance and reboot scheduling remain unverified.

## v0.4.0 — In-app update checking

- Manual GitHub checks, including prereleases; opt-in daily metadata checks.
- Available-version notice, release notes/link, manual APK download/progress/cancel.
- Checksum/size, HTTPS origin, Android package/version and current certificate
  validation before explicit Android settings/installer handoff.
- Private, scoped read-only APK sharing; no silent install or automatic download.
- Preserve music downloads, credentials and player layout. Warn before restarting
  playback/process for installation; real update replacement still needs acceptance.
- Passed 60 JVM, 38 native and 8 focused appearance tests; reviewed actual Android
  captures matching the versioned release APK and prepared source/checksum assets.

## Later iterations — not yet implemented

- Automatic cache management, smart downloads and broader offline synchronization.
- Physical-phone acceptance for queue/session restoration after
  process death or phone restart; notification-only cold resume remains future work.
- Playlist editing and more detailed library filters.
- Full in-app listening statistics and richer history visualization.
- Android Auto, widgets and additional personalization.
- Production signing-key lifecycle and additional device testing.
- Consider network handover and queue migration separately, with explicit
  authenticated-stream and playback-continuity tests.

## Development record

- 2026-12-08: Created the Android scaffold in the temporary workspace.
- 2026-12-08: User named the project **Navify** and selected their CODE folder.
  Moved source to `T:\CODE\Navify`, initialized a local Git repository, and moved
  the isolated toolchain to `T:\NavifyBuildTools`.
- Corrected the new Android CLI package syntax, disabled CLI metrics for setup
  commands, and verified required platform/build-tool files after installation.
- Implemented the initial Compose UI, Keystore account vault, Subsonic API and
  Media3 foreground playback service. Initial APK and test APK assembled; 14 JVM
  tests passed before review fixes.
- Parallel reviews identified and prompted fixes for request cancellation,
  noncanonical HTTP consent, saved-login retry, fail-closed logout, stale mix
  responses, buffering pause intent, foreground service task removal, settings
  scrolling and playback-mode accessibility.
- Added an isolated debug-only playback test activity so native queue tests never
  initialize the production account/view-model or contact a real music server.
- v0.1.0: 20 JVM tests passed after the review fixes, including cancellation, normalized
  HTTP consent and fail-closed credential revocation regressions.
- v0.1.0: Two native API-36 emulator tests passed with the activity stopped and display off:
  sequential queue advancement and complete shuffled queue traversal. Evidence
  includes the app/test APK hashes in `test-evidence/native-test-result.json`.
- Login activity launches with expected controls in the UI hierarchy. The ATD
  screenshot is black; no visual-rendering/real-phone acceptance claim is made.
- Added versioned APK/source/checksum packaging and an explicit, temporary
  Tailscale-only APK delivery helper. Physical-phone testing remains the next gate.
- v0.1.1: restored single-field preset buttons using ignored local configuration,
  added explicit session-only/saved/restored persistence modes, updated the login
  quote, and verified 25 JVM plus 6 native tests. User selected a GitHub Release
  for APK delivery, with awareness that preset addresses are extractable.
