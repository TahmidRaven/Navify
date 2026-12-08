# Navify

Personal native Android music client for the user's existing Navidrome server.

- Keep the project at `T:\CODE\Navify`. Build-tool downloads and Gradle caches live
  separately at `T:\NavifyBuildTools`; do not commit them.
- Native Kotlin, Jetpack Compose, AndroidX Media3. Do not replace the audio engine
  with a WebView/PWA: reliable screen-off queue advancement is the main purpose.
- Playback belongs to a `MediaSessionService`, not to the activity or its lifecycle.
- Keep server credentials out of source, logs, tests, APK defaults and documentation.
  Persist user-entered credentials encrypted with the device's Android Keystore.
- Never change the real Navidrome server, playlists or media as part of app tests.
  Use a mock Subsonic server for automated protocol tests.
- Preserve existing user work; do not overwrite APKs, signing keys or configuration
  belonging to other iterations. Do not publish, upload or commit without a request.
- Document iterations and verification honestly. An assembled APK is not proof of
  lock-screen behavior on a physical phone.
- Run `python tools/gradle.py testDebugUnitTest assembleDebug` when the toolchain is
  ready. Keep setup instructions and delivery status current in `README.md`.
