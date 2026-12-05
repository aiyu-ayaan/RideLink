package com.aiyu.ridelink.core.protocol

import java.util.UUID

/**
 * Encoder for the TVS SmartXonnect cluster BLE protocol.
 * Every byte layout here is recovered from TVS Connect 8.13.2; see PROTOCOL.md for sources.
 */
object ClusterProtocol {
    val SERVICE: UUID = UUID.fromString("5456534d-5647-5341-5342-454e544f5251")
    val WRITE: UUID = UUID.fromString("00005352-0000-1000-8000-00805f9b34fb")
    val NOTIFY: UUID = UUID.fromString("00005354-0000-1000-8000-00805f9b34fb")
    val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    const val MTU = 512
    const val FRAME_SIZE = 20
    const val STATUS_INTERVAL_MS = 2_000L
    const val CALLER_REPEAT_MS = 500L
    const val NAV_FRAME_GAP_MS = 400L
    /** Stock resends the current turn this often for the whole route (NavigationRepoImpl.startTimer). */
    const val NAV_RESEND_MS = 2_000L

    /**
     * SmartXonnect LCD: TVSMMapActivity writes the text 100 ms after the control frame and resends every 800 ms. Road tests
     * (issue #5, Race XP) showed that restarts the marquee; the LCD's watchdog drops navigation after 3.5-4 s, so 2.2 s is
     * used: longer than the 1.8 s marquee, safely under the watchdog.
     */
    const val SMARTXONNECT_NAV_RESEND_MS = 2_200L
    const val SMARTXONNECT_NAV_GAP_MS = 100L

    /** The Raider shares the SmartXonnect method and its 800 ms stock period, so it shares the road-tested resend too. */
    private fun smartXonnectNav(model: ClusterModel) = model.family == ClusterFamily.SMARTXONNECT || model.family == ClusterFamily.N360 ||
        // Stock sends Apache / Ronin turns every 500 ms; the LCD-tested 2.2 s / 100 ms rhythm stays under any watchdog.
        model.family == ClusterFamily.APACHE || model.family == ClusterFamily.RONIN

    fun navResendMs(model: ClusterModel) = if (smartXonnectNav(model)) SMARTXONNECT_NAV_RESEND_MS else NAV_RESEND_MS

    /** Pause between the two frames [navigation] returns, in the order they are sent. */
    fun navGapMs(model: ClusterModel) = if (smartXonnectNav(model)) SMARTXONNECT_NAV_GAP_MS else NAV_FRAME_GAP_MS

    private const val START = 0x5B.toByte()
    private const val START_NAV = 0x5A.toByte()
    private const val END = 0xFF.toByte()
    private const val TEXT_MAX = 17

    const val DID_STATUS = 0x4A
    const val DID_RIDER_NAME = 0x52
    const val DID_TEXT_LINE_1 = 0x4C
    const val DID_TEXT_LINE_2 = 0x63
    const val DID_CALLER = 0x43
    const val DID_NAV_TEXT = 0x4F
    const val DID_NAV_CONTROL = 0x4E
    const val DID_SOCIAL = 0x9C
    const val DID_SCREEN = 0x4C
    const val DID_WEATHER = 0x5D
    const val DID_LOCATION = 0x5C
    const val DID_SONG = 0x62
    const val DID_ARTIST = 0x63
    const val DID_ARTIST_RAIDER = 0x65
    const val DID_PLAY_STATE = 0x60
    const val DID_SMS = 0x53

    /** `5B DID <text, 17 bytes max> <zero pad> FF`, same sanitising as the stock app. */
    fun text(did: Int, value: String): ByteArray = frame(START, did, displayText(value).toByteArray(Charsets.US_ASCII))

    /** What a text frame will actually show: 17 chars, anything but `A-Z a-z 0-9 space` becomes `X`. */
    fun displayText(value: String): String =
        value.map { c -> if (c.isLetterOrDigit() && c.code < 128 || c == ' ') c else 'X' }.joinToString("").take(TEXT_MAX).trim()

    /** Free text for the display: punctuation and emoji become spaces (not `X`), runs of spaces collapse. */
    fun plainText(value: String): String = value.replace(NOT_DISPLAYABLE, " ").replace(SPACES, " ").trim()

    private val NOT_DISPLAYABLE = Regex("[^A-Za-z0-9 ]")
    private val SPACES = Regex(" {2,}")

    fun riderName(name: String) = text(DID_RIDER_NAME, name)

    /**
     * Custom text line 1 (DID 0x4C), as the stock app's "custom text" setting writes it. The Raider puts two parameter
     * bytes before the text (N360DataSenderToCluster.sendMobileData51: feedback id, TFT state), 0 0 for plain text.
     */
    fun customLine1(value: String, model: ClusterModel = ClusterModel.DEFAULT) =
        // Legacy Apache sendMobileData5 has the same `00 <feedbackId>` pair.
        if (model.family == ClusterFamily.N360 || model.family == ClusterFamily.APACHE)
            frame(START, DID_TEXT_LINE_1, byteArrayOf(0, 0) + displayText(value).toByteArray(Charsets.US_ASCII))
        else text(DID_TEXT_LINE_1, value)

    /**
     * The display's own low-fuel pop-up, or null where stock has none. Ronin and U449 / U469
     * (U368SendDataToCluster / U449SendDataToCluster.sendLowFuelAlertMessage): `5B 4C 20 <15 shows, 00 clears>
     * "Low Fuel Alert"`. Raider (N360DataSenderToCluster.sendAutoNavigationCommand -> sendCustomData("", "", 0, 67)):
     * line 1 with feedback 0 and state 67, then an empty line 2; stock repeats it every second up to 10 times and has
     * no clear frame. The Ronin / U449 / U469 also get the nearest pump's distance ([nearestPump]).
     */
    fun lowFuelAlert(model: ClusterModel, show: Boolean): List<ByteArray>? = when {
        model == ClusterModel.RONIN || model == ClusterModel.APACHE_U449 || model == ClusterModel.APACHE_U469 ->
            listOf(frame(START, DID_TEXT_LINE_1, byteArrayOf(0x20, if (show) 0x15 else 0) + "Low Fuel Alert".toByteArray(Charsets.US_ASCII)))
        model.family == ClusterFamily.N360 && show -> listOf(frame(START, DID_TEXT_LINE_1, byteArrayOf(0, 67)), text(DID_TEXT_LINE_2, ""))
        else -> null
    }

