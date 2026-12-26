# RideLink

RideLink is an Android companion app for TVS scooters with a SmartXonnect Bluetooth display
(Ntorq 125, Ntorq XT, Race XP, 2025+ Ntorq). It replaces the official TVS Connect app for the
riding features: it connects to the scooter display over BLE, shows Google Maps turn-by-turn
directions on it, forwards incoming calls, and keeps the display's clock, phone battery and
signal up to date. No TVS account or server is needed.

The BLE protocol was recovered from TVS Connect 8.13.2. `PROTOCOL.md` is the source of truth
for every byte the app sends. Personal-use project: never ship TVS code, assets or branding. Licensed view-only (`LICENSE`): never describe the project as open source.

## Stack

Native Android, Kotlin, Jetpack Compose. Package `com.aiyu.ridelink` (debug: `.debug` suffix).
Build setup mirrors `../Findex` (AGP 9.4, Kotlin 2.4, Compose BOM 2026.08, Material3 1.5 alpha, Hilt, KSP).

Modules:

- `app` => entry point: `MainActivity`, `RideLinkApp`, and the Android services
  (`ClusterService` foreground service, `RideNotificationListener` + `MusicWatcher`, `BootReceiver`).
- `core` => no UI. `protocol/` (frame encoder, models, turn/weather tables, `DisplayTelemetry` parser),
  `ble/ClusterLink` (GATT), `ClusterController` (ride session logic), `nav/MapsNotificationParser`,
  `notify/SocialNotificationParser`, `weather/WeatherRepository` (Open-Meteo + coarse location + Geocoder + Overpass nearest pump),
  `phone/CallControl` (TelecomManager), `display/DisplayTemplate` (live custom lines), `settings/` (DataStore),
  `analytics/` (`RideMath` pure stats, `RideRecorder` auto-records rides, `RideStore` framework SQLite),
  `care/` (`CareMath` mileage + due status, `FuelWatch` refuel / low fuel, `CareMonitor`, `CareStore` care.db),
  `phone/RideCheckIn` (start/end SMS), `protocol/VirtualDisplay` (in-app display for the emulator).
  `account/AccountRepository` (optional Google sign-in: Credential Manager bottom sheet -> Firebase Auth).
  `backup/` (Firestore cloud backup: `BackupCodec` pure doc mapping + plans, `BackupRepository` engine + sync state
  `backup.db` + WorkManager scheduling, `BackupWorker`). Firebase Analytics is on via the `core` dependency.
- `ui` => all Compose screens, theme, and **all strings** (`ui/src/main/res/values/strings.xml`).
  `core` and `app` hold no user-facing strings; the app module reads them via `com.aiyu.ridelink.ui.R`.

`tools/` holds desktop test tools (system Python with python3-dbus + gi):
- `fake_cluster.py` emulates the scooter display over BlueZ and decodes every frame it receives.
- `central_test.py` plays the phone from a second adapter and writes the pinned test frames.

## How it works

1. Pair: scan for BLE names containing `TVS` (not `HUD`). Every paired scooter is saved in `GarageStore`
   (SQLite, own model per bike); the selected one is copied to DataStore (`deviceAddress`, `model`),
   so the service and boot paths see one bike. Settings -> Scooter switches, adds, renames and removes bikes
   (a rename overwrites the saved name; add and re-pair keep it).
