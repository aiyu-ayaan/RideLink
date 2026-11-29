# Vehicle support

Goal: support almost every TVS vehicle with a Bluetooth display, so that RideLink can fully replace TVS Connect for
the riding features. Progress is tracked in [issue #20](https://github.com/aiyu-ayaan/RideLink/issues/20).

## Supported

The Ntorq 125 has been supported since 1.0. Every other family, and the first-generation classic Bluetooth Ntorq, is new
in 1.2.0 and **has not been tried on a real vehicle yet**.

Ntorq 125 (all generations), Raider 125, Apache (RR 310, RTR 310, RTR 4V U449 / U469, basic U796 / U797,
N597), Ronin, Jupiter (U279, U566, U745, SmartXonnect U408 / U532), Zest 110 and iQube. See the
[supported scooters table](../README.md#supported-scooters). Pick the model in Settings → Scooter; Ntorq displays
are also recognised on their own.

| Vehicle | Notes |
|---|---|
| First-generation Ntorq, classic Bluetooth ([#33](https://github.com/aiyu-ayaan/RideLink/issues/33)) | Uses classic Bluetooth (SPP) for data. Pick it in Settings → Scooter. Messages from the display are only logged until a rider log shows their layout. |
| Raider ([#19](https://github.com/aiyu-ayaan/RideLink/issues/19)) | SmartXonnect-style navigation with its own arrow table. TFT and LCD clusters are told apart by the model code the display sends; the frame format follows the cluster firmware date in its Bluetooth name. Gear and trip data shown. |
| Apache | Per-model frame format. Gear, ride mode, cruising range, lean angle and lap timer shown. |
| Ronin | Navigation with the TVS turn codes; gear and ride data. |
| Jupiter / Zest | 2025+ Ntorq protocol with each model's arrow table. Zest overspeed default 70. U279 find my vehicle. |
| iQube | Battery %, range and trip A / B. Fuel features hidden, EV care items only. |

## Not supported yet

| Vehicle | Why |
|---|---|
| NTORQ 150 | Not in the TVS Connect version studied; needs a newer one. |
| U388 and TVS X | Not planned: the display requires an account-bound security handshake. |

If your vehicle connects but something is wrong or missing, please report it (below): a Console log usually shows
the fix.

## Report your vehicle

Open the [vehicle report form](https://github.com/aiyu-ayaan/RideLink/issues/new?template=vehicle_report.yml), or comment on [issue #20](https://github.com/aiyu-ayaan/RideLink/issues/20), with:

- Vehicle model and year
- Display type (LCD or TFT)
- Whether RideLink finds and connects to the display
- A Console log, if it connects: **Settings → Developer options → Developer mode**, then **Save logs**

Remove names, phone numbers, locations and Bluetooth addresses from the log before you share it.

## Adding a vehicle

Follow the phased plan in `development/docs/vehicles/IMPLEMENTATION_PLAN.md`. In short: every byte layout goes into
`PROTOCOL.md` with byte-exact tests in `ClusterProtocolTest`, each model gets capability flags so only supported
features show.
