<p align="center">
  <img src="development/brand/final/ridelink-app-icon.svg" alt="RideLink logo" width="96" />
</p>

# RideLink

<p align="center">
  <b>Your scooter display, without the account.</b><br>
  A private, local-first Android companion app for TVS SmartXonnect scooter displays.
</p>

<p align="center">
  <a href="https://github.com/aiyu-ayaan/RideLink/releases/latest/download/RideLink.apk"><img src="https://img.shields.io/badge/Download-APK-B3261E?style=for-the-badge&logo=android&logoColor=white" alt="Download the APK" height="40" /></a>
</p>

<p align="center">
  <a href="https://github.com/aiyu-ayaan/RideLink/actions/workflows/release.yml"><img src="https://img.shields.io/github/actions/workflow/status/aiyu-ayaan/RideLink/release.yml?branch=master&label=release&logo=githubactions&logoColor=white" alt="Release status" /></a>
  <a href="https://github.com/aiyu-ayaan/RideLink/releases"><img src="https://img.shields.io/github/v/release/aiyu-ayaan/RideLink?include_prereleases&label=version&logo=github" alt="Latest release" /></a>
  <a href="https://github.com/aiyu-ayaan/RideLink/commits/master"><img src="https://img.shields.io/github/last-commit/aiyu-ayaan/RideLink/master" alt="Last commit" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.4" />
  <img src="https://img.shields.io/badge/Compose-Material%203%20Expressive-4285F4?logo=jetpackcompose&logoColor=white" alt="Material 3 Expressive" />
  <img src="https://img.shields.io/badge/data-on--device%20only-0f766e" alt="On-device only" />
</p>

---

RideLink connects your phone to your TVS SmartXonnect scooter display over Bluetooth Low Energy (BLE). It replaces the official TVS Connect app for riding features: it streams Google Maps turn-by-turn directions, forwards caller ID and accepts/rejects calls with handlebar buttons, syncs media info, and keeps time, battery, signal, and local weather up to date.

**No TVS account, no TVS servers.** Riding features run between your phone and your scooter. A Google account is optional and only used for your own cloud backup.

## Highlights

