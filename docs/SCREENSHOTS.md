# Navify screenshots

## 0.6.1 — New app branding and hold-to-seek

<img src="images/0.6.1/app-icon-native-20261219-153837.png" alt="Navify 0.6.1 supplied artwork rendered by Android AdaptiveIconDrawable" width="150">

<img src="images/0.6.1/login-native-20261219-153837.png" alt="Native Navify 0.6.1 login with the new app icon and generic fixture endpoint" width="260">

[Long-audio player](images/0.6.1/long-audio-native-20261219-153837.png) ·
[Compact lyrics](../design/lyrics/compact-lyrics-native-20261219-153837.png) ·
[Expanded lyrics](../design/lyrics/lyrics-native-20261219-153837.png)

Visually reviewed captures from `Navify_Visual_API36`, bound to the same APK that
passed **76 JVM and 62 native API-36 tests**. The app-icon image is an Android
`AdaptiveIconDrawable` rendered into a 512×512 bitmap, not a screenshot of a home
screen. Login is a native full-display fixture with a generic endpoint and no
credentials; player/lyrics are activity-overlay captures with synthetic metadata,
original sample lyrics and fallback artwork. They are not HTML mockups.

Gesture behavior is verified by native input/callback and service tests, not by
these still images: holds repeat, do not skip on release, and stop after cancellation,
hiding, track changes or lifecycle pause. Source artwork and favicon variants:
[branding provenance](../design/branding/README.md). Tabler action icons are unchanged.

Evidence: `test-evidence/player-navigation/20261219-153837.json`. APK SHA-256:
`1ad0e8a678c76f5f9741498fc4c7aad9cdc032a83b746c77b5f6d3b9ff9e9138`.
Physical-phone gestures/launcher caching/OEM behavior and full process-death/reboot
still need acceptance. Older images below retain their historical version.

## 0.6.0 — Long-audio timestamps and paused resume

<img src="images/0.6.0/long-audio-native-20261219-145734.png" alt="Native Navify 0.6.0 paused sample player showing 1:00:00 elapsed of 2:00:00" width="320">

[Compact lyrics](../design/lyrics/compact-lyrics-native-20261219-145734.png) ·
[Expanded lyrics](../design/lyrics/lyrics-native-20261219-145734.png)

These visually reviewed native activity-overlay captures use synthetic track
metadata, original sample lyrics and fallback artwork on `Navify_Visual_API36`.
They are not HTML mockups, live-library captures or phone certification. The
long-audio fixture is paused and omits the optional Download action; the separate
compact-lyrics fixture verifies that action remains present. Empty backdrop areas
belong to the isolated fixture, not the real library.

**74 JVM and 53 native API-36 tests passed**, including `59:59` → `1:00:00`, a
two-hour duration, seeking below an hour in expanded lyrics and paused online/
offline restoration. APK-bound evidence:
`test-evidence/player-navigation/20261219-145734.json`. APK SHA-256:
`6f61fc127947908b9dbb47c061a851c31c3c6ff184112e7bfab16085ab82f2ec`.
Player/store recreation is tested; full OS process-death/reboot, OEM behavior and
physical-phone restart/resume still need acceptance. Older images below retain
their historical version and do not certify this APK.

## 0.5.1 — Compact lyrics and retained player overlay

<img src="../design/lyrics/compact-lyrics-native-20261210-144125.png" alt="Native Navify 0.5.1 player with one lyric line directly under artwork and original sample text" width="320">

<img src="../design/lyrics/lyrics-native-20261210-144125.png" alt="Native Navify 0.5.1 expanded synced sample lyrics after tapping the compact line" width="320">

These visually reviewed 1080×2400 RGBA images capture the production overlay in
the activity's Compose tree on the owned API-36 visual emulator. They are not
separate dialog-window captures or HTML mockups. Original sample text and fallback
artwork are used; no personal account or real server is accessed. Empty backdrop
areas are part of this isolated fixture, not a screenshot of the real library.

