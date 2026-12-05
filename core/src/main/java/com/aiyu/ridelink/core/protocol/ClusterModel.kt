package com.aiyu.ridelink.core.protocol

/**
 * Which stock code path builds frames for a model (see PROTOCOL.md, "Bike families").
 * SMARTXONNECT is the original Ntorq SmartXonnect LCD (stock legacy app, vehicle type 9 "nTorq251", themes such as
 * Race XP "Racing 2.0" and Marvel): its own nav control and status layouts in TVSMMapActivity and
 * N109U347N251DataSenderToCluster.
 */
enum class ClusterFamily { NTORQ, JUPITER, SMARTXONNECT, N360, APACHE, RONIN, IQUBE, SPP }

/** Product line, for grouping the model picker. Families cut across it (a Jupiter can run the Ntorq 2025+ protocol). */
enum class Series { NTORQ, RAIDER, RONIN, APACHE, JUPITER, IQUBE }

/**
 * What a display can show or report (development/docs/vehicles/FEATURES.md). Defaults come from the family; a few
 * models override them. Every frame and screen that needs one of these checks it, so a rider never sees a feature
 * their display cannot show.
 */
data class Capabilities(
    val music: Boolean,
    /** Weather + AQI screen (`5B 5D` after the `5B 4C 00 78` switch). */
    val weather: Boolean,
    /** Place name `5B 5C`. */
    val location: Boolean,
    /** Chat counts `5B 9C`. */
    val socialCounts: Boolean,
    /** SMS sender `5B 53`. */
    val smsSender: Boolean,
    /** False for EVs: no fuel tile, fuel log, refuel detection or low-fuel prompt. */
    val fuel: Boolean = true,
    /** EV battery percent and distance to empty. */
    val battery: Boolean = false,
    val gear: Boolean = false,
    val rideMode: Boolean = false,
    val leanAngle: Boolean = false,
    val lapTimer: Boolean = false,
    /** Birthday / purchase-day greeting `5A 7E`. */
    val birthday: Boolean = false,
    /** Find-my-vehicle flag in the status frame (Jupiter U279 only). */
    val findMe: Boolean = false,
    /** Follow-me headlamp timer `5B 73 0A 12` (ClusterProtocol.followMeHeadlamp). */
    val headlampTimer: Boolean = false,
)

/**
 * Turn types, named after the Mappls TurnTypeConstants the stock tables are keyed on.
 * Roundabout exits are Mappls 65..71, the angle travelled round in 45 degree steps (TVSMMapActivity.getManeuverID:
 * up to 45 -> 65 ... over 270 -> 71); [ROUNDABOUT] (68, 180 degrees) is straight across. Named for India's
 * clockwise roundabouts: 90 degrees round is the left exit.
 */
enum class Maneuver(val mappls: Int) {
    LEFT(0), SHARP_LEFT(1), SLIGHT_LEFT(2),
    RIGHT(3), SHARP_RIGHT(4), SLIGHT_RIGHT(5),
    U_TURN(6), STRAIGHT(7), DESTINATION(8),
    FORK_LEFT(15), FORK_RIGHT(16), ROUNDABOUT(68),
    ROUNDABOUT_SHARP_LEFT(65), ROUNDABOUT_LEFT(66), ROUNDABOUT_SLIGHT_LEFT(67),
    ROUNDABOUT_SLIGHT_RIGHT(69), ROUNDABOUT_RIGHT(70), ROUNDABOUT_SHARP_RIGHT(71);

    val isRoundabout: Boolean get() = mappls in 65..71
}

/** Weather groups RideLink can tell apart; the display picks the icon from them. */
enum class WeatherKind { CLEAR, CLEAR_NIGHT, CLOUDY, FOG, RAIN, SNOW, THUNDERSTORM, HAIL;