    /** Displays that take the nearest-pump frame next to the low-fuel pop-up (U368 / U449 ClusterDataManager). */
    fun hasPumpFrame(model: ClusterModel) = model == ClusterModel.RONIN || model == ClusterModel.APACHE_U449 || model == ClusterModel.APACHE_U469

    /**
     * Nearest fuel pump, U368SendDataToCluster / U449SendDataToCluster.sendLowFuelAlert:
     * `5A 4E <dist 2> 00 00 00 00 00 51 01 00… FF`. Stock scales the distance in metres by its own rule: under 1000 m
     * it sends metres × 10, from 1000 m metres / 100, big-endian.
     */
    fun nearestPump(metres: Int): ByteArray {
        val v = (if (metres < 1000) metres.coerceAtLeast(0) * 10 else metres / 100).coerceAtMost(0x7FFF)
        return frame(START_NAV, DID_NAV_CONTROL, byteArrayOf((v shr 8).toByte(), v.toByte(), 0, 0, 0, 0, 0, 0x51, 0x01))
    }

    /** Custom text line 2 (DID 0x63). The same DID carries the music artist, so a playing song replaces it. */
    fun customLine2(value: String) = text(DID_TEXT_LINE_2, value)

    /**
     * Incoming call name or number. Stock app strips the +91 prefix. A number as dialers format it
     * ("(987) 654-3210", "+91 98765 43210") is sent as digits only; the display has no ( ) - +.
     */
    fun caller(nameOrNumber: String): ByteArray {
        // Dialers wrap numbers in invisible bidi marks (U+202A..U+202C); drop format characters first.
        val v = nameOrNumber.filterNot { Character.getType(it) == Character.FORMAT.toInt() }.replace("+91", "").trim()
        return text(DID_CALLER, if (v.matches(PHONE_NUMBER)) v.filter(Char::isDigit) else v)
    }

    private val PHONE_NUMBER = Regex("""[\d\s()+\-.]{3,}""")

    data class PhoneStatus(
        val batteryPercent: Int,
        /** 0..4, from SignalStrength.getLevel(). */
        val signalLevel: Int,
        /** 0 none, 3 = 3G, 4 = LTE, 5 = 5G; see [networkTypeCode]. */
        val networkType: Int,
        val hour12: Int,
        val minute: Int,
        val second: Int,
        val isPm: Boolean,
        val day: Int,
        val month: Int,
        val year: Int,
        val missedCalls: Int = 0,
        /** Celsius from weather; 0 when unknown. */
        val temperatureC: Int = 0,
        /** null = alert off. */
        val overSpeedKmh: Int? = null,
        val callState: CallState = CallState.IDLE,
        /** Find-my-vehicle flag (Jupiter U279, JupiterMobileToCluster.sendMobileData). */
        val findMe: Boolean = false,
    )

    enum class CallState(val code: Int) { RINGING(0), ACCEPTED(1), DISCONNECTED(2), ENDED(5), IDLE(0xFF) }

    /** Cyclic `5B 4A` status frame, sent every [STATUS_INTERVAL_MS]. */
    fun status(model: ClusterModel, s: PhoneStatus): ByteArray {
        val netBatt = (s.signalLevel.coerceIn(0, 9) shl 4) or batteryLevel(s.batteryPercent)
        val body = when (model.family) {
            // BlePacketsProvider.sendJupiterMobileData; AM = 0, PM = 1; temp offset +40; missed calls in body[8].
            ClusterFamily.JUPITER -> byteArrayOf(
                netBatt.toByte(), (s.overSpeedKmh ?: model.overspeedOff).toByte(), (s.temperatureC + 40).coerceIn(-128, 127).toByte(), 0,
                s.hour12.toByte(), s.minute.toByte(), s.second.toByte(), (if (s.isPm) 1 else 0).toByte(),
                // Stock sends 0 missed calls here; RideLink sends the real count so the call icon can show.
                s.missedCalls.coerceIn(0, 255).toByte(), s.networkType.toByte(), s.day.toByte(), s.month.toByte(), (s.year % 100).toByte(), 0, 0,
                (if (s.findMe && model.capabilities.findMe) 1 else 0).toByte(),
            )
            // BlePacketsProvider.sendNtorqMobileData; AM = 1, PM = 0; 0xFF = no overspeed alert.
            ClusterFamily.NTORQ -> {
                val head = byteArrayOf(
                    netBatt.toByte(), (s.overSpeedKmh ?: 0xFF).toByte(), s.temperatureC.toByte(), 0,
                    s.hour12.toByte(), s.minute.toByte(), s.second.toByte(), (if (s.isPm) 0 else 1).toByte(),
                    s.missedCalls.coerceIn(0, 255).toByte(), s.networkType.toByte(),
                    s.day.toByte(), s.month.toByte(), (s.year % 100).toByte(), 0, 0,
                )
                // U577 base ends with find-my-vehicle flag; the others end with 0 + call state.
                if (model == ClusterModel.NTORQ_U577_BASE) head + byteArrayOf(0) else head + byteArrayOf(0, s.callState.code.toByte())
            }
            // N109U347N251DataSenderToCluster.sendMobileData, themes other than U445B/U566 (Race XP "Racing 2.0",
            // Marvel, Default): temperature 0, byte 3 = 2, network type 0, then unread and voice-assist state 0.
            // SPP displays get their status as ASCII (SppProtocol); this frame is dropped on the way out.
            ClusterFamily.SMARTXONNECT, ClusterFamily.SPP -> byteArrayOf(
                netBatt.toByte(), (s.overSpeedKmh ?: 120).toByte(), 0, 2,
                s.hour12.toByte(), s.minute.toByte(), s.second.toByte(), (if (s.isPm) 1 else 0).toByte(),
                s.missedCalls.coerceIn(0, 255).toByte(), 0, s.day.toByte(), s.month.toByte(), (s.year % 100).toByte(), 0, 0, 0, 0,
            )
            // N360DataSenderToCluster.sendMobileData: battery 0..4, byte 5 = 2, AM 0 / PM 1, unread [15], voice assist
            // [16], call status [18] (1, 2 or 5, else 0).
            ClusterFamily.N360 -> byteArrayOf(
                ((s.signalLevel.coerceIn(0, 9) shl 4) or raiderBattery(s.batteryPercent)).toByte(), (s.overSpeedKmh ?: 120).toByte(),
                s.temperatureC.coerceIn(0, 127).toByte(), 2,
                s.hour12.toByte(), s.minute.toByte(), s.second.toByte(), (if (s.isPm) 1 else 0).toByte(),
                s.missedCalls.coerceIn(0, 255).toByte(), s.networkType.toByte(), s.day.toByte(), s.month.toByte(), (s.year % 100).toByte(),
                // shortcut: unread SMS count stays 0; RideLink does not read the SMS inbox.
                0, 0, 0, s.callState.code.takeIf { it in RAIDER_CALL_CODES }?.toByte() ?: 0,
            )
            ClusterFamily.APACHE -> apacheStatus(model, s, netBatt)
            // U368SendDataToCluster.sendMobileData (12 h branch): battery 0..4, SMS-sent [5], missed SMS [15],
            // voice assist [16], crash alert [17], all 0 from RideLink.
            ClusterFamily.RONIN -> byteArrayOf(
                ((s.signalLevel.coerceIn(0, 9) shl 4) or roninBattery(s.batteryPercent)).toByte(), (s.overSpeedKmh ?: 120).toByte(), 0, 0,
                s.hour12.toByte(), s.minute.toByte(), s.second.toByte(), (if (s.isPm) 1 else 0).toByte(),
                s.missedCalls.coerceIn(0, 255).toByte(), 0, s.day.toByte(), s.month.toByte(), (s.year % 100).toByte(), 0, 0, 0, 0,
            )
            ClusterFamily.IQUBE -> iqubeStatus(model, s)
        }
        return frame(START, DID_STATUS, body)
    }

