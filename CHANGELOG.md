# Changelog

## 0.6.1 — 2026-12-19

- Move the user's original Icon.png unchanged into `design/branding/icon-source.png`.
  Generate launcher/round/adaptive/themed, login and proper white-alpha notification
  icons, plus favicon assets, with a reproducible checked-in generator. Keep Tabler
  transport/action icons unchanged.
- Hold Next/Previous to repeatedly seek within the current audio; preserve normal
  taps as track skips and never trigger a skip on releasing a hold.
- Wire the same native relative-seek path into Now Playing, expanded lyrics and
  the mini-player Next button. Use live controller position, not the UI ticker.
- Use index-based seeks so repeated holds also update an unprepared restored
  queue without starting playback or fetching audio. The current-item-only seek
  command is unavailable until preparation.
- Add cancellation, bounds/overflow, repeated seeking, track-change, mini-player
  and accessibility-action tests. Keep pause/play state unchanged.
- Increment version code to 13 and retain signing continuity. Supersede already
  published v0.6.0 rather than overwrite its APK or move its tag.
- Pass 76 JVM and 62 native API-36 tests against the combined hold-to-seek and
  branding APK; retain reviewed native icon/login/player/lyrics captures and hashes.
- Physical-phone gesture/background acceptance remains pending.

## 0.6.0 — 2026-12-19

- Show `h:mm:ss` only at one hour and above; retain `m:ss` for shorter timestamps.
- Checkpoint service-owned queue metadata, current track/position, shuffle and repeat
  every five seconds and on player changes. Restore paused on app reopening without
  replacing active playback or a newer selection.
- Resolve original-owner downloads or matching login credentials afresh; never
  persist authenticated media/artwork URLs. Session-only online playback needs
  sign-in again. Explicit Stop/sign-out clears the checkpoint.
- Add timestamp boundary, checkpoint codec and native player/store restoration tests.
- Pass 74 JVM and 53 native API-36 tests, including account-scoped online and
  downloaded ViewModel restoration, hour-aware UI labels and screen-off playback.
  Wait for the complete controller state in the native resume test: metadata may
  arrive before the remote seek acknowledgement. Keep reviewed APK-bound captures.
- Preserve the v0.5.1 signing identity; increment Android version code to 12 for
  in-place updates. Physical-phone process-death/reboot acceptance remains pending.

## 0.5.1 — 2026-12-10

- Replace the bottom lyrics preview card with one synced line immediately below
  player artwork; tapping it opens the existing expanded lyrics view.
- Preserve transport/queue/Download actions, show honest plain/unavailable states,
  and keep retry in expanded lyrics. Truncate long lines without wrapping.
- Add native coverage for placement, changing playback time, backwards seeks,
  pre-lyric gaps, single-line truncation and compact-to-expanded navigation.
- Keep a precomposed player in the existing activity window instead of creating
  a separate dialog on tap. Closed content is unplaced, inaccessible and untouchable.
- Show the selected song immediately while the native queue/service prepares;
  list and Downloads selections open the player without waiting for that work.
- Guard pending selections against old controller ticks and superseded requests.
- Reproduce the old window-per-tap delay with a real-frame negative-control fixture;
  the candidate passes the 100 ms callback-to-first-draw emulator regression.
- Pass 70 JVM and 46 native API-36 tests, including screen-off/offline playback.
  Final fixture measured 37 ms callback-to-first-draw; not a phone/GPU guarantee.
- Physical-phone latency and live-provider acceptance remain unverified.

## 0.5.0 — 2026-12-10

- Add server-mediated OpenSubsonic lyrics lookup, including installed server-side
  lyric plugins, without direct provider requests or server/music modifications.
- Add a lyrics preview card and expanded native reading view, line highlighting,
  auto-follow/manual scrolling, timestamp tap-to-seek and existing player controls.
- Support plain lyrics honestly, loading/empty/error/retry states, timing offsets,
  bounded responses and cancellation/account isolation in a session-only cache.
- Replace the player popup's wait-for-exit-animation dismissal with an immediate
  native dialog path; preserve playback ownership, backdrop and compact controls.
- Add mock-server/model/native UI tests and an explicitly illustrative mockup GIF.
- Keep offline lyric persistence, word-level karaoke and physical-phone performance
  acceptance out of the implemented scope. Passed 70 JVM and 43 native API-36 tests,
  including existing screen-off/offline playback and reviewed native lyric capture.

## 0.4.0 — 2026-12-08

- Add manual in-app GitHub update checks and an off-by-default daily metadata
  check using network-constrained WorkManager scheduling, including prereleases.
