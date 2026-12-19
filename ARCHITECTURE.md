# Navify architecture

Current version: **v0.6.1**, Android version code **13**. Settings reads
`BuildConfig.VERSION_NAME`; historical iteration headings below describe when each
contract was introduced, rather than relabelling older implementation history.

## System boundary

UI icon artwork is bundled as native `ImageVector`s in `NavifyIcons.kt`, generated
from 27 pinned Tabler 3.56.0 SVGs. `third_party/tabler/` retains original assets,
checksums and MIT notice; the notice is also bundled inside the APK. Back, logout
and queue preserve their existing auto-mirroring policy. Playback ownership,
protocol and encrypted login contracts remain native.

### Offline ownership (v0.2.0)

`OfflineDownloadService` owns foreground data-sync downloads through a process-wide
Media3 `DownloadManager`. `OfflineLibrary` owns a non-evicting `SimpleCache` under
app-private files, a SQLite DownloadIndex for metadata, a SQLite collection-order
catalog and local artwork. Only completed downloads with all cache spans present
are playable. `PlaybackService` selects a cache-only source for `navify-offline:`
items; missing bytes cannot trigger a network request.

Download request URIs use opaque account-scoped IDs. Credentials and signed stream
URLs are generated only inside the HTTP data source, whose reported URI remains
the opaque request URI: Media3 cannot persist a signed redirect URI. Session-only
credentials stay in memory; saved credentials are obtained from the existing
Keystore vault only when an unfinished download needs HTTP. Explicit sign out
stops unfinished downloads and disables credential resolution. Local audio remains
available until explicitly removed or the app is uninstalled/cleared.

UI startup can open Downloads without authentication and avoids a saved-account
ping when complete local audio exists. Online reconnection remains explicit in
that case. Playback queues remain service-owned. The v0.6.0 checkpoint feature
below adds paused restoration; persisted download collections can also start a new queue.

### Listening reporting (v0.3.0)

`PlaybackListeningTracker` samples the service player with a monotonic clock and
flushes state changes independently of the UI. Media transitions are handled in
one final-state event batch so the next item's duration cannot qualify the old
item. `ListeningCounter` permits one UUID event per visit/repeat: duration >=30s,
threshold min(duration/2, 240s), with paused/buffered/disabled time excluded.
Seek positions are never inputs. An ended track replay starts another visit.

`ListeningStore` persists qualified events and acknowledged UUID tombstones in
private SQLite. Only event ID, opaque owner hash, song ID, original Unix-ms start
time and acknowledgement state are stored. `ListeningReports` owns credential
resolution, account isolation and settings. Download playback resolves the original
owner from the existing DownloadIndex, not the currently selected account.
Endpoint URL plus username defines ownership; aliases/routes are not auto-merged.

`ListeningSyncWorker` uses network-constrained durable WorkManager work with
exponential backoff. Login/network callbacks and manual sync also attempt direct
foreground sync for LAN networks without validated Internet. One mutex serializes
worker/direct submission. Memory or the existing encrypted vault supplies auth;
WorkManager input contains no credentials. Sign-out/disable cancels active sync,
blocks further credential resolution and retains the outbox. An in-flight request
already received by the server cannot be revoked.

Each submission calls `/rest/scrobble.view` with `submission=true` and the original
millisecond timestamp. Acknowledgements mark UUIDs locally; failed attempts remain
pending. The protocol exposes no client idempotency token, so an accepted request
whose response is lost can duplicate on retry. Exactly-once server delivery is not
guaranteed. Navify does not enable external scrobblers or alter server configuration;
existing Navidrome forwarding still applies. No statistics dashboard is added.

Navify is the listening client, not the music acquisition or storage service:

```text
Permitted music -> external Downtify workflow -> Sisyphus audio storage
                                                |
                                           Navidrome library
                                                |
                                     LAN or private Tailscale access
                                                |
                                           Navify Android
```

Sisyphus is the creator's own storage server. Navidrome indexes and streams its
music library. Downtify is a user-described external upstream tool, with no
Navify dependency or API integration. Tailscale is an independently managed VPN,
not an app-controlled service. Other compatible Navidrome libraries work too.