    data class NavStep(
        val distanceToTurnM: Int,
        val etaSeconds: Long,
        val distanceLeftM: Int,
        val maneuver: Maneuver,
        val instruction: String,
        val stopped: Boolean = false,
        /** Maps is finding a new route: the display shows [REROUTING] instead of the last turn. */
        val rerouting: Boolean = false,
    )

    /**
     * The frames for one turn, in send order, [navGapMs] apart. 2025+ / U577: text first, then control after 400 ms
     * (BleEngine.sendNavigationData writes pair.second, sleeps 400 ms, writes pair.first). SmartXonnect: see
     * [smartXonnectNavigation].
     */
    fun navigation(model: ClusterModel, step: NavStep): List<ByteArray> {
        // The Raider runs the same legacy navigation method as the SmartXonnect LCD (isN360Theme branches).
        if (model.family == ClusterFamily.SMARTXONNECT || model.family == ClusterFamily.N360) return smartXonnectNavigation(step, model)
        if (model.family == ClusterFamily.APACHE) return apacheNavigation(step, model)
        if (model.family == ClusterFamily.SPP) return listOfNotNull(SppProtocol.navigation(step))
        if (model.family == ClusterFamily.RONIN) return roninNavigation(step, model)
        // The direction in words, not the Maps street name: the 2026 Race XP LCD has no arrow segments and shows
        // this text as the turn ("250 m / SHARP LEFT"), as stock does with the Mappls short text.
        val textFrame = frame(START, DID_NAV_TEXT, navText(step).take(TEXT_MAX).toByteArray(Charsets.UTF_8))
        val dist = if (step.distanceToTurnM >= 0xFFFF) 0xFFFF else step.distanceToTurnM.coerceAtLeast(0)
        val etaMin = (step.etaSeconds / 60).toInt().coerceIn(0, 0xFFFF)
        val left = step.distanceLeftM.coerceIn(0, 0xFFFFFF)
        val control = byteArrayOf(
            (dist shr 8).toByte(), dist.toByte(),
            (etaMin shr 8).toByte(), etaMin.toByte(),
            (left shr 16).toByte(), (left shr 8).toByte(), left.toByte(),
            model.pictogram(step.maneuver).toByte(),
            // Stock: 2 when the text is over 17 chars, else 1. Every directionText fits, so always 1.
            1,
            // byteArrayForNavigation (iQube) keeps navOn 0 even when stopped.
            (if (step.stopped && model.family != ClusterFamily.IQUBE) 0xFF else 0).toByte(),
            0, 0, 0, 0, 0, 0, 0,
        )
        return listOf(textFrame, frame(START_NAV, DID_NAV_CONTROL, control))
    }

    /**
     * Developer sweep: a left turn 500 m ahead with a raw arrow [code] and "CODE n" as the text, so the rider can read
     * on the display which codes draw an arrow (stage 1 on the SmartXonnect LCD).
     */
    fun arrowProbe(model: ClusterModel, code: Int, label: String = "CODE $code"): List<ByteArray> =
        navigation(model, NavStep(500, 300, 2_000, Maneuver.LEFT, "")).map { f ->
            if ((f[1].toInt() and 0xFF) == DID_NAV_CONTROL) f.copyOf().also { it[9] = code.toByte() } else text(DID_NAV_TEXT, label)
        }

    /** Short name of each turn for the Console arrow test, at most 12 characters with its id. */
    fun shortName(m: Maneuver): String = when (m) {
        Maneuver.LEFT -> "LEFT"
        Maneuver.SHARP_LEFT -> "SHARP L"
        Maneuver.SLIGHT_LEFT -> "SLIGHT L"
        Maneuver.FORK_LEFT -> "KEEP L"
        Maneuver.RIGHT -> "RIGHT"
        Maneuver.SHARP_RIGHT -> "SHARP R"
        Maneuver.SLIGHT_RIGHT -> "SLIGHT R"
        Maneuver.FORK_RIGHT -> "KEEP R"
        Maneuver.STRAIGHT -> "STRAIGHT"
        Maneuver.U_TURN -> "U TURN"
        Maneuver.DESTINATION -> "DEST"
        Maneuver.ROUNDABOUT -> "RB AHEAD"
        Maneuver.ROUNDABOUT_SHARP_LEFT -> "RB SHARP L"
        Maneuver.ROUNDABOUT_LEFT -> "RB LEFT"
        Maneuver.ROUNDABOUT_SLIGHT_LEFT -> "RB SLIGHT L"
        Maneuver.ROUNDABOUT_SLIGHT_RIGHT -> "RB SLIGHT R"
        Maneuver.ROUNDABOUT_RIGHT -> "RB RIGHT"
        Maneuver.ROUNDABOUT_SHARP_RIGHT -> "RB SHARP R"
    }