- Expose update settings at login, connection Settings and offline Downloads;
  show available updates in-app with notes, official release link and download.
- Require explicit download/install actions. Show progress/cancel, preserve music
  downloads, and warn that installation stops playback and restarts the app.
- Bound public metadata/APK downloads, allow only HTTPS GitHub/CDN URLs and require
  expected size/SHA-256, matching package/version, higher version code, compatible
  Android and the installed signing certificate before installer handoff.
- Use a private APK cache and narrowly scoped FileProvider read grant. Android
  handles unknown-source permission and final confirmation/signature verification.
- Keep updater traffic separate from Navidrome credentials and playback ownership.
  Daily checks neither download automatically nor silently install.
- Pass 60 JVM, 38 native API-36 and 8 focused appearance tests against the same
  APK. Retain reviewed update/login/listening/Downloads/player captures under
  `docs/images/0.4.0/`, matching the verified release APK and existing signing key.
- Phone/OEM/older-Android installation, actual future-version replacement and
  24-hour background cadence remain separate manual acceptance work.

## 0.3.0 — 2026-12-08

- Count qualified plays inside the native playback service: tracks >=30 seconds,
  after half their duration or four minutes of actual playback. Exclude paused,
  buffered and disabled time and seek jumps; allow one report per visit/repeat.
- Persist offline listens with original timestamps in an account-scoped SQLite
  outbox. Retry through WorkManager and foreground LAN sync; resolve credentials
  only from memory or the existing encrypted vault, never from persisted job data.
- Add reporting toggle, pending/reported counters, manual sync and confirmed
  clear-pending to connection Settings and standalone Downloads settings.
- Retain pending records on logout/disable; never submit another account's plays.
  Preserve downloaded-track ownership through reopen. Exact endpoint URLs define
  separate owners; LAN/Tailscale aliases are not automatically merged.
- Send Subsonic scrobbles without enabling external services or changing server
  configuration. Existing server forwarding applies; lost acknowledgements can
  cause duplicate retries because the protocol lacks client idempotency keys.
- Preserve the approved compact queue/Download row, Tabler assets, branding,
  circular white controls, repeat behavior and offline queue engine.
- Pass 44 JVM, 28 native API-36 and 7 focused appearance tests against the same
  APK. Verify actual-service display-off reporting through a mock-server outage,
  original-timestamp retries, outbox reopen, account isolation and offline ownership.
- Retain reviewed native listening-settings/Downloads/player/login images under
  `docs/images/0.3.0/`. Phone acceptance and reboot scheduling remain unverified;
  tests never contact the real music server.

## 0.2.1 — 2026-12-08

- Place the Tabler queue icon + Your queue and download icon + Download beside
  each other on one centered row, removing the extra Download song line.
- Keep full Download song accessibility semantics, both callbacks and the
  queue-only centered state when no download action is available.
- Extend native appearance checks for same-row, non-overlapping placement and
  clickable actions at 320dp, plus hidden download action when unavailable.
- Playback/download behavior, white circular controls, repeat and branding stay
  unchanged. Passed 32 JVM, 21 native and 6 appearance tests; reviewed versioned
  Android captures match the release APK.

## 0.2.0 — 2026-12-08

- Implement explicit song and playlist/album downloads with Media3 DownloadManager
  and a foreground data-sync download service, progress, pause/retry and removal.
- Add a Downloads tab and no-login entry; complete audio works without a server
  ping. Preserve collection order and duplicate tracks in SQLite.
- Prefer complete local copies; a cache-only data source prevents offline playback
  from requesting the network or treating partial files as ready.
- Keep signed URLs/credentials out of the index and cache redirect metadata;
  resolve fresh authentication in memory from session/Keystore credentials.
- Add default unmetered-network requirements, configurable storage caps and local
  artwork. Sign out stops downloads/revokes credentials but retains local audio.
- Add Tabler download/trash/check assets and mock-server/UI/airplane-mode tests.
- Pass 32 JVM, 21 native and 6 appearance tests against the same APK; retain
  reviewed native Downloads/player/login images under `docs/images/0.2.0/`.
- Keep emulator airplane-mode tests observable through a verified loopback ADB
  transport; capture Downloads with root PixelCopy after rejecting a blank race.
- Handle Android data-sync timeout by pausing downloads and stopping the service;
  include the permission needed by older-Android persisted download scheduling.

## 0.1.4 — 2026-12-08

- Apply the approved Tabler Icons 3.56.0 assets to playback, navigation, queue,
  favorites, connection presets, password visibility and artwork placeholders.