## Ownership

```text
Compose screens -> MusicViewModel -> NavidromeApi -> user's Navidrome
                       |
                  MediaController
                       |
                PlaybackService (MediaSessionService)
                       |
                 Media3 ExoPlayer -> complete native queue
```

The activity owns neither the player nor automatic track changes. It attaches a
controller to the service and submits the whole queue. ExoPlayer owns media
loading, timing and next-track transitions even when the Compose UI is stopped.
The UI's progress ticker runs only while its lifecycle is resumed; disabling the
ticker must never stop playback or advancement.

### Player opening (v0.5.1)

`NowPlayingOverlay` stays composed and measured in the activity's existing window.
While closed its content is not placed/drawn, receives no touch events, exposes no
child accessibility semantics and handles no Back events. Opening places cached
content rather than constructing a platform dialog. The covered library's semantics
are cleared while the player is visible. Lyrics load only when opened.

Song selection immediately publishes a pending `PlaybackState` while the complete
queue is prepared asynchronously and submitted to the service. Old controller ticks
cannot replace that selection; stop/logout/newer requests invalidate it. Native
service-owned playback and queue advancement are unchanged. The preview is visual
feedback, not a claim that audio is already playing or buffered.

The real-frame test measures the MiniPlayer callback to Compose's first draw on
the owned emulator. It excludes OS input delivery and GPU/display presentation,
and does not certify latency on a physical phone.

## Modules

- `Models.kt`: immutable library and player state; no Android lifecycle logic.
- `NavidromeApi.kt`: Subsonic-compatible reads, user-initiated favorites and
  qualified listening submissions.
  HTTP/auth/query construction is testable with MockWebServer, not the real server.
  Requests use the protocol's salted MD5 token, never a password query parameter.
- `AccountVault.kt`: AES-GCM authenticated encryption backed by Android Keystore.
  Ciphertext stays in private preferences. Logout clears the saved account.
- `PlaybackService.kt`: foreground media service, ExoPlayer, audio focus, network
  wake mode, headphone-disconnect handling, trusted media controller connections,
  media notification and lock-screen integration. It does not own UI state.
- `PlaybackCheckpoint.kt` / `PlaybackResume.kt`: credential-free metadata allowlist,
  private checkpoint storage, service-owned sampling and guarded paused restoration.
- `MusicViewModel.kt`: loads library data, manages the app's media controller,
  translates failures into safe messages, and exposes state flows to Compose.
- `NavifyUi.kt`: login, library, search, details, now playing, queue and connection
  settings. Password input is intentionally absent from saved-state bundles.
- `Lyrics.kt` / `LyricsUi.kt`: bounded OpenSubsonic lyric parsing, account/track-keyed
  cancellable session cache and native synced/plain lyrics presentation. Only the
  selected server is queried. Lyrics never own the player, write media files or
  delay showing/closing its window. Positive timing offsets display earlier and
  are applied consistently to highlighting and tap-to-seek. Word-level karaoke,
  translation selection and persistent offline lyric storage are not implemented.
- `ListeningCounter.kt` / `PlaybackListeningTracker.kt`: actual-playback policy
  and service-owned sampling; no UI lifecycle dependency.
- `ListeningStore.kt` / `ListeningReports.kt`: private SQLite outbox, settings,
  account checks, serialized sync and credential-free WorkManager scheduling.
- `UpdateRelease.kt` / `GitHubUpdates.kt`: strict semantic versions, canonical
  official-repository URLs, bounded public metadata and APK HTTP, HTTPS redirect
  allowlist, asset size/SHA verification. This client never receives an account.
- `AppUpdates.kt`: opt-in network-constrained 24-hour metadata worker, private
  update cache, persisted candidate/preferences, serialized manual actions and
  observable progress/errors. No background download or silent installation.
