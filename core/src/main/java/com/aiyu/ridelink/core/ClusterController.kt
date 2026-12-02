package com.aiyu.ridelink.core

import android.telephony.CellInfo
import com.aiyu.ridelink.core.analytics.RideStore
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.BatteryManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.aiyu.ridelink.core.diag.LogFile
import com.aiyu.ridelink.core.ble.ClusterLink
import com.aiyu.ridelink.core.ble.LinkState
import com.aiyu.ridelink.core.analytics.RideMath
import com.aiyu.ridelink.core.display.DisplayTemplate
import com.aiyu.ridelink.core.notify.MessageAlert
import com.aiyu.ridelink.core.notify.SocialNotificationParser.App as SocialApp
import com.aiyu.ridelink.core.protocol.ClusterFamily
import com.aiyu.ridelink.core.protocol.ClusterModel
import com.aiyu.ridelink.core.protocol.ClusterProtocol
import com.aiyu.ridelink.core.protocol.ClusterProtocol.CallState
import com.aiyu.ridelink.core.protocol.ClusterProtocol.NavStep
import com.aiyu.ridelink.core.protocol.Maneuver
import com.aiyu.ridelink.core.protocol.WeatherKind
import com.aiyu.ridelink.core.settings.Settings
import com.aiyu.ridelink.core.phone.CallControl
import com.aiyu.ridelink.core.phone.MissedCalls
import com.aiyu.ridelink.core.phone.RejectMessage
import com.aiyu.ridelink.core.protocol.CallButton
import com.aiyu.ridelink.core.protocol.DisplayTelemetry
import com.aiyu.ridelink.core.protocol.MusicCommand
import com.aiyu.ridelink.core.protocol.CalibrationReply
import com.aiyu.ridelink.core.protocol.FrameCrypto
import com.aiyu.ridelink.core.protocol.SppProtocol
import com.aiyu.ridelink.core.protocol.FrameDecoder
import com.aiyu.ridelink.core.settings.GarageStore
import com.aiyu.ridelink.core.settings.SettingsRepository
import com.aiyu.ridelink.core.weather.WeatherRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import kotlin.math.roundToInt
import javax.inject.Singleton

/** [rx] = sent by the display; otherwise written by us and [ok] tells if it was acknowledged. */
data class FrameLog(val time: String, val hex: String, val ok: Boolean, val rx: Boolean = false, val decoded: String? = null) {
    /** One line for "Copy log": direction, time, hex and meaning. */
    fun line() = "${if (rx) "RX" else if (ok) "TX" else "TX-FAIL"} $time $hex${decoded?.let { "  | $it" }.orEmpty()}"
}