- Use outline `repeat` / `repeat-once`, as approved after the first preview;
  preserve modes, tint, callbacks and rightmost placement.
- Keep the original Navify brand mark, white circular play/pause control, native
  seek bar, layout and scoped Now Playing translucency unchanged.
- Vendor 24 original MIT-licensed SVGs and hashes, generate bundled native Compose
  vectors reproducibly, and include the license in the APK. No runtime fetching.
- Add asset/style/mirroring JVM tests. All 28 JVM, 15 API-36 ATD and 5 focused
  appearance tests pass; actual Android popup/login captures were reviewed and
  retained under `docs/images/0.1.4/`, tied to the tested APK hash.
- Credit Tabler Icons and its MIT-licensed source in the GitHub README and release
  notes. Offline downloads remain planned, not implemented.

## 0.1.3 — 2026-12-08

- Reproduced the user's screenshot mismatch with a failing native artwork-ratio
  test; the old popup used a square instead of the approved compact rectangle.
- Replaced the thick default seek-bar visuals with a 3dp white track and 14dp round
  thumb while preserving native seeking, accessibility and RTL direction.
- Align artwork height, typography, spacing, control icon sizes and repeat/queue
  labels with the approved mockup. Keep the repeat button's behavior and position.
- Blur the underlying library only while the popup is open on Android 12+; use a
  denser dark translucent sheet on older Android instead of unsupported blur.
- Extract the real popup content for native layout tests and screenshot capture
  using local sample state. No saved credentials or real music server are accessed.
- Settings displays the actual build version instead of the old hardcoded 0.1.0.
- Verified 25 JVM tests, 15 ATD tests after a fresh cold boot and 5 full-Android
  appearance tests. An earlier ATD repeat froze; non-rendering screenshot calls
  were removed and the final run passed.
- Failed/incomplete retries now invalidate stale passing evidence. Packaging checks
  test counts, APK identity, native visual review and published image hashes.
- Reviewed native popup/login captures are present under `docs/images/0.1.3/` with
  APK-bound metadata. The popup is a raw RGBA Android dialog-window PixelCopy plus
  a separately labelled crop/dark-matte preview, not a full-phone screenshot.
  Login is a full-display native capture using generic examples and no account.
- Current-version app text, documentation and release paths are aligned to 0.1.3;
  historical changelog/test versions are retained rather than relabelled.

## 0.1.2 — 2026-12-08

- White circular play/pause and white rounded previous/next controls in Now Playing.
- Dark translucent background only on the expanded Now Playing popup; library,
  login, mini-player and other sheets retain their existing styling.
- Repeat icon, tint, modes and far-right position are preserved. No playback-engine,
  credential-storage or server-configuration changes.
- Transport controls retain accessible labels, buffering pause and 48dp touch targets.
- Four new isolated Compose tests cover transport callbacks, pause while buffering,
  repeat cycling/placement at narrow widths and the popup alpha/color contract.
- 25 JVM tests and all 10 API-36 emulator tests passed. Physical-phone appearance
  and playback acceptance are not implied by the HTML mockup or UI color contract.
- Higher Android version code and the existing signing certificate permit an
  in-place update without deleting saved logins.

## 0.1.1 — 2026-12-08

- Original Tailscale/Home Wi-Fi buttons autofill one editable server field.
- Personal preset addresses come from ignored `.env`; public source has no personal
  server IPs. Generic builds can disable local presets explicitly.
- Save login is opt-in and off by default; opted-in credentials are encrypted with
  Android Keystore and reconnect to the chosen endpoint on launch.
- Session-only authentication revokes any stale saved login. Failed authentication
  does not overwrite it. Saved-login retries can manually select another preset.
- New HTTP endpoint selection resets the explicit trust acknowledgement.
- Login quote: Marcus Aurelius, *Meditations* 7.59.
- README explains the motivation, stack, Sisyphus storage, external Downtify workflow,
  Navidrome library, installation and curl downloads.
- 25 JVM tests and 6 API-36 emulator tests pass, including display-off queue playback,
  Compose login interactions and actual Keystore persistence/revocation.
- Physical-phone acceptance and automatic cross-network failover remain out of scope
  of these test results. This is a debug-signed personal test build, not a Play Store release.

## 0.1.0 — 2026-12-08

- Native Compose browsing, Subsonic-compatible API and foreground Media3 playback.
- Playlists, albums, favorites, search, shuffle/repeat and media controls.
- Initial encrypted login storage and mock/native test harnesses.
- Historical verification: 20 JVM tests and 2 display-off emulator queue tests.