- `UpdateInstaller.kt` / `AppUpdateUi.kt`: Android package/version/min-SDK/current
  certificate checks, scoped read-only FileProvider URI and explicit system
  settings/installer handoff after user confirmation. Android independently
  validates the install; no app self-replacement or shell/root install is used.

## v0.6.1 hold-to-seek

The user's original icon is retained unchanged under `design/branding/`.
`tools/app_icons.py` generates/checks launcher density variants, safe-inset adaptive
and Android 13 themed icons, login artwork, notification alpha silhouettes and
favicon assets. Playback/download notifications explicitly use the new silhouette;
launcher and round icons resolve through the adaptive resources. Tabler action
icons and native playback ownership are unchanged. Navify has no browser favicon
at runtime; favicon files are provided for repository/web preview use.

`HoldSeekButton` separates normal click from long click: a long press starts
two-second relative seeks every 200 ms, with no trailing track skip. Release,
pointer cancellation, hiding the retained player, lifecycle pause and changing
track identity cancel the hold. The same control is used in Now Playing, expanded
lyrics and the mini-player Next button. Accessibility long-click performs one
two-second seek rather than starting an unattended loop. Layout/icons stay unchanged.

`MusicViewModel.seekBy` reads the live service controller on every step, not the
half-second UI ticker, so steps accumulate even while position updates recompose
the controls. Saturating arithmetic clamps known-duration audio and handles an
unknown duration without overflow. Index-based seeks update an unprepared restored
queue's pending position, where MediaController does not yet expose the
current-item-only seek command. This does not prepare/fetch media. Play/pause is
not toggled. Native ExoPlayer
and the server/source still determine whether a particular audio is seekable.
Notification/lock-screen button gestures are unchanged.

Verified with 76 JVM and 62 native API-36 tests against the combined gesture and
branding APK. Evidence: `test-evidence/player-navigation/20261219-153837.json`.
Reviewed native icon/login/player/lyrics captures match that APK. Phone gesture/
background and full process-death/reboot acceptance remain separate checks.

## v0.6.0 playback restoration

The service records the ordered queue (including duplicates), opaque account owner
per track, track metadata/offline identity, selected index, position, shuffle flag
and repeat mode. SharedPreferences applies each snapshot atomically, with async
disk writes. Queue JSON changes only when queue metadata/order changes; position
is sampled every five seconds and flushed on player events/service destruction.
An abrupt kill or power loss can lose recent unsynced progress. Empty service startup
does not erase a checkpoint; explicit Stop, queue clearing and sign-out do.

`MusicViewModel` restores only into an empty service player, checking login generation
and playback requests again after suspending local-file resolution. A user-selected
queue or existing background playback wins. Each item resolves to verified completed
local audio from its original owner or a freshly built stream using matching account
credentials. Session-only accounts must sign in again. Removed offline items or
unavailable credentials defer the whole restore rather than change queue indices.
Changing LAN/Tailscale routes does not merge owner identities. Downloaded items
never acquire a network fallback.

Restoration does not prepare audio, contact the stream endpoint or autoplay; Play
uses the normal service path. Credentials remain in memory/the Keystore vault;
neither stream URLs nor authenticated artwork URLs enter checkpoint storage.
Shuffle/repeat settings survive, but the randomized future shuffle permutation and
partial listening-report qualification are not restored. This is playback resume,
not arbitrary navigation/scroll-state persistence or notification-only cold resume.

Verified with 74 JVM and 53 native API-36 tests on `Navify_Visual_API36`, including
real controller/ViewModel restoration and screen-off playback. Evidence:
`test-evidence/player-navigation/20261219-145734.json`. The controller may publish
metadata before its seek acknowledgement; native tests await the full restored
state, not merely the selected title. Full process-death/reboot and physical-phone
acceptance remain separate checks.

## v0.4.0 update boundary

The only source is the public `TahmidRaven/Navify` GitHub releases feed. The newest
eligible semantic version among the 100 recent published releases is considered,
including prerelease-flagged releases. Candidates must contain the exact versioned
Navify debug APK and either an asset SHA-256 digest or exact checksum-file entry.
Metadata may not supply another repository, arbitrary executable URL or downgrade.
Redirect destinations are checked before requesting them. Check/download errors
are safe fixed messages, not raw remote content or exception URLs.