2. Auto-connect: once a scooter is paired and Bluetooth is granted, `RideLinkRoot` starts
   `ClusterService` (foreground, `connectedDevice`) on app start, after pairing, and `BootReceiver` on boot.
   The service calls `ClusterController.start()`. The Ride button is Disconnect / Connect.
   While the session runs, `NearbyReceiver.watch` arms a low-power PendingIntent BLE scan for the scooter's
   address; if Android kills the app, ignition-on wakes `NearbyReceiver`, which restarts the service
   (Android 12+: needs battery optimisation off, else it posts a "Scooter nearby" tap-to-connect notification).
   Disconnect disarms it. OEM killers (OxygenOS `o-kill`) end the process even out of battery optimisation: Android rebinds
   `RideNotificationListener` about 1 s later and `onListenerConnected` calls `ClusterService.resume()`, which restarts a
   session that was running (no-backup flag; Disconnect and the idle stop clear it). With no link and no advert for 60 s (scooter off) the service ends itself and its notification,
   and the armed scan brings it back at the next ignition on. Only an app out of battery optimisation does this: Android 12+
   blocks the restart otherwise, so that app keeps waiting in the foreground service.
   Settings -> Scooter -> "Let Android wake RideLink" associates the scooter with `CompanionDeviceManager` (Android 12+);
   `ScooterCompanionService` then starts the service when it advertises, with background-start rights even under
   battery optimisation (#94).
   The quick settings tile (`ConnectionTileService`) opens `ConnectionPanelActivity`: status, connection switch, saved scooters.
3. `ClusterLink` connects, requests MTU 512, enables notify on `5354`, then writes on `5352`
   with response, one frame at a time. Setup has a 15 s watchdog; a drop, GATT error or failed discovery
   falls back to a background `autoConnect = true` connect plus a filtered scan for the scooter's address, and the
   first advert seen dials it directly. While the app is open, AutoConnect restarts a session the service ended.
4. On ready: rider name, social counts and music frames, then the `5B 4A` status frame every 2 s
   and (TFT models) weather + AQI + place name every 15 min.
5. `RideNotificationListener` turns Google Maps notifications into `NavStep`s (`MapsRoute` reads Maps 26.49's Live Update
   `progress` / `progressMax` for the route left, anchors each turn so the last ~50 m without a distance keep counting
   down, and sends "Rerouting" while Maps reroutes)
   (nav text frame, 400 ms gap, nav control frame), call notifications into a caller frame
   repeated every 500 ms while ringing, and WhatsApp/Facebook/Instagram notifications into `5B 9C`
   counts. `MusicWatcher` follows the active media session (`5B 62/63/60`).
6. Frames from the display are logged and folded into `DisplayTelemetry` (speed, odometer, trip, fuel,
   range, speeds, mileage). A change of `5A 10` byte 12 accepts/rejects the ringing call. Also used for
   Auto model detection.
7. Every TFT feature has a Settings toggle. Runtime grants: Bluetooth (required), notification access,
   and the optional READ_PHONE_STATE + ACCESS_COARSE_LOCATION + ANSWER_PHONE_CALLS card.

Google sign-in (optional, for backups): fresh installs open `ui/account/WelcomeScreen` (skippable, `Settings.welcomeDone`);
Settings -> Google account signs in/out later. `app/google-services.json` is gitignored; CI writes it from the
`GOOGLE_SERVICES_JSON` secret. The web client ID is `GOOGLE_WEB_CLIENT_ID` in gitignored `local.properties`
(CI: same-named secret), compiled into `core` `BuildConfig`. Without it the build still works and sign-in is hidden (`AccountRepository.available`).
Cloud backup (signed in only): everything lives under `RideLink/{uid}` in Firestore (`firestore.rules` at the repo root;
paths are case-sensitive). Docs (schema 2): each is `{d: gzipped binary fields, h: hash}`, samples column-major with whole-number columns delta-encoded; schema 1 docs (plain fields, gzipped CSV) still read, and the first run of a newer app rewrites them in place (summary marked schema 2 just before the writes, local `layout` flag until a run finishes; a fresh install starts at the current layout). `firestore.indexes.json` exempts `d`/`h` from indexing (`firebase deploy --only firestore --project monolith-664a6` with `firebase.json`, or by hand in the console). Paths: `rides/{start ms}` (row + samples + turns), `fills/{bike}_{t}`,
`care/{bike}_{item}`, `readings/{bike}`, `bikes/{address}`, `settings/prefs` (typed DataStore values); the summary doc
holds `revision`, `updatedAt`, `device`, `schema`, `counts`, `bytes`. Free Spark plan: a backup reads 1 doc and writes
only changed docs (hashes in `backup.db`). A revision this phone did not write = conflict; the rider picks Merge
(phone wins ties, prefs merge per key), Use cloud, or Use phone (Settings -> Backup). Schedule: `Settings.backupFrequency`
(Manual/Daily/Weekly/Monthly) + `backupWifiOnly`; `BackupRepository.startScheduling()` from `RideLinkApp`.
Delete cloud backup leaves the summary as a marker (`deleted: true`): scheduled and sign-in runs (`byRider = false`)
stop there on every phone; only "Back up now" starts again. Restore/merge selects the first restored scooter when the
backed-up selection is missing. Settings -> Scooter -> Re-pair moves a saved scooter's rides, fuel log, care records,
parked spot and selection to the address picked (`MainViewModel.repair`). The Google account opens as a Play Store style
dialog (`ui/account/AccountDialog`), with Manage backup, Delete cloud data (Firestore only) and Sign out.
Analytics follows `Settings.usageStats` (Settings -> Analytics & feedback, on by default) via `account/UsageStats`.
Dwell (self-hosted analytics + feedback, app "RideLink"): `core/account/UsageStats` starts it and passes consent from
`Settings.usageStats`; every event and field is in `core/account/Track` (describe new ones in Dwell; usage only,
never distances, places, names or numbers). The connect file `app/src/main/assets/dwell-services.json` is gitignored;
CI writes it from the `DWELL_SERVICES_JSON` secret. Debug builds use `app/src/debug/assets/dwell-services.json`
(app "RideLink (dev)", also gitignored; copy kept in the `DWELL_SERVICES_JSON_DEV` secret). Without it nothing is recorded or sent. The rating form is
`ui/settings/FeedbackForm`. `kotlin-metadata-jvm` is on the app's processor path because Dwell is built with Kotlin 2.5.
Release builds keep Room's `_Impl` constructors (`app/proguard-rules.pro`): WorkManager crashes at startup without it.
A new SQLite column is backed up automatically (rows are column maps); a new table or DataStore-only list needs a
kind in `BackupCodec`. Bump `BackupCodec.SCHEMA` only for layout changes an older app cannot read.
Error `[28444] Developer console is not set up correctly` = the package + SHA-1 has no Android OAuth client in project
`monolith-664a6`.

## Design

- Material 3 Expressive only: `MaterialExpressiveTheme`, `MotionScheme.expressive()`, dynamic color
  on Android 12+, red tonal-spot fallback scheme. See `development/docs/DESIGN_SYSTEM.md`.
- Brand: "Closed loop" mark (ring + spark), RideLink Red `#B3261E`, Spark Amber `#FFB82E`, Ink `#1C1B1F`.
  `development/brand/BRAND.md`; every logo file and Android icon/splash drawable is generated by
  `development/brand/logo_geometry.py` (edit the script, then re-run it). Splash: AndroidX SplashScreen,
  `Theme.RideLink.Starting`, animated icon + exit in `MainActivity.playSplashExit`.
- Floating pill bar (Rewire/Domus design, `ui/nav/FloatingNavBar.kt`) with three tabs: Ride, Analytics, Settings.
  Scrolling down compacts it and hides the label (Worth's logic); tab screens end with `BottomBarSpacer()`. No drawer. Pages (Settings sections, ride detail,
  Console, Updates, About) open on the stack in `RideLinkRoot` with predictive back.
- Landscape (`ui/nav/AdaptivePane.kt`, `isTwoPane()`: landscape window at least 600dp wide): every screen shows two panes,
  the compact app bar (`AdaptiveTopAppBar`, `adaptiveScrollBehavior`) and an upright pill at the start edge (`FloatingNavRail`).
  Settings becomes list-detail. Portrait layouts stay single column.
- Analytics: period picker, one hero number (distance + change), stat tiles, Canvas charts in `ui/analytics/Charts.kt`
  (single series, primary marks, tertiary selection, tap/drag readout, no dual axis), records, last 5 rides + "See all rides",
  ride detail page (`RideDetailScreen`: star, rename, distance source, all stats, charts, speed bands, Maps turn timeline).
  `RideHistoryScreen`: search, filter chips (period, Yesterday, Dates range picker, starred, with route), Filters sheet (distance, top speed, samples,
  sort), 20-ride pages from `RideStore.page(RideFilter)`. Untitled rides read "From A to B" (Geocoder places at start/end).
- Ride screen: hero status card (cookie shape, `LoadingIndicator` while searching), turn-arrow
  dashboard (big arrow, distance, ETA, left, speed), ride data card, vehicle card, weather card, music card, call card,
  one primary button (Connect / Disconnect). New cards live in `ui/ride/RideCards.kt`.
- Console is a developer option (Settings -> Developer options -> Developer mode): manual text, test turn,
  test call, demo ride, one chip per TFT frame, Feature tests (refuel, low fuel, service due, park here,
  check-in SMS, pretend riding), frame log. "Save logs" also writes it to `files/logs` for export.
- Settings home is grouped section cards (`SettingsSection`); each section is its own page. Rows that open
  something use `ui/nav/LinkRow` (icons stay centred on wrapped text).

## AI Agents

- Never add yourself as co-author in any commit or PR. No `Co-Authored-By`, no session links.
- Commit messages use `scope(Change) : Message`, e.g. `ui(Ride) : Add speed tile`.
  Commit at each finished stage.
- `development/` folder is for you. Docs in `development/docs/`, tasks in `development/TODO.md`.
- You may update this file and other AI-brain files.
- Use `codegraph` to scan code when a `.codegraph/` index exists.
- For architecture changes, update the diagram in `development/docs/ARCHITECTURE.md`.
- Protocol changes: change `PROTOCOL.md`, the encoder and `ClusterProtocolTest` together.
  Every byte layout needs the stock-app class it came from.
- Never commit the TVS APK, decompiled sources, `jadx/` or `captures/` (personal data).

## Conventions

- Compose only, `androidx.compose.material3` 1.5 alpha (Expressive opt-ins set in Gradle).
- Colors only through `MaterialTheme.colorScheme` roles. No raw `Color(0x…)` in screens
  (the fallback scheme in `ui/theme/Theme.kt` is the one exception).
- Spacing through `Dimens`; shapes through `MaterialTheme.shapes` / `MaterialShapes`.
- Motion through `MaterialTheme.motionScheme` specs, never ad-hoc `tween` durations.
- Settings live in DataStore (`core/settings`). Nothing list-like in DataStore: ride history is SQLite (`RideStore`).
- All BLE writes go through `ClusterController.send` -> `ClusterLink.send` (queued, with response).
  Never write GATT from UI code.
- Long-lived work (the ride session) runs in `ClusterService`, never on a ViewModel scope.
- `shortcut:` comments mark known limits; list them before releases.

## Releases

- `VERSION` holds the version; `app/build.gradle.kts` derives versionCode from it. Release signing: env vars in CI,
  gitignored `keystore.properties` locally (alias `ridelink` in `~/Keys/aiyu-soft-android-keys.jsk`).
- `.github/workflows/release.yml` (ported from Rewire): a `!alpha` / `!beta` / `!fix` / `!feat` / `!major` /
  `!stable` / `!patch` marker at the start of a commit subject opens a release PR; merging it (a
  `chore(release): vX` commit on master) builds the signed `RideLink-<version>.apk` (plus a `RideLink.apk` copy for the README download button) and publishes the Release.
  The PR step needs "Allow GitHub Actions to create pull requests" in the repo settings; without it, bump
  `VERSION` + `CHANGELOG.md` with `scripts/release-version.mjs` / `release-notes.mjs` and push `chore(release): vX`.
- The docs site (GitHub Pages, source "GitHub Actions") is deployed by the `site` job in `release.yml` only after a
  stable release is published. To publish a docs change sooner: `gh workflow run pages-deploy.yml`. It writes the latest stable release's version and APK size into the runner's copy
  of `docs/` (`scripts/site-version.mjs`) and deploys it, so nothing is pushed to master and the site never lags.
  `docs/version.json` in the repo may name an older release; that is expected.
- Every release gets a post in GitHub Discussions (category Announcements, `gh api graphql` `createDiscussion`), written
  like Telegram's update posts: a short headline, one emoji-led section per feature in plain words, screenshots or GIFs
  from the emulator (`ffmpeg` from `adb screenrecord`; never the rider's own phone), then fixes, then a download link to
  the Release. Images are committed under `development/release-media/v<version>/` and linked by raw URL.
- The app updates itself from those releases (`core/update/AppUpdater`). Debug builds (`.debug`, "RideLink Dev",
  DEV icon tag) never self-update.

## Commands

- Unit tests: `./gradlew :core:testDebugUnitTest`
  (protocol, nav, social and telemetry tests are pure Kotlin; they also run in a plain Kotlin/JVM project
  when the Android SDK is not available)
- Build: `./gradlew :app:assembleDebug` (signed release: `./gradlew :app:assembleRelease`)
- Run on emulator/device: `./run.sh` (`--logs` to follow logcat)
- Fake display (needs a BLE adapter): `/usr/bin/python3 tools/fake_cluster.py --adapter hci0`
- End-to-end BLE check (two adapters): run the fake on hci0, then
  `/usr/bin/python3 tools/central_test.py --adapter hci1`
- Frame XOR (U716 0xEB TX, U577 premium 0xEA both ways): `--model u716|u577p` on both tools above;
  offline check without Bluetooth: `/usr/bin/python3 tools/emulate_test.py`

## Testing without the scooter

1. Console -> Demo ride: fake route, speed and call through the real encoder (UI + frames).
2. `fake_cluster.py` on this PC + the app on a real phone: pair with `TVSBT01`, every frame is decoded
   and logged to `captures/`. Type hex into the fake's stdin to send frames back (e.g. `5a 10 00 3e …`).
3. Maps routes from the desk: the debug build is a mock location app (`app/src/debug/.../MockRouteReceiver`). Pick
   "RideLink Dev" under Developer options -> Select mock location app, then send one fix per broadcast
   (`am broadcast -n com.aiyu.ridelink.debug/com.aiyu.ridelink.service.MockRouteReceiver --es op fix --es at lat,lng,speed,bearing`;
   `--es op stop` removes the test providers). Play services throttles mock fixes, so Maps advances about 10 m a post.
   Never install builds on the user's own phone without asking.
4. The Android emulator has no host Bluetooth passthrough. Console -> Virtual scooter saves an in-app display for the
   picked model (`VirtualDisplay`, address `02:52:4C:56:44:<model ordinal>`): a full session with telemetry, ride
   recording and the estimated range, and `Display:` notes showing each frame as that display reads it (pick another
   model afterwards to see a wrong key garble text, issue #79). Radio, pairing and bonding still need a real phone.

## Working docs

- `PROTOCOL.md` — recovered BLE protocol with sources.
- `development/docs/ARCHITECTURE.md` — module and data-flow diagrams.
- `development/docs/TRANSLATIONS.md` — new strings are English only; keys waiting for a translation agent, with its prompt.
- `development/docs/DESIGN_SYSTEM.md` — color, shape, motion, layout rules.
- `development/TODO.md` — open work. Each open line ends with its issue number; the same work is on the public board
  https://github.com/users/aiyu-ayaan/projects/4, grouped by vehicle under issue #20. Rules: "GitHub dev board" in
  the global `CLAUDE.md`. Keep the line and the issue in step.
- `development/docs/vehicles/` — research for every other TVS vehicle (Raider, Ronin, Apache, Jupiter, Zest, iQube):
  ids, stock stacks, frame XOR, layouts, feature matrix and the phased `IMPLEMENTATION_PLAN.md`. Relevant decompiled
  packages are kept in gitignored `jadx/src-8.13.2/`.
