package com.aiyu.ridelink.core.protocol

/**
 * Ride data the display notifies on `5354` (JupiterClusterDataReceiver / NtorqClusterDataReceiver).
 * Stock `@ParsingMeta(start = N)` is 1-based; the indexes below are 0-based into the frame.
 * Odometer and trip come in 0.1 km steps (confirmed on the rider's Ntorq XT: raw 1718 = 171.8 km).
 * Other values are raw: the stock parser applies no scaling. shortcut: confirm the remaining units on the scooter.
 */
data class DisplayTelemetry(
    /**
     * SmartXonnect race stats (`5A 16`, N251ClusterDataReceiver): best lap in centiseconds, top and average speed,
     * best 0-60 km/h in tenths of a second, lap distance in 0.1 km.
     */
    val raceBestLapCs: Int? = null,
    val raceTopSpeedKmh: Int? = null,
    val raceAverageKmh: Int? = null,
    val raceZeroTo60Tenths: Int? = null,
    val raceLapTenths: Int? = null,
    val speedKmh: Int? = null,
    /** 0.1 km steps; see [odometerKm]. */
    val odometerTenths: Int? = null,
    val fuelLevel: Int? = null,
    val averageSpeedKmh: Int? = null,
    val topSpeedKmh: Int? = null,
    /** 0.1 km steps; see [tripKm]. */
    val tripTenths: Int? = null,
    val rpm: Int? = null,
    /** 5A 10 [12]: scooter buttons and ignition, see [CallButton.from]. */
    val switchStatus: Int? = null,
    val serviceReminder: Int? = null,
    val turnIndicators: Int? = null,
    /** 5A 11 [9]; may identify the model (not used for Auto detection until confirmed). */
    val vehicleModel: Int? = null,
    /** km/l, 5A 19 [8]. */
    val averageEconomy: Int? = null,
    val instantEconomy: Int? = null,
    /** Distance to empty, 5A 19 [11..12]. */
    val rangeKm: Int? = null,
    /** 5A 11 [7]. */
    val softwareVersion: Int? = null,
    /** Malfunction indicator code, 5A 11 [8]; non-zero means the engine light is on. */
    val milCode: Int? = null,
    /** 5A 18 [2]. */
    val engineLoad: Int? = null,
    /** 5A 18 [7], raw. */
    val intakeTemp: Int? = null,
    /** 5A 18 [8], raw. */
    val engineTemp: Int? = null,
    /** 5A 18 [11], raw (likely tenths of a volt; confirm). */
    val batteryVoltage: Int? = null,
    /** 5A 18 [12..13]. */
    val engineRunTime: Int? = null,
    /** Gear position, 5A 11 [5] (Raider, Apache, Ronin). */
    val gear: Int? = null,
    /** Apache vehicle / ride mode, 5A 11 [17], raw. */
    val rideMode: Int? = null,
    /** Apache lean angle, 5A 12 [2], raw degrees. */
    val leanAngle: Int? = null,
    /** Apache lap number, 5A 16 [5]. */
    val lapNumber: Int? = null,
    /** EV battery percent, 5A 13 / 5A 23 [2] (U467BatteryPercentage). */
    val evBatteryPercent: Int? = null,
    /** Trip A / B distance from 5A 19: EV [3..4] / [8..9] (U546TripData) and Raider [5..6] / [8..9] raw, Ronin in km. */
    val tripA: Int? = null,
    val tripB: Int? = null,
) {
    val odometerKm: Double? get() = odometerTenths?.let { it / 10.0 }
    val tripKm: Double? get() = tripTenths?.let { it / 10.0 }

    /**
     * Raw fuel steps, 0..6 (Zest U714: 0..7). This is what ride samples and the care baseline store; show [fuelGauge].
     * The SmartXonnect LCD, Ntorq, Raider and Apache displays keep them in the low nibble of `5A 10` [6]
     * (N251ClusterDataReceiver: `String.format("0x%02X ", b[6]).substring(3, 4)`, NtorqSpeedOMeter1 /
     * RaiderSpeedOMeter1.getFuelLevel: second hex digit, U449DataParser `& 15`); the high nibble is the backlight on the
     * U445B / U566 themes. JupiterSpeedOMeter1 stores the whole byte. Null on [ClusterModel.fuelPercent] displays.
     */
    fun fuelBars(model: ClusterModel): Int? = fuelLevel?.let {
        if (model.fuelPercent) return null
        if (model.family == ClusterFamily.JUPITER) it else it and 0x0F
    }

    /** Bars lit on the display's fuel gauge (ClusterModel.gaugeBars); [bars] is the gauge size, the model's by default. */
    fun fuelGauge(model: ClusterModel, bars: Int = model.fuelGaugeBars): Int? = fuelBars(model)?.let { model.gaugeBars(it, bars) }

    /** Fuel percent on [ClusterModel.fuelPercent] displays (Ronin, RR310, RTR 310), else null. */
    fun fuelPercent(model: ClusterModel): Int? = fuelLevel?.takeIf { model.fuelPercent && it <= 100 }

    /**
     * Folds one notified frame in; unknown frames return this unchanged. [family] picks the `5A 10` / `5A 11` layout:
     * the Raider (com.tvs.bike.core.protocol.raider, RaiderFrameIdentifier) has the switch at [11], average mileage at
     * [13], a 2-byte trip at [14..15], RPM at [16..17] and the gear at `5A 11` [5].
     */
    fun merge(frame: ByteArray, family: ClusterFamily = ClusterFamily.JUPITER): DisplayTelemetry {
        if (frame.size < 3 || frame[0] != 0x5A.toByte()) return this
        fun u8(i: Int) = frame.getOrNull(i)?.toInt()?.and(0xFF)
        fun be(from: Int, len: Int): Int? {
            if (frame.size < from + len) return null
            var v = 0
            for (i in from until from + len) v = (v shl 8) or (frame[i].toInt() and 0xFF)
            return v
        }
        val did = frame[1].toInt() and 0xFF
        // Distance to empty at [11..12]. A Raider sends 00 00 while its dash shows DTE, so 0 means "not sent": the app's
        // own estimate takes over (FuelWatch reads 0 the same way).
        fun dte() = if (frame.size >= 13) be(11, 2)?.takeIf { it > 0 } else rangeKm
        // U368DataParser.getParsedData: gear is the low hex digit of 5A 11 [5], ride mode [17] & 0x0F; 5A 19 trip A
        // [5..6] and trip B [8..9] in 0.1 km, distance to empty [11..12]. 5A 10 / 12 / 16 match the Apache classes.
        if (family == ClusterFamily.RONIN) when (did) {
            0x11 -> return merge(frame, ClusterFamily.N360).copy(gear = u8(5)?.and(0x0F) ?: gear, rideMode = u8(17)?.and(0x0F) ?: rideMode)
            0x19 -> return copy(
                tripA = be(5, 2)?.div(10) ?: tripA,
                tripB = be(8, 2)?.div(10) ?: tripB,
                rangeKm = dte(),
            )
        }
        // Apache (com.tvs.bike.core.protocol.apache) and Ronin (U368 parser, same platform) share the Raider 5A 10 / 5A 11.
        if (family == ClusterFamily.APACHE || family == ClusterFamily.RONIN) when (did) {
            0x11 -> return merge(frame, ClusterFamily.N360).copy(rideMode = u8(17) ?: rideMode)
            // ApacheSpeedOMeter3: lean angle [2], cruising range [3..4].
            0x12 -> return copy(leanAngle = u8(2) ?: leanAngle, rangeKm = be(3, 2) ?: rangeKm)
            // ApacheSpeedOMeter4 lap timer: best lap min [6] s [7] centiseconds [8], lap number [5].
            0x16 -> return copy(
                raceBestLapCs = if (frame.size > 8) u8(6)!! * 6000 + u8(7)!! * 100 + u8(8)!! else raceBestLapCs,
                lapNumber = u8(5) ?: lapNumber,
            )
            0x10 -> return merge(frame, ClusterFamily.N360)
        }
        if (family == ClusterFamily.IQUBE) when (did) {
            // Battery percent [2], distance to empty [3..4].
            0x13, 0x23 -> return copy(evBatteryPercent = u8(2) ?: evBatteryPercent, rangeKm = be(3, 2) ?: rangeKm)
            0x19 -> return copy(tripA = be(3, 2) ?: tripA, tripB = be(8, 2) ?: tripB)
        }
        if (family == ClusterFamily.N360) when (did) {
            0x10 -> return copy(
                speedKmh = u8(2) ?: speedKmh,
                odometerTenths = be(3, 3) ?: odometerTenths,
                fuelLevel = u8(6) ?: fuelLevel,
                averageSpeedKmh = u8(7) ?: averageSpeedKmh,
                topSpeedKmh = u8(9) ?: topSpeedKmh,
                // The legacy receiver drops frames with bit 7 set; CallButton.from reads the low bits only.
                switchStatus = u8(11) ?: switchStatus,
                averageEconomy = u8(13) ?: averageEconomy,
                tripTenths = be(14, 2) ?: tripTenths,
                rpm = be(16, 2) ?: rpm,
            )
            // readFrame11: gearPosition = [5] & 15 (a shift sets 0x20: 0x22 is 2nd gear).
            0x11 -> return merge(frame).copy(gear = u8(5)?.and(0x0F) ?: gear)
            // Stock runs vehicle 29 on N360HelperService, so N360ClusterDataReceiver.readFrame19 applies, not the unified
            // RaiderSpeedOMeter3: trip A [5..6], trip B [8..9] (raw, as stock keeps them), distance to empty [11..12].
            0x19 -> return copy(tripA = be(5, 2) ?: tripA, tripB = be(8, 2) ?: tripB, rangeKm = dte())
        }
        return when (did) {
            // Speedometer 1.
            0x10 -> copy(
                speedKmh = u8(2) ?: speedKmh,
                odometerTenths = be(3, 3) ?: odometerTenths,
                fuelLevel = u8(6) ?: fuelLevel,
                averageSpeedKmh = u8(7) ?: averageSpeedKmh,
                topSpeedKmh = u8(9) ?: topSpeedKmh,
                switchStatus = u8(12) ?: switchStatus,
                tripTenths = be(14, 3) ?: tripTenths,
                rpm = be(17, 2) ?: rpm,
            )
            0x16 -> copy(
                raceBestLapCs = if (frame.size > 8) u8(6)!! * 6000 + u8(7)!! * 100 + u8(8)!! else raceBestLapCs,
                raceTopSpeedKmh = u8(10) ?: raceTopSpeedKmh,
                raceLapTenths = be(11, 3) ?: raceLapTenths,
                raceZeroTo60Tenths = u8(14) ?: raceZeroTo60Tenths,
                raceAverageKmh = u8(15) ?: raceAverageKmh,
            )
            // Speedometer 2.
            0x11 -> copy(
                serviceReminder = u8(4) ?: serviceReminder,
                softwareVersion = u8(7) ?: softwareVersion,
                milCode = u8(8) ?: milCode,
                vehicleModel = u8(9) ?: vehicleModel,
                turnIndicators = u8(12) ?: turnIndicators,
            )
            // Speedometer 3.
            0x19 -> copy(
                averageEconomy = u8(8) ?: averageEconomy,
                instantEconomy = u8(9) ?: instantEconomy,
                rangeKm = dte(),
            )
            // Speedometer 4.
            0x18 -> copy(
                engineLoad = u8(2) ?: engineLoad,
                intakeTemp = u8(7) ?: intakeTemp,
                engineTemp = u8(8) ?: engineTemp,
                batteryVoltage = u8(11) ?: batteryVoltage,
                engineRunTime = be(12, 2) ?: engineRunTime,
            )
            else -> this
        }
    }
}