    /**
     * SmartXonnect vehicle data (N109U347N251DataSenderToCluster.onVehicleDataForU458, Race XP "Racing 2.0"):
     * `5A F1 <brightness 2..5> <ride mode, 0 on the Race XP> 00 00 00 00 00 <day> <month> <yy> 00 00 01 00 00 00 00 FF`.
     */
    fun vehicleData(brightness: Int, date: java.time.LocalDate): ByteArray = byteArrayOf(
        0x5A, 0xF1.toByte(), brightness.coerceIn(2, 5).toByte(), 0, 0, 0, 0, 0, 0,
        date.dayOfMonth.toByte(), date.monthValue.toByte(), (date.year % 100).toByte(), 0, 0, 1, 0, 0, 0, 0, END,
    )

    /** SMS sender (`BluetoothUtil.createSendSMSNameArray`): `5B 53 <name up to 17> FF`; stock writes it 8 times. */
    fun smsSender(name: String): ByteArray {
        val v = name.filterNot { Character.getType(it) == Character.FORMAT.toInt() }.replace("+91", "").trim()
        return text(DID_SMS, if (v.matches(PHONE_NUMBER)) v.filter(Char::isDigit) else v)
    }

    /** Whose date the display greets on (`sendBirthDate`): the rider's birthday or the scooter's purchase day. */
    enum class Anniversary(val code: Int) { PURCHASE(1), BIRTHDAY(2) }

    /** `5A 7E <whose> <day> <month> <yy> 00 ... FF` (N109U347N251DataSenderToCluster.sendBirthDate). */
    fun anniversary(whose: Anniversary, date: java.time.LocalDate): ByteArray = byteArrayOf(
        0x5A, 0x7E, whose.code.toByte(), date.dayOfMonth.toByte(), date.monthValue.toByte(), (date.year % 100).toByte(),
        0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, END,
    )

    /** Vehicle timers in `5B 73` calibration frames (BluetoothConstants.FOLLOW_ME_HEAD_LAMP / IDLE_START_STOP_CALIBRATION_ID). */
    enum class VehicleTimer(val id: Int) { FOLLOW_ME_HEADLAMP(18), IDLE_START_STOP(9) }

    /** BluetoothConstants.WRITE_REQUEST_CALIBRATION, also the default command of BlePacketsProvider.sendCalibrationUpdate. */
    const val CALIBRATION_WRITE_REQUEST = 8

    /** NtorqMobileToCluster.calibrationWriteRequest: `5B 73 08` and 17 zero bytes, no end byte. */
    fun calibrationWriteRequest(): ByteArray = ByteArray(FRAME_SIZE).also {
        it[0] = 0x5B; it[1] = 0x73; it[2] = CALIBRATION_WRITE_REQUEST.toByte()
    }

    /**
     * BlePacketsProvider.sendCalibrationUpdate: `5B 73 <command> <id> <length> <data 4> <checksum> 00… FF`.
     * Data is the value's big-endian two's-complement bytes (BigInteger.toByteArray) reversed, left-padded to 4;
     * length is the count of those bytes. Checksum = -(command + id + 4 + data bytes) mod 256.
     * Stock names the value `timeInMilliSec`; the settings screen that picks it is not in the decompile.
     */
    fun calibration(timer: VehicleTimer, value: Int, command: Int = CALIBRATION_WRITE_REQUEST): ByteArray {
        require(value >= 0) { "calibration value must not be negative" }
        val raw = java.math.BigInteger.valueOf(value.toLong()).toByteArray().reversedArray()
        val data = ByteArray(4 - raw.size) + raw
        val sum = command + timer.id + data.size + data.sumOf { it.toInt() }
        val head = byteArrayOf(0x5B, 0x73, command.toByte(), timer.id.toByte(), raw.size.toByte()) + data + ((-sum) and 0xFF).toByte()
        return head + ByteArray(FRAME_SIZE - 1 - head.size) + END
    }

    /**
     * Follow-me headlamp seconds the 2025+ family takes: stock's checksum in updateFollowMeHeadlampTimer is a table for
     * the low byte of 10000, 20000 and 30000 ms (0x10 -> AB, 0x20 -> 74, else 3D), so no other value is ever sent.
     */
    val HEADLAMP_TIMER_SECONDS = listOf(10, 20, 30)

    /**
     * BlePacketsProvider.updateFollowMeHeadlampTimer (JupiterMobileToCluster.sendFollowMeHeadLampTimer for U812, N251 /
     * U458 / U377 new, U566, U745, U714): `5B 73 0A 12 02 00 00 <ms hi> <ms lo> <checksum> 00… FF`, write command 10,
     * id 18, data big-endian. Checksum = -(0x0A + 0x12 + 2 + hi + lo) mod 256, which reproduces stock's table.
     */
    fun followMeHeadlamp(seconds: Int): ByteArray {
        require(seconds in HEADLAMP_TIMER_SECONDS) { "headlamp timer must be one of $HEADLAMP_TIMER_SECONDS s" }
        val ms = seconds * 1000
        val hi = ms shr 8 and 0xFF
        val lo = ms and 0xFF
        val head = byteArrayOf(0x5B, 0x73, 0x0A, 0x12, 0x02, 0, 0, hi.toByte(), lo.toByte(), (-(0x0A + 0x12 + 2 + hi + lo) and 0xFF).toByte())
        return head + ByteArray(FRAME_SIZE - 1 - head.size) + END
    }

    /** Rounded like stock: 5 m steps under 25 m, else 50 m (TVSMMapActivity.N251N109U347sendNavigationData). */
    fun smartXonnectDistance(m: Int): Int = if (m < 25) Math.round(m / 5.0).toInt() * 5 else Math.round(m / 50.0).toInt() * 50

    /** Text the SmartXonnect LCD shows instead of an upcoming turn more than 1 km away (R.string.navigation_straight). */
    const val STAY_ON_ROAD = "STAY SAME RD"
    const val ARRIVED = "You Arrived"

