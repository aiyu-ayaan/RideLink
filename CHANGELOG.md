# Changelog

## [1.3.1-alpha.1](https://github.com/aiyu-ayaan/RideLink/compare/v1.3.0...v1.3.1-alpha.1) (2026-12-26)

### Other changes

* Build(Dwell) : Release analytics and feedback with Dwell
* Docs(Architecture) : Add the Dwell analytics flow
* Analytics(Events) : Name settings screens like the other screens
* Analytics(Events) : Count calls and routes only with a scooter connected, never a guessed model
* Docs(Privacy) : Describe Dwell usage statistics and feedback
* Ui(Settings) : Add Analytics & feedback page with a rating form
* Analytics(Events) : Track feature usage with coarse custom fields
* Build(Dwell) : Add Dwell with consent from the usage statistics setting

## [1.3.0](https://github.com/aiyu-ayaan/RideLink/compare/v1.2.5...v1.3.0) (2026-12-08)

### Other changes

* Update screenshot showcase for cluster face and new screens
* Docs(Screenshots) : Update Ride, Analytics, Care and add Fuel, History, Ride detail screenshots
* Debug(Demo) : Add DemoSeedReceiver to populate virtual cluster, rides, fuel and care data
* I18n(Strings) : Translate care, fuel, chart and cluster keys across 22 locales
* I18n(Strings) : Translate OEM, headlamp and companion keys across 22 locales
* Ui(Ride) : Cluster face fits narrow screens and large fonts
* Ui(Care) : Fuel card shows mileage, this month's spend, the last three stops and Add fuel stop
* Ui(Ride) : Instrument cluster face while connected
* Ui(Fuel) : Own Fuel page with a period filter; Analytics gets a fuel card, riding calendar and hero sparkline
* Ui(Care) : Fuel insights, charts, distance ridden on each fill and service progress
* Core(Care) : Distance on each fill, fuel totals, monthly spend and daily ride km

## [1.2.5](https://github.com/aiyu-ayaan/RideLink/compare/v1.2.4...v1.2.5) (2026-12-08)

### Bug fixes

* Release(Fix) : Smaller cloud backups, Raider gear, range and call button fixes

### Other changes

* Test(Care) : Check the Raider range estimate from road-log frames
* Core(Backup) : Mark the schema only before a rewrite and skip it on a fresh install
* Docs(TODO) : Keep the section spacing
* Docs(TODO) : Close the Raider v1.2.1 road test and track the backup layout check
* Core(Calls) : Let the scooter button answer a call the phone still rings
* Core(Telemetry) : Read the Raider gear without the shift flag and a zero range as unknown
* Core(Backup) : Pack each cloud document into one gzipped field
* Docs(TODO) : Close the OEM kill recovery, checked on a real phone
* Refactor screenshot showcase to a scroll story format
* Docs(Site) : Add the display band, roadmap, help wanted and developer sections
* Ci(Pages) : Deploy the docs of any ref by hand
* Ci(Pages) : Deploy the docs site by hand from pages-deploy.yml
* Ci(Release) : Deploy the docs site by hand with mode site
* Docs(Site) : Show a live scooter display and the latest release notes
* Ci(Release) : Deploy the docs site only after a stable release

## [1.2.4](https://github.com/aiyu-ayaan/RideLink/compare/v1.2.3...v1.2.4) (2026-12-05)

### New

* Maps navigation follows Google Maps' new Live Update notification: the turn distance keeps counting down, the route left is real, and "Rerouting" shows on the display while Maps finds a new way
* RideLink comes back by itself when the phone closes it mid-ride (OnePlus and other phones that kill apps in the background)
* OnePlus, OPPO, realme, Xiaomi and vivo phones get a card that opens the right battery page
* Settings -> Scooter -> Let Android wake RideLink: link the scooter to Android so RideLink starts at ignition on (Android 12+)
* Follow-me headlamp timer (10 / 20 / 30 s) for the 2025+ Ntorq displays (U812, N251, U458, U377), Jupiter U566 / U745 and Zest U714
* Low fuel on a Ronin or Apache RTR 4V: the display also shows the distance to the nearest fuel pump

### Bug fixes

* Raider: trip A / B read from the right frame, and the display's call icon gets the same codes as the TVS app
* Translations for history dates, range estimate, tank size and U507 strings

### Other changes