All **70 JVM and 46 native API-36 tests passed**.
APK-bound evidence: `test-evidence/player-navigation/20261210-144125.json`.
APK SHA-256: `bb4e6b3cb2dc8b2d3038f87e1cd5d6595740a4466a24aa3649de15da140c504b`.
The fixture tests tap-to-expand/back and visible playback/queue/Download controls.
It does not certify phone latency, GPU presentation, live artwork/providers or
every device/font size. The older animated design GIF describes the historical
0.5.0 bottom-card design, not this compact-line revision.

## 0.5.0 — Synced lyrics, actual Android capture

The production lyrics composable was captured inside the production player dialog
on the owned Google API-36 visual emulator, using original sample lyrics and no
real server/account. This is a native dialog-window PixelCopy, not a whole-phone
capture or the separately labelled animated mockup.

<img src="../design/lyrics/lyrics-native-20261210-124019.png" alt="Native Navify 0.5.0 synced lyrics with sample line highlighted and playback controls" width="320">

All **70 JVM and 43 native API-36 tests passed**, including existing screen-off and
offline playback. APK-bound evidence:
`test-evidence/player-navigation/20261210-124019.json`. The tested APK SHA-256 is
`9fb2cd540bc6132bc00228b2205244fb0bacca66a639e9181dd2ae75939d1dd4`.

The image was visually reviewed. It does not prove live-provider availability,
real-phone rendering/latency or GPU backdrop blur. The
[animated design GIF](../design/lyrics/navify-lyrics-mockup.gif) is illustrative,
not a recording of Android or a timing benchmark. Older captures below retain
their original version/evidence; they do not certify the new APK.

## 0.4.0 — App updates, actual Android captures (historical)

Production composables captured on the owned Google API-36 visual emulator,
1080×2400 at 420 dpi, using injected local state and generic login addresses.
These are **native Android captures, not HTML mockups**. The update image's
**0.5.0 available** state is illustrative only: it does not claim that release
exists. Daily checking is shown off, matching the production default.

All **60 JVM, 38 native API-36 and 8 focused appearance tests passed**.
Images were visually inspected. The APK-bound capture metadata
in `test-evidence/appearance-result.json` identifies SHA-256:

`1739e049259f4791c3c3b701132142c893db3350ab5c2dfd45a2a348bca1ccc7`

<img src="images/0.4.0/updates.png" alt="Native Navify 0.4.0 app update settings, illustrative future-release state" width="320">
<img src="images/0.4.0/login.png" alt="Native Navify 0.4.0 generic login with App updates entry" width="320">
<img src="images/0.4.0/now-playing.png" alt="Native Navify 0.4.0 preserves approved queue and Download player row" width="320">
<img src="images/0.4.0/downloads.png" alt="Native Navify 0.4.0 Downloads with local fixture data" width="320">
<img src="images/0.4.0/listening.png" alt="Native Navify 0.4.0 listening settings with illustrative totals" width="320">

Updates, Downloads and listening settings are Compose-root PixelCopy images;
login is a full-display capture. Player is the inspected crop/dark-matte preview
of the retained [native dialog-window capture](images/0.4.0/now-playing-window.png),
not a full-phone/backdrop image. No real account or personal server is used, and
the fixture performs no real GitHub check, APK download or installation.
Images do not certify Android installer behavior, future-version replacement,
24-hour scheduling, physical phones or backdrop blur. `design/app-updates.html`
remains the separately labelled preview mockup. The update-capable APK must first
be installed manually; v0.3.0 cannot check for updates itself.

## 0.3.0 — Listening settings, actual Android captures (historical)

Captured production composables on the owned Google API-36 visual emulator,
1080×2400 at 420 dpi, using injected local sample state and generic login
addresses. These are **native Android captures, not HTML renders**. The listening
settings image shows illustrative pending/reported totals, not a real account.

