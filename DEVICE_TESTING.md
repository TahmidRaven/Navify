# Navify device acceptance

An APK build or JVM test does not prove Android screen-off playback. Run these
checks on an Android phone/emulator and record the device, Android version and
result. Do not use a real account in automated test fixtures.

## v0.6.1 hold-to-seek

**76 JVM and 62 native API-36 tests passed** on `Navify_Visual_API36`.
Evidence: `test-evidence/player-navigation/20261219-153837.json`.
APK SHA-256: `1ad0e8a678c76f5f9741498fc4c7aad9cdc032a83b746c77b5f6d3b9ff9e9138`.
This includes native repeated-hold, release/cancel/hidden/lifecycle/track-change,
mini-player/accessibility, unprepared-queue relative seeking and branding checks.

Check the new launcher/round/themed icon, login logo and playback/download status
icons. Android launchers may cache an old icon until refresh/restart. Notification
icons must remain recognizable when Android tints them; favicon assets are for
repository/web previews, not a native app runtime feature.

1. In Now Playing, tap Next/Previous and verify normal track navigation. Hold each
   instead: repeated seeking starts after a long press, without skipping on release.
2. Check short music and multi-hour audio, streamed and downloaded, playing and
   paused. Holding must not change play/pause; seek to both boundaries safely.
3. Repeat in expanded lyrics and on the mini-player Next button. A mini-player
   hold must not open the player. Progress-bar dragging remains available.
4. Release, drag off/cancel, close the player, switch tracks, background the app
   and turn the display off during a hold. Seeking must stop, not run unattended.
5. TalkBack long-click should perform one two-second seek without starting a loop.
   Notification/lock-screen button hold behavior is unchanged.

Physical-phone gesture and lifecycle acceptance remain required; emulator results
are recorded against the final APK, not inherited from v0.6.0 below.

## v0.6.0 long audio and playback resume (historical)

**74 JVM and all 53 native API-36 tests passed** on `Navify_Visual_API36`.
Evidence: `test-evidence/player-navigation/20261219-145734.json`.
APK SHA-256: `6f61fc127947908b9dbb47c061a851c31c3c6ff184112e7bfab16085ab82f2ec`.
The native tests cover independent five-second sampling, player/store recreation,
matching-account online and offline ViewModel restoration, long-audio UI labels,
and existing screen-off queue advancement. The online test waits for both metadata
and position because MediaController can deliver the seek acknowledgement later.
These are not full OS process-death/reboot or physical-phone tests.

1. Check `59:59` → `1:00:00`, multi-hour duration/seek labels, expanded lyrics and
   short tracks retaining `m:ss`.
2. With a saved login, play a later item in a queue and seek beyond an hour. Pause,
   reopen after process death and reboot; verify song, queue, position, shuffle and
   repeat. Reopening must not autoplay. Tap Play and check playback/advancement.
3. While playing with the screen off, wait over five seconds before force-stopping
   the app. Reopen and verify progress is within the checkpoint interval (recent
   async disk writes can be lost). An ordinary UI close must not pause live audio.
4. Repeat with fully downloaded audio while offline and with no saved login.
   Session-only online queues need the original account to sign in again; another
   account/route must never authenticate the old queue. Missing downloads defer restore.
5. Start another track during startup: it must win over a pending restore. Explicit
   Stop/sign-out must not resurrect the old queue after reopening.
6. Upgrade acceptance applies only once a checkpoint-enabled build has saved state;
   older published versions have no checkpoint to migrate. Keep app data/signing key.

Native fixtures recreate the player/store and use synthetic metadata, not a real
music server. They do not alone establish full process-death/reboot or phone behavior.

## v0.5.1 compact lyrics and opening latency

The player now places a single synced lyric line directly under artwork. Tap it
to expand; plain lyrics use an explicit label rather than fake synchronization.
Long lines ellipsize. Errors open the expanded view for details and Retry.
The published v0.5.0 APK still has the earlier bottom lyrics card.

Build and **70 JVM tests passed**. Eight focused native tests passed against
0.5.1, including lyrics, dismissal, synchronous selection and the
real-frame opening regression. All **46 native tests passed**, including
screen-off/offline playback. Evidence: `test-evidence/player-navigation/20261210-144125.json`.
APK SHA-256: `bb4e6b3cb2dc8b2d3038f87e1cd5d6595740a4466a24aa3649de15da140c504b`. Only
`Navify_Visual_API36` is used for these checks.

