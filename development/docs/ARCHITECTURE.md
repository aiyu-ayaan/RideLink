# Architecture

## Modules

```mermaid
graph LR
    app[":app<br/>MainActivity, ConnectionPanelActivity, ClusterService,<br/>ConnectionTileService, RideNotificationListener,<br/>BootReceiver, NearbyReceiver, ScooterCompanionService"]
    ui[":ui<br/>Compose screens, theme, strings,<br/>MainViewModel"]
    core[":core<br/>protocol, ble, ClusterController,<br/>nav + social parsers, weather, phone, settings,<br/>care (fuel log, service), check-in,<br/>account (Firebase Auth), backup (Firestore + WorkManager)"]
    app --> ui
    app --> core
    ui --> core
```

## Ride data flow

```mermaid
sequenceDiagram
    participant Maps as Google Maps / Dialer / chat notifications, media sessions
    participant L as RideNotificationListener + MusicWatcher
    participant C as ClusterController (singleton)
    participant W as WeatherRepository (Open-Meteo, coarse location)
    participant B as ClusterLink (GATT, RFCOMM for NTORQ_SPP, or VirtualDisplay for a 02:52:4C:56:44:xx address)
    participant D as Scooter display

    Note over C,B: auto-connect when paired: ClusterService.start() -> C.start() -> B.connect(saved address)
    Note over C,B: ClusterService holds a partial wake lock while Ready, so loops run with the screen off
    Note over L,C: process killed (OxygenOS o-kill): Android rebinds L about 1 s later, L.onListenerConnected -> ClusterService.resume() restarts the session (flag in SharedPreferences "session"; Disconnect / idle stop clear it)
    Note over B,D: virtual address (Console -> Virtual scooter): no radio; VirtualDisplay reads writes with the display's own key and notifies 5A 10 / 19 / 13 every second
    B->>D: connect, MTU per model (ClusterModel.mtu), service by 5352 + 5354, enable notify 5354
    B-->>C: LinkState.Ready
    C->>B: rider name 5B 52, social counts 5B 9C, song/artist/state 5B 62/63/60
    loop every 2 s
        C->>B: status 5B 4A (time, battery, signal, network, temperature, call state)
    end
    loop every 15 min (TFT models)
        W-->>C: weather, AQI, place name
        C->>B: screen 5B 4C 00 78, weather 5B 5D, location 5B 5C
    end
    Maps->>L: notification posted
    L->>L: Maps turn = large icon matched against Maps' own maneuver drawables (MapsTurnIcons)
    L->>L: MapsRoute: route left = progressMax - progress (Live Update), turn anchored at progress + distance, Rerouting step
    L->>C: onNavigation / onIncomingCall / onSocialCounts / onMusic
    C->>B: 5B 4F text, 400 ms, 5A 4E control
    loop every 2 s while a route is active (stock NavigationRepoImpl timer)
        C->>B: repeat last 5B 4F + 5A 4E
    end
    C->>B: 5B 43 caller every 500 ms while ringing
    D-->>B: notify frames (5A 10 / 11 / 19 ride data, 5A 6B music, ...)
    B-->>C: incoming -> log, Auto model detection, DisplayTelemetry
    C->>C: 5A 10 [12] switch: accept / reject call via CallControl (TelecomManager)
    C->>C: send(frame): FrameCrypto.encode (per-model XOR, nav checksum) or SppProtocol.translate (SPP)
    B->>D: write with response (5352) when the characteristic allows it, else without
```

## Vehicle families

```mermaid
graph TD
    M["ClusterModel (picked in Settings, or Auto for Ntorq)"] --> R["ClusterModel.resolve(picked, detected)"]
    R --> F["ClusterFamily: NTORQ, JUPITER, SMARTXONNECT, N360 (Raider), APACHE, RONIN, IQUBE, SPP"]
    R --> K["Capabilities (music, weather, place, chat counts, SMS, fuel / battery, gear, ride mode, lean, laps, find me)"]
    F --> P["ClusterProtocol: status / navigation / text per family"]
    F --> X["FrameCrypto.encode / decode: the one frame transform"]
    F --> T["DisplayTelemetry.merge(frame, family)"]
    F --> S["SppProtocol: ASCII lines over RFCOMM"]
    K --> UI["Settings toggles, Ride cards, Care (EV: no fuel)"]
```

