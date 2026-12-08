# Changelog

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