    /**
     * Ntorq SmartXonnect LCD (legacy N251, e.g. the 2026 Race XP), from TVSMMapActivity.N251N109U347sendNavigationData:
     * ```
     * 5A 4E dist(2) etaMin(2) left(3) code lines 01 00 flag stage 00 alertType alertDist(2) FF
     * ```
     * then, 100 ms later, `5B 4F <text> FF`. `code` is the pictogram id ([ClusterModel.pictogram], the 2025+ table).
     * `stage` picks what the display draws: 1 = turn within 65..1000 m, 3 / 4 = left / right turn under 65 m (the
     * display then shows chevrons such as `->->->` in the text lines), 5 = keep straight (also for any turn over
     * 1 km, with "STAY SAME RD"), 8 = arrived, 0 = text only (rerouting, U-turn hint). Byte 11 is always 1 while
     * navigating. Alerts (traffic camera etc.) are U445B only.
     * A stopped route sends "You Arrived" when the last turn was the destination, else nothing (stock just stops).
     */
    fun smartXonnectNavigation(step: NavStep, model: ClusterModel = ClusterModel.NTORQ_SMARTXONNECT): List<ByteArray> {
        val arrived = step.stopped
        if (arrived && step.maneuver != Maneuver.DESTINATION) return emptyList()
        // A 0 m straight step (route start, cruising) left the distance blank on the LCD (issue #4): show the route left.
        val toTurn = step.distanceToTurnM.coerceAtLeast(0)
        val shown = if (toTurn == 0 && step.maneuver == Maneuver.STRAIGHT) step.distanceLeftM.coerceAtLeast(50) else toTurn
        val d = if (arrived) 0 else smartXonnectDistance(shown)
        val straight = model.pictogram(Maneuver.STRAIGHT)
        var code = model.pictogram(step.maneuver)
        var text = directionText(step.maneuver)
        val lines = if (text.length > TEXT_MAX) 2 else 1
        val stage: Int
        when {
            arrived -> { stage = 8; text = ARRIVED }
            // Stock rerouting screen (TVSMMapActivity.N251N109U347sendNavigationData): stage 0, code 72, text only.
            step.rerouting -> { stage = 0; code = SMARTXONNECT_REROUTING_CODE; text = REROUTING }
            step.maneuver == Maneuver.STRAIGHT -> { stage = 5; code = straight; text = STAY_ON_ROAD }
            // Stock leaves U-turn / roundabout / destination at stage 0 (text only) here; 1 keeps their arrow up.
            // Chevrons only at the junction: with a distance in the frame, stage 3 / 4 made the LCD flip between "50m" and `<-<-<-`.
            d == 0 -> stage = when { "left" in text -> 3; "right" in text -> 4; else -> 1 }
            d <= 1000 -> stage = 1
            else -> { stage = 5; code = straight; text = STAY_ON_ROAD }
        }
        val dist = d.coerceAtMost(0xFFFF)
        val etaMin = (step.etaSeconds / 60).toInt().coerceIn(0, 0xFFFF)
        val left = step.distanceLeftM.coerceIn(0, 0xFFFFFF)
        val control = byteArrayOf(
            (dist shr 8).toByte(), dist.toByte(),
            (etaMin shr 8).toByte(), etaMin.toByte(),
            (left shr 16).toByte(), (left shr 8).toByte(), left.toByte(),
            code.toByte(), lines.toByte(), 1, 0, 0, stage.toByte(), 0, 0, 0, 0,
        )
        return listOf(frame(START_NAV, DID_NAV_CONTROL, control), frame(START, DID_NAV_TEXT, text.take(TEXT_MAX).toByteArray(Charsets.UTF_8)))
    }

    /** Arrival arrow on Apache displays (BluetoothConstants.DATA_ID_USER_ID). */
    const val APACHE_ARRIVED_ARROW = 34

    /**
     * Apache (BleNavigationSendData.sendApacheNavigationDataToCluster, ApacheClusterNavigationData.toByteArray):
     * `5A 4E dist(2) etaMin(2) left(3) arrow lines status unit alert prefix 00 00 00 00 FF`, then the legacy text frame
     * `5B 4F` (U399 / U400 / U449 send the pair). Distance 0 goes out as 1. Prefix: 1 turn within 65..1000 m, 3 / 4 left /
     * right under 65 m, 5 straight or over 1 km (with "STAY SAME RD"). Arrived (stopped, or under 20 m left): arrow 34,
     * status 0. [FrameCrypto.encode] adds the checksum and the XOR.
     */
    fun apacheNavigation(step: NavStep, model: ClusterModel): List<ByteArray> {
        val arrived = step.stopped || step.distanceLeftM <= 20
        if (step.stopped && step.maneuver != Maneuver.DESTINATION) return emptyList()
        val d = step.distanceToTurnM.coerceIn(0, 0xFFFF).let { if (it == 0) 1 else it }
        var text = directionText(step.maneuver)
        var arrow = model.pictogram(step.maneuver)
        val prefix = when {
            arrived -> { text = ARRIVED; arrow = APACHE_ARRIVED_ARROW; 0 }
            step.maneuver == Maneuver.STRAIGHT || d >= 1000 -> { text = STAY_ON_ROAD; 5 }
            d < 65 && "left" in text -> 3
            d < 65 && "right" in text -> 4
            else -> 1
        }
        val etaMin = (step.etaSeconds / 60).toInt().coerceIn(0, 0xFFFF)
        val left = step.distanceLeftM.coerceIn(0, 0xFFFFFF)
        val control = byteArrayOf(
            (d shr 8).toByte(), d.toByte(), (etaMin shr 8).toByte(), etaMin.toByte(),
            (left shr 16).toByte(), (left shr 8).toByte(), left.toByte(),
            arrow.toByte(), (if (text.length > TEXT_MAX) 2 else 1).toByte(), (if (arrived) 0 else 1).toByte(), 0, 0, prefix.toByte(),
        )
        return listOf(frame(START_NAV, DID_NAV_CONTROL, control), frame(START, DID_NAV_TEXT, text.take(TEXT_MAX - 1).toByteArray(Charsets.UTF_8)))
    }

    /**
     * Ronin (TVSMMapActivity.U368sendNavigationData, 500 ms in stock): `5A 4E dist(2, 50 m steps) etaMin(2) left(3) code
     * lines 01 00 00 stage 00 00 00 <checksum> FF`, then `5B 4F <text> FF`; code is the TVS short-instruction code
     * ([ClusterModel.pictogram]), straight 7. Stage: 1 turn ahead, 3 / 4 left / right under 65 m, 5 straight or over
     * 1 km, 8 arrived. [FrameCrypto.encode] adds the checksum and the XOR.
     */
    fun roninNavigation(step: NavStep, model: ClusterModel): List<ByteArray> {
        if (step.stopped && step.maneuver != Maneuver.DESTINATION) return emptyList()
        val d = if (step.stopped) 0 else Math.round(step.distanceToTurnM.coerceAtLeast(0) / 50.0).toInt() * 50
        var text = directionText(step.maneuver)
        var code = model.pictogram(step.maneuver)
        val stage = when {
            step.stopped -> { text = ARRIVED; 8 }
            step.maneuver == Maneuver.STRAIGHT || d > 1000 -> { text = STAY_ON_ROAD; code = 7; 5 }
            d < 65 && "left" in text -> 3
            d < 65 && "right" in text -> 4
            else -> 1
        }
        val dist = d.coerceAtMost(0xFFFF)
        val etaMin = (step.etaSeconds / 60).toInt().coerceIn(0, 0xFFFF)
        val left = step.distanceLeftM.coerceIn(0, 0xFFFFFF)
        val control = byteArrayOf(
            (dist shr 8).toByte(), dist.toByte(), (etaMin shr 8).toByte(), etaMin.toByte(),
            (left shr 16).toByte(), (left shr 8).toByte(), left.toByte(),
            code.toByte(), (if (text.length > TEXT_MAX) 2 else 1).toByte(), 1, 0, 0, stage.toByte(),
        )
        return listOf(frame(START_NAV, DID_NAV_CONTROL, control), frame(START, DID_NAV_TEXT, text.take(TEXT_MAX - 1).toByteArray(Charsets.UTF_8)))
    }