Daily checking is off by default and persisted independently of login. WorkManager
owns the periodic metadata check and may defer it; it does not download, install
or notify. In-app state/notice surfaces the candidate. A mutex serializes checks,
downloads and install validation. Foreground downloads are cancellable, bounded
and non-resumable; they can be interrupted by process death. Incomplete files are
not exposed to the installer. A ready cache is revalidated after reopen and again
before handoff. Files remain inside private cache; only `updates/ready/` is shared
by the non-exported FileProvider with a temporary read grant.

The user must request every APK download and confirm every install. Android's
unknown-app-source settings and installer handle authorization. Same package/key
and a higher version code are required; signing-key rotation is deliberately not
implemented. Installation stops the process/playback but retains ordinary app
data. This is a personal sideload workflow, not a Play Store in-app update API.
No Navidrome endpoint, credential, cookie, token or device ID is sent to GitHub.

Kotlin and coroutines implement state and asynchronous work; Jetpack Compose
renders the interface, Media3 owns playback, OkHttp carries protocol requests and
Coil loads artwork.

## v0.1.1 connection and account contract

- Gradle reads optional `NAVIFY_HOME_URL` and `NAVIFY_TAILSCALE_URL` from ignored
  `.env`; `.env.example` contains only generic examples. Missing values produce
  empty presets and disabled preset buttons, not hardcoded personal addresses.
- Home Wi-Fi/Tailscale selection copies a preset into one editable endpoint field.
  A preset is a convenience, not a second player, VPN manager or hidden routing policy.
- Save login defaults off. An unsaved account is session-only. After successful
  session-only authentication, remove stale persisted credentials; failed login
  must not be represented as a successful account replacement.
- Opt-in persistence encrypts the account and chosen endpoint using Keystore.
   Launch reconnects to that saved endpoint; manual route retry can select another
   configured preset. Neither behavior implies automatic fallback to the other endpoint.
- Automatic dual-endpoint failover and live queue migration are out of scope.
  In particular, editing a login URL must not be described as transparently
  rewriting every already-queued authenticated stream URI.

v0.1.1 passed 25 JVM and 6 owned-emulator tests. Saved-route retry and ViewModel
cancellation/logout races were reviewed, not covered by dedicated end-to-end tests.

## v0.1.2 Now Playing presentation

`NowPlayingDialog` owns the expanded popup's dark alpha-composited surface and
scrim. This is transparency, not a platform blur effect or a transparent activity;
it works without changing the opaque main app theme or requiring newer Android
rendering APIs. The mini-player and other sheets are unchanged.

`PlayerControls` renders white transport controls and delegates actions to the same
ViewModel callbacks. Repeat retains its original icon, colors, cycle and far-right
position. The extraction permits isolated Compose tests without creating a media
controller, reading saved credentials or contacting a server. PlaybackService and
the queue engine are unchanged.

## v0.1.3 visual-parity correction

The real `NowPlayingContent` is shared by the production popup and isolated native
appearance fixture. This closes the gap where HTML was reviewed but only transport
callbacks and color constants were tested in Android. Artwork geometry and the
seek bar's actual track/thumb bounds are now checked at that call site.

`NowPlayingSeekBar` retains Material Slider's gesture and accessibility handling,
but draws a thin white track and a small round thumb. RTL progress is drawn from
the right. Scrubbing state is scoped to the current song.

While the popup is present, Android 12+ blurs only the underlying Scaffold. Dismissal
removes that modifier. Earlier Android uses a denser translucent popup instead.
This supersedes v0.1.2's alpha-only backdrop treatment; it does not change other
screens while the popup is closed or change native playback ownership.

## 0.5.0 player navigation

The production `NowPlayingDialog` now uses a native Compose `Dialog` with platform
window animations disabled, rather than waiting for Material's modal-sheet spring
before invoking dismissal. It retains the compact artwork/transport body, scoped
library backdrop, outside/back dismissal and a downward-drag handle. Expanded
lyrics share that window; Back first returns to the player. The underlying library
stays composed and is not refreshed when the player closes.