The old window-per-tap negative-control fixture measured **788.04 ms** from the
MiniPlayer callback to first draw; the retained/premeasured activity-window overlay
measured **48.91 ms**, then **61.51 ms**, and **37.30 ms** in the final suite. These use real
Choreographer frames without Compose's virtual test clock. The regression requires
<=100 ms in the isolated fixture; it does not measure GPU/display presentation,
OS touch delivery, network/audio startup or the user's physical phone. The original
Compose-rule wall-clock probes included test idling overhead and are not benchmarks.

The opt-in `legacyOpening=true` instrumentation argument deliberately enables the
historical slow window construction as a negative control. Its expected failing
log and the passing candidate log are retained under `test-evidence/player-navigation/`.
The normal suite never enables it.

Phone acceptance: verify artwork → lyric → title ordering, tap-to-expand/back,
readability at enlarged font sizes, pause/forward/backwards seeks, track changes,
plain/no-lyrics/error states, and unchanged queue/Download/playback controls.
Physical-phone performance and live provider availability are not certified by
sample-state emulator tests. No app test contacts the real music server.

## v0.5.0 lyrics and player navigation (published)

Version 0.5.0 / code 10 is a personal debug-signed prerelease. Use only the
owned-emulator runner for automated testing:

```text
python tools/player_navigation_check.py --all --screenshots
```

`LyricsUiTest` exercises synced highlighting, timestamp seeking, plain lyrics,
loading/error/retry/expand, transport callbacks and the actual expanded native
window using original sample lyrics. The full suite also retains the existing
mock-server, offline, display-off playback and encrypted-account checks. No test
uses a real server or account. The final local build passed **70 JVM / 43 native
API-36 tests**, including existing screen-off and offline playback. Evidence:
`test-evidence/player-navigation/20261210-124019.json`. Reviewed sample capture:
`design/lyrics/lyrics-native-20261210-124019.png`. APK SHA-256:
`9fb2cd540bc6132bc00228b2205244fb0bacca66a639e9181dd2ae75939d1dd4`.

`PlayerNavigationTest` reproduced the old player still blocking library input
180 ms after dismissal, then passed after removing the wait-for-sheet-animation
path. This is a virtual-frame Compose regression, not a physical-phone stopwatch.

Phone acceptance still required:

1. Install the preview over the existing app without uninstalling; verify saved
   login, offline audio and playlists remain available.
2. Open Now Playing, scroll to Lyrics and expand it. Confirm synchronized lyrics
   follow playback, a manual scroll suspends following and Follow lyrics resumes.
3. Tap a timed line and check audio seeks to that line. Pause, seek backwards,
   skip tracks and switch accounts; lyrics must not keep the wrong track/account.
4. Verify plain/empty/provider-error cases and Retry, without blocking controls.
5. Back from expanded lyrics returns to the player; Back/outside/downward drag on
   its handle returns to the same library position. Check tap/open/dismiss latency
   on the actual phone, with both warm/cold artwork and online/offline playback.
6. Screen-off playback and queue advancement must remain independent of this UI.
   Offline lyric persistence and word-by-word karaoke are not implemented.

## v0.4.0 status (published release)

Current build **0.4.0 / code 9** adds manual and opt-in daily GitHub update
checks. **60 JVM / 38 native API-36 / 8 focused appearance tests passed**.
Reviewed captures and test evidence match APK SHA-256
`1739e049259f4791c3c3b701132142c893db3350ab5c2dfd45a2a348bca1ccc7`.
The native suite covers consent persistence, manual checking, safe errors, APK
package/version/current-signing-certificate validation and scoped installer URI
sharing, plus existing offline/reporting/playback regressions. It does not launch
the real installer or replace the test app during instrumentation. Real 24-hour
cadence, phone/OEM/older-Android permission/install and future-version replacement
remain unverified. The versioned release is v0.4.0.

### App-update phone acceptance

1. Install the new build manually once; v0.3.0 has no in-app updater. Confirm App
   updates is accessible without login and from normal/offline settings.
2. Daily checking starts off. A manual check should report up to date when no
   newer release exists, a safe offline/rate-limit error when unavailable, and
   never confuse a failed request with up-to-date status.
3. With a future newer same-key release published, inspect its version/notes and
   official URL. No APK should download until you tap Download update. Cancel
   midway and retry; this must not remove downloaded music.
4. After verification, tap Install update. Confirm the restart warning. Grant
   Android's allow-updates-from-Navify permission if requested, return and tap
   Install again. Cancel the system installer once; no app replacement should
   occur. Then explicitly approve an authorized update when ready to stop music.
5. Confirm package/signing continuity, higher version code, retained saved login,
   downloads and preferences. Queue/process restoration is not promised.