Detection (`ClusterModel.detect`) only returns Ntorq models and is ignored once another family is picked.

## Ride analytics

```mermaid
graph LR
    D[Display 5A 10/11/18/19] --> C[ClusterController.telemetry]
    N[Google Maps notification] --> CN[ClusterController.nav]
    C --> R[RideRecorder<br/>every 5 s while connected or demo]
    CN -->|distance left + new instructions| R
    R -->|ride ends: link drop, demo off, 10 min still| M[RideMath.summarize]
    M --> S[(RideStore v3<br/>SQLite rides + samples + turns,<br/>each ride tagged with its scooter)]
    S --> V[AnalyticsViewModel<br/>one scooter at a time,<br/>RideMath.stats per period]
    V --> UI[AnalyticsScreen]
    UI -->|ride:id page| RD[RideDetailScreen<br/>source, stats, charts, turns]
```

`RideRecorder` is started from `RideLinkApp.onCreate` and lives for the process. Distance per interval:
Google Maps route progress (drop in distance-left) while navigating; the rest from the odometer (0.1 km) when it
agrees with integrated speed within 2x, otherwise integrated speed. The split is stored per ride (`maps_m`,
`odo_m`, `speed_m`).

## Fuel, service and safety

```mermaid
graph LR
    T[ClusterController.telemetry<br/>5A 10 odometer + fuel bars, 5A 19 range] --> M[CareMonitor<br/>while Ready, not demo]
    M -->|RefuelDetector: +2 bars held 10 s, standing| F[(CareStore care.db<br/>fills, items, readings per bike)]
    M -->|LowFuelWatch: range under limit or 1 bar, 30 s| E[events]
    M -->|once per connect: CareMath.status SOON/OVERDUE| X[ClusterController.flashText<br/>custom line 1 for 10 s]
    M --> E
    E --> CN[app CareNotifier<br/>notifications, Maps petrol pump search]
    F --> VM[CareViewModel<br/>CareMath.spans full-to-full mileage] --> CS[CareScreen + Ride CareCard]
    RR[RideRecorder.recording] --> CI[RideCheckIn<br/>SMS start + end with Maps link]
    WA[WhatsApp notification<br/>RemoteInput reply action] --> L[RideNotificationListener] -->|onChatMessage: riding, once per chat| C[ClusterController]
    LD[link drop at speed 0] --> P[parked spot, precise when granted]
```

`ClusterService` runs as `connectedDevice|location` when location is granted (falls back to `connectedDevice`
when started from boot), so the parked spot and check-in link get a fix with the screen off.
Console -> Feature tests runs each of these paths without a scooter (Pretend riding enables WhatsApp replies).

## App shell and updates

```mermaid
graph TD
    Root[RideLinkRoot] --> Tabs[Ride / Analytics / Settings<br/>floating pill, compacts on scroll]
    Root --> Stack[page stack: settings:SECTION, ride:ID, Console, Updates, About, Acknowledgements, Care, History, Backup<br/>SeekableTransitionState + PredictiveBackHandler]
    Root --> Host[UpdateHost sheet]
    Host --> U[AppUpdater: GitHub releases API -> RideLink-version.apk -> PackageInstaller session]
    U --> IR[UpdateInstallReceiver: confirm / failure reason]
    Settings[Settings -> Developer options] -->|developer mode| Console[Console page]
    Console --> LF[LogFile: files/logs, 7 days, export via SAF]
```

## Cloud backup

```mermaid
graph LR
    S[(rides.db / care.db / garage.db<br/>+ DataStore prefs)] -->|backupRows, exportPrefs| C[BackupCodec<br/>docs + content hash<br/>toCloud: d = gzip binary, h = hash]
    C --> R[BackupRepository.run mode]
    W[BackupWorker<br/>WorkManager periodic or one-time] --> R
    UI[BackupScreen<br/>Back up now, conflict choice] -->|enqueue mode| W
    R -->|1 read: RideLink/uid summary| F[(Firestore<br/>RideLink/uid + rides, fills, care,<br/>readings, bikes, settings)]
    R -->|batched writes of changed docs,<br/>then revision transaction| F
    R <-->|path -> hash, uid, revision, status| B[(backup.db)]
    R -->|USE_CLOUD / MERGE: replaceAll, importPrefs| S
```

