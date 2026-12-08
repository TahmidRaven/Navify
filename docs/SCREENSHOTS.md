# Navify screenshots

## 0.1.3 — Native Android captures

The files under `docs/images/0.1.3/` are captured from the actual Android
composables on the dedicated full API-36 emulator, using local sample state.
They are **not HTML mockups**. No production account, personal server address,
real library or playback service is initialized by the capture fixture.

Captured on the owned Google API-36 `Navify_Visual_API36` emulator (1080×2400,
420 dpi), which is now stopped. All five focused appearance tests passed for this
capture run, and the popup/login images were visually reviewed. Version and
APK-bound metadata are in `test-evidence/appearance-result.json`, which records
`visual_reviewed: true` and app APK SHA-256:

`ec0106cdd332f0d0319044976b86040f374483ff9df7dc28de78d1dfeaf41ca2`

The final v0.1.3 APK matches that capture hash. Verification passed 25 JVM tests,
15 ATD tests after a fresh cold boot and 5 focused visual-emulator tests. An earlier
ATD repeat froze; the final run passed after non-rendering capture calls were removed.
The metadata's `published_images` field records the versioned export paths and
hashes. A future rebuilt APK must be checked against fresh matching evidence.

### Now Playing

The actual `NowPlayingDialog`, `NowPlayingContent`, `NowPlayingSeekBar` and
`PlayerControls` are used. The artwork is a local placeholder, and the fixture's
library content is sample data. The exported image captures only the dialog window,
not the underlying library; it does not independently verify backdrop blur.

<img src="images/0.1.3/now-playing.png" alt="Native Navify 0.1.3 Now Playing popup" width="400">

[Unmodified native RGBA dialog-window PNG](images/0.1.3/now-playing-window.png),
captured by PixelCopy of the Android Dialog root.
The display preview above crops only empty dialog-window margins and mattes its
native alpha onto Navify's dark background. It is not an HTML render or a pasted
reconstruction or fictional/composited phone frame. The raw capture retains the
original alpha/window bounds; even though its canvas is display-sized, it is not
a full-display phone screenshot.
The raw PNG is 1080×2400 RGBA; the derived preview is 1050×1921 RGB, using crop
bounds `[15, 479, 1065, 2400]` and matte color `#0B0F12` as recorded by the exporter.

### Login

The actual `LoginScreen` is captured from the full Android display with generic
example address presets, empty credential fields and no account. The form scrolls;
a viewport capture need not show every field at once. The PNG is 1080×2400 RGB.
Those example addresses are not the creator's personal endpoints.

<img src="images/0.1.3/login.png" alt="Native Navify 0.1.3 login with generic examples" width="320">

## Reproduce

```text
python tools/setup_visual_emulator.py
python tools/run_visual_emulator.py
python tools/now_playing_check.py --serial emulator-5582
python tools/export_visuals.py
```

Inspect the exported images, then run `python tools/export_visuals.py --reviewed`
to record the review. This validates capture/APK hashes and records the crop/matte
transformation; it does not publish files remotely by itself.

The runner checks the owned AVD name before installation and requires a non-flat
native capture. Screenshot metadata is recorded in
`test-evidence/appearance-result.json`. Python Pillow is needed for image checks.

These captures verify one emulator's rendering, not real-account login, every
Android version, OEM font scaling, physical-phone battery policies or VPN playback.
The source HTML design in `design/navify-player-controls.html` remains a separately
labelled prototype, not proof of what an APK renders.