`PlayerNavigationTest` exercises this same production window with local fixtures.
The original dismiss path failed its 180 ms virtual-frame budget, and the new path
passed. These are deterministic Compose animation/input checks, not physical-phone
latency numbers or a complete diagnosis of GPU blur, artwork or network buffering.

## Network and privacy

- No Spotify client API, third-party analytics, advertising SDK or crash-upload
  service. Qualified plays are sent only to the user's selected Navidrome endpoint;
  any existing server-side scrobble forwarding is outside Navify's configuration.
- The user supplies their server/account. Optional LAN/Tailscale presets are
  extractable from a compiled personal APK, not authentication material or secrets.
- HTTPS uses standard certificate validation. HTTP requires an explicit trusted
  LAN/VPN acknowledgement and is not represented as encrypted by the app.
- The media service suppresses Media3 logs because stream URLs include reusable
  authentication tokens. App-visible playback errors contain error codes, not URLs.
- Backup/cloud/device-transfer exclusions protect the local account store.
- This iteration does not add reverse proxies, change server accounts, edit
  playlists, expose ports or modify the real music files.

## Verification boundaries

- JVM tests exercise protocol parsing, authentication and URL construction.
- `tools/check_architecture.py` checks structural service/security requirements.
- The instrumented native test generates silent audio locally and requires two
  automatic transitions while the isolated activity is stopped and emulator
  display is off, in sequential and shuffle modes.
- A physical screen-lock test remains necessary for OEM battery behavior,
  Bluetooth/notifications and the user's real Tailscale/network configuration.
- v0.1.3 passed 25 JVM, 15 ATD (fresh cold boot) and 5 focused visual-emulator tests.
  An earlier repeat froze; ATD no longer attempts non-rendering screenshot calls.
  Failed/incomplete retries invalidate old evidence and packaging checks APK and
  reviewed-image hashes before creating a delivery.
- v0.1.4 passed 28 JVM, 15 ATD and 5 focused appearance tests, with new reviewed
  native popup/login captures bound to the Tabler APK. SVG checksums, generated
  vectors and the APK's MIT notice are verified before packaging.
- Native popup images capture the Android dialog window with PixelCopy, not the
  complete display/backdrop; a cropped/matted preview is labelled separately.
  They do not independently prove the Scaffold blur on a physical phone.
- Historical v0.1.0 results were 20 passing JVM tests and 2 passing emulator tests;
  they must not be reused as evidence for later code or APKs.
- v0.3.0 passed 44 JVM, 28 native API-36 and 7 focused appearance tests with
  reviewed native listening-settings/Downloads/player/login images. The actual
  service qualified a local listen with activity/display off, retained it through
  a mock-server outage and retried the original timestamp after recovery. Outbox
  reopen/acknowledgement, account/logout/disable behavior and downloaded-owner
  metadata are tested separately. Reboot scheduling and real-phone behavior are
  not established by these tests.
- v0.4.0 passed 60 JVM, 38 native API-36 and 8 focused appearance tests against one
  APK, with reviewed update/login/listening/Downloads/player captures. Fake GitHub
  tests cover versions, links, checksums, redirects and failures. Native tests
  cover consent persistence, explicit UI actions, current APK identity/version/
  certificate validation and scoped read-only sharing. No real installer upgrade,
  24-hour scheduling interval or physical phone was exercised. Reviewed captures
  match the release APK; older evidence is retained under its historical tag.

## Known limits

Offline downloads are included in v0.2.0, with 32 JVM, 21 native and 6 appearance
tests passing against the same APK. Real phone, storage exhaustion, metered network
transitions and older Android restart scheduling still need device acceptance.
Versions through v0.5.1 have no durable playback-queue restoration; the v0.6.0
implementation above still needs phone acceptance. No Android Auto or playlist editing yet.
A native foreground service is not a promise to override
every Android battery policy or keep a separately installed VPN alive.