    /**
     * Stock nav text: Mappls `AdviseInfo.getShortText()`, from the SDK's `mappls-directions-en_short_instructions.json`
     * (v5), the part before `$`: "Turn left", "sharp left", "slightly left", "Keep left", "U-turn",
     * "Enter roundabout", "Destination", "Go straight". Direction only, never the street.
     */
    const val REROUTING = "Rerouting"
    const val SMARTXONNECT_REROUTING_CODE = 72

    /** Text frame of a step: the direction in words, or [REROUTING] while Maps finds a new route. */
    fun navText(step: NavStep): String = if (step.rerouting) REROUTING else directionText(step.maneuver)

    fun directionText(m: Maneuver): String = when (m) {
        Maneuver.LEFT -> "Turn left"
        Maneuver.RIGHT -> "Turn right"
        Maneuver.SHARP_LEFT -> "Sharp left"
        Maneuver.SHARP_RIGHT -> "Sharp right"
        Maneuver.SLIGHT_LEFT -> "Slightly left"
        Maneuver.SLIGHT_RIGHT -> "Slightly right"
        Maneuver.U_TURN -> "U-turn"
        Maneuver.STRAIGHT -> "Go straight"
        Maneuver.DESTINATION -> "Destination"
        Maneuver.FORK_LEFT -> "Keep left"
        Maneuver.FORK_RIGHT -> "Keep right"
        Maneuver.ROUNDABOUT -> "Enter roundabout"
        Maneuver.ROUNDABOUT_SHARP_LEFT, Maneuver.ROUNDABOUT_LEFT, Maneuver.ROUNDABOUT_SLIGHT_LEFT -> "Roundabout left"
        Maneuver.ROUNDABOUT_SHARP_RIGHT, Maneuver.ROUNDABOUT_RIGHT, Maneuver.ROUNDABOUT_SLIGHT_RIGHT -> "Roundabout right"
    }

    /** Unread counts per app. Telegram is counted by the stock app but never sent. */
    data class SocialCounts(
        val whatsappMessages: Int = 0,
        val whatsappChats: Int = 0,
        val facebookMessages: Int = 0,
        val instagram: Int = 0,
    )

    /**
     * `5B 9C <WA> <FB> <IG> <zero pad> FF` (BleWriteSocialMediaNotificationDataSrcImpl,
     * BluetoothUtil.getSocialMediaDataToWriteToCluster, DID SampleGattAttributes.DATA_ID_MESSAGE5 = -100).
     * WA = msgs (5 bits) << 3 | chats (3 bits). FB = msgs (4 bits) << 4 | chats (4 bits); the stock app passes
     * the message count for both FB fields, so we do too.
     */
    /**
     * SmartXonnect LCD (N109U347N251DataSenderToCluster.sendMobileDataNotificationAndAlert with getWhatsappByte /
     * getFBByte / getInstaByte): `5B 9C <WA> <FB> <IG> 00 <alert 0> 00 ... FF`, no checksum; WA = messages (5 bits)
     * << 3 with chats 0, FB = messages (4 bits) << 4.
     */
    fun socialCounts(model: ClusterModel, c: SocialCounts, delivery: Int = 0, carbon: Int = 0): ByteArray =
        if (model.family != ClusterFamily.SMARTXONNECT) socialCounts(c)
        else frame(
            START, DID_SOCIAL,
            byteArrayOf(
                (c.whatsappMessages.coerceIn(0, 0x1F) shl 3).toByte(),
                (c.facebookMessages.coerceIn(0, 0x0F) shl 4).toByte(),
                c.instagram.coerceIn(0, 0xFF).toByte(),
                // sendDeliveryAlert puts its code here, carbonEmission its value in the next byte.
                delivery.coerceIn(0, 0xFF).toByte(),
                carbon.coerceIn(0, 0xFF).toByte(),
            ),
        )

    /** Stock onClearCall: `5A F1 05 00 00 00 00 00 00 <d> <m> <yy> 01 00 01 00 00 00 00 FF` (never called in stock). */
    fun clearCallLed(date: java.time.LocalDate): ByteArray = byteArrayOf(
        0x5A, 0xF1.toByte(), 5, 0, 0, 0, 0, 0, 0,
        date.dayOfMonth.toByte(), date.monthValue.toByte(), (date.year % 100).toByte(), 1, 0, 1, 0, 0, 0, 0, END,
    )

    /** Stock onClearSMS: `5A F1 <brightness> 00 00 02 AA 00 00 <d> <m> <yy> 00 01 01 00 00 00 00 FF` (never called). */
    fun clearSmsLed(brightness: Int, date: java.time.LocalDate): ByteArray = byteArrayOf(
        0x5A, 0xF1.toByte(), brightness.coerceIn(2, 5).toByte(), 0, 0, 2, 0xAA.toByte(), 0, 0,
        date.dayOfMonth.toByte(), date.monthValue.toByte(), (date.year % 100).toByte(), 0, 1, 1, 0, 0, 0, 0, END,
    )

    fun socialCounts(c: SocialCounts): ByteArray {
        val wa = (c.whatsappMessages.coerceIn(0, 0x1F) shl 3) or c.whatsappChats.coerceIn(0, 0x07)
        val fbCount = c.facebookMessages.coerceIn(0, 0x0F)
        val fb = (fbCount shl 4) or fbCount
        return checksummed(frame(START, DID_SOCIAL, byteArrayOf(wa.toByte(), fb.toByte(), c.instagram.coerceIn(0, 0xFF).toByte())))
    }

