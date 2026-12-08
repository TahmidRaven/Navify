# Changelog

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