/** True once any vehicle-health field has arrived (5A 10 RPM, 5A 11, 5A 18, 5A 19 instant economy). */
val DisplayTelemetry.hasHealth: Boolean
    get() = listOf(rpm, batteryVoltage, engineTemp, instantEconomy, serviceReminder, milCode, turnIndicators).any { it != null }

/** Scooter button presses carried in 5A 10 [12] (TelephonyUtils.handleCallAcceptRejectAction). */
enum class CallButton(val code: Int) {
    ACCEPT(1), REJECT(2), REJECT_WITH_SMS(3), VOICE_ASSISTANT(4);

    companion object {
        /** 64 (ignition change) and 128 (vehicle off) are flags in the same byte; the action is in the low bits. */
        fun from(switchStatus: Int?): CallButton? {
            val action = (switchStatus ?: return null) and 0x3F
            return entries.firstOrNull { it.code == action }
        }
    }
}

/**
 * Music buttons on the display: `5A 6B <command>` (older Ntorq U716 / U577, Raider, U388). One frame per press.
 * NtorqClusterDataReceiver forwards DID 0x6B to BluetoothUtil.processMusicControls, which reads byte 2.
 */
enum class MusicCommand(val code: Int) {
    PLAY(0), PAUSE(1), TOGGLE(2), NEXT(3), PREVIOUS(4), VOLUME_UP(5), VOLUME_DOWN(6);

    companion object {
        fun from(frame: ByteArray): MusicCommand? {
            if (frame.size < 3 || frame[0] != 0x5A.toByte() || frame[1] != 0x6B.toByte()) return null
            val code = frame[2].toInt() and 0xFF
            return entries.firstOrNull { it.code == code }
        }
    }
}

/**
 * Display answer to a calibration frame, `5A 37` (JupiterCalibrationResponse / NtorqCalibrationResponse, 1-based
 * positions there): command [2], calibration id [3], data length [4], data [5..8], checksum [9].
 */
data class CalibrationReply(val command: Int, val id: Int, val length: Int, val data: List<Int>) {
    companion object {
        fun from(frame: ByteArray): CalibrationReply? {
            if (frame.size < 10 || frame[0] != 0x5A.toByte() || frame[1] != 0x37.toByte()) return null
            fun u(i: Int) = frame[i].toInt() and 0xFF
            return CalibrationReply(u(2), u(3), u(4), (5..8).map(::u))
        }
    }
}