* The website now always shows the newest version
* Debug builds can replay a route as mock GPS for testing Maps from the desk

## [1.2.3](https://github.com/aiyu-ayaan/RideLink/compare/v1.2.2...v1.2.3) (2026-12-05)

### Other changes

* Test(Virtual) : Every model's display reads its own text
* Ui(History) : Filter rides by yesterday, a day or a date range
* Core(Link) : Drop the virtual display on every connect
* Core(Fuel) : Word the low-fuel alert with the estimated range
* Core(Fuel) : Show the stock low-fuel pop-up on the display
* Core(Range) : Estimate range and add a virtual scooter display
* Core(Apache) : Add the RTR 160 4V TFT (U507) with XOR 0xEB
* Docs(TODO) : Mark the v1.2.2 release items
* Docs(Website) : Point the site at v1.2.2

## [1.2.2](https://github.com/aiyu-ayaan/RideLink/compare/v1.2.1...v1.2.2) (2026-12-04)

### 🛠️ Raider fixes and scooter renaming

RideLink read some newer Raider 125 scooters as old firmware and scrambled every frame, so speed, odometer, fuel and the dash clock were wrong.

**The Raider fixes have not been confirmed on a real Raider yet.** Please [report how it behaves](https://github.com/aiyu-ayaan/RideLink/issues/19).

### Bug fixes

* **Raider 125:** frames are now sent and read plain, which fixes speed 237, the huge odometer, fuel 5/5, the false engine light, the "oil overdue" alert and the wrong dash clock, phone battery and signal (#81)
* **Google Maps:** turns posted without a distance are now shown, and the ETA is read from the arrival time (#81)
* **Disconnect:** the ride notification is now removed (#81)
* **Saved scooters:** the active scooter keeps its place in the list and its display code after an app restart (#84)

### Features

* **Settings → Scooter:** rename a saved scooter (#82)
* The bottom bar now shrinks and hides its label while you scroll, instead of sliding away (#83)
* More translated text across all 22 Indian languages

## [1.2.1](https://github.com/aiyu-ayaan/RideLink/compare/v1.2.0...v1.2.1) (2026-11-29)

### ⛽ Fuel gauge fix

The app showed the raw fuel level from the display, so a full tank could read 6 on a 5-bar gauge.

### Bug fixes

* Fuel now shows as lit bars out of your gauge, for example **3/5 bars** (#77)
* **5 bars:** 2025+ Ntorq 125, SmartXonnect Ntorq (2026 Race XP) and Raider 125
* **6 bars:** older Ntorq (U716, U577) and Jupiter. **8 bars:** Apache
* **Ronin, RR310 and RTR 310** send a percentage, so they now show **%**

### Features

* **Settings → Scooter → Fuel gauge bars:** if the app and your display differ, pick the count your display has

**On an older SmartXonnect Ntorq with a 6-bar gauge**, set **Fuel gauge bars** to **6**.

Bar counts come from TVS owner's manuals. Only the 2026 Ntorq Race XP and the Raider 125 were checked against a photo of a real display. Please [report](https://github.com/aiyu-ayaan/RideLink/issues/new?template=vehicle_report.yml) a gauge that does not match.

## [1.2.0](https://github.com/aiyu-ayaan/RideLink/compare/v1.1.0...v1.2.0) (2026-11-29)

### 🏍️ More TVS vehicles

RideLink now knows more than the Ntorq. Pick your model in **Settings → Scooter**.

**The new vehicles are built from each display's protocol and checked with unit tests only. None has been tried on a real vehicle yet.** If you own one, please [report how it behaves](https://github.com/aiyu-ayaan/RideLink/issues/new?template=vehicle_report.yml).

### Features

* **Raider 125** (TFT and LCD clusters): navigation, calls, gear and ride data, with weather and music on the TFT (requested in #19)
* **Apache and Ronin:** navigation, calls, gear, ride mode, range, lean angle and lap timer
* **Jupiter and Zest 110:** navigation, calls and phone status, plus *Find my scooter* on the Jupiter U279
* **iQube:** battery percent, range and trip A / B, with fuel features hidden
* **First-generation Ntorq** with a classic Bluetooth cluster: navigation and phone status
* **Music buttons:** the buttons on the display now control the app that is playing
* **Backup conflicts:** a notification tells you when a scheduled backup stops, and opens **Settings → Backup**
* **Model picker** grouped by series. Screens your display cannot show stay hidden
* The new vehicle and backup text is translated into all 22 Indian languages

### Bug fixes

* Turn arrows are still recognised when Google Maps renames its direction icons
* The scooter's Bluetooth service is found by what it offers, which helps displays that differ from the Ntorq

### ⚠ If you ride an Ntorq XT or U716

Picking **Ntorq 125 (U716)** or **Ntorq XT TFT (U577 premium)** now sends these displays their own frame format. It is not yet confirmed on a real vehicle (#23). If your display stops showing data, switch the model to **Auto** and open an issue.

## [1.1.0](https://github.com/aiyu-ayaan/RideLink/compare/v1.0.0...v1.1.0) (2026-11-27)

### ☁️ Cloud backup, if you want it

Sign in with Google and RideLink can back up your rides, fuel log, service records, scooters and settings, then bring them to a new phone. Signing in stays optional, and nothing is backed up until you do.

### Features

* **Google sign-in:** optional, with a welcome screen you can skip. The account opens as a Play Store style dialog
* **Backup your way:** daily, weekly, monthly or only when you tap **Back up now**, in the background, with a Wi-Fi only option and a progress ring
* **Nothing overwritten by surprise:** when the cloud and the phone differ, choose **Merge both**, **Use cloud backup** or **Keep this phone's data**, with counts and last backup time for each side
* **Restore on a new phone:** the restore offer opens after sign-in and brings your saved scooters back
* **Re-pair a scooter:** move its rides, fuel log and service records to a new Bluetooth address (Settings → Scooter)
* **Delete cloud data:** removes the backup from the server only. Automatic backups pause on every phone until you tap **Back up now**
* **Sign out** at any time. Your data stays on the phone

### Privacy

* **Anonymous usage statistics are now on by default** (Firebase Analytics, without the advertising ID, no ride data, names or numbers). Turn them off in **Settings → In the app → Usage statistics**
* A cloud backup holds your rides, places, check-in contact number, birthday and parked spot. Only your Google account can read it
* New backup and account text is in English for now

## [1.0.0](https://github.com/aiyu-ayaan/RideLink/compare/v0.2.1-alpha.13...v1.0.0) (2026-11-18)

### 🎉 RideLink 1.0: the first stable release

Two weeks, 13 alpha builds and more than 150 commits later, RideLink is stable! Your scooter's display gets turn-by-turn directions, calls and live ride data, with no account and no server.

Thank you to everyone who rode with the alphas. A special thank you to **Amish** (@BlackFeather-git), whose road tests and detailed reports in #4, #5, #11 and #12 made this release better.

### 🏍️ What RideLink does

* **Google Maps on your display:** turn arrows, distance and street names while you ride
* **Calls:** see who is ringing, accept or reject from the scooter's switch, and auto-reply to missed calls
* **Live phone status:** clock, battery, signal, music and WhatsApp, Facebook and Instagram counts
* **Weather on TFT displays:** temperature, air quality and your current place
* **Connects by itself:** pair once and RideLink finds the scooter when the ignition comes on
* **Ride analytics:** rides record automatically, with charts, records, search and filters
* **Fuel and service:** real mileage, service reminders, paper expiry dates and low fuel alerts
* **Safety and convenience:** ride check-in SMS and the spot where you parked
* **Your whole garage:** save several scooters and switch between them
* **Your language:** English and 22 Indian languages
* **Always current:** RideLink updates itself from GitHub releases

### ✨ New in 1.0

* **Landscape layout:** every screen now uses two panes on a handlebar mount, with a side rail for navigation
* **Settings side by side:** the section list stays open next to the section you are editing
* **Quick settings tile:** connect, switch scooters and see live stats from the notification panel
* **Rebuilt ride charts:** drag across a chart to read any moment, or tap through to the ride

### 🐛 Fixed in 1.0

* Caller name and number no longer collide with Maps turn frames on the display (#12)
* A phone number can no longer replace a contact name that has just arrived (#12)
* Calls you dial yourself stay off the display
* The scooter reconnects reliably after it is switched off
* Unread chats already in the notification shade now show on the display
* Ride detail shows the fuel drop and a working trip meter
* About no longer crashes on Android 8.0 and 8.1 (#11)
* The scooter wake-up scan checks its Bluetooth permission on Android 12 and newer (#11)
* A settings failure during boot can no longer leave the boot receiver hanging (#11)
* RideLink can now be installed on devices without a cellular radio (#11)

### 📌 Known limits

* The #12 call fixes come from reading the code and are not yet confirmed on a scooter. If the caller still glitches, please reopen #12 with your Console frame log
* Some ride data and vehicle health values are shown raw until they are confirmed on each scooter
* Turn detection from Maps text works in English only
* Air quality uses the US and European scales, not the Indian NAQI scale
* Missed-call pop-ups cover phone calls only, not WhatsApp calls
* Turning Bluetooth off and on stops the wake-up scan until the next ride session starts

### 🛵 Works with

Ntorq 125, Ntorq XT, Race XP and the 2025+ Ntorq with a SmartXonnect Bluetooth display, on Android 8.0 or newer.

RideLink is an independent personal project and is not affiliated with or endorsed by TVS Motor Company.

Ride safe! 🏁

## [0.2.1-alpha.13](https://github.com/aiyu-ayaan/RideLink/compare/v0.2.1-alpha.12...v0.2.1-alpha.13) (2026-11-13)

### Features

* Add translations for all 22 Indian languages
* Add in-app language picker and locale wiring

### Bug fixes

* Match language picker list background to dialog surface

### Other changes

* Mark Indian language localization done in TODO
* Document Indian language support in README and development docs
* Docs(License) : Add view-only source-available license, About link, README and CLAUDE.md notes

## [0.2.1-alpha.12](https://github.com/aiyu-ayaan/RideLink/compare/v0.2.1-alpha.11...v0.2.1-alpha.12) (2026-11-12)

### Other changes

* Fix(Analytics) : Period picker keeps labels on one line and scrolls at large font sizes; About shows the live GitHub profile
* Core(About) : Fetch the developer's GitHub profile (name, bio, avatar, counts)

## [0.2.1-alpha.11](https://github.com/aiyu-ayaan/RideLink/compare/v0.2.1-alpha.10...v0.2.1-alpha.11) (2026-11-12)

### Other changes

* Cut next alpha build
* Docs(TODO) : Road-test list for auto-connect, call indicator and notification icons
* Core(Calls) : Keep the caller on the display for the whole call, phone and app calls, as stock does
* Ui(Analytics) : Full-width odometer tile on ride detail, hide empty charts on a day with no rides
* Ui(Analytics) : Today view with live ride card, km by hour, today's rides and yesterday comparison
* Core(Analytics) : Add Today period, km by hour of day and the live ride summary
* Fix(BLE) : Retry link setup with a watchdog, dial the scooter on its first advert, reconnect from the open app

## [0.2.1-alpha.10](https://github.com/aiyu-ayaan/RideLink/compare/v0.2.1-alpha.9...v0.2.1-alpha.10) (2026-11-11)

### Other changes

* Fix(Nav) : SmartXonnect skips identical turn repeats, resends every 2.2 s, and shows chevrons only at the junction (#5)
* Cut next alpha build
* App(Service) : End ride session after 60 s without the scooter; nearby scan restarts it
* App(Service) : Wake ride session when the paired scooter advertises nearby

## [0.2.1-alpha.9](https://github.com/aiyu-ayaan/RideLink/compare/v0.2.1-alpha.8...v0.2.1-alpha.9) (2026-11-10)

### Other changes

* Cut next alpha build
* Test(Rides) : Extra ride filter tests
* Docs(Rides) : Ride history and display hold notes
* Ui(Rides) : Ride history page with search, filter chips, filter sheet and paging; rename and star rides; recent 5 on Analytics
* Core(Rides) : Ride names, stars, start and end places, and a filtered paged history query
* Fix(Ride) : Hide tiles for values the display never sends instead of showing rows of dashes
* Fix(Display) : Hold turn frames while a message pop-up shows or a call rings, so both stay visible during a route

## [0.2.1-alpha.8](https://github.com/aiyu-ayaan/RideLink/compare/v0.2.1-alpha.7...v0.2.1-alpha.8) (2026-11-08)

### Other changes

* Cut next alpha build
* Fix(Startup) : Start the controller's background jobs only after all its fields exist, so a fresh process no longer crashes and the app opens after process death
* Feat(Messages) : Queue pop-ups, add missed-call and delivery pop-ups, per-app and text filters, and a short sender flash during navigation
* Fix(Signal) : Ask the modem for fresh signal bars every 10 s so the display updates while the phone is locked
* Feat(Messages) : Show the app, sender and text of every new chat or SMS on the display for a few seconds
* Fix(Chats) : Count each new WhatsApp, Facebook and Instagram message like the TVS app so the display badge pops every time

## [0.2.1-alpha.7](https://github.com/aiyu-ayaan/RideLink/compare/v0.2.1-alpha.6...v0.2.1-alpha.7) (2026-11-06)

### Other changes

* Fix(Theme) : Text on tinted cards uses the card's own on-colour so it stays readable in dark and dynamic themes

## [0.2.1-alpha.6](https://github.com/aiyu-ayaan/RideLink/compare/v0.2.1-alpha.5...v0.2.1-alpha.6) (2026-11-06)

### Other changes

* Fix(Nav) : Back on Analytics or Settings returns to the Ride tab before leaving the app
* Fix(Theme) : Reapply status bar icon colour on resume and focus so the system cannot leave white icons on a light bar
* Ui(Care) : Fuel and service page, messages settings, Console feature tests
* App(Care) : Care notifications, WhatsApp auto-reply, location foreground service
* Core(Care) : Fuel log, refuel and low-fuel detection, service reminders, check-in SMS
* Ui(Theme) : Top bars stay on surface colour when scrolled
* Fix(Theme) : Dark window background stops white flash on predictive back
* Fix(Nav) : Keep scroll state of tabs and pages across navigation
* Docs(Readme) : Ntorq compatibility matrix and new SmartXonnect features

## [0.2.1-alpha.5](https://github.com/aiyu-ayaan/RideLink/compare/v0.2.1-alpha.4...v0.2.1-alpha.5) (2026-11-05)

### Other changes

* Feat(SmartXonnect) : Experimental notification light clear, food delivery alerts and last-ride CO2
* Feat(SmartXonnect) : Race stats, last parked spot, display brightness, SMS sender, birthday greeting, missed-call auto-reply
* Core(Protocol) : SmartXonnect chat counts without checksum, caller cleared at once, arrow test walks every direction
* Core(Nav) : Race XP arrows use the 2025+ pictogram ids, roundabout exits get their own arrow
* Core(Protocol) : Auto-detect the SmartXonnect LCD (Race XP) and send its own nav and status frames
* Core(Nav) : Demo navigation runs even with Forward navigation off and ends with the stop frame
* Core(Nav) : Send the turn as words like the stock Mappls short text, not the Maps street name

## [0.2.1-alpha.4](https://github.com/aiyu-ayaan/RideLink/compare/v0.2.1-alpha.3...v0.2.1-alpha.4) (2026-11-05)

### Other changes

* Docs(Arch) : Document Maps icon turns, nav repeat, wake lock and per-scooter rides
* Ui(Analytics) : Show rides per scooter with a scooter picker
* App(Service) : Hold a wake lock while connected and ask to skip battery optimisation
* Core(Nav) : Read the turn arrow from the Maps notification icon, repeat the turn every 2 s like stock, demo navigation

## [0.2.1-alpha.3](https://github.com/aiyu-ayaan/RideLink/compare/v0.2.1-alpha.2...v0.2.1-alpha.3) (2026-11-05)

### Other changes

* Core(Nav) : Always send one text line in the nav control frame so the TFT shows the turn arrow
* Docs(Readme) : Add demo ride data & analytics screenshots to gallery
* Docs(Readme) : Switch screenshots path to docs/screenshots to bust Camo cache
* Docs(Screenshots) : Fix corrupted PNG headers from multi-display screencap
* Docs(Screenshots) : Refresh screenshots from running app build
* Docs(Screenshots) : Capture current AVD ride screen
* Docs(Readme) : Add project README with architecture, features and setup
* Ui(Update) : Keep the space before the download size

## [0.2.1-alpha.2](https://github.com/aiyu-ayaan/RideLink/compare/v0.2.1-alpha.1...v0.2.1-alpha.2) (2026-11-04)

### Other changes

* Docs(Arch) : Document app shell, updater, developer console, ride distance sources and release flow
* App(Icon) : Tonal launcher icon matching the app theme, DEV tag and name on debug builds, single activity instance
* Ui(Analytics) : Ride detail page with distance source, all stats, charts, speed bands and Maps turn timeline; scooter chips on Ride
* Core(Analytics) : Ride distance from Maps route progress, odometer or speed per interval, record route and turns
* Core(Calls) : Strip bidi marks dialers wrap around caller numbers
* Core(Calls) : Send dialer-formatted caller numbers as digits only
* Core(Protocol) : Checksum social count and music frames like the stock app, phone-state backup for incoming calls

## [0.2.1-alpha.1](https://github.com/aiyu-ayaan/RideLink/compare/v0.2.0...v0.2.1-alpha.1) (2026-11-04)

### Other changes

* Ui(Nav) : Floating pill bar, Settings sections, predictive back, Console as developer option with saved logs, About, Updates
* Core(Update) : Self-update from GitHub releases with channels, checksum and system installer
* Ci(Release) : Replace debug APK workflow with signed release flow from Rewire, version from VERSION file
* App(Splash) : Match splash background and mark to the app theme, light, dark and dynamic
* Docs(Garage) : Document multi-scooter storage and switching
* Ui(Settings) : List saved scooters, switch between them, add and remove
* Core(Garage) : Store every paired scooter with its own model and reset display state on bike switch
* App(Notify) : Detect ringing calls on more dialers, rebind the listener, note unparsed Maps and call events in Console
* Core(Nav) : Match Maps distances written with no-break spaces
* App(Music) : Fall back to another active player when a session ends
* Core(Nav) : Send one turn at a time, drop stale steps, resend after reconnect
* Core(Nav) : Find turn distance anywhere in Maps text and strip separators
* Ci(Build) : Add debug APK workflow
* Core(Nav) : Parse Maps direction from any field so dashboard arrow shows
* Ui(Analytics) : Fix odometer smart cast across modules
* App(Splash) : Add Closed loop launcher icon and animated splash screen with safe exit
* Docs(Brand) : Add Closed loop logo masters, brand guide and splash preview
* Docs(Brand) : Rethink ring and spark without the vehicle, round 4
* Docs(Brand) : Rethink concept B with the scooter, round 3
* Docs(Brand) : Add logo concepts round 2
* Ui(Analytics) : Add Analytics tab with charts, records, ride history and CSV export
* Core(Analytics) : Record rides automatically and compute period stats
* Ui(Console) : Decode every frame and add Copy log for scooter captures
* Core(Display) : Fix odometer scale, send real signal and missed calls, add live display text templates
* Core(Weather) : Fix getCurrentLocation overload ambiguity
* Core(Calls) : Text the caller on reject-with-SMS and open the assistant from the voice button
* Ui(Settings) : Add custom display text lines with send-now
* Ui(Console) : Add per-frame test chips and return to the default screen before navigation
* Ui(Vehicle) : Show engine, battery and service data and the display's model code
* Core(Status) : Add overspeed alert limit and missed-call badge
* Docs(Handoff) : Record TFT feature port, version 0.2.0 and what still needs a build
* App(Social) : Fix group-summary flag precedence in unread count
* Ui(Ride) : Add ride data card, Settings toggle and demo data for every TFT feature
* Core(Calls) : Accept and reject calls from the scooter switch, parse display ride data
* Core(Music) : Send song, artist and play state from the active media session
* Core(Weather) : Send weather, AQI, temperature and place name to TFT displays
* Core(Social) : Send WhatsApp, Facebook and Instagram unread counts as 5B 9C
* App(Permissions) : Ask for phone state and coarse location so signal and network show
* App(Connect) : Auto-connect when a scooter is paired, ride button becomes Disconnect
* Core(Protocol) : Read speed from frame[2], ParsingMeta is 1-based
* Docs(Handoff) : Record TFT feature map, testing method and next steps
* Docs(Project) : Add CLAUDE.md, architecture, design system, TODO and run.sh
* Ui(Ride) : Add turn-arrow dashboard, speed readout and demo ride
* Tools(Emulation) : Add BlueZ central test for the fake display
* Core(Model) : Add Auto model detection from display frames
* App(RideLink) : Add BLE link, ride service and M3 Expressive UI
* Core(Protocol) : Add cluster frame encoder, Maps nav parser and Gradle setup
* Add recovered BLE protocol notes and fake cluster tool