All **44 JVM, 28 native API-36 and 7 focused appearance tests passed**.
Images were visually inspected. Historical
[capture metadata](https://github.com/TahmidRaven/Navify/blob/v0.3.0/test-evidence/appearance-result.json) records review, exported image hashes and
the matching APK SHA-256:

`3e012e0d33828be9b9d6ced19ae0e586b33038c5a9da03e28323908b398db7f2`

<img src="images/0.3.0/listening.png" alt="Native Navify 0.3.0 listening settings with illustrative totals" width="320">
<img src="images/0.3.0/now-playing.png" alt="Native Navify 0.3.0 preserves the compact queue and Download row" width="320">
<img src="images/0.3.0/downloads.png" alt="Native Navify 0.3.0 Downloads with sample state" width="320">
<img src="images/0.3.0/login.png" alt="Native Navify 0.3.0 login with generic example address" width="320">

Listening settings and Downloads are Compose-root PixelCopy images, not whole
phone frames. Settings uses the shared production reporting composable without
initializing the production account or server. The player preview crops empty
window margins and mattes alpha onto `#0B0F12`; its
[unmodified dialog-window capture](images/0.3.0/now-playing-window.png) is retained.
Login is a full-display capture. No real credentials, server addresses or library
are used. These images do not prove backdrop blur or physical-phone behavior.
`design/listening-reporting.html` remains a separately labelled preview mockup.

## 0.2.1 — Compact player action row, actual Android captures (historical)

Your queue and icon + Download share one centered row. The production composables
were captured on the owned Google API-36 `Navify_Visual_API36` emulator, 1080×2400
at 420 dpi, with injected local sample state and generic login addresses. These
are **native Android captures, not HTML renders**.

All **32 JVM, 21 native and 6 focused appearance tests passed**. Images were
visually inspected; historical [capture metadata](https://github.com/TahmidRaven/Navify/blob/v0.2.1/test-evidence/appearance-result.json) records review,
capture/export hashes and matching tested APK SHA-256:

`a333229710aa40309699ca7bf26ef03433db3bf03a3dfb5e3db9e6918f3fa750`

<img src="images/0.2.1/now-playing.png" alt="Native Navify 0.2.1 queue and Download on one row" width="400">
<img src="images/0.2.1/downloads.png" alt="Native Navify 0.2.1 Downloads with local sample state" width="320">
<img src="images/0.2.1/login.png" alt="Native Navify 0.2.1 login with generic address and no-login Downloads entry" width="320">

[Raw native dialog-window PNG](images/0.2.1/now-playing-window.png) is 1080×2400
RGBA. The displayed 1050×1921 RGB popup crops empty margins `[15, 479, 1065, 2400]`
and mattes alpha onto `#0B0F12`; it is not a complete display/backdrop capture.
Downloads is a 1080×2400 RGBA Compose-root PixelCopy; progress/metadata are
illustrative fixture state, not proof of a live server download. Login is a
1080×2400 RGB full-display capture. No real credentials/server/library is used.

The same-row, non-overlapping action geometry and both callbacks are verified at
320dp. Hidden Download state is verified too. Rendering on real phones, older
Android, runtime RTL and large font scales remains separate acceptance work.
`design/player-actions-inline.html` remains a labelled mockup only.

## 0.2.0 — Actual Android Downloads, player and login (historical)

The images under `docs/images/0.2.0/` come from the production composables running
on the owned Google API-36 `Navify_Visual_API36` emulator (1080×2400, 420 dpi).
All **6 focused appearance tests passed**, and these images were reviewed.
All **32 JVM and 21 native tests** also passed against this exact APK, including
the real download-service enqueue path and offline screen-off queue advancement.
They are **not HTML mockups**. No production ViewModel, real account or real
server/library is initialized by the appearance fixture.

Capture metadata and reviewed image hashes are in
[historical 0.2.0 metadata](https://github.com/TahmidRaven/Navify/blob/v0.2.0/test-evidence/appearance-result.json), tied to APK SHA-256:

`226af6265e674d86ee4426ef26d0c8b8f39716b63656acd83832a17a5e583125`

<img src="images/0.2.0/downloads.png" alt="Native Navify 0.2.0 Downloads screen with local sample state" width="320">
<img src="images/0.2.0/now-playing.png" alt="Native Navify 0.2.0 player with Download song action" width="320">
<img src="images/0.2.0/login.png" alt="Native Navify 0.2.0 no-login Downloads entry and generic example address" width="320">

- **Downloads:** 1080×2400 RGBA PixelCopy of the actual Compose root, not a full
  phone/display frame. Titles, byte counts, playlist membership and progress are
  injected sample state; the screenshot itself is not proof of network download
  completion. Separate mock-server/native playback tests cover functionality.
- **Player:** [raw RGBA dialog-window capture](images/0.2.0/now-playing-window.png)
  is 1080×2400. The 1050×2047 RGB display derivative crops empty window margins
  `[15, 353, 1065, 2400]` and mattes alpha onto `#0B0F12`. It does not show the
  underlying library or independently prove blur on a phone.
- **Login:** full-display RGB native capture, 1080×2400, generic example address,
  empty credentials and illustrative downloaded count. The form scrolls.

An initial whole-display Downloads capture raced composition and was rejected as
blank. The capture now uses PixelCopy of the Compose root and retains a non-flat
pixel check; rejected images are not published as evidence.

The HTML `design/offline-downloads.html` remains a labelled design mockup. Real
phone rendering/battery/VPN, old Android, RTL gestures and non-default font scales
remain separate acceptance work. Icon source is credited below and in README.

## 0.1.4 — Tabler icons, actual Android captures (historical)

The images in `docs/images/0.1.4/` were captured from the real popup/login
composables on the owned full Google API-36 `Navify_Visual_API36` emulator,
1080×2400 at 420 dpi. Local sample state only: no real account, library or personal
server endpoints. They are **not HTML mockups**.

All 28 JVM tests, 15 API-36 ATD tests and 5 focused appearance tests passed. The
native popup and example-address login images were visually inspected.
[Historical 0.1.4 metadata](https://github.com/TahmidRaven/Navify/blob/v0.1.4/test-evidence/appearance-result.json) records review, source/export hashes,
crop bounds and matching APK SHA-256:

`9834a1148bcd43220766b0a5886ad64cb94b8cfe9cfb8897718057ba5d84fd63`

<img src="images/0.1.4/now-playing.png" alt="Native Navify 0.1.4 Now Playing with approved Tabler icons" width="400">
<img src="images/0.1.4/login.png" alt="Native Navify 0.1.4 login with Tabler presets and generic addresses" width="320">

[Unmodified 0.1.4 native dialog-window PNG](images/0.1.4/now-playing-window.png).
The popup is a dialog-window PixelCopy, not a complete phone/backdrop capture.
The display derivative crops empty window margins `[15, 479, 1065, 2400]` and
mattes alpha onto `#0B0F12`; raw image 1080×2400 RGBA, display preview 1050×1921 RGB.
Login is a full-display native screenshot. Capture mechanics/limits below still
apply; these images do not prove physical-phone blur, real login or VPN behavior.

Icon source: [Tabler Icons](https://tabler.io/icons), version 3.56.0, MIT.
Original SVGs, license and generation details: [third_party/tabler](../third_party/tabler/README.md).
Only the original Navify brand mark stays Material; repeat now uses Tabler.

The captures show the popup, repeat-all state and login viewport, not every icon
in every state. JVM asset/style tests also construct both repeat variants and all
24 vectors; native interaction tests cycle all repeat modes. The HTML contact
sheet is a separately labelled design comparison, not APK rendering evidence.

## 0.1.3 — Native Android captures (historical)

The files under `docs/images/0.1.3/` are captured from the actual Android
composables on the dedicated full API-36 emulator, using local sample state.
They are **not HTML mockups**. No production account, personal server address,
real library or playback service is initialized by the capture fixture.

Captured on the owned Google API-36 `Navify_Visual_API36` emulator (1080×2400,
420 dpi), which is now stopped. All five focused appearance tests passed for this
capture run, and the popup/login images were visually reviewed. Historical
[APK-bound metadata](https://github.com/TahmidRaven/Navify/blob/v0.1.3/test-evidence/appearance-result.json)
records `visual_reviewed: true` and app APK SHA-256:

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