    /** TrafficSequence ids for [screen]. Cricket/football need TVS's score API and are not used. */
    enum class Screen(val id: Int) { DEFAULT(0x00), WEATHER(0x78), CRICKET(0x79), FOOTBALL(0x80) }

    /** `5B 4C 00 <id> <15 zero> FF` (BluetoothUtil.createTrafficSequenceCustomFrame). */
    fun screen(screen: Screen) = frame(START, DID_SCREEN, byteArrayOf(0, screen.id.toByte()))

    data class Weather(
        val kind: WeatherKind,
        val temperatureC: Int,
        /** 0..65535; RideLink sends the US AQI from Open-Meteo. */
        val aqi: Int,
        val rainPercent: Int,
        val description: String,
    )

    private const val WEATHER_TEXT_MAX = 13

    /**
     * `5B 5D <icon> <AQI hi> <AQI lo> <rain %> <description, 13 bytes UTF-8, space padded> FF`
     * (BluetoothUtil.createClimateData). Send [screen] WEATHER first.
     */
    fun weather(model: ClusterModel, w: Weather): ByteArray {
        val aqi = w.aqi.coerceIn(0, 0xFFFF)
        // N360DataSenderToCluster.sendWeatherData: no rain byte, 14 description bytes, space padded.
        if (model.family == ClusterFamily.N360) {
            val text = utf8Take(w.description, WEATHER_TEXT_MAX + 1).copyOf(WEATHER_TEXT_MAX + 1)
            for (i in text.indices) if (text[i] == 0.toByte()) text[i] = 0x20
            return frame(START, DID_WEATHER, byteArrayOf(model.weatherIcon(w.kind).toByte(), (aqi shr 8).toByte(), aqi.toByte()) + text)
        }
        val text = utf8Take(w.description, WEATHER_TEXT_MAX).copyOf(WEATHER_TEXT_MAX)
        for (i in text.indices) if (text[i] == 0.toByte()) text[i] = 0x20
        val head = byteArrayOf(model.weatherIcon(w.kind).toByte(), (aqi shr 8).toByte(), aqi.toByte(), w.rainPercent.coerceIn(0, 100).toByte())
        return frame(START, DID_WEATHER, head + text)
    }

    /** `5B 5C <place name, 17 bytes UTF-8> <zero pad> FF` (BluetoothUtil.createCurrentLocationArray). */
    fun location(placeName: String) = frame(START, DID_LOCATION, utf8Take(placeName.trim(), TEXT_MAX))