- **Turn-by-turn navigation**: Reads Google Maps notifications live and maps navigation icons directly to scooter dashboard arrows and distance readouts.
- **Call control**: Shows caller ID on incoming calls; answer or reject calls using scooter switches or quick auto-SMS templates.
- **Media sessions**: Syncs track title, artist, playback state, and volume to compatible digital displays; the display's music buttons control the playing app.
- **Live telemetry & status**: Real-time speed, trip meters, odometer, fuel level, range, engine temperatures, service reminders, and MIL diagnostics.
- **Ride analytics & history**: Automatic ride recording with split distance sourcing (Google Maps route progress vs. odometer vs. speed integration), elevation, speed bands, and SQLite history exportable to CSV.
- **Weather & environment**: Optional local temperature, AQI, and location sync via Open-Meteo (no API key required).
- **Fuel and service**: Fuel log with real full-to-full mileage and cost per km (₹), automatic refuel detection from the fuel gauge, low-fuel alert that finds a petrol pump in Maps, and service / insurance / PUC reminders shown on the display.
- **Riding safety**: WhatsApp auto-reply while riding (one-to-one chats, once per ride), ride check-in SMS with a Google Maps link at start and end, and a precise last-parked spot.
- **Cloud backup (optional)**: Sign in with Google to back up rides, fuel log, care records, scooters and settings to Firestore, WhatsApp style: daily, weekly, monthly or only when you tap *Back up now*, in the background via WorkManager. A new phone gets a restore offer; when two phones disagree you choose *Merge both*, *Use cloud backup* or *Keep this phone's data*.
- **Multi-scooter garage**: Pair and manage multiple scooters with per-bike model profiles and auto-reconnect.
- **Material 3 Expressive UI**: Built entirely in Jetpack Compose with dynamic color, adaptive layouts, dark/light themes, and floating pill navigation.
- **22 Indian languages + English**: In-app language picker (**Settings → In-App → Language**) supporting System default, English, and all 22 Scheduled Indian Languages (Hindi, Bengali, Telugu, Marathi, Tamil, Urdu, Gujarati, Kannada, Malayalam, Odia, Punjabi, Assamese, Kashmiri, Nepali, Sindhi, Sanskrit, Maithili, Santali, Konkani, Dogri, Manipuri, and Bodo).
- **More TVS families**: Ntorq, plus Raider, Apache, Ronin, Jupiter, Zest and iQube (new in 1.2.0, [awaiting rider tests](#supported-scooters)), each with its own frame format.
- **Race XP extras**: Race stats, display brightness, SMS sender, birthday greeting, last parked location and missed-call auto-reply.
- **Developer tools**: Demo navigation through every turn type, arrow and alert code sweeps, and a live frame console.
- **In-app updates**: Built-in GitHub Releases updater supporting Stable, Beta, and Alpha release channels.

## Supported scooters

Every Ntorq 125 is recognised from the frames its display sends (Settings → Scooter → Auto). For every other
vehicle, and for the Ntorq U716 and Ntorq XT, pick the model once in **Settings → Scooter**: each family speaks its
own frame format.

**Status:** ✅ supported on the Ntorq since 1.0 · 🧪 new in 1.2.0: built from the display's protocol and checked with
unit tests, **not yet tried on a real vehicle**. [Reports are welcome](#something-not-working).
If an Ntorq XT or U716 display stops showing data on 1.2.0, switch **Settings → Scooter** to *Auto* and report it.

| Vehicle | Display | Pick in Settings → Scooter | Turn-by-turn | Status |
|---|---|---|---|---|
| **NTORQ 125 Race XP** (2020 – 2026) | SmartXonnect LCD | Auto, or *Ntorq 125 SmartXonnect LCD* | Arrow + distance + direction words | ✅ Confirmed by riders |
| **NTORQ 125** Standard / Race Edition / Super Squad / Marvel (2018 – 2024) | SmartXonnect LCD | Auto | Arrow + distance + direction words | ✅ Supported |
| **NTORQ 125 XT** (2023+) | Hybrid TFT + LCD | *Ntorq XT, TFT (U577 premium)* | Arrow + distance | ✅ Supported · 🧪 new 1.2.0 frame format needs a test ([#23](https://github.com/aiyu-ayaan/RideLink/issues/23)) |
| **NTORQ 125** U716 / U577 base (2022 – 2024) | LCD | *Ntorq 125 (U716)* / *U577 base* | Arrow + distance | ✅ Supported · 🧪 new 1.2.0 frame format needs a test ([#23](https://github.com/aiyu-ayaan/RideLink/issues/23)) |
| **NTORQ 125** 2025+ (U812, N251, U458 Race, U377 Super Squad) | Digital cluster | Auto | Arrow + distance + text | ✅ Supported |
| **NTORQ 125**, first generation | Classic Bluetooth cluster | *Ntorq 125, first generation (classic Bluetooth)* | Arrow + distance | 🧪 Needs a rider test |
| **Raider 125** (TFT and LCD clusters) | SmartXonnect TFT / LCD | *Raider 125* | Arrow + distance + direction words | 🧪 Needs a rider test |
| **Apache** RR 310, RTR 310, RTR 4V (U449 / U469), basic Apache (U796 / U797), N597 | TFT / LCD | *Apache …* | Arrow + distance + prefix arrows | 🧪 Needs a rider test |
| **Ronin** | LCD | *Ronin* | Arrow + distance + direction words | 🧪 Needs a rider test |
| **Jupiter** U279 / U566 / U745, **Jupiter 125 SmartXonnect** U408 / U532, **Zest 110** | Digital cluster / LCD | *Jupiter …* / *Zest 110* | Arrow + distance | 🧪 Needs a rider test |
| **iQube** (2020 onwards, S, ST, Orbiter U829) | Digital cluster | *iQube …* | Arrow + distance | 🧪 Needs a rider test |
| **NTORQ 150** | TFT / LCD | – | – | ❌ Not yet: needs a newer TVS Connect version to study |
| **iQube U388**, **TVS X** | TFT | – | – | ❌ Not supported: the display only pairs with an account-bound security handshake |

What works on every supported display: Google Maps turn-by-turn, caller ID with accept/reject from the handlebar
switch, missed calls, phone battery, signal, clock sync, rider name and custom text lines, overspeed alert, live ride
data and ride analytics. RideLink only shows the screens your display has, so the app adapts to the model you pick.

- **Ntorq SmartXonnect LCD (Race XP)**: race stats (best lap, top speed, 0–60), display brightness, SMS sender,
  birthday / purchase-day greeting, plus experimental notification-light clear, food delivery alerts and last-ride CO2.
- **TFT displays (2025+ Ntorq, Ntorq XT, Jupiter, Zest, Raider TFT)**: weather + AQI, place name and music info.
- **Raider**: gear, SMS sender, weather and music on the TFT cluster.
- **Apache / Ronin**: gear, ride mode, cruising range, lean angle and lap timer.
- **Jupiter U279**: *Find my scooter* lights the find-my-vehicle sign on the display.
- **iQube**: battery percent, range and trip A / B; fuel features stay hidden and Care lists only what an EV needs.

### Raider 125

Added in 1.2.0 for the request in [#19](https://github.com/aiyu-ayaan/RideLink/issues/19).

- Pick *Raider 125* in **Settings → Scooter**. TFT and LCD clusters are told apart from what the display sends.
- Built: turn-by-turn with the Raider arrow table, caller ID with accept/reject from the switch, gear and ride data.
  The TFT cluster also gets weather and music.
- **Not verified:** no Raider has been tried yet ([#46](https://github.com/aiyu-ayaan/RideLink/issues/46)). Trip A / B
  and some call-status values are still unknown ([#45](https://github.com/aiyu-ayaan/RideLink/issues/45)).

### Something not working?

If something fails on your scooter, or a screen is missing, please
[open an issue with the vehicle report form](https://github.com/aiyu-ayaan/RideLink/issues/new?template=vehicle_report.yml)
with the model, year and a Console log (Settings → Developer options → Save logs). It is the fastest way to get your
display fixed. More detail per vehicle: [vehicle support](docs/VEHICLE_SUPPORT.md).

## Screenshots

| Ride (Demo Mode) | Ride (Dark Theme) | Analytics | Ride History | Ride Detail |
|:---:|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/ride-light.png" width="180" alt="Ride Screen with Full Instrument Cluster and Live Demo Ride" /> | <img src="docs/screenshots/ride-dark.png" width="180" alt="Ride Screen Dark Theme with Full Instrument Cluster" /> | <img src="docs/screenshots/analytics.png" width="180" alt="Analytics with 30-day Chart and Fuel Summary" /> | <img src="docs/screenshots/history.png" width="180" alt="Searchable Ride History with Period Filters" /> | <img src="docs/screenshots/ride-detail.png" width="180" alt="Ride Detail Telemetry Breakdown" /> |
| Full instrument cluster face, turn-by-turn & live telemetry | Material 3 dark theme with cluster face & scooter chips | 30-day distance chart, ride stats & fuel summary | Searchable ride log with period filters & bookmarks | Per-ride distance source, RPM, fuel drop & speed stats |

| Fuel Log & Insights | Fuel & Service | Garage & Model | Welcome & Sign-in |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/fuel.png" width="180" alt="Fuel Log and Period Insights" /> | <img src="docs/screenshots/care.png" width="180" alt="Fuel and Service Care Screen" /> | <img src="docs/screenshots/garage.png" width="180" alt="Scooter Garage and Protocol Picker" /> | <img src="docs/screenshots/welcome.png" width="180" alt="Welcome and Optional Google Sign-in" /> |
| Full-to-full mileage, ₹/km cost & period fuel insights | Recent fuel stops & service interval trackers | Multi-scooter garage & cluster model picker | Optional Google sign-in or skip for local-only |

| Cloud Backup | Settings | 23 Languages | Developer Console |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/backup.png" width="180" alt="Cloud Backup Screen" /> | <img src="docs/screenshots/settings.png" width="180" alt="Settings Screen" /> | <img src="docs/screenshots/languages.png" width="180" alt="Language Picker (23 Languages)" /> | <img src="docs/screenshots/console.png" width="180" alt="Developer Console" /> |
| Firestore backup for rides, care & scooters | Modular settings sections & account status | English + 22 Scheduled Indian Languages | Live BLE frame log & diagnostic test injection |

## How it works

```mermaid
flowchart LR
    subgraph Phone["Android Device (RideLink)"]
        direction TB
        Service["ClusterService<br/>Foreground Service"]
        Notif["RideNotificationListener<br/>Maps turns · Calls · Media"]
        Controller["ClusterController<br/>Session state · Telemetry"]
        Recorder["RideRecorder & Store<br/>SQLite v2 · Period stats"]
        Link["ClusterLink<br/>BLE GATT engine"]
        
        Notif --> Controller
        Controller --> Recorder
        Controller <--> Link
        Service --> Controller
    end

    subgraph Scooter["TVS SmartXonnect Display"]
        direction TB
        GATT["GATT Server"]
        Dash["Instrument Cluster<br/>LCD / TFT"]
        GATT <--> Dash
    end

    Link <-->|"BLE (Service 5351 · Write 5352 · Notify 5354)"| GATT
```

### Data flow

1. **Connection**: Scans for BLE advertisements matching TVS displays. Once paired, `ClusterService` maintains a persistent foreground GATT link with automatic reconnection.
2. **Handshake**: Negotiates MTU 512, enables notifications on `5354`, authenticates rider profile (`5B 52`), and syncs media state and social counts.
3. **Heartbeat & Telemetry**: Emits status packets (`5B 4A`) every 2 seconds with time, battery percentage, signal strength, network status, and ambient temperature. Incoming notify frames (`5A 10`, `5A 11`, `5A 19`) update local speed, trip distance, fuel, range, and diagnostic telemetry.
4. **Navigation**: Intercepts Google Maps active navigation steps, converts direction arrows and distance meters into cluster-native control codes (`5B 4F` text + `5A 4E` instruction), and streams them with synchronized timing.
5. **Calls**: Injects ringing caller frames (`5B 43`) every 500 ms; handles cluster switch presses to answer or reject calls through Android's `TelecomManager`.

Full protocol reverse-engineering notes and frame structures are documented in [`PROTOCOL.md`](PROTOCOL.md).

## Architecture

RideLink is organized into three clean Gradle modules:

```mermaid
graph LR
    app[":app<br/>MainActivity · ClusterService · RideNotificationListener · BootReceiver"]
    ui[":ui<br/>Compose screens · Theme · Material 3 Expressive · Strings"]
    core[":core<br/>Protocol · BLE GATT · ClusterController · Parsers · SQLite stores"]

    app --> ui
    app --> core
    ui --> core
```

- **`:app`**: Application entry point, Android manifest, foreground services, broadcast receivers, and application lifecycle.
- **`:core`**: Protocol encoders/decoders, BLE GATT link manager, notification parsers, telecom integration, weather repository, SQLite databases (`garage.db`, `rides.db`, `care.db`), optional Google sign-in and the Firestore cloud backup (`core/backup`).
- **`:ui`**: 100% Jetpack Compose UI, Material 3 Expressive theming, navigation graphs, canvas analytics charts, and localized strings.

For deep dive into state ownership and lifecycle, see [`development/docs/ARCHITECTURE.md`](development/docs/ARCHITECTURE.md).

## Installation

### Releases

**[Download RideLink.apk](https://github.com/aiyu-ayaan/RideLink/releases/latest/download/RideLink.apk)** (latest stable, signed), open it on your phone and allow the install.
Older versions, Beta and Alpha builds are on the [Releases](https://github.com/aiyu-ayaan/RideLink/releases) page.

RideLink features an in-app updater (**Settings → About → Updates**). Once installed, updates can be checked, downloaded, and installed directly with support for **Stable**, **Beta**, and **Alpha** channels.

### Permissions explained

RideLink requests only the permissions needed to replicate dashboard functionality:

| Permission | Purpose |
|---|---|
| **Nearby devices / Bluetooth** | Connect to the scooter cluster over BLE. |
| **Notification access** | Read Google Maps navigation steps and incoming caller details. |
| **Phone state & call log** *(Optional)* | Display caller names and signal bar status on the speedometer. |
| **Answer phone calls** *(Optional)* | Accept incoming calls using the scooter's handlebar switch. |
| **Location (Coarse)** *(Optional)* | Fetch local weather and air quality via Open-Meteo for TFT clusters, and the nearest fuel pump via OpenStreetMap (Overpass) when fuel runs low on a Ronin or Apache 4V. |

## Development & build

### Prerequisites

- Android Studio Ladybug / Meerkat or newer
- JDK 17 or 21
- Android SDK 35 (Android 15)

### Build commands

```bash
# Clone the repository
git clone https://github.com/aiyu-ayaan/RideLink.git
cd RideLink

# Assemble debug APK
./gradlew assembleDebug

# Run unit tests
./gradlew test

# Run protocol verification tests
./gradlew :core:test --tests "com.aiyu.ridelink.core.protocol.*"
```

The debug APK will be placed at `app/build/outputs/apk/debug/app-debug.apk`.

### Test tools (`tools/`)

The repository includes desktop Python test utilities (requires BlueZ on Linux, `python3-dbus`, and `python3-gi`):

- **`tools/fake_cluster.py`**: Emulates a TVS SmartXonnect scooter display over BlueZ GATT, printing decoded frames received from the phone.
- **`tools/central_test.py`**: Simulates the phone central and injects pinned test frames into a real or virtual display.

## Privacy & ethics

- **Usage statistics** (on by default): Release builds send which screens and features are used, the scooter model and app settings to [Dwell](https://github.com/aiyu-ayaan) on the developer's own server, which also stores an approximate location (city) worked out from the connection, and anonymous app opens and sessions to Firebase Analytics without the advertising ID. No distances, speeds, routes, names or numbers are sent. Turn both off in **Settings → Analytics & feedback**. Ratings, ideas and problems you send from that page go to the same server, with an approximate location. With statistics off the app still asks that server for remote settings, under a random install ID.
- **Cloud backup is opt-in**: Nothing is backed up until you sign in with Google. The backup lives at `RideLink/{your uid}` in Firestore, readable only by your account (see [`firestore.rules`](firestore.rules)). It holds your rides (routes, speeds, places), fuel log, care records, scooters and settings, including the check-in contact number, birthday and last parked spot. *Delete cloud data* (Google account dialog or Settings → Backup) removes it from the server only; other phones on the same account stop backing up automatically until someone taps *Back up now*. After a restore, *Settings → Scooter → Re-pair* moves a scooter's history to its new Bluetooth address if it changed.
- **Personal use project**: RideLink is an independent project and is not affiliated with, endorsed by, or connected to TVS Motor Company. No proprietary TVS code or assets are distributed.

## Related docs

- [`docs/VEHICLE_SUPPORT.md`](docs/VEHICLE_SUPPORT.md) — Vehicle support plan, rider reports and how to add a model
- [`PROTOCOL.md`](PROTOCOL.md) — Specification of TVS SmartXonnect BLE frames and opcodes
- [`development/docs/ARCHITECTURE.md`](development/docs/ARCHITECTURE.md) — Subsystem architecture and data flow
- [`development/docs/DESIGN_SYSTEM.md`](development/docs/DESIGN_SYSTEM.md) — Visual styling, tokens, and motion curves
- [`development/brand/BRAND.md`](development/brand/BRAND.md) — Brand identity, geometry, and asset guidelines
- [`CHANGELOG.md`](CHANGELOG.md) — Version history and release notes

## License

RideLink is **source-available, not open source**. The code is public to read and audit; copying, modifying, redistributing
or building your own version needs written permission. You may install and use the official release APKs for personal use.
See [LICENSE](LICENSE) for the full terms.
