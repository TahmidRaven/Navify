# Navify device acceptance

An APK build or JVM test does not prove Android screen-off playback. Run these
checks on an Android phone/emulator and record the device, Android version and
result. Do not use a real account in automated test fixtures.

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
appearance acceptance test. The v0.1.2 suite has ten native tests in total.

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
    background, and unchanged repeat placement/modes. Dismiss it and confirm that
    the library and mini-player remain opaque and otherwise unchanged.

Record any limitations accurately. A native media service avoids browser-tab
freezing but cannot override every manufacturer's battery controls or repair a
suspended VPN connection.