    companion object {
        /** WMO weather interpretation code, as returned by Open-Meteo `weather_code`. */
        fun fromWmo(code: Int, isDay: Boolean): WeatherKind = when (code) {
            0, 1 -> if (isDay) CLEAR else CLEAR_NIGHT
            2, 3 -> CLOUDY
            45, 48 -> FOG
            in 51..67, in 80..82 -> RAIN
            in 71..77, 85, 86 -> SNOW
            96, 99 -> HAIL
            95 -> THUNDERSTORM
            else -> CLOUDY
        }
    }
}

/**
 * Supported scooters. [vehicleId] is the TVS account VehicleId. [txXor] / [rxXor] are the [FrameCrypto] keys for
 * frames sent to / received from the display, null when the display uses plain frames (stock
 * BleEngine.writeCharacteristicToCentral and its receive switch, INVENTORY.md section 5).
 */
enum class ClusterModel(
    val vehicleId: Int,
    val family: ClusterFamily,
    val txXor: Int? = null,
    val rxXor: Int? = null,
    /** Account theme; with [vehicleId] it picks the model (BikeVariantsComponentImplement.getBikeType). */
    val theme: Int = 0,
    /** [vehicleId] is in the EV account numbering (BluetoothConstants.VEHICLE_TYPE_*), which collides with the ICE one. */
    val ev: Boolean = false,
    /** MTU to request after connecting, null = do not ask (stock U368HelperService). INVENTORY.md section 4. */
    val mtu: Int? = ClusterProtocol.MTU,
) {
    NTORQ_SMARTXONNECT(9, ClusterFamily.SMARTXONNECT),
    NTORQ_U716(34, ClusterFamily.NTORQ, txXor = 0xEB),
    NTORQ_U577_BASE(37, ClusterFamily.NTORQ),
    NTORQ_U577_PREMIUM(38, ClusterFamily.NTORQ, txXor = 0xEA, rxXor = 0xEA),
    NTORQ_U812(39, ClusterFamily.JUPITER),
    NTORQ_N251(43, ClusterFamily.JUPITER),
    NTORQ_U458(44, ClusterFamily.JUPITER),
    NTORQ_U377(45, ClusterFamily.JUPITER),

    /** First-generation Ntorq 125 with a classic Bluetooth cluster (vehicle 8 `N251Spp`): ASCII lines, [SppProtocol]. */
    NTORQ_SPP(8, ClusterFamily.SPP, mtu = null),

    /** Raider 125 (RAIDER.md). Frame XOR depends on the firmware date in the BLE name, see [FrameCrypto.encode]. */
    RAIDER(29, ClusterFamily.N360, mtu = 137),

    /**
     * Apache (APACHE.md). RR310 / RTR 310 run the legacy U399 / U400 senders (MTU 141); the others the unified
     * ApacheBleService. Keys: BleEngine.writeCharacteristicToCentral / receive switch, legacy writeData methods.
     */
    APACHE_RR310(23, ClusterFamily.APACHE, txXor = 0xEA, rxXor = 0xEA, mtu = 141),
    APACHE_RTR310(33, ClusterFamily.APACHE, txXor = 0xEA, rxXor = 0xEA, mtu = 141),
    APACHE_U449(31, ClusterFamily.APACHE, txXor = 0xEB, rxXor = 0xEB),
    APACHE_U469(32, ClusterFamily.APACHE, txXor = 0xEB, rxXor = 0xEB),
    APACHE_U796(35, ClusterFamily.APACHE, txXor = 0xEA, rxXor = 0xEA),
    APACHE_U797(36, ClusterFamily.APACHE, txXor = 0xEA, rxXor = 0xEA),
    APACHE_N597(42, ClusterFamily.APACHE, txXor = 0xEA),

    /**
     * Apache RTR 160 4V TFT (vehicle 27, `APACHE160`): legacy U324HelperService -> U507SendDataToCluster on the new
     * service UUID, every frame XOR 0xEB (U368EncryptDecryptDataUtils), no MTU request. Issue #79: a rider on a 0xEA
     * entry saw every text XOR 0x01. shortcut: the old-UUID U507 (N112 classes, plain frames) is not covered; add a
     * plain entry if a rider log shows one.
     */
    APACHE_U507(27, ClusterFamily.APACHE, txXor = 0xEB, rxXor = 0xEB, mtu = null),

    /** Ronin (RONIN.md): legacy U368 stack only, every frame XOR 0xEB, no MTU request. */
    RONIN(25, ClusterFamily.RONIN, txXor = 0xEB, rxXor = 0xEB, mtu = null),

    /**
     * Jupiter and Zest (JUPITER_ZEST.md): the unified Jupiter protocol of the 2025+ Ntorq, plain frames. U408 / U532 are
     * the older SmartXonnect Jupiter on the Ntorq SmartXonnect sender. U566 asks for MTU 515 in stock.
     */
    JUPITER_U279(22, ClusterFamily.JUPITER, theme = 3),
    JUPITER_U566(22, ClusterFamily.JUPITER, theme = 2, mtu = 515),
    JUPITER_U745(22, ClusterFamily.JUPITER, theme = 4),
    ZEST_U714(40, ClusterFamily.JUPITER),
    JUPITER_U408(22, ClusterFamily.SMARTXONNECT, theme = 0),
    JUPITER_U532(22, ClusterFamily.SMARTXONNECT, theme = 1),

    /**
     * iQube (EV.md), EV account ids. One entry per status-frame tail and key group (BlePacketsProvider.sendIQubeMobileData,
     * BleEngine.writeCharacteristicToCentral): U347 also covers U347 UG / UG plus / gen 3 and U702; U829 covers U759 and
     * U829 A / B; U546 covers U546 V1; U467 plus covers U467 UG, U467S gen 3, U467 plus UG and U710S. U467 helpers ask
     * for MTU 141. U388 and TVS X are not here: they need the TVS account's access-control answer.
     */
    IQUBE_U347(7, ClusterFamily.IQUBE, ev = true),
    IQUBE_U829(52, ClusterFamily.IQUBE, ev = true),
    IQUBE_U546(17, ClusterFamily.IQUBE, ev = true, mtu = 141),
    IQUBE_U467(8, ClusterFamily.IQUBE, txXor = 0xEB, ev = true, mtu = 141),
    IQUBE_U467_PLUS(10, ClusterFamily.IQUBE, txXor = 0xEB, ev = true, mtu = 141);

    /** Mappls turn id to cluster arrow id, per BleNavigationDataSourceImp. */
    fun pictogram(m: Maneuver): Int = when (this) {
        RAIDER -> RAIDER_TABLE[m.mappls] ?: 0
        // getNewPictogramMappingBasedOnClusterVersion returns the Mappls id unchanged for U279, U745 and Zest.
        // iQube: byteArrayForNavigation with the raw id, so it is unchanged too.
        JUPITER_U279, JUPITER_U745, ZEST_U714, IQUBE_U347, IQUBE_U829, IQUBE_U546, IQUBE_U467, IQUBE_U467_PLUS -> m.mappls
        // U566 with cluster software > 7 takes the U577 premium table (sendNavigationDataToCluster); the older branch
        // switches on another id space, so the newer mapping is used for every U566.
        JUPITER_U566 -> NTORQ_U577_PREMIUM.pictogram(m)
        // TVS short-instruction codes (en_tvs_short_instuctions.json), as U368sendNavigationData sends them.
        RONIN -> RONIN_TABLE[m] ?: m.mappls
        // The U577 tables have no roundabout exits; they get the plain roundabout arrow.
        NTORQ_U577_BASE -> BASE_U577[m.mappls] ?: BASE_U577[Maneuver.ROUNDABOUT.mappls].takeIf { m.isRoundabout } ?: 5
        // Stock app parses the premium table value as hex: "10" becomes 0x10.
        NTORQ_U577_PREMIUM -> (PREMIUM_U577[m.mappls] ?: PREMIUM_U577[Maneuver.ROUNDABOUT.mappls].takeIf { m.isRoundabout } ?: 64)
            .toString().toInt(16)
        // Apache: BleNavigationDataSourceImp.getIceClusterPictogramId, the U812 table except the U-turn (6 -> 9).
        else -> if (family == ClusterFamily.APACHE && m == Maneuver.U_TURN) 9
        // U716 is not in any stock nav table; it falls back to the U812 one. The SmartXonnect LCD (2026 Race XP) draws
        // this table too: on the rider's display 0, 1 and 2 drew the left arrows, 7 a keep-left arrow and 3, 4, 5, 15,
        // 16, 41, 72 (the raw codes stock's legacy screen sends) drew nothing (2026-11-06).
        else NEW_NTORQ[m.mappls] ?: 0
    }

    /**
     * Weather icon id. 2025+ family: BluetoothUtil.getWeatherIcon (clouds 1, clear 2, thunderstorm 3, snow 4, rain 5,
     * fog 9, night 11, hailstorm 16). Older Ntorq: getWeatherIconForPremium (clouds 1, clear 2, thunderstorm 3,
     * snow 4, rain 5, fog 9, else 0).
     */
    fun weatherIcon(kind: WeatherKind): Int = when (family) {
        ClusterFamily.JUPITER -> when (kind) {
            WeatherKind.CLOUDY -> 1
            WeatherKind.CLEAR -> 2
            WeatherKind.THUNDERSTORM -> 3
            WeatherKind.SNOW -> 4
            WeatherKind.RAIN -> 5
            WeatherKind.FOG -> 9
            WeatherKind.CLEAR_NIGHT -> 11
            WeatherKind.HAIL -> 16
        }
        else -> when (kind) {
            WeatherKind.CLOUDY -> 1
            WeatherKind.CLEAR, WeatherKind.CLEAR_NIGHT -> 2
            WeatherKind.THUNDERSTORM, WeatherKind.HAIL -> 3
            WeatherKind.SNOW -> 4
            WeatherKind.RAIN -> 5
            WeatherKind.FOG -> 9
        }
    }

    /** Family defaults from FEATURES.md, then the per-model exceptions. */
    val capabilities: Capabilities get() = when (family) {
        // TFT 2025+ family: weather, place, music, chat counts. No SMS sender in the unified sender.
        ClusterFamily.JUPITER ->
            Capabilities(music = true, weather = true, location = true, socialCounts = true, smsSender = false, findMe = this == JUPITER_U279,
                headlampTimer = this != JUPITER_U279)
        // Only the U577 premium TFT has the weather and place screens.
        ClusterFamily.NTORQ -> (this == NTORQ_U577_PREMIUM).let {
            Capabilities(music = true, weather = it, location = it, socialCounts = true, smsSender = false)
        }
        // Stock sends no music to the SmartXonnect LCD, where 5B 63 is the second text line, not the artist.
        ClusterFamily.SMARTXONNECT ->
            Capabilities(music = false, weather = false, location = true, socialCounts = true, smsSender = true, birthday = true)
        // TFT Raider; the LCD cluster (5A 11 [9] = 0xE3) gets no weather or music, see ClusterController.raiderLcd.
        ClusterFamily.N360 -> Capabilities(
            music = true, weather = true, location = true, socialCounts = true, smsSender = true, gear = true, birthday = true,
        )
        // Legacy Apache senders have no 5B 9C or music method; the unified ones are unconfirmed.
        ClusterFamily.APACHE -> Capabilities(
            music = false, weather = false, location = true, socialCounts = false, smsSender = false,
            gear = true, rideMode = true, leanAngle = true, lapTimer = true, birthday = true,
        )
        // U368SendDataToCluster has no music, social or weather frames.
        ClusterFamily.RONIN -> Capabilities(
            music = false, weather = false, location = true, socialCounts = false, smsSender = true, gear = true, rideMode = true,
        )
        // SppSendDataToCluster: status, rider name, place, turns, caller and SMS sender only.
        ClusterFamily.SPP -> Capabilities(music = false, weather = false, location = true, socialCounts = false, smsSender = true)
        ClusterFamily.IQUBE -> Capabilities(
            music = false, weather = false, location = false, socialCounts = false, smsSender = false, fuel = false, battery = true,
        )
    }

    /** Weather, AQI and the weather screen. */
    val hasTft: Boolean get() = capabilities.weather

    val hasLocation: Boolean get() = capabilities.location

    val hasMusic: Boolean get() = capabilities.music

    /** Overspeed limit the status frame carries when the alert is off (PROTOCOL.md: 120, Zest 70). */
    val overspeedOff: Int get() = if (this == ZEST_U714) 70 else 120

    val series: Series get() = when {
        name.startsWith("NTORQ_") -> Series.NTORQ
        name.startsWith("RAIDER") -> Series.RAIDER
        name.startsWith("RONIN") -> Series.RONIN
        name.startsWith("APACHE_") -> Series.APACHE
        name.startsWith("IQUBE_") -> Series.IQUBE
        else -> Series.JUPITER
    }

    /**
     * `5A 10` [6] is a fuel percentage, not gauge steps: Ronin (U368DataParser.getFuelLevelPercentage, `& 255`) and
     * RR310 / RTR 310 (U399 / U400DataParser, shown with "%" in U400AlertsUtils.getAlertModelFuel).
     */
    val fuelPercent: Boolean get() = this == RONIN || this == APACHE_RR310 || this == APACHE_RTR310

    /**
     * Bars on this display's fuel gauge, from the TVS owner's manual of the cluster (tvsmotor.com, read 2026-11-29):
     * six on the Ntorq 125 before 2025 (connected and non-connected LCD, Race XP, XT TFT) and the Jupiter 125 TFT;
     * five on the 2025+ Ntorq 125 / Race Edition (2026 manual), the Jupiter DT SXC and the Raider (LCD and TFT);
     * eight on the Apache RTR 160 4V TFT. Every manual lights three bars at half tank, the step the display sends
     * there (a Raider 125 sent 3 and lit 3 segments, issue #19). The 2026 Ntorq 125 Race XP on vehicle code 9 has the
     * same 5-segment gauge (rider's photo, 3 lit). The rider can override it (Settings.fuelGaugeBars).
     * shortcut: one count per model; vehicle code 9 also covers the pre-2025 SmartXonnect Ntorq (6 bars, pick it in
     * Settings), Zest and the unified Jupiter themes are guessed (6), other Apaches assumed to match the RTR 160 4V TFT (8).
     */
    val fuelGaugeBars: Int get() = when {
        this == RAIDER || this == NTORQ_SMARTXONNECT -> 5
        isNtorq && family == ClusterFamily.JUPITER -> 5
        family == ClusterFamily.APACHE -> 8
        else -> 6
    }

    /**
     * Bars lit on a [bars]-bar gauge for a raw fuel step (DisplayTelemetry.fuelBars): the step, capped at the gauge.
     * A full tank sends 6 (Zest U714: up to 7, `ImageUtils.getFuelDrawable`), so a 5-bar gauge shows 5. A value past a
     * nibble (a Jupiter whole byte with the backlight bits) is not a reading: null.
     */
    fun gaugeBars(step: Int, bars: Int = fuelGaugeBars): Int? = if (step in 0..15) minOf(step, bars) else null

    /**
     * Fuel tank in litres from TVS spec sheets, for the estimated range; null for EVs. The rider can override it.
     * shortcut: one size per product line (RTR 200 4V and RTR 160 4V both 12 l, RR310 / RTR 310 11 l); Settings fixes
     * a variant that differs.
     */
    val tankLitres: Double? get() = when {
        !capabilities.fuel -> null
        series == Series.NTORQ -> 5.8
        this == RAIDER -> 10.0
        this == RONIN -> 14.0
        this == APACHE_RR310 || this == APACHE_RTR310 -> 11.0
        series == Series.APACHE -> 12.0
        this == ZEST_U714 -> 5.0
        else -> 5.1
    }

    /** One of the Ntorq models, the only ones [detect] can recognise from frames (INVENTORY.md section 6). */
    val isNtorq: Boolean get() = series == Series.NTORQ

    companion object {
        /** A model saved by name (DataStore, garage.db, cloud backup); null = Auto for a name a newer app wrote. */
        fun byName(name: String?): ClusterModel? = name?.let { runCatching { valueOf(it) }.getOrNull() }

        /** Used in Auto mode until the display proves it is an older Ntorq. */
        val DEFAULT = NTORQ_U812

        /**
         * The model frames are built for. A non-Ntorq pick always wins: other families send DIDs that look like an
         * Ntorq SmartXonnect or U577 (Apache 5A 16 / 5A 29, Raider 5A 6B). Among Ntorq models a display that proves it
         * is a SmartXonnect LCD wins over the pick: its frames only exist in that protocol, and the 2025+ format leaves
         * its turn arrow blank.
         */
        fun resolve(picked: ClusterModel?, detected: ClusterModel?): ClusterModel =
            if (picked != null && (!picked.isNtorq || picked.family == ClusterFamily.SPP)) picked
            else detected?.takeIf { it.family == ClusterFamily.SMARTXONNECT } ?: picked ?: detected ?: DEFAULT

        /**
         * Infers the model from a frame the display notifies; null when the frame proves nothing. Ntorq models only:
         * other families must be picked by hand, see [resolve].
         * - `5A 16` (race stats: best lap, top speed, 0-60) and `5B 42` (the display's own Bluetooth MAC) are parsed
         *   only by the legacy N251ClusterDataReceiver; the 2025+ and U577 frame identifiers know neither. The 2026
         *   Race XP sends both, every second.
         * - Only the older Ntorq displays (U716/U577) send music-control `5A 6B` or Wi-Fi `5A 29` (NtorqFrameIdentifier).
         * shortcut: U716 and U577 base cannot be told apart from frames yet; refine from real captures.
         */
        fun detect(frame: ByteArray): ClusterModel? {
            if (frame.size < 2) return null
            val start = frame[0].toInt() and 0xFF
            val did = frame[1].toInt() and 0xFF
            return when {
                start == 0x5A && did == 0x16 || start == 0x5B && did == 0x42 -> NTORQ_SMARTXONNECT
                start == 0x5A && (did == 0x6B || did == 0x29) -> NTORQ_U577_PREMIUM
                else -> null
            }
        }

        /** getPictogramMappingForNtorqU812, the Mappls ids RideLink produces. */
        private val NEW_NTORQ = mapOf(
            0 to 0, 1 to 1, 2 to 2, 3 to 10, 4 to 11, 5 to 12, 6 to 19, 7 to 57, 8 to 22, 15 to 7, 16 to 17,
            65 to 27, 66 to 28, 67 to 29, 68 to 48, 69 to 31, 70 to 32, 71 to 33,
        )
        /**
         * BleNavigationDataSourceImp.getClusterPictogramMappingForRaider for the Mappls ids RideLink produces. Stock
         * sends 0 for 71 (sharp-right roundabout); 33 is the arrow every other table uses for it.
         */
        private val RAIDER_TABLE = mapOf(
            0 to 0, 1 to 1, 2 to 2, 3 to 10, 4 to 11, 5 to 12, 6 to 9, 7 to 57, 8 to 22, 15 to 2, 16 to 12,
            65 to 27, 66 to 28, 67 to 29, 68 to 48, 69 to 31, 70 to 32, 71 to 33,
        )
        /** Ronin: the TVS short-instruction codes where they differ from the Mappls id; straight is 7 in stock. */
        private val RONIN_TABLE = mapOf(
            Maneuver.SLIGHT_LEFT to 15, Maneuver.SLIGHT_RIGHT to 16, Maneuver.U_TURN to 41, Maneuver.FORK_LEFT to 2,
            Maneuver.FORK_RIGHT to 5,
        )
        private val PREMIUM_U577 = mapOf(0 to 0, 1 to 1, 2 to 2, 3 to 10, 4 to 11, 5 to 12, 6 to 9, 7 to 57, 8 to 22, 15 to 7, 16 to 17, 68 to 48)
        private val BASE_U577 = mapOf(0 to 6, 1 to 12, 2 to 10, 3 to 7, 4 to 13, 5 to 11, 6 to 15, 7 to 5, 8 to 2, 15 to 19, 16 to 20, 68 to 45)
    }
}