    /** UTF-8 bytes of [s], cut to [max] bytes without splitting a character. */
    private fun utf8Take(s: String, max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            val bytes = String(Character.toChars(cp)).toByteArray(Charsets.UTF_8)
            if (out.size() + bytes.size > max) break
            out.write(bytes)
            i += Character.charCount(cp)
        }
        return out.toByteArray()
    }

    /**
     * Song title (`BlePacketsProvider.returnMusicPacket(name, 98)`), checksummed like every music write
     * (`BleMusicDataSourceImpl`). The checksum takes byte 18, so 16 characters fit instead of 17.
     */
    fun song(title: String) = checksummed(text(DID_SONG, title.take(TEXT_MAX - 1)))

    /** Artist (`BleMusicDataSourceImpl`; Raider uses 0x65, N360DataSenderToCluster.sendArtistName). Checksummed, 16 characters. */
    fun artist(name: String, model: ClusterModel = ClusterModel.DEFAULT) =
        checksummed(text(if (model.family == ClusterFamily.N360) DID_ARTIST_RAIDER else DID_ARTIST, name.take(TEXT_MAX - 1)))

    enum class PlayState { PLAYING, PAUSED, STOPPED }

    data class Music(
        val title: String,
        val artist: String,
        val state: PlayState,
        val positionMs: Long = 0,
        val durationMs: Long = 0,
        val volumePercent: Int = 0,
    )

    /**
     * Generic (`returnPlayPauseState`): `5B 60 00 <state> 00 00 00 <volume %> <pad> FF`, state pause 1, stop 4, else 0.
     * U577 (`returnPlayPauseStateU577`): `5B 60 00 <state> 01 <cur min> <cur sec> <volume> 00 00 00 00 <total min> <total sec>
     * <pad> FF`, stop 254.
     */
    fun playState(model: ClusterModel, m: Music): ByteArray {
        val vol = m.volumePercent.coerceIn(0, 100).toByte()
        val u577 = model == ClusterModel.NTORQ_U577_BASE || model == ClusterModel.NTORQ_U577_PREMIUM
        val state = when (m.state) {
            PlayState.PLAYING -> 0
            PlayState.PAUSED -> 1
            PlayState.STOPPED -> if (u577) 254 else 4
        }.toByte()
        if (!u577) return checksummed(frame(START, DID_PLAY_STATE, byteArrayOf(0, state, 0, 0, 0, vol)))
        fun minSec(ms: Long): Pair<Byte, Byte> {
            val total = (ms.coerceAtLeast(0) / 1000).coerceAtMost(255L * 60 + 59)
            return (total / 60).toInt().toByte() to (total % 60).toInt().toByte()
        }
        val (curMin, curSec) = minSec(m.positionMs)
        val (totMin, totSec) = minSec(m.durationMs)
        return checksummed(frame(START, DID_PLAY_STATE, byteArrayOf(0, state, 1, curMin, curSec, vol, 0, 0, 0, 0, totMin, totSec)))
    }

    /**
     * Speed in km/h from the display's `5A 10` speedometer frame, else null.
     * Stock `@ParsingMeta(start = 3)` is 1-based (DataParser.parseData does `start - 1`), so it is `frame[2]`.
     */
    fun speedKmh(frame: ByteArray): Int? =
        if (frame.size > 2 && frame[0] == START_NAV && frame[1] == 0x10.toByte()) frame[2].toInt() and 0xFF else null

    private val RAIDER_CALL_CODES = setOf(1, 2, 5)

    /** Call state byte for the Apache tails: the stock code, 0 when no call. */
    private fun apacheCall(s: PhoneStatus) = (if (s.callState == CallState.IDLE) 0 else s.callState.code).toByte()

    /**
     * Apache status body. RR310 / RTR 310 (legacy U399DataSenderToCluster / U400SenderDataToCluster.sendMobileData):
     * `netBatt overspeed 00 02 hour min sec ampm(PM 1) missed 00 d m yy`, then RR310 `missedSms voiceAssist crash 00`,
     * RTR 310 `callStatus voiceAssist 00 00`. Unified (BlePacketsProvider.sendApacheMobileData):
     * `netBatt overspeed 00 00 hour min sec ampm(AM 1) missed netType d m yy` then N597 `call va 00 00`,
     * U449 / U469 `00 va 00 00`, U796 / U797 `00 va 00 call`. RideLink sends voice assist, missed SMS and crash 0.
     */
    private fun apacheStatus(model: ClusterModel, s: PhoneStatus, netBatt: Int): ByteArray {
        // U507SendDataToCluster.sendMobileData (12 h branch): U449 battery levels, SMS sent [5], PM 1, network type 0,
        // missed SMS [15], voice assist [16], crash [17], all 0 from RideLink.
        if (model == ClusterModel.APACHE_U507) return byteArrayOf(
            ((s.signalLevel.coerceIn(0, 9) shl 4) or u449Battery(s.batteryPercent)).toByte(), (s.overSpeedKmh ?: 120).toByte(), 0, 0,
            s.hour12.toByte(), s.minute.toByte(), s.second.toByte(), (if (s.isPm) 1 else 0).toByte(),
            s.missedCalls.coerceIn(0, 255).toByte(), 0, s.day.toByte(), s.month.toByte(), (s.year % 100).toByte(), 0, 0, 0, 0,
        )
        val legacy = model == ClusterModel.APACHE_RR310 || model == ClusterModel.APACHE_RTR310
        val head = byteArrayOf(
            netBatt.toByte(), (s.overSpeedKmh ?: 120).toByte(), 0, (if (legacy) 2 else 0).toByte(),
            s.hour12.toByte(), s.minute.toByte(), s.second.toByte(), (if (if (legacy) s.isPm else !s.isPm) 1 else 0).toByte(),
            s.missedCalls.coerceIn(0, 255).toByte(), (if (legacy) 0 else s.networkType).toByte(),
            s.day.toByte(), s.month.toByte(), (s.year % 100).toByte(),
        )
        val tail = when (model) {
            ClusterModel.APACHE_RTR310, ClusterModel.APACHE_N597 -> byteArrayOf(apacheCall(s), 0, 0, 0)
            ClusterModel.APACHE_U796, ClusterModel.APACHE_U797 -> byteArrayOf(0, 0, 0, apacheCall(s))
            else -> byteArrayOf(0, 0, 0, 0)
        }
        return head + tail
    }

    /** BluetoothUtil.getBatteryLevel (iQube): under 10 % 0, else percent / 25 (integer division, 0..4). */
    fun iqubeBattery(percent: Int) = if (percent in 0..9) 0 else (percent / 25).coerceIn(0, 4)

    /**
     * iQube (BlePacketsProvider.sendIQubeMobileData): `netBatt 78 temp+127 02 hour min sec ampm(PM 1) missed netType`,
     * no date, then by group: U347 zero pad; U829 / U759 call status at [18]; U467 / U546 call status at [12];
     * U467 plus `call 00 00 00 voiceAssist 00 00`. Call status 0 when no call.
     */
    private fun iqubeStatus(model: ClusterModel, s: PhoneStatus): ByteArray {
        val head = byteArrayOf(
            ((s.signalLevel.coerceIn(0, 9) shl 4) or iqubeBattery(s.batteryPercent)).toByte(), 0x78,
            (s.temperatureC + 127).coerceIn(0, 255).toByte(), 2,
            s.hour12.toByte(), s.minute.toByte(), s.second.toByte(), (if (s.isPm) 1 else 0).toByte(),
            s.missedCalls.coerceIn(0, 99).toByte(), s.networkType.toByte(),
        )
        val call = apacheCall(s)
        val tail = when (model) {
            ClusterModel.IQUBE_U829 -> ByteArray(7).also { it[6] = call }
            ClusterModel.IQUBE_U467, ClusterModel.IQUBE_U546, ClusterModel.IQUBE_U467_PLUS -> ByteArray(7).also { it[0] = call }
            else -> ByteArray(7)
        }
        return head + tail
    }

    /** BluetoothUtil.getU368BatteryLevel: 0..4 bars. */
    /** BluetoothUtil.getU449BatteryLevel: 0..20 -> 1, 21..40 -> 2, 41..60 -> 3, 61..80 -> 4, 81..100 -> 5. */
    fun u449Battery(percent: Int) = when {
        percent <= 20 -> 1
        percent <= 40 -> 2
        percent <= 60 -> 3
        percent <= 80 -> 4
        else -> 5
    }

    fun roninBattery(percent: Int) = when {
        percent <= 20 -> 0
        percent <= 40 -> 1
        percent <= 60 -> 2
        percent <= 80 -> 3
        else -> 4
    }

    /** BluetoothUtil.getN360BatteryLevel: 0..4 bars. */
    fun raiderBattery(percent: Int) = when {
        percent <= 10 -> 0
        percent <= 24 -> 1
        percent <= 49 -> 2
        percent <= 74 -> 3
        else -> 4
    }

    /** BluetoothUtil.getIceBatteryLevel: 0..5 bars. */
    fun batteryLevel(percent: Int) = when (percent) {
        in 0..9 -> 0
        in 10..19 -> 1
        in 20..39 -> 2
        in 40..59 -> 3
        in 60..79 -> 4
        in 80..100 -> 5
        else -> 0
    }

    /** BluetoothUtil.getNetworkType, input is TelephonyManager.NETWORK_TYPE_*. */
    fun networkTypeCode(telephonyNetworkType: Int) = when (telephonyNetworkType) {
        2, 3, 8, 10, 15, 16 -> 3
        13 -> 4
        20 -> 5
        else -> 0
    }

    /**
     * `BluetoothUtil.addChecksum`, used when the stock app writes with `isChecksumNeeded = true` (social counts and
     * music): byte 18 = 255 - (unsigned sum of bytes 0..17) mod 256, byte 19 stays FF. Displays drop these frames
     * without it.
     */
    fun checksummed(frame: ByteArray): ByteArray {
        val out = frame.copyOf()
        val sum = (0 until FRAME_SIZE - 2).sumOf { out[it].toInt() and 0xFF }
        out[FRAME_SIZE - 2] = (255 - sum % 256).toByte()
        out[FRAME_SIZE - 1] = END
        return out
    }

    private fun frame(start: Byte, did: Int, payload: ByteArray): ByteArray {
        val out = ByteArray(FRAME_SIZE)
        out[0] = start
        out[1] = did.toByte()
        payload.copyInto(out, 2, 0, minOf(payload.size, FRAME_SIZE - 3))
        out[FRAME_SIZE - 1] = END
        return out
    }
}