/** Owns the ride session: status loop, navigation and call forwarding to the cluster. */
@Singleton
class ClusterController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val link: ClusterLink,
    private val settings: SettingsRepository,
    private val weatherRepo: WeatherRepository,
    private val calls: CallControl,
    private val missedCalls: MissedCalls,
    private val logFile: LogFile,
    private val garage: GarageStore,
    private val rides: RideStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var session: Job? = null
    private var callJob: Job? = null
    @Volatile private var callState = CallState.IDLE

    private val _nav = MutableStateFlow<NavStep?>(null)
    val nav: StateFlow<NavStep?> = _nav.asStateFlow()

    @Volatile private var navDismissed = false

    enum class ButtonGesture {
        SINGLE,
        DOUBLE,
        TRIPLE,
        LONG,
        DOUBLE_HOLD,
        TRIPLE_HOLD,
    }

    enum class ButtonAction {
        NONE,
        ASSISTANT,
        MEDIA_PLAY_PAUSE,
        MEDIA_NEXT,
        MEDIA_PREVIOUS,
        FLASH_FUEL_RANGE,
        END_NAVIGATION,
        SAVE_PARKED,
        FIND_MY_SCOOTER,
    }

    private inner class ButtonGestureDetector {
        private val lock = Mutex()
        private var pressCount = 0
        private var holdTriggered = false
        private var holdJob: Job? = null
        private var timeoutJob: Job? = null

        fun onPressEdge(pressed: Boolean, s: Settings) {
            scope.launch {
                lock.withLock {
                    if (pressed) {
                        timeoutJob?.cancel()
                        holdJob?.cancel()
                        holdTriggered = false
                        pressCount = (pressCount + 1).coerceAtMost(3)
                        val count = pressCount
                        val hasAnyHold = s.btnLong != ButtonAction.NONE ||
                            s.btnDoubleHold != ButtonAction.NONE ||
                            s.btnTripleHold != ButtonAction.NONE
                        if (hasAnyHold) {
                            holdJob = scope.launch {
                                delay(LONG_PRESS_MS)
                                lock.withLock {
                                    holdTriggered = true
                                    pressCount = 0
                                    val gesture = when (count) {
                                        1 -> ButtonGesture.LONG
                                        2 -> ButtonGesture.DOUBLE_HOLD
                                        else -> ButtonGesture.TRIPLE_HOLD
                                    }
                                    onAssistantGesture(gesture)
                                }
                            }
                        }
                    } else {
                        holdJob?.cancel()
                        if (holdTriggered) {
                            holdTriggered = false
                            return@withLock
                        }
                        val count = pressCount
                        val maxTaps = when {
                            s.btnTriple != ButtonAction.NONE -> 3
                            s.btnDouble != ButtonAction.NONE -> 2
                            else -> 1
                        }
                        if (count >= maxTaps) {
                            timeoutJob?.cancel()
                            pressCount = 0
                            val gesture = when (count) {
                                1 -> ButtonGesture.SINGLE
                                2 -> ButtonGesture.DOUBLE
                                else -> ButtonGesture.TRIPLE
                            }
                            onAssistantGesture(gesture)
                        } else {
                            timeoutJob?.cancel()
                            timeoutJob = scope.launch {
                                delay(MULTI_PRESS_GAP_MS)
                                lock.withLock {
                                    pressCount = 0
                                    val gesture = when (count) {
                                        1 -> ButtonGesture.SINGLE
                                        2 -> ButtonGesture.DOUBLE
                                        else -> ButtonGesture.TRIPLE
                                    }
                                    onAssistantGesture(gesture)
                                }
                            }
                        }
                    }
                }
            }
        }

        fun reset() {
            scope.launch {
                lock.withLock {
                    holdJob?.cancel()
                    timeoutJob?.cancel()
                    pressCount = 0
                    holdTriggered = false
                }
            }
        }
    }

    private val gestureDetector = ButtonGestureDetector()

    private val _caller = MutableStateFlow<String?>(null)
    val caller: StateFlow<String?> = _caller.asStateFlow()

    private val _log = MutableStateFlow<List<FrameLog>>(emptyList())
    val log: StateFlow<List<FrameLog>> = _log.asStateFlow()

    val linkState = link.state
    val scooterSeenAt = link.seenAt

    /** The rider pressed Disconnect (app, notification or quick settings): stay off until they connect again. */
    val userStopped = MutableStateFlow(false)

    init {
        scope.launch { link.events.collect(::note) }
    }

    /** Model inferred from display frames while in Auto mode; null until something proves it. */
    private val _detected = MutableStateFlow<ClusterModel?>(null)
    val detected: StateFlow<ClusterModel?> = _detected.asStateFlow()

    /** Km/h reported by the display. */
    private val _speed = MutableStateFlow<Int?>(null)
    val speed: StateFlow<Int?> = _speed.asStateFlow()

    /** Odometer, trip, fuel, range and the rest from the display's 5A 10 / 11 / 19 frames. */
    private val _telemetry = MutableStateFlow(DisplayTelemetry())
    val telemetry: StateFlow<DisplayTelemetry> = _telemetry.asStateFlow()

    /**
     * Scooter buttons arrive as a level in every 5A 10 frame, so act only when the action changes.
     * Accept and reject only touch a call we are showing as ringing; the voice button works any time.
     */
    /**
     * Scooter buttons arrive as a level in every 5A 10 frame (~50 ms).
     * While a call is ringing/active, gestures pause so call accept/reject works from the cluster.
     */
    private fun onSwitchStatus(old: Int?, new: Int?) {
        val prev = CallButton.from(old)
        val curr = CallButton.from(new)
        if (prev == curr) return

        if (_caller.value != null) {
            gestureDetector.reset()
            val button = curr ?: return
            scope.launch {
                val s = settings.current()
                if (!s.callButtons) return@launch
                when (button) {
                    CallButton.ACCEPT -> if (callState == CallState.RINGING && calls.accept()) onCallAnswered()
                    CallButton.REJECT -> if (calls.end()) onCallEnded()
                    CallButton.REJECT_WITH_SMS -> if (calls.end()) {
                        onCallEnded()
                        if (s.rejectSms) calls.smsLastCaller(RejectMessage.text(s.rejectSmsText))
                    }
                    CallButton.VOICE_ASSISTANT -> Unit
                }
            }
            return
        }

        if (curr == CallButton.VOICE_ASSISTANT || prev == CallButton.VOICE_ASSISTANT) {
            val pressed = curr == CallButton.VOICE_ASSISTANT
            scope.launch { gestureDetector.onPressEdge(pressed, settings.current()) }
        }
    }

    private suspend fun onAssistantGesture(gesture: ButtonGesture) {
        val s = settings.current()
        val action = s.actionFor(gesture)
        if (action == ButtonAction.NONE) return

        note("Button gesture: $gesture -> $action")
        when (action) {
            ButtonAction.NONE -> Unit
            ButtonAction.ASSISTANT -> calls.openAssistant()
            ButtonAction.MEDIA_PLAY_PAUSE -> calls.media(MusicCommand.TOGGLE)
            ButtonAction.MEDIA_NEXT -> calls.media(MusicCommand.NEXT)
            ButtonAction.MEDIA_PREVIOUS -> calls.media(MusicCommand.PREVIOUS)
            ButtonAction.FLASH_FUEL_RANGE -> {
                val t = _telemetry.value
                val m = model(s)
                val fuel = t.fuelGauge(m, s.fuelGaugeBars ?: m.fuelGaugeBars)
                val range = t.rangeKm
                val info = listOfNotNull(
                    fuel?.let { "FUEL $it BARS" },
                    range?.let { "RANGE $it KM" },
                ).joinToString("  ").ifBlank { "NO FUEL DATA" }
                flashText(info)
            }
            ButtonAction.END_NAVIGATION -> endNav()
            ButtonAction.SAVE_PARKED -> saveParkedNow()
            ButtonAction.FIND_MY_SCOOTER -> findMe()
        }
    }

    /** Answered from the scooter button. */
    private fun onCallAnswered() = onCallActive(null)

    /**
     * The caller of the call that rang on this phone, set at once by [onIncomingCall]; null for a call the rider dialled.
     * The display draws every caller frame as an incoming call, and stock PhoneStateReceiver sends none for a dialled call.
     */
    @Volatile private var ringingCaller: String? = null

    /**
     * A ringing call was answered (phone, WhatsApp, Instagram, Messenger): the caller frames stop and the display gets
     * the status frame, as when a call ends, so it leaves the incoming-call screen and the route comes back.
     * Stock does this for every RideLink model: only the vehicle types in PhoneStateReceiver.getVehicleTypeIdList
     * (none of ours) skip broadcastDisconnectCall on OFFHOOK. Repeating the caller frame for the whole call left the
     * display on "Incoming" and held the turns until the call ended (issue #16).
     * [caller] stays set for the app and the scooter's end-call button. A call the rider dialled never rang, so it is ignored.
     */
    fun onCallActive(name: String?) {
        val shown = name?.takeIf { it.isNotBlank() } ?: ringingCaller ?: return
        if (ringingCaller == null) return
        ringingCaller = shown
        if (callState == CallState.ACCEPTED && shown == _caller.value) return
        // Answered: not a missed call, so no auto-reply or missed-call pop-up when it ends.
        ringStartedAt = 0
        callJob?.cancel()
        callJob = scope.launch {
            if (!settings.current().forwardCalls) return@launch
            _caller.value = shown
            callState = CallState.ACCEPTED
            if (link.state.value !is LinkState.Ready) return@launch
            val s = settings.current()
            dropCallFromDisplay(model(s))
            if (_nav.value != null) resendNav() else sendDisplayText(s, force = false)
        }
    }

    /**
     * Stock writes the status frame when a call is answered or ends, so the display drops the caller
     * (SmartXonnect: three times, 100 ms apart, N109U347N251DataSenderToCluster.onDisconnectCall).
     */
    private suspend fun dropCallFromDisplay(m: ClusterModel) {
        repeat(if (m.family == ClusterFamily.SMARTXONNECT) 3 else 1) {
            if (it > 0) delay(100)
            send(ClusterProtocol.status(m, phoneStatus(settings.current())))
        }
    }

    /** Demo ride: fake speed, turns and a call, for screenshots and testing without a scooter. */
    private val _demo = MutableStateFlow(false)
    val demo: StateFlow<Boolean> = _demo.asStateFlow()
    private var demoJob: Job? = null

    /** See [ClusterModel.resolve]. */
    private fun model(s: Settings) = ClusterModel.resolve(s.model, _detected.value)

    /**
     * The rider's model pick, the only source of the [FrameCrypto] keys. Cached because every frame needs it.
     * shortcut: Auto never XORs: detect() cannot tell U716 / U577 base / U577 premium apart, and a wrong key blanks
     * the display; detect from the RX payload (premium XORs it with 0xEA) once a capture confirms the bytes.
     */
    @Volatile private var picked: ClusterModel? = null

    @Volatile private var lastMovingAt = 0L

    /** Connected and the scooter moved in the last [RIDING_GAP_MS] (a red light still counts as riding). */
    fun isRiding(): Boolean = _pretendRiding.value ||
        link.state.value is LinkState.Ready && System.currentTimeMillis() - lastMovingAt < RIDING_GAP_MS

    private val _pretendRiding = MutableStateFlow(false)
    /** Developer test: treat the phone as riding (WhatsApp auto-reply) without a scooter. Cleared on restart. */
    val pretendRiding: StateFlow<Boolean> = _pretendRiding.asStateFlow()

    fun setPretendRiding(on: Boolean) {
        _pretendRiding.value = on
        if (!on) repliedChats.clear()
        note("Pretend riding ${if (on) "on" else "off"}")
    }

    /** Developer test: save the phone's position as the parked spot, as a disconnect does. */
    fun saveParkedNow() = scope.launch {
        val at = weatherRepo.location(precise = true)
        if (at == null) note("Parked test: no location (permission or GPS off)")
        else {
            settings.setParked(at.latitude, at.longitude, System.currentTimeMillis(), settings.current().deviceAddress)
            note("Parked test: saved ${"%.5f, %.5f".format(at.latitude, at.longitude)} (accuracy ${at.accuracy.toInt()} m)")
        }
    }

    /** Chats already answered this ride; cleared when the link drops. */
    private val repliedChats = ConcurrentHashMap.newKeySet<String>()

    /**
     * A new WhatsApp message in [chat]. While riding, [reply] sends the riding message through the notification's
     * own reply action; once per chat per ride, so a conversation never gets a stream of auto-replies.
     */
    fun onChatMessage(chat: String, reply: (String) -> Boolean) = scope.launch {
        val s = settings.current()
        if (!s.chatAutoReply || !isRiding() || !repliedChats.add(chat)) return@launch
        if (reply(RejectMessage.text(s.rejectSmsText))) note("Auto-reply sent on WhatsApp to $chat")
        else {
            repliedChats.remove(chat)
            note("WhatsApp auto-reply failed for $chat (no reply action)")
        }
    }

    /** The display format in use: the saved pick, else what the display proved, else the default. */
    suspend fun currentModel(): ClusterModel = model(settings.current())

    @Volatile private var textHeldUntil = 0L

    private var flashJob: Job? = null

    /**
     * Shows [text] on custom line 1 (and [line2] on line 2) for [ms], then puts the rider's own lines back (or blanks
     * them). A newer flash replaces the one showing. Skipped during a route: on the SmartXonnect LCD
     * the lines share the turn text area. SmartXonnect gets the pair 5 times, 300 / 100 ms apart, as stock
     * sendCustomData writes it.
     */
    fun flashText(text: String, line2: String? = null, ms: Long = FLASH_MS) {
        flashJob?.cancel()
        flashJob = scope.launch {
            if (link.state.value !is LinkState.Ready || _nav.value != null) return@launch
            val until = System.currentTimeMillis() + ms + 2_000
            textHeldUntil = until
            val times = if (line2 != null) popupRounds(model(settings.current())) else 1
            try {
                repeat(times) {
                    send(textLine1(text))
                    if (line2 != null) {
                        delay(300)
                        send(ClusterProtocol.customLine2(line2))
                        delay(100)
                    }
                }
                delay(ms)
            } finally {
                // A newer flash may have taken the hold already.
                if (textHeldUntil == until) textHeldUntil = 0
            }
            sentLine1 = null
            sentLine2 = null
            val s = settings.current()
            // During a route the turn takes the text area back (showAlert resends it); no custom lines.
            if (link.state.value !is LinkState.Ready || _nav.value != null) return@launch
            // An empty text frame blanks the line.
            if (s.displayLine1.isBlank()) send(textLine1(""))
            if (line2 != null && s.displayLine2.isBlank()) send(ClusterProtocol.customLine2(""))
            sendDisplayText(s, force = true)
        }
    }

    private val alerts = Channel<MessageAlert>(ALERT_QUEUE, BufferOverflow.DROP_OLDEST)
    private val alertWorker by lazy { scope.launch { for (a in alerts) showAlert(a) } }

    /** A message, missed call or delivery update for the pop-up. Queued: each one gets its time on the display. */
    fun onMessage(alert: MessageAlert) {
        alertWorker
        alerts.trySend(alert)
    }

    private suspend fun showAlert(a: MessageAlert) {
        val s = settings.current()
        if (!s.messageAlerts || !a.allowed(s.messageMuted, s.messageGroups) || link.state.value !is LinkState.Ready) return
        val (line1, line2) = a.lines(s.messageText)
        note("Message: ${a.app} / ${a.sender}")
        if (_nav.value == null) {
            flashText(line1, line2, MESSAGE_FLASH_MS)
            flashJob?.join()
            return
        }
        showPopup(line1, line2)
    }

    private suspend fun showPopup(line1: String, line2: String?) {
        if (link.state.value !is LinkState.Ready) return
        if (_nav.value == null) {
            flashText(line1, line2, MESSAGE_FLASH_MS)
            flashJob?.join()
            return
        }
        flashJob?.cancel()
        navPaused = true
        try {
            repeat(OVER_NAV_ROUNDS) {
                if (link.state.value !is LinkState.Ready || _caller.value != null && callState == CallState.RINGING) return
                val m = model(settings.current())
                navLock.withLock { _nav.value?.let { sendNav(settings.current(), it) } } ?: return
                repeat(if (line2 != null) popupRounds(m) else 1) {
                    send(textLine1(line1))
                    if (line2 != null) {
                        delay(300)
                        send(ClusterProtocol.customLine2(line2))
                        delay(100)
                    }
                }
                delay((navSentAt + ClusterProtocol.navResendMs(m) - System.currentTimeMillis()).coerceAtLeast(0))
            }
        } finally {
            navPaused = false
            sentLine1 = null
            sentLine2 = null
            resendNav()
        }
    }

    /** Set while a message pop-up shows over a route. */
    @Volatile private var navPaused = false

    /**
     * Turn frames wait while a pop-up or a ringing call (not an answered one) is on the display: each resend replaces the text area, so
     * the caller name and messages vanished during a route. The step itself keeps updating and goes out afterwards.
     */
    private fun navHeld() = navPaused || _caller.value != null && callState != CallState.ACCEPTED

    private suspend fun resendNav() {
        val step = _nav.value ?: return
        navLock.withLock { if (_nav.value === step && !navHeld()) sendNav(settings.current(), step) }
    }

    /** Called by the foreground service. Connects to the saved cluster and keeps the session alive. */
    fun start() {
        if (session?.isActive == true) return
        session = scope.launch {
            val s = settings.current()
            val address = s.deviceAddress ?: return@launch
            link.mtu = model(s).mtu
            link.classic = model(s).family == ClusterFamily.SPP
            link.connect(address)
            link.state.collect { state ->
                if (state is LinkState.Ready) onReady()
            }
        }
    }

    fun stop() {
        session?.cancel()
        statusJob?.cancel()
        weatherJob?.cancel()
        callJob?.cancel()
        link.disconnect()
    }

    /** Ends the session and forgets what the last display reported, before connecting to another scooter. */
    fun stopForBikeSwitch() {
        stop()
        _detected.value = null
        _telemetry.value = DisplayTelemetry()
    }

    private var statusJob: Job? = null
    private var weatherJob: Job? = null

    private val _weather = MutableStateFlow<ClusterProtocol.Weather?>(null)
    val weather: StateFlow<ClusterProtocol.Weather?> = _weather.asStateFlow()

    private val _place = MutableStateFlow<String?>(null)
    val place: StateFlow<String?> = _place.asStateFlow()

    private suspend fun onReady() {
        val s = settings.current()
        if (model(s) == ClusterModel.JUPITER_U745) {
            send(ClusterProtocol.jupiterU745Setup(s.displayBrightness, LocalDate.now()))
        }
        if (s.riderName.isNotBlank()) send(ClusterProtocol.riderName(s.riderName))
        if (model(s).family == ClusterFamily.SMARTXONNECT) sendSmartXonnectSetup()
        sendDisplayText(s, force = true)
        sendSocial()
        sendMusic(force = true)
        // After a reconnect the display has lost the route; put the current turn back without waiting for Maps.
        _nav.value?.let { postNav(it, demo = _demoNav.value) }
        startWeather()
        statusJob?.cancel()
        statusJob = scope.launch {
            while (isActive) {
                val now = settings.current()
                // Under navLock so the status frame cannot land between the two frames of a turn (issue #4).
                val m = model(now)
                navLock.withLock {
                    if (m.family == ClusterFamily.SPP) SppProtocol.status(phoneStatus(now), now.riderName).forEachIndexed { i, line ->
                        if (i > 0) delay(SPP_LINE_GAP_MS)
                        send(line)
                    } else send(ClusterProtocol.status(m, phoneStatus(now)))
                }
                if (findMeFrames > 0) findMeFrames--
                // Stock writes no custom lines during a route; on the Race XP LCD they share the text area with
                // the turn, so live lines (speed, time) would keep replacing it. They come back when the route ends.
                if (_nav.value == null) sendDisplayText(now, force = false)
                delay(ClusterProtocol.STATUS_INTERVAL_MS)
            }
        }
    }

    /** Weather, AQI and place name every [WEATHER_INTERVAL_MS] while connected (stock weather loop). */
    private fun startWeather() {
        weatherJob?.cancel()
        weatherJob = scope.launch {
            while (isActive) {
                if (!_demo.value) refreshWeather()
                delay(WEATHER_INTERVAL_MS)
            }
        }
    }

    private suspend fun refreshWeather() {
        val s = settings.current()
        if (!s.showWeather && !s.showLocation) return
        val here = weatherRepo.location() ?: return
        if (s.showWeather) weatherRepo.weather(here)?.let { _weather.value = it }
        if (s.showLocation) weatherRepo.placeName(here)?.let { _place.value = it }
        sendWeather()
    }

    /** Set when we switched the display to the weather screen; cleared when nav switches it back. */
    @Volatile private var weatherScreenOn = false

    /**
     * Screen switch to weather, then the weather frame, then the place name. Skipped while navigating, and
     * [onNavigation] switches back to the default screen first, so weather never covers the turn arrow.
     */
    private suspend fun sendWeather() {
        val s = settings.current()
        val m = model(s)
        if (!m.hasLocation || link.state.value !is LinkState.Ready) return
        val w = _weather.value
        if (m.hasTft && !raiderLcd && s.showWeather && w != null && _nav.value == null) {
            // The Raider sender writes 5B 5D on its own, without the screen switch.
            if (m.family != ClusterFamily.N360) {
                send(ClusterProtocol.screen(ClusterProtocol.Screen.WEATHER))
                weatherScreenOn = true
            }
            send(ClusterProtocol.weather(m, w))
        }
        _place.value?.takeIf { s.showLocation }?.let { send(ClusterProtocol.location(it)) }
    }

    private val _music = MutableStateFlow<ClusterProtocol.Music?>(null)
    val music: StateFlow<ClusterProtocol.Music?> = _music.asStateFlow()
    private var sentMusic: ClusterProtocol.Music? = null

    /** Current media session, or null when nothing is playing. Frames go out only for what changed. */
    fun onMusic(m: ClusterProtocol.Music?) {
        _music.value = m
        scope.launch { sendMusic(force = false) }
    }

    private val musicLock = Mutex()

    private suspend fun sendMusic(force: Boolean) = musicLock.withLock {
        val s = settings.current()
        val m = _music.value ?: return@withLock
        if (!s.showMusic || !model(s).hasMusic || raiderLcd || link.state.value !is LinkState.Ready) return@withLock
        val last = sentMusic.takeUnless { force }
        if (last?.title != m.title) send(ClusterProtocol.song(m.title))
        if (last?.artist != m.artist) send(ClusterProtocol.artist(m.artist, model(s)))
        if (last?.state != m.state || last?.volumePercent != m.volumePercent) send(ClusterProtocol.playState(model(s), m))
        sentMusic = m
    }

    /**
     * Maps posts a new step about once a second and each one is two frames 400 ms apart. Steps go out one at a
     * time under [navLock], and a step that a newer update (or the end of navigation) replaced is dropped, so the
     * display never gets one step's text with another's arrow and a late step cannot bring back an ended route.
     */
    private val navLock = Mutex()
    private val navSeq = AtomicLong()

    /** A Google Maps step. Ignored while Demo navigation runs, so the two routes do not mix on the display. */
    fun onNavigation(step: NavStep) {
        if (navDismissed || _demoNav.value || _arrowSweep.value) return
        postNav(step)
    }

    /** [demo] steps go out even with "Forward navigation" off: the demo exists to test the display. */
    private fun postNav(step: NavStep, demo: Boolean = false) {
        val seq = navSeq.incrementAndGet()
        scope.launch {
            val s = settings.current()
            if (!(s.forwardNavigation || demo) || seq != navSeq.get()) return@launch
            _nav.value = step
            navLock.withLock {
                if (seq != navSeq.get() || navHeld()) return@withLock
                // Maps reposts about every second; an identical SmartXonnect turn resent that fast restarts the LCD's
                // marquee and blinks its location icon. Real changes go out at once, repeats wait for the resend period.
                val m = model(s)
                val key = navKey(m, step)
                if (m.family == ClusterFamily.SMARTXONNECT && key == lastNavKey &&
                    System.currentTimeMillis() - navSentAt < ClusterProtocol.navResendMs(m)) return@withLock
                sendNav(s, step)
            }
            keepNavAlive()
        }
    }

    @Volatile private var navSentAt = 0L
    private var lastNavKey: List<Any>? = null

    private fun navKey(m: ClusterModel, step: NavStep): List<Any> =
        listOf(step.maneuver, ClusterProtocol.smartXonnectDistance(step.distanceToTurnM.coerceAtLeast(0)), step.instruction, step.stopped)
    private var navKeepAlive: Job? = null

    /**
     * Stock resends the current turn every 2 s for the whole route (NavigationRepoImpl.startTimer, period 2000 ms),
     * while Maps only reposts when its text changes, sometimes 10+ s apart. Without the repeat the display drops
     * out of navigation between Maps updates.
     */
    private fun keepNavAlive() {
        if (navKeepAlive?.isActive == true) return
        navKeepAlive = scope.launch {
            while (isActive) {
                val every = ClusterProtocol.navResendMs(model(settings.current()))
                // Wait from the last turn actually sent, not a fixed tick: a new Maps step just before a tick made it
                // skip and wait a whole extra period, 4-5 s gaps the display's watchdog dropped navigation on (issue #16).
                delay((navSentAt + every - System.currentTimeMillis()).coerceIn(NAV_KEEPALIVE_MIN_WAIT_MS, every))
                val step = _nav.value ?: break
                if (link.state.value !is LinkState.Ready || _arrowSweep.value || navHeld()) continue
                if (System.currentTimeMillis() - navSentAt < every) continue
                val seq = navSeq.get()
                navLock.withLock { if (seq == navSeq.get() && _nav.value === step && !navHeld()) sendNav(settings.current(), step) }
            }
        }
    }

    private suspend fun sendNav(s: Settings, step: NavStep) {
        if (weatherScreenOn) {
            weatherScreenOn = false
            send(ClusterProtocol.screen(ClusterProtocol.Screen.DEFAULT))
        }
        val m = model(s)
        ClusterProtocol.navigation(m, step).forEachIndexed { i, f ->
            if (i > 0) delay(ClusterProtocol.navGapMs(m))
            send(f)
        }
        lastNavKey = navKey(m, step)
        navSentAt = System.currentTimeMillis()
    }

    fun onNavigationEnded() {
        navDismissed = false
        if (_demoNav.value) return
        endNav()
    }

    private fun endNav(demo: Boolean = false) {
        navSeq.incrementAndGet()
        navKeepAlive?.cancel()
        scope.launch {
            navLock.withLock {
                val last = _nav.value ?: return@withLock
                _nav.value = null
                val s = settings.current()
                if (s.forwardNavigation || demo) {
                    val m = model(s)
                    ClusterProtocol.navigation(m, last.copy(stopped = true)).forEachIndexed { i, f ->
                        if (i > 0) delay(ClusterProtocol.navGapMs(m))
                        send(f)
                    }
                }
                // Custom lines were held back during the route (see the status loop); put them back.
                if (link.state.value is LinkState.Ready) sendDisplayText(s, force = true)
            }
        }
    }

    private val _arrowSweep = MutableStateFlow(false)
    /**
     * Console arrow test, about 2.4 s per step: every direction by name ("RIGHT 10"), then every id from 0 to
     * [ARROW_CODE_MAX] with its direction when RideLink uses it ("10 RIGHT") or "CODE n".
     */
    val arrowSweep: StateFlow<Boolean> = _arrowSweep.asStateFlow()
    private var sweepJob: Job? = null

    fun setArrowSweep(on: Boolean) {
        sweepJob?.cancel()
        _arrowSweep.value = on
        if (!on) return
        if (_demoNav.value) setDemoNav(false)
        sweepJob = scope.launch {
            val m = model(settings.current())
            val names = Maneuver.entries.associateBy({ m.pictogram(it) }, { ClusterProtocol.shortName(it) })
            // Every direction RideLink uses, by name, then each raw id with its direction when it has one.
            val plan = Maneuver.entries.map { m.pictogram(it) to "${ClusterProtocol.shortName(it)} ${m.pictogram(it)}" } +
                (0..ARROW_CODE_MAX).map { code -> code to (names[code]?.let { "$code $it" } ?: "CODE $code") }
            for ((code, label) in plan) {
                repeat(3) {
                    navLock.withLock {
                        ClusterProtocol.arrowProbe(m, code, label).forEachIndexed { i, f ->
                            if (i > 0) delay(ClusterProtocol.navGapMs(m))
                            send(f)
                        }
                    }
                    delay(ClusterProtocol.SMARTXONNECT_NAV_RESEND_MS)
                }
            }
            _arrowSweep.value = false
        }
    }

    /** Console debug: send a single raw arrow [code] (0..255) and hold it on the display for ~11 s. */
    fun sendArrowCode(code: Int) {
        sweepJob?.cancel()
        if (_demoNav.value) setDemoNav(false)
        _arrowSweep.value = true
        sweepJob = scope.launch {
            val clamped = code.coerceIn(0, 255)
            val m       = model(settings.current())
            val label   = "CODE $clamped"

            repeat(5) {
                navLock.withLock {
                    ClusterProtocol.arrowProbe(m, clamped, label).forEachIndexed { i, f ->
                        if (i > 0) delay(ClusterProtocol.navGapMs(m))
                        send(f)
                    }
                }
                delay(ClusterProtocol.navResendMs(m))
            }
            _arrowSweep.value = false
        }
    }

    private val _demoNav = MutableStateFlow(false)
    /** Developer option: a fake route through every turn type, sent to the display like a Maps route. */
    val demoNav: StateFlow<Boolean> = _demoNav.asStateFlow()
    private var demoNavJob: Job? = null

    fun setDemoNav(on: Boolean) {
        if (on) navDismissed = false
        if (on && _arrowSweep.value) setArrowSweep(false)
        demoNavJob?.cancel()
        _demoNav.value = on
        if (!on) {
            endNav(demo = true)
            return
        }
        demoNavJob = scope.launch {
            val turns = DEMO_TURNS
            val leg = 300
            while (isActive) {
                var left = turns.size * leg
                for (maneuver in turns) {
                    val text = ClusterProtocol.directionText(maneuver)
                    // Count down to the turn in 50 m steps, so each arrow stays up for a few seconds.
                    for (d in leg downTo 50 step 50) {
                        postNav(NavStep(d, (left / 6.0).toLong(), left, maneuver, text), demo = true)
                        left -= 50
                        delay(DEMO_NAV_STEP_MS)
                    }
                }
            }
        }
    }

    /**
     * SmartXonnect extras on connect: backlight (`5A F1`) and the birthday / purchase-day greetings (`5A 7E`),
     * which the display shows on the day itself.
     */
    private suspend fun sendSmartXonnectSetup() {
        if (link.state.value !is LinkState.Ready) return
        val s = settings.current()
        send(ClusterProtocol.vehicleData(s.displayBrightness, LocalDate.now()))
        if (s.carbon) smartXonnectAlert()
        listOf(ClusterProtocol.Anniversary.BIRTHDAY to s.birthday, ClusterProtocol.Anniversary.PURCHASE to s.purchaseDate)
            .forEach { (whose, iso) ->
                runCatching { LocalDate.parse(iso) }.getOrNull()?.let { send(ClusterProtocol.anniversary(whose, it)) }
            }
    }

    /** CO2 of the last saved ride in kg (petrol 2.31 kg/l, litres from distance and mileage), for `carbonEmission`. */
    private fun lastRideCarbonKg(): Int {
        val r = rides.rides.value.firstOrNull { !it.demo }?.summary ?: return 0
        val eco = r.avgEconomy?.takeIf { it > 0 } ?: return 0
        return (r.distanceKm / eco * 2.31).roundToInt()
    }

    private suspend fun smartXonnectAlert(delivery: Int = 0) {
        val s = settings.current()
        val m = model(s)
        if (m.family != ClusterFamily.SMARTXONNECT || link.state.value !is LinkState.Ready) return
        send(ClusterProtocol.socialCounts(m, _social.value, delivery, if (s.carbon) lastRideCarbonKg() else 0))
    }

    /**
     * A delivery or shopping app posted: "Food" or "Order" over "Notification" in the pop-up, as stock
     * sendEcommerceCustomData does. Food apps also get the experimental alert code [Settings.deliveryCode] for 5 s.
     */
    fun onDelivery(food: Boolean) = scope.launch {
        onMessage(MessageAlert(MessageAlert.Source.DELIVERY, if (food) "Food" else "Order", "", "Notification"))
        val s = settings.current()
        if (!food || !s.deliveryAlerts) return@launch
        smartXonnectAlert(s.deliveryCode)
        delay(5_000)
        smartXonnectAlert(0)
    }

    /** Experimental: the SMS was read, turn the notification LED off (stock onClearSMS). */
    fun onSmsRead() = scope.launch {
        val s = settings.current()
        if (s.ledClear && model(s).family == ClusterFamily.SMARTXONNECT && link.state.value is LinkState.Ready) {
            send(ClusterProtocol.clearSmsLed(s.displayBrightness, LocalDate.now()))
        }
    }

    private val _alertSweep = MutableStateFlow(false)
    /** Console: delivery alert codes 1..20, 4 s each, to see which the display shows. */
    val alertSweep: StateFlow<Boolean> = _alertSweep.asStateFlow()
    private var alertJob: Job? = null

    fun setAlertSweep(on: Boolean) {
        alertJob?.cancel()
        _alertSweep.value = on
        if (!on) return
        alertJob = scope.launch {
            for (code in 1..20) {
                note("Alert code $code")
                smartXonnectAlert(code)
                delay(4_000)
            }
            smartXonnectAlert(0)
            _alertSweep.value = false
        }
    }

    /** Settings changed brightness or a date: send them now. */
    fun applyDisplaySettings() = scope.launch {
        if (model(settings.current()).family == ClusterFamily.SMARTXONNECT) sendSmartXonnectSetup()
    }

    /** New SMS from [sender]: the SmartXonnect shows it (stock writes `5B 53` 8 times, 100 ms apart). */
    fun onSms(sender: String) = scope.launch {
        val s = settings.current()
        if (!s.smsAlerts || !model(s).capabilities.smsSender || link.state.value !is LinkState.Ready) return@launch
        val frame = ClusterProtocol.smsSender(sender)
        repeat(8) { if (it > 0) delay(100); send(frame) }
    }

    @Volatile private var ringStartedAt = 0L

    /**
     * Phone-state backup for [onIncomingCall]: only shows [fallback] when no call has started yet. Checks the job too,
     * because [caller] is set a moment later and the number must not replace a name that just arrived (issue #12).
     */
    fun onPhoneRinging(fallback: String) {
        if (callJob?.isActive != true && _caller.value == null) onIncomingCall(fallback)
    }

    fun onIncomingCall(nameOrNumber: String) {
        // A late "ringing" repost for the call just answered must not put it back on the display.
        if (callState == CallState.ACCEPTED && _caller.value == nameOrNumber) return
        ringingCaller = nameOrNumber
        if (callJob?.isActive == true && _caller.value == nameOrNumber) return
        if (_caller.value == null) ringStartedAt = System.currentTimeMillis()
        callJob?.cancel()
        callJob = scope.launch {
            if (!settings.current().forwardCalls) return@launch
            _caller.value = nameOrNumber
            callState = CallState.RINGING
            if (_nav.value == null) sendDisplayText(settings.current(), force = false)
            val frame = ClusterProtocol.caller(nameOrNumber)
            // Stock app repeats the caller frame every 500 ms while ringing; cap it at 60 s.
            withTimeoutOrNull(60_000) {
                while (isActive) {
                    // Under navLock so a caller frame cannot land between the two frames of a turn (issue #12).
                    navLock.withLock { send(frame) }
                    delay(ClusterProtocol.CALLER_REPEAT_MS)
                }
            }
        }
    }

    fun onCallEnded() {
        // A dialled call put nothing on the display, so there is nothing to clear.
        if (ringingCaller == null) return
        ringingCaller = null
        callJob?.cancel()
        val rang = ringStartedAt.also { ringStartedAt = 0 }
        if (rang > 0) scope.launch {
            val s = settings.current()
            // Stock "auto reply SMS": only a missed call gets the text (CallControl checks the call log).
            if (s.autoReply && link.state.value is LinkState.Ready) {
                val ok = calls.smsMissedCaller(RejectMessage.text(s.rejectSmsText), rang - 5_000)
                if (ok) note("Auto-reply sent to the missed caller")
            }
            // shortcut: only phone calls (the call log); a missed WhatsApp call gets no pop-up.
            calls.missedCallerSince(rang - 5_000)?.let { onMessage(MessageAlert(MessageAlert.Source.CALL, "Missed call", it, "")) }
        }
        _caller.value = null
        callState = CallState.ENDED
        scope.launch {
            if (link.state.value is LinkState.Ready) {
                val s = settings.current()
                val m = model(s)
                dropCallFromDisplay(m)
                if (s.ledClear && m.family == ClusterFamily.SMARTXONNECT) send(ClusterProtocol.clearCallLed(
                    LocalDate.now()))
                // The route was held while ringing; custom lines stay off during a route.
                if (_nav.value != null) resendNav() else sendDisplayText(s, force = false)
            }
            delay(ClusterProtocol.STATUS_INTERVAL_MS * 2)
            callState = CallState.IDLE
        }
    }

    private val _social = MutableStateFlow(ClusterProtocol.SocialCounts())
    val social: StateFlow<ClusterProtocol.SocialCounts> = _social.asStateFlow()

    /** Unread chat counts; sent when they change and again on every (re)connect. */
    fun onSocialCounts(counts: ClusterProtocol.SocialCounts) {
        if (counts == _social.value) return
        _social.value = counts
        scope.launch { sendSocial() }
    }

    /**
     * A new chat message: +1 for that app and the frame is written at once, so the display's badge pops on every
     * message (stock SocialMediaCountHelper.insert*Record, then sendWhatsappData / sendFBData / sendInstaData).
     * [chats] is how many WhatsApp chats are in the shade (only the older Ntorq frame shows it).
     */
    fun onChatPosted(app: SocialApp, chats: Int = 0) {
        val c = _social.value
        _social.value = when (app) {
            SocialApp.WHATSAPP -> c.copy(whatsappMessages = c.whatsappMessages + 1, whatsappChats = chats)
            SocialApp.FACEBOOK -> c.copy(facebookMessages = c.facebookMessages + 1)
            SocialApp.INSTAGRAM -> c.copy(instagram = c.instagram + 1)
        }
        scope.launch { sendSocial() }
    }

    /** Every notification of [app] is gone (read or dismissed): its count goes back to 0. */
    fun onChatCleared(app: SocialApp) = onSocialCounts(
        _social.value.let { c ->
            when (app) {
                SocialApp.WHATSAPP -> c.copy(whatsappMessages = 0, whatsappChats = 0)
                SocialApp.FACEBOOK -> c.copy(facebookMessages = 0)
                SocialApp.INSTAGRAM -> c.copy(instagram = 0)
            }
        },
    )

    private suspend fun sendSocial() {
        val s = settings.current()
        if (s.showSocial && model(s).capabilities.socialCounts && link.state.value is LinkState.Ready) {
            send(ClusterProtocol.socialCounts(model(s), _social.value, 0, if (s.carbon) lastRideCarbonKg() else 0))
        }
    }

    fun setDemo(on: Boolean) {
        demoJob?.cancel()
        _demo.value = on
        if (!on) {
            _speed.value = null
            _telemetry.value = DisplayTelemetry()
            _weather.value = null
            _place.value = null
            onMusic(null)
            onSocialCounts(ClusterProtocol.SocialCounts())
            onNavigationEnded()
            onCallEnded()
            return
        }
        // Fake data for every TFT feature, sent through the same encoder and link as real data.
        _weather.value = ClusterProtocol.Weather(WeatherKind.CLOUDY, temperatureC = 27, aqi = 84, rainPercent = 20, description = "Cloudy")
        _place.value = "Indiranagar"
        scope.launch { sendWeather() }
        onSocialCounts(ClusterProtocol.SocialCounts(whatsappMessages = 5, whatsappChats = 2, facebookMessages = 1, instagram = 3))
        onMusic(ClusterProtocol.Music("Kesariya", "Arijit Singh", ClusterProtocol.PlayState.PLAYING, 83_000, 268_000, 60))
        demoJob = scope.launch {
            val route = listOf(
                Triple(Maneuver.RIGHT, "Turn right onto MG Road", 450),
                Triple(Maneuver.SLIGHT_LEFT, "Slight left toward Ring Rd", 900),
                Triple(Maneuver.ROUNDABOUT, "At the roundabout take exit 2", 300),
                Triple(Maneuver.U_TURN, "Make a U-turn", 200),
                Triple(Maneuver.DESTINATION, "Arrive at Home", 120),
            )
            var left = route.sumOf { it.third }
            var tick = 0
            while (isActive) {
                for ((maneuver, text, length) in route) {
                    var d = length
                    while (d > 0 && isActive) {
                        val v = 28 + (tick * 7) % 24
                        _speed.value = v
                        _telemetry.value = DisplayTelemetry(
                            speedKmh = v, odometerTenths = 17_180 + tick, fuelLevel = 6, averageSpeedKmh = 34,
                            topSpeedKmh = 72, tripTenths = 182 + tick, averageEconomy = 48, rangeKm = 182 - tick / 20,
                            rpm = 3_000 + v * 60, instantEconomy = 40 + tick % 12, batteryVoltage = 128, engineTemp = 92,
                            serviceReminder = 0, milCode = 0, turnIndicators = 0,
                        )
                        onNavigation(NavStep(d, (left / 8.0).toLong(), left, maneuver, text))
                        if (tick == 4) onIncomingCall("Mom") else if (tick == 9) onCallEnded()
                        tick++
                        d -= 50
                        left = (left - 50).coerceAtLeast(0)
                        delay(DEMO_STEP_MS)
                    }
                }
                left = route.sumOf { it.third }
            }
        }
    }

    @Volatile private var sentLine1: String? = null
    @Volatile private var sentLine2: String? = null

    /**
     * Custom lines are templates (see DisplayTemplate). Rendered on connect and every status tick; a line is
     * written only when its text changed, or always with [force].
     */
    private suspend fun sendDisplayText(s: Settings, force: Boolean) {
        if (s.displayLine1.isNotBlank() && System.currentTimeMillis() >= textHeldUntil) {
            val line = renderLine(s.displayLine1, s)
            if (force || line != sentLine1) { send(textLine1(line)); sentLine1 = line }
        }
        if (s.displayLine2.isNotBlank() && System.currentTimeMillis() >= textHeldUntil) {
            val line = renderLine(s.displayLine2, s)
            if (force || line != sentLine2) { send(ClusterProtocol.customLine2(line)); sentLine2 = line }
        }
    }

    private fun renderLine(template: String, s: Settings) = ClusterProtocol.displayText(DisplayTemplate.render(template, templateValues(s)))

    /** What a template shows on the display right now; for the live preview in Settings. */
    fun previewLine(template: String, s: Settings): String = renderLine(template, s)

    /** Settings "Send to display": rider name and both custom lines right away. */
    fun sendDisplayTextNow() = scope.launch {
        val s = settings.current()
        if (s.riderName.isNotBlank()) send(ClusterProtocol.riderName(s.riderName))
        sendDisplayText(s, force = true)
    }

    /** Live values for the template tokens. Text frames only show letters, digits and spaces, so no dots or colons. */
    private fun templateValues(s: Settings): Map<DisplayTemplate.Token, String?> {
        val now = LocalDateTime.now()
        val t = _telemetry.value
        val w = _weather.value?.takeIf { s.showWeather }
        val m = _music.value?.takeIf { s.showMusic }
        val hour12 = (now.hour % 12).let { if (it == 0) 12 else it }
        return mapOf(
            DisplayTemplate.Token.RIDER to s.riderName,
            DisplayTemplate.Token.CALLER to _caller.value,
            DisplayTemplate.Token.TIME to "%d %02d %s".format(hour12, now.minute, if (now.hour >= 12) "PM" else "AM"),
            DisplayTemplate.Token.DATE to "${now.dayOfMonth} ${now.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }}",
            DisplayTemplate.Token.BATTERY to batteryPercent().toString(),
            DisplayTemplate.Token.TEMP to w?.let { "${it.temperatureC}C" },
            DisplayTemplate.Token.WEATHER to w?.description,
            DisplayTemplate.Token.AQI to w?.aqi?.toString(),
            DisplayTemplate.Token.PLACE to _place.value?.takeIf { s.showLocation },
            DisplayTemplate.Token.SONG to m?.title,
            DisplayTemplate.Token.ARTIST to m?.artist,
            DisplayTemplate.Token.SPEED to (t.speedKmh ?: _speed.value)?.toString(),
            DisplayTemplate.Token.ODO to t.odometerKm?.toInt()?.toString(),
            DisplayTemplate.Token.TRIP to t.tripKm?.toInt()?.toString(),
            DisplayTemplate.Token.RANGE to t.rangeKm?.toString(),
            DisplayTemplate.Token.FUEL to model(s).let { m -> t.fuelGauge(m, s.fuelGaugeBars ?: m.fuelGaugeBars) ?: t.fuelPercent(m) }?.toString(),
            DisplayTemplate.Token.MILEAGE to t.averageEconomy?.toString(),
            DisplayTemplate.Token.WHATSAPP to _social.value.whatsappMessages.takeIf { it > 0 }?.toString(),
            DisplayTemplate.Token.MISSED to (if (s.missedCalls) missedCalls.count() else 0).takeIf { it > 0 }?.toString(),
        )
    }

    private fun batteryPercent() =
        context.getSystemService(BatteryManager::class.java)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 0

    /** Debug screen: write raw text to custom line 1. */
    fun sendTestText(text: String) = scope.launch { send(ClusterProtocol.text(ClusterProtocol.DID_TEXT_LINE_1, text)) }

    /** Console test frames, one feature at a time, for checking each on the real display. */
    enum class TestFrame { WEATHER, LOCATION, SOCIAL, MUSIC, DEFAULT_SCREEN }

    fun sendTest(which: TestFrame) = scope.launch {
        val m = model(settings.current())
        when (which) {
            TestFrame.WEATHER -> {
                val w = _weather.value ?: ClusterProtocol.Weather(WeatherKind.RAIN, 24, aqi = 120, rainPercent = 70, description = "Rain")
                send(ClusterProtocol.screen(ClusterProtocol.Screen.WEATHER))
                weatherScreenOn = true
                send(ClusterProtocol.weather(m, w))
            }
            TestFrame.LOCATION -> send(ClusterProtocol.location(_place.value ?: "Test place"))
            TestFrame.SOCIAL -> send(ClusterProtocol.socialCounts(m, ClusterProtocol.SocialCounts(3, 2, 1, 4)))
            TestFrame.MUSIC -> {
                val music = _music.value ?: ClusterProtocol.Music("Test song", "Test artist", ClusterProtocol.PlayState.PLAYING, 60_000, 200_000, 50)
                send(ClusterProtocol.song(music.title))
                send(ClusterProtocol.artist(music.artist, m))
                send(ClusterProtocol.playState(m, music))
            }
            TestFrame.DEFAULT_SCREEN -> {
                weatherScreenOn = false
                send(ClusterProtocol.screen(ClusterProtocol.Screen.DEFAULT))
            }
        }
    }

    private suspend fun textLine1(text: String) = ClusterProtocol.customLine1(text, model(settings.current()))

    /**
     * Raider firmware before 2023 XORs its data frames; read from the BLE name when the link comes up
     * ([FrameCrypto.raiderLegacyFirmware]). Only used for Raider models.
     */
    @Volatile private var legacyFirmware = false

    /** A Raider with the LCD cluster (5A 11 [9] = 0xE3): no weather or music, pop-ups 4 times (RAIDER.md). */
    private val raiderLcd get() = picked?.family == ClusterFamily.N360 && _telemetry.value.vehicleModel == RAIDER_LCD_CODE

    /** Rounds of the line 1 + line 2 pop-up pair: stock sendCustomData. */
    private fun popupRounds(m: ClusterModel) = when {
        m.family == ClusterFamily.SMARTXONNECT -> 5
        raiderLcd -> 4
        else -> 1
    }

    private suspend fun send(frame: ByteArray): Boolean {
        // Classic Bluetooth displays take ASCII lines: translate, or drop what they have no form for.
        if (picked?.family == ClusterFamily.SPP) {
            return SppProtocol.translate(frame).fold(true) { ok, line -> link.send(line).also { log(line, it) } && ok }
        }
        // Auto (no pick) never transforms: detect() cannot tell the XORing Ntorq models apart.
        val wire = picked?.let { FrameCrypto.encode(it, frame, legacyFirmware) } ?: frame
        return link.send(wire).also { log(frame, it, wire = wire) }
    }

    /** Console line for a phone-side event (raw Maps / call notification), so "Copy log" shows what the app saw. */
    fun note(text: String) {
        val line = FrameLog(LocalDateTime.now().toLocalTime().withNano(0).toString(), "note", ok = true, rx = true, decoded = text)
        _log.update { (listOf(line) + it).take(LOG_SIZE) }
        logFile.write(line.line())
    }

    /** [frame] is the plain frame; [wire] the bytes on the air when [FrameCrypto] changed them. */
    private fun log(frame: ByteArray, ok: Boolean, rx: Boolean = false, wire: ByteArray = frame) {
        val hex = { b: ByteArray -> b.joinToString(" ") { "%02x".format(it) } }
        val decoded = FrameDecoder.decode(frame, picked?.family)
        val line = FrameLog(
            LocalDateTime.now().toLocalTime().withNano(0).toString(),
            hex(frame),
            ok,
            rx,
            if (wire === frame) decoded else listOfNotNull(decoded, "wire ${hex(wire)}").joinToString("  "),
        )
        _log.update { (listOf(line) + it).take(LOG_SIZE) }
        logFile.write(line.line())
    }

    @SuppressLint("MissingPermission")
    private fun phoneStatus(s: Settings): ClusterProtocol.PhoneStatus {
        val battery = batteryPercent()
        val tm = dataTelephony()
        // getSignalStrength needs no permission (the stock app gated it on location; that left the bars empty).
        val signal = signalLevel(tm)
        // getDataNetworkType needs READ_PHONE_STATE; without it the cluster shows no network type.
        val network = if (granted(Manifest.permission.READ_PHONE_STATE)) {
            runCatching { ClusterProtocol.networkTypeCode(tm?.dataNetworkType ?: 0) }.getOrDefault(0)
        } else 0
        val now = LocalDateTime.now()
        return ClusterProtocol.PhoneStatus(
            batteryPercent = battery,
            signalLevel = signal,
            networkType = network,
            hour12 = (now.hour % 12).let { if (it == 0) 12 else it },
            minute = now.minute,
            second = now.second,
            isPm = now.hour >= 12,
            day = now.dayOfMonth,
            month = now.monthValue,
            year = now.year,
            callState = callState,
            temperatureC = _weather.value?.takeIf { s.showWeather }?.temperatureC ?: 0,
            overSpeedKmh = s.overSpeedKmh.takeIf { s.overSpeedAlert },
            missedCalls = if (s.missedCalls) missedCalls.count() else 0,
            findMe      = findMeFrames > 0,
            navActive   = _nav.value != null,
        )
    }

    /** Sta tus frames left with the find-my-vehicle flag set; stock sets it for the first 10 after the rider asks. */
    @Volatile private var findMeFrames = 0

    /** Jupiter U279: the display shows find-my-vehicle for the next 10 status frames (about 20 s). */
    fun findMe() {
        findMeFrames = FIND_ME_FRAMES
    }

    /** TelephonyManager for the SIM that carries mobile data; on dual-SIM phones the default one may report nothing. */
    private fun dataTelephony(): TelephonyManager? {
        val base = context.getSystemService(TelephonyManager::class.java) ?: return null
        val sub = SubscriptionManager.getDefaultDataSubscriptionId()
        return if (sub != SubscriptionManager.INVALID_SUBSCRIPTION_ID) runCatching { base.createForSubscriptionId(sub) }.getOrDefault(base) else base
    }

    @Volatile private var cellLevel = -1
    @Volatile private var cellLevelAt = 0L
    @Volatile private var cellAskedAt = 0L

    /**
     * With the screen off Android stops the modem's signal reports, so getSignalStrength keeps the value from when
     * the phone was last unlocked. requestCellInfoUpdate makes the modem measure now; it needs fine location
     * (API 30+ for CellInfo.getCellSignalStrength). Asked at most every [CELL_REFRESH_MS].
     */
    @SuppressLint("MissingPermission")
    private fun refreshCellLevel(tm: TelephonyManager) {
        val now = System.currentTimeMillis()
        if (Build.VERSION.SDK_INT < 30 || now - cellAskedAt < CELL_REFRESH_MS || !granted(Manifest.permission.ACCESS_FINE_LOCATION)) return
        cellAskedAt = now
        runCatching {
            tm.requestCellInfoUpdate(Runnable::run, object : TelephonyManager.CellInfoCallback() {
                override fun onCellInfo(cells: MutableList<CellInfo>) {
                    cellLevel = cells.filter { it.isRegistered }.maxOfOrNull { it.cellSignalStrength.level } ?: -1
                    cellLevelAt = System.currentTimeMillis()
                }
            })
        }
    }

    /**
     * 0..4 bars: a fresh modem reading when there is one (see [refreshCellLevel]), else SignalStrength.getLevel or
     * the best cell in it (some phones report level 0 with valid cells).
     */
    private fun signalLevel(tm: TelephonyManager?): Int {
        if (tm == null || Build.VERSION.SDK_INT < 28) return 0
        refreshCellLevel(tm)
        if (cellLevel >= 0 && System.currentTimeMillis() - cellLevelAt < CELL_REFRESH_MS * 3) return cellLevel.coerceIn(0, 4)
        val strength = runCatching { tm.signalStrength }.getOrNull() ?: return 0
        val cells = if (Build.VERSION.SDK_INT >= 29) runCatching { strength.cellSignalStrengths.maxOfOrNull { it.level } }.getOrNull() else null
        return maxOf(strength.level, cells ?: 0).coerceIn(0, 4)
    }

    private fun granted(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    // Last in the class on purpose: these coroutines start on another thread at once, so every field above must
    // already be initialised (an init block above repliedChats crashed the app on a fresh process start).
    init {
        scope.launch { settings.settings.collect { picked = it.model } }
        // Last parked location: where the phone was when the scooter went away.
        scope.launch {
            var wasReady = false
            link.state.collect { st ->
                val ready = st is LinkState.Ready
                if (st is LinkState.Ready && model(settings.current()).family == ClusterFamily.N360) {
                    legacyFirmware = FrameCrypto.raiderLegacyFirmware(st.name ?: settings.current().deviceName)
                    note("Raider firmware ${if (legacyFirmware) "before 2023: frames XOR 0xED" else "2023 or later: plain frames"} (name ${st.name})")
                }
                // A drop while the wheels still turn is a lost signal, not parking.
                if (wasReady && !ready && (_telemetry.value.speedKmh ?: 0) == 0) {
                    weatherRepo.location(precise = true)?.let { settings.setParked(it.latitude, it.longitude, System.currentTimeMillis(), settings.current().deviceAddress) }
                }
                if (!ready) {
                    repliedChats.clear()
                    gestureDetector.reset()
                }
                wasReady = ready
            }
        }
        scope.launch {
            link.incoming.collect { raw ->
                // XOR leaves bytes 0 and 1 plain, so detect() below reads either; everything else needs the plain frame.
                val frame = picked?.let { FrameCrypto.decode(it, raw, legacyFirmware) } ?: raw
                log(frame, ok = true, rx = true, wire = raw)
                // shortcut: SPP display messages are only logged; their value layout is not read yet (NTORQ.md).
                if (picked?.family == ClusterFamily.SPP) return@collect
                // Other families send DIDs that look like an Ntorq's; only an Ntorq (or Auto) pick listens to detect().
                ClusterModel.detect(frame)?.takeIf { picked?.isNtorq != false }?.let { found ->
                    if (_detected.value != found) {
                        _detected.value = found
                        note("Display detected: ${found.name} (from ${"%02x %02x".format(frame[0], frame[1])})")
                        // Saved for this scooter, so the next connect uses the right format from its first frame.
                        if (found.family == ClusterFamily.SMARTXONNECT) {
                            sendSmartXonnectSetup()
                            val s = settings.current()
                            if (s.model != found) {
                                settings.setModel(found)
                                s.deviceAddress?.let { garage.setModel(it, found) }
                            }
                        }
                    }
                }
                // shortcut: timer replies are only logged until a capture shows their units (#58).
                CalibrationReply.from(frame)?.let { note("Display calibration reply: $it") }
                MusicCommand.from(frame)?.let { cmd ->
                    if (settings.current().showMusic) {
                        note("Display music button: $cmd")
                        scope.launch { calls.media(cmd) }
                    }
                }
                val before = _telemetry.value
                val after = before.merge(frame, model(settings.current()).family)
                if (after !== before) {
                    _telemetry.value = after
                    after.vehicleModel?.takeIf { it != before.vehicleModel }?.let { code ->
                        note("Display model code 0x%02x (5A 11 [9]), software %d".format(code, after.softwareVersion ?: 0))
                        settings.current().deviceAddress?.let { garage.setDisplayCode(it, code) }
                    }
                    after.speedKmh?.let { _speed.value = it }
                    if ((after.speedKmh ?: 0) >= RideMath.MOVING_KMH) lastMovingAt = System.currentTimeMillis()
                    onSwitchStatus(before.switchStatus, after.switchStatus)
                }
            }
        }
    }

    private companion object {
        const val LOG_SIZE = 300
        const val RAIDER_LCD_CODE = 0xE3
        const val FIND_ME_FRAMES = 10
        /** SppSendDataToCluster waits 100 ms between lines. */
        const val SPP_LINE_GAP_MS = 100L
        /** Keep-alive poll while turns are held (call, pop-up) or the link is down; never a busy loop. */
        const val NAV_KEEPALIVE_MIN_WAIT_MS = 250L
        const val DEMO_STEP_MS = 1_500L
        const val DEMO_NAV_STEP_MS = 1_000L
        const val ARROW_CODE_MAX = 20

        /** One of every turn type. */
        val DEMO_TURNS = listOf(
            Maneuver.STRAIGHT, Maneuver.LEFT, Maneuver.RIGHT, Maneuver.SLIGHT_LEFT, Maneuver.SLIGHT_RIGHT,
            Maneuver.SHARP_LEFT, Maneuver.SHARP_RIGHT, Maneuver.FORK_LEFT, Maneuver.FORK_RIGHT,
            Maneuver.ROUNDABOUT, Maneuver.ROUNDABOUT_LEFT, Maneuver.ROUNDABOUT_RIGHT, Maneuver.U_TURN, Maneuver.DESTINATION,
        )
        const val WEATHER_INTERVAL_MS = 15 * 60_000L
        const val RIDING_GAP_MS = 5 * 60_000L
        const val LONG_PRESS_MS = 550L
        const val MULTI_PRESS_GAP_MS = 350L
        const val FLASH_MS = 10_000L
        const val MESSAGE_FLASH_MS = 6_000L
        /** Pop-up rounds over a route, one turn resend period each: about [MESSAGE_FLASH_MS] in all. */
        const val OVER_NAV_ROUNDS = 3
        const val ALERT_QUEUE = 5
        const val CELL_REFRESH_MS = 10_000L
    }
}