6. Opt into daily checks; observe a later network-constrained check. Android may
   defer it beyond 24 hours. Updates appear in-app, not as notification prompts or
   silent downloads. Disable and confirm no new periodic metadata checks start.
7. Test on the oldest supported Android and an OEM phone; unknown-source settings,
   package installation and background scheduling may differ.

Automated tests use loopback fake GitHub responses or the owned emulator's existing
APK as an identity fixture; they do not install an upgrade or access real server
accounts. Full future-version replacement and actual 24-hour cadence require
separate manual acceptance; an assembled APK is not evidence for those paths.

## v0.3.0 status (historical)

Current build **0.3.0 / code 8** adds service-owned listening reports and a durable
account-scoped outbox. **44 JVM / 28 native / 7 focused appearance tests passed**.
The actual media service qualified a local 34-second listen with activity/display
off, retained it through a mock-server outage and retried its original start time
after recovery. Outbox reopen, acknowledgement deduplication, account/logout/
disable isolation, confirmed clearing and downloaded-owner metadata are covered.
All tests use mock servers. Existing airplane-mode offline advancement also passes.
Reviewed versioned captures and tests match APK SHA-256
`3e012e0d33828be9b9d6ced19ae0e586b33038c5a9da03e28323908b398db7f2`.
Physical-phone acceptance, reboot scheduling and lost-acknowledgement behavior
remain unverified; exact-once server delivery cannot be guaranteed by this API.

### Listening-report acceptance on a phone

1. In Settings, confirm reporting is on. Listen to a >=30s track for half its
   duration or four minutes, whichever comes first. Verify Navidrome records it.
2. Pause/buffer and seek forward; neither should add listening time. Skip early:
   no play should report. Repeat/replay a qualified track: each visit can report.
3. Download a track, disconnect the server/network and listen with the screen off.
   Confirm a queued record. Reconnect the original endpoint/account and sync;
   history should use the original listen start, not the reconnect time.
4. Repeat after process death with saved login, then with session-only login
   (sign back in). A previously acknowledged visit must not normally resend.
5. Disable reporting during playback; disabled time must not count. Pending
   records remain until enabled or explicitly cleared. Confirm clear-pending
   asks first and does not alter server counts. Check standalone Downloads settings.
6. Sign out or switch accounts; the old account's pending records must not submit
   to the new account. Return to the original exact endpoint URL and username.
   LAN/Tailscale aliases are separate owners; no automatic migration is provided.

Use only your authorized manual acceptance account. Automated tests use mock
servers exclusively. No external scrobbler is configured, though existing server
forwarding applies. Lost acknowledgements may produce duplicate retries because
Subsonic has no client idempotency token. Physical-phone acceptance is pending.

## v0.2.1 status (historical)

Current version **0.2.1 / code 7** puts Your queue and icon + Download on one
row. Native assertions check 320dp alignment/non-overlap, both click callbacks and
the hidden-download state. **32 JVM / 21 native / 6 appearance tests passed**.
Reviewed new native captures match tested APK SHA-256
`a333229710aa40309699ca7bf26ef03433db3bf03a3dfb5e3db9e6918f3fa750`.
The service-owned offline queue/airplane-mode tests pass too. Physical-phone
acceptance remains separate; the versioned release is v0.2.1.

## v0.2.0 status (historical)

Current version **0.2.0 / code 6** adds song/collection downloads and no-login
offline playback. **32 JVM, 21 native API-36 and 6 focused appearance tests pass**.
Tests use a loopback mock server and generated audio, never a real account/library.
Reviewed Downloads/player/login images and the tests match APK SHA-256
`226af6265e674d86ee4426ef26d0c8b8f39716b63656acd83832a17a5e583125`.
Physical-phone acceptance remains pending; the versioned release is v0.2.0.

The focused offline run passed download/reopen-without-login, removal, byte-range
resume and actual-service queue advancement with airplane mode enabled, the mock
server stopped and display off. The initial whole-suite run lost its default ADB
transport during airplane mode, so it is not a passing result. The runner now
verifies and uses the owned emulator's explicit loopback transport; the final full
21-test run passed, including real foreground download-service enqueue and
saved-order persistence. The native screenshots were recaptured/reviewed against
the identical final APK. Initial failures were not reused as passing evidence.

Still requiring device acceptance: real-server formats/artwork, metered-network
transitions, low-disk/storage-cap exhaustion, Android's long-running data-sync
quota and older-Android restart scheduling. Airplane-mode tests use an owned
emulator, not a physical phone. A local catalog reopen/ViewModel recreation is
tested; complete process-death queue restoration is not implemented.

## v0.1.4 status (historical)