Modes: `BACKUP` (incremental; stops with a `Conflict` when the cloud revision is not the one this phone wrote, or this
phone never backed up to the account), `MERGE` (union, phone wins ties, prefs per key, newer reading), `USE_CLOUD`,
`USE_PHONE` (mirror, deletes cloud-only docs), `DELETE_CLOUD`. Progress is a `StateFlow` in the singleton (worker and
UI share the process); `queued` follows the unique `backup_now` work. A cloud or phone still on an older layout
(summary `schema` or local `layout` below `BackupCodec.SCHEMA`) gets every doc rewritten in place by the next run.

## Localization

- **Supported languages**: System default, English (`en`), and all 22 Scheduled Indian Languages: Hindi (`hi`), Bengali (`bn`), Telugu (`te`), Marathi (`mr`), Tamil (`ta`), Urdu (`ur`), Gujarati (`gu`), Kannada (`kn`), Malayalam (`ml`), Odia (`or`), Punjabi (`pa`), Assamese (`as`), Kashmiri (`ks`), Nepali (`ne`), Sindhi (`sd`), Sanskrit (`sa`), Maithili (`mai`), Santali (`sat`), Konkani (`kok`), Dogri (`doi`), Manipuri (`mni`), and Bodo (`brx`).
- **Picker & locale wiring**: Exposed in **Settings → In-App → Language** (`SettingsSection.IN_APP`), backed by `AppLocale` (`core/settings/AppLocale.kt`) and `Settings.languageTag` in `SettingsRepository`.
  - **API 33+**: `AppLocale` delegates to platform `LocaleManager.applicationLocales`, paired with `app/src/main/res/xml/locales_config.xml` (`android:localeConfig="@xml/locales_config"` in `AndroidManifest.xml`).
  - **API 26–32**: Persists the selected tag in `SharedPreferences` (`app_locale`) and wraps/updates `Configuration` via `AppLocale.wrap` and `AppLocale.applyToResources` in `RideLinkApp`, `MainActivity`, `ClusterService`, and `RideNotificationListener` (recreating `MainActivity` on change).
- **Resource layout**: Base strings live in `ui/src/main/res/values/strings.xml`. Translations use `values-<lang>/strings.xml` for 2-letter codes (`values-hi`, `values-bn`, …, `values-sa`) and `values-b+<tag>/strings.xml` for 3-letter codes (`values-b+mai`, `values-b+sat`, `values-b+kok`, `values-b+doi`, `values-b+mni`, `values-b+brx`).

## State ownership

| State | Owner | Exposed as |
|---|---|---|
| Active device, its model (null = Auto), rider name, toggles, language tag | `SettingsRepository` (DataStore) | `Flow<Settings>` |
| Every paired scooter with its own model | `GarageStore` (SQLite `garage.db`) | `StateFlow<List<Bike>>` |
| Connection | `ClusterLink` | `StateFlow<LinkState>` |
| Estimated range (display sends none) | `CareMath.rangeEstimate` from fuel bars, `Settings.tankDecilitres` / `ClusterModel.tankLitres`, fuel-log mileage | Ride data tile, `{range}` token |
| Current nav step, caller, speed, telemetry, weather, place, music, social counts, detected model, frame log, demo | `ClusterController` | `StateFlow`s |
| Ride history (summaries + 5 s samples + Maps turns, per scooter) | `RideStore` (SQLite `rides.db`, v3) | `StateFlow<List<RideRecord>>` |
| Google account (optional, for backups), welcome-screen gate | `AccountRepository` (Firebase Auth + Credential Manager), `Settings.welcomeDone` | `Flow<Account?>` |
| Cloud backup status, progress, conflict, sync hashes | `BackupRepository` (Firestore, `backup.db`, WorkManager `backup_periodic` / `backup_now`) | `StateFlow<BackupStatus>`, `StateFlow<BackupProgress?>` |
| Update check / download / install | `AppUpdater` | `StateFlow<UpdateState>` |
| Saved Console log | `LogFile` (`files/logs`) | export to a file the rider picks |
| Ride session lifetime | `ClusterService` (foreground, connectedDevice) | notification |

`ClusterLink` and `ClusterController` are Hilt singletons, so the service, the notification
listener and the UI all share one session.

## Analytics and feedback

```
Settings.usageStats -> account/UsageStats -> Dwell.setConsent + Firebase Analytics
app events -> account/Track -> Dwell (queued on the phone, then the Dwell server)
ui/settings/FeedbackForm -> Dwell.feedback
```