Current version **0.1.4 / code 5** applies the approved Tabler icon assets,
including both repeat variants. All 28 JVM and 15 native API-36 ATD tests passed;
all 5 focused visual-emulator tests also passed, and the native popup/login
captures were reviewed. Evidence matches APK SHA-256
`9834a1148bcd43220766b0a5886ad64cb94b8cfe9cfb8897718057ba5d84fd63`.
The v0.1.3 results below do not certify this changed APK. Physical-phone
acceptance remains pending; the versioned release is v0.1.4.

## v0.1.3 status (historical)

Current build: **0.1.3**, version code **4**. Final verification passed 25 JVM
tests, 15 API-36 ATD tests and 5 focused appearance tests on the full Android visual
emulator. A prior ATD repeat froze; capture calls were removed from non-rendering
ATD runs and the fresh cold-boot rerun passed. Reviewed sample-data images and their APK hash are
documented in [docs/SCREENSHOTS.md](docs/SCREENSHOTS.md). The visual emulator used
for those captures is now stopped. Physical-phone acceptance is still pending;
the versioned release is v0.1.3.

## Automated native tests

Use the owned-emulator runner, never a personal phone installation:

```text
python tools/device_test.py
```

`BackgroundPlaybackTest` queues three generated silent WAV files, stops an
isolated debug-only activity, turns the test emulator display off, and requires
two automatic transitions through the actual Media3 media service. It tests both
sequential and shuffle queues. It does not initialize production saved accounts,
download music or modify any server playlists.

`LoginScreenTest` verifies autofill buttons, optional saving and HTTP-consent reset
using example endpoints and no production ViewModel. `AccountVaultTest` verifies
real Android Keystore storage and revocation. It clears the test app's credential
store before and after each test, so it must never run on a personal install.
`PlayerControlsTest` checks transport actions, pause while buffering, repeat modes
and far-right placement in a narrow layout, and the Now Playing alpha/color
contract. These are interaction/configuration checks, not a screenshot-based
appearance acceptance test. The historical v0.1.2 suite had ten native tests in total.

The v0.1.3 suite adds `NowPlayingAppearanceTest`: compact artwork geometry,
thin track/round thumb bounds and native seeking, scoped backdrop/older-Android
fallback configuration, and the actual popup fixture. That historical suite expected
fifteen native tests, including sample-only login capture. v0.3.0 expects 28 native
tests, including reporting persistence/UI and a listening-settings capture. A separate full Android
visual emulator is used to review rendered captures, since the ATD image's
screenshots are black. The popup capture is the dialog window, not the full display
or a rendered acceptance check of the backdrop blur; login uses a full-display capture.

`python tools/now_playing_check.py --serial emulator-5582` asserts the owned visual
AVD name, builds/installs only to that emulator, and requires a non-flat native
capture. It does not initialize real saved accounts or the production ViewModel.

This test controls the test app's playback queue. Do not run it against an install
you are actively using for music. The owned-emulator runner is:

```text
python tools/device_test.py
```

Emulator display-off behavior is not proof of a physical phone's keyguard,
manufacturer battery controls, Bluetooth behavior or VPN policies.

## Physical phone checklist

1. Install the APK and enter the Navidrome account in the app, not in source code.
2. For HTTP over Tailscale, keep Tailscale connected before opening the app.
3. Load a real playlist with at least three available songs and tap **Play**.
4. Confirm the notification and lock-screen media title, art and controls.
5. Seek the first song near the end, lock the phone and confirm automatic next.
6. Leave it locked through another transition. No manual Next or unlock.
7. Return to Navify: the current track, queue and progress should match playback.
8. Test headphones unplugged, another app taking audio focus, pause/resume, shuffle
   and repeat. Test a temporary network outage and the retry/error display.
9. Sign out: playback stops, the queue clears, and reopening requires a login.
10. With Save login off, end the app process and reopen: sign-in should be required.
11. With Save login on, reopen: the chosen endpoint should reconnect. If unavailable,
    select the other preset on the saved-login retry screen and acknowledge HTTP
    trust when applicable. Automatic network failover is not implemented.
12. Expand Now Playing: verify white transport controls, a dark translucent popup
    background, compact artwork, thin seek track/round thumb and unchanged repeat
    placement/modes. On Android 12+, check the scoped underlying-library blur;
    on older Android, check the denser translucent fallback. Check seeking and RTL
    gestures where applicable. Dismiss it and confirm that the library and
    mini-player remain opaque and otherwise unchanged.

Record any limitations accurately. A native media service avoids browser-tab
freezing but cannot override every manufacturer's battery controls or repair a
suspended VPN connection.
