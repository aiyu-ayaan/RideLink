package com.aiyu.ridelink.core.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClusterProtocolTest {
    private fun hex(b: ByteArray) = b.joinToString(" ") { "%02x".format(it) }

    @Test fun riderNameIsPaddedTwentyBytes() {
        assertEquals(
            "5b 52 41 79 61 61 6e 00 00 00 00 00 00 00 00 00 00 00 00 ff",
            hex(ClusterProtocol.riderName("Ayaan")),
        )
    }

    @Test fun textReplacesSymbolsAndTruncates() {
        val f = ClusterProtocol.text(ClusterProtocol.DID_TEXT_LINE_1, "Hi! this is way too long")
        assertEquals(20, f.size)
        assertEquals("HiX this is way t", String(f, 2, 17))
    }

    @Test fun plainTextTurnsPunctuationIntoSpaces() {
        assertEquals("WhatsApp Mom", ClusterProtocol.plainText("WhatsApp: Mom"))
        assertEquals("Hi where are you", ClusterProtocol.plainText("Hi, where are you?? 😀"))
    }

    @Test fun callerStripsCountryCode() {
        assertEquals("9876543210", String(ClusterProtocol.caller("+919876543210"), 2, 10))
    }

    private val status = ClusterProtocol.PhoneStatus(
        batteryPercent = 85, signalLevel = 3, networkType = 4,
        hour12 = 9, minute = 5, second = 7, isPm = true, day = 4, month = 11, year = 2026,
        temperatureC = 30,
    )

    @Test fun jupiterFamilyStatusFrame() {
        assertEquals(
            "5b 4a 35 78 46 00 09 05 07 01 00 04 04 0b 1a 00 00 00 00 ff",
            hex(ClusterProtocol.status(ClusterModel.NTORQ_U812, status)),
        )
    }

    @Test fun ntorqFamilyStatusFrame() {
        assertEquals(
            "5b 4a 35 ff 1e 00 09 05 07 00 00 04 04 0b 1a 00 00 00 ff ff",
            hex(ClusterProtocol.status(ClusterModel.NTORQ_U577_PREMIUM, status)),
        )
    }

    @Test fun navigationFrames() {
        val (text, control) = ClusterProtocol.navigation(
            ClusterModel.NTORQ_U812,
            ClusterProtocol.NavStep(300, 600, 70_000, Maneuver.RIGHT, "Turn right"),
        )
        assertEquals("5b 4f 54 75 72 6e 20 72 69 67 68 74 00 00 00 00 00 00 00 ff", hex(text))
        assertEquals("5a 4e 01 2c 00 0a 01 11 70 0a 01 00 00 00 00 00 00 00 00 ff", hex(control))
    }

    /** Maps gives the street; the display gets the direction in words, like the stock Mappls short text. */
    @Test fun navTextIsTheDirectionNotTheStreet() {
        val (text, control) = ClusterProtocol.navigation(
            ClusterModel.NTORQ_U458,
            ClusterProtocol.NavStep(250, 180, 1_800, Maneuver.SHARP_LEFT, "Mohan Khoper Rd"),
        )
        assertEquals("Sharp left", String(text, 2, 10, Charsets.UTF_8))
        assertEquals(0, text[12].toInt())
        assertEquals(1, control[10].toInt())
        Maneuver.entries.forEach { assertTrue(it.name, ClusterProtocol.directionText(it).length <= 17) }
    }

    @Test fun premiumPictogramUsesHexQuirk() {
        assertEquals(0x10, ClusterModel.NTORQ_U577_PREMIUM.pictogram(Maneuver.RIGHT))
        assertEquals(0x57, ClusterModel.NTORQ_U577_PREMIUM.pictogram(Maneuver.STRAIGHT))
    }

    @Test fun detectsOlderNtorqFromMusicOrWifiFrames() {
        assertEquals(ClusterModel.NTORQ_U577_PREMIUM, ClusterModel.detect(byteArrayOf(0x5A, 0x6B, 1)))
        assertEquals(ClusterModel.NTORQ_U577_PREMIUM, ClusterModel.detect(byteArrayOf(0x5A, 0x29, 1)))
        assertEquals(null, ClusterModel.detect(byteArrayOf(0x5A, 0x10, 1)))
        assertEquals(null, ClusterModel.detect(byteArrayOf(0x5A)))
    }

    /** BluetoothUtil.encryptData: U716 frames go out with bytes 2..18 XORed with 0xEB; start, DID and FF stay plain. */
    @Test fun u716StatusFrameIsXoredWithEb() {
        val plain = ClusterProtocol.status(ClusterModel.NTORQ_U716, status)
        assertEquals("5b 4a 35 ff 1e 00 09 05 07 00 00 04 04 0b 1a 00 00 00 ff ff", hex(plain))
        assertEquals("5b 4a de 14 f5 eb e2 ee ec eb eb ef ef e0 f1 eb eb eb 14 ff", hex(FrameCrypto.xor(plain, ClusterModel.NTORQ_U716.txXor)))
        assertNull(ClusterModel.NTORQ_U716.rxXor)
    }

    /** encryptDataU577Premium / decryptDataForNtorqU577: 0xEA both ways, and XOR undoes itself. */
    @Test fun u577PremiumNavFrameIsXoredWithEa() {
        val (_, control) = ClusterProtocol.navigation(
            ClusterModel.NTORQ_U577_PREMIUM,
            ClusterProtocol.NavStep(300, 600, 70_000, Maneuver.RIGHT, "Turn right"),
        )
        val wire = FrameCrypto.xor(control, ClusterModel.NTORQ_U577_PREMIUM.txXor)
        assertEquals("5a 4e 01 2c 00 0a 01 11 70 10 01 00 00 00 00 00 00 00 00 ff", hex(control))
        assertEquals("5a 4e eb c6 ea e0 eb fb 9a fa eb ea ea ea ea ea ea ea ea ff", hex(wire))
        assertEquals(hex(control), hex(FrameCrypto.xor(wire, ClusterModel.NTORQ_U577_PREMIUM.rxXor)))
    }

    @Test fun plainModelsAndShortFramesAreNotXored() {
        ClusterModel.entries.filter { it.isNtorq && it != ClusterModel.NTORQ_U716 && it != ClusterModel.NTORQ_U577_PREMIUM }.forEach {
            assertNull(it.name, it.txXor)
            assertNull(it.name, it.rxXor)
        }
        val short = byteArrayOf(0x5A, 0x29, 1)
        assertTrue(short === FrameCrypto.xor(short, 0xEA))
    }

    /** The XOR never touches the start byte or DID, so detection works on still-encrypted frames. */
    @Test fun detectIgnoresXor() {
        val wifi = byteArrayOf(0x5A, 0x29, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0xFF.toByte())
        val wire = FrameCrypto.xor(wifi, 0xEA)
        assertEquals("5a 29 eb ea ea ea ea ea ea ea ea ea ea ea ea ea ea ea ea ff", hex(wire))
        assertEquals(ClusterModel.detect(wifi), ClusterModel.detect(wire))
    }

    @Test fun speedFromSpeedometerFrame() {
        // ParsingMeta(start = 3) is 1-based: speed is index 2, odometer starts at index 3.
        assertEquals(62, ClusterProtocol.speedKmh(byteArrayOf(0x5A, 0x10, 62, 0, 0x30, 0x39)))
        assertEquals(200, ClusterProtocol.speedKmh(byteArrayOf(0x5A, 0x10, 200.toByte(), 0)))
        assertEquals(null, ClusterProtocol.speedKmh(byteArrayOf(0x5A, 0x11, 62, 0)))
        assertEquals(null, ClusterProtocol.speedKmh(byteArrayOf(0x5A, 0x10)))
    }

    @Test fun socialCountsFrame() {
        // WA 5 msgs / 2 chats -> 0b00101_010 = 0x2a; FB 3 -> 0x33; IG 9.
        assertEquals(
            "5b 9c 2a 33 09 00 00 00 00 00 00 00 00 00 00 00 00 00 a2 ff",
            hex(ClusterProtocol.socialCounts(ClusterProtocol.SocialCounts(5, 2, 3, 9))),
        )
    }

    @Test fun callerNumberIsDigitsOnly() {
        assertEquals("9876543210", String(ClusterProtocol.caller("(987) 654-3210"), 2, 10, Charsets.US_ASCII))
        assertEquals("9876543210", String(ClusterProtocol.caller("+91 98765 43210"), 2, 10, Charsets.US_ASCII))
        assertEquals("9876543210", String(ClusterProtocol.caller("\u202A(987) 654-3210\u202C"), 2, 10, Charsets.US_ASCII))
        assertEquals("Mom", String(ClusterProtocol.caller("Mom"), 2, 3, Charsets.US_ASCII))
    }

    @Test fun checksumMatchesStockAddChecksum() {
        // 5B 9C 2A 33 09: sum = 0x5b+0x9c+0x2a+0x33+0x09 = 0x15d; 255 - (0x15d % 256) = 255 - 0x5d = 0xa2.
        val f = ClusterProtocol.socialCounts(ClusterProtocol.SocialCounts(5, 2, 3, 9))
        assertEquals(0xa2, f[18].toInt() and 0xFF)
        assertEquals(0xff, f[19].toInt() and 0xFF)
        // A 17-character title loses its last character to the checksum, as on the stock app.
        assertEquals("ABCDEFGHIJKLMNOP", String(ClusterProtocol.song("ABCDEFGHIJKLMNOPQ"), 2, 16, Charsets.US_ASCII))
    }

    @Test fun socialCountsClampToBitFields() {
        // WA msgs cap at 31, chats at 7 -> 0xff; FB caps at 15 -> 0xff; IG caps at 255.
        assertEquals(
            "5b 9c ff ff ff 00 00 00 00 00 00 00 00 00 00 00 00 00 0b ff",
            hex(ClusterProtocol.socialCounts(ClusterProtocol.SocialCounts(40, 9, 20, 300))),
        )
    }

    @Test fun screenSwitchFrame() {
        assertEquals(
            "5b 4c 00 78 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff",
            hex(ClusterProtocol.screen(ClusterProtocol.Screen.WEATHER)),
        )
        assertEquals(0x00, ClusterProtocol.screen(ClusterProtocol.Screen.DEFAULT)[3].toInt())
    }

    @Test fun weatherFrameIsSpacePadded() {
        val w = ClusterProtocol.Weather(WeatherKind.RAIN, temperatureC = 24, aqi = 312, rainPercent = 80, description = "Rain")
        // icon 5, AQI 312 = 01 38, rain 80 = 0x50, "Rain" + 9 spaces.
        assertEquals(
            "5b 5d 05 01 38 50 52 61 69 6e 20 20 20 20 20 20 20 20 20 ff",
            hex(ClusterProtocol.weather(ClusterModel.NTORQ_U812, w)),
        )
    }

    @Test fun weatherFrameClampsAndTruncates() {
        val w = ClusterProtocol.Weather(WeatherKind.THUNDERSTORM, 30, aqi = 70_000, rainPercent = 140, description = "Thunderstorms nearby")
        val f = ClusterProtocol.weather(ClusterModel.NTORQ_U812, w)
        assertEquals(20, f.size)
        assertEquals("03 ff ff 64", hex(f.copyOfRange(2, 6)))
        assertEquals("Thunderstorms", String(f, 6, 13))
    }

    @Test fun weatherIconsPerFamily() {
        assertEquals(11, ClusterModel.NTORQ_U812.weatherIcon(WeatherKind.CLEAR_NIGHT))
        assertEquals(16, ClusterModel.NTORQ_U812.weatherIcon(WeatherKind.HAIL))
        assertEquals(2, ClusterModel.NTORQ_U577_PREMIUM.weatherIcon(WeatherKind.CLEAR_NIGHT))
        assertEquals(9, ClusterModel.NTORQ_U577_PREMIUM.weatherIcon(WeatherKind.FOG))
    }

    @Test fun wmoCodesMapToKinds() {
        assertEquals(WeatherKind.CLEAR, WeatherKind.fromWmo(0, isDay = true))
        assertEquals(WeatherKind.CLEAR_NIGHT, WeatherKind.fromWmo(1, isDay = false))
        assertEquals(WeatherKind.RAIN, WeatherKind.fromWmo(81, isDay = true))
        assertEquals(WeatherKind.SNOW, WeatherKind.fromWmo(73, isDay = true))
        assertEquals(WeatherKind.HAIL, WeatherKind.fromWmo(99, isDay = true))
        assertEquals(WeatherKind.FOG, WeatherKind.fromWmo(45, isDay = false))
    }

    @Test fun locationFrame() {
        assertEquals(
            "5b 5c 49 6e 64 69 72 61 6e 61 67 61 72 00 00 00 00 00 00 ff",
            hex(ClusterProtocol.location("Indiranagar")),
        )
    }

    @Test fun locationKeepsUtf8CharactersWhole() {
        // 9 two-byte characters = 18 bytes; only 8 (16 bytes) fit in 17.
        val f = ClusterProtocol.location("ééééééééé")
        assertEquals("éééééééé", String(f, 2, 16, Charsets.UTF_8))
        assertEquals(0, f[18].toInt())
    }

    private val music = ClusterProtocol.Music(
        "Kesariya", "Arijit Singh", ClusterProtocol.PlayState.PAUSED,
        positionMs = 83_000, durationMs = 268_000, volumePercent = 60,
    )

    @Test fun songAndArtistAreTextFrames() {
        assertEquals("5b 62 4b 65 73 61 72 69 79 61 00 00 00 00 00 00 00 00 09 ff", hex(ClusterProtocol.song(music.title)))
        assertEquals("5b 63 41 72 69 6a 69 74 20 53 69 6e 67 68 00 00 00 00 c5 ff", hex(ClusterProtocol.artist(music.artist)))
    }

    @Test fun genericPlayStateFrame() {
        assertEquals(
            "5b 60 00 01 00 00 00 3c 00 00 00 00 00 00 00 00 00 00 07 ff",
            hex(ClusterProtocol.playState(ClusterModel.NTORQ_U812, music)),
        )
        val stopped = ClusterProtocol.playState(ClusterModel.NTORQ_U812, music.copy(state = ClusterProtocol.PlayState.STOPPED))
        assertEquals(4, stopped[3].toInt())
        assertEquals(0, ClusterProtocol.playState(ClusterModel.NTORQ_U812, music.copy(state = ClusterProtocol.PlayState.PLAYING))[3].toInt())
    }

    @Test fun u577PlayStateCarriesProgress() {
        // 83 s = 1:23, 268 s = 4:28, volume 60 = 0x3c.
        assertEquals(
            "5b 60 00 01 01 01 17 3c 00 00 00 00 04 1c 00 00 00 00 ce ff",
            hex(ClusterProtocol.playState(ClusterModel.NTORQ_U577_PREMIUM, music)),
        )
        val stopped = ClusterProtocol.playState(ClusterModel.NTORQ_U577_BASE, music.copy(state = ClusterProtocol.PlayState.STOPPED))
        assertEquals(254, stopped[3].toInt() and 0xFF)
    }

    @Test fun overspeedAndMissedCallsInStatus() {
        val alert = status.copy(overSpeedKmh = 80, missedCalls = 3)
        // Jupiter family: limit in byte 3; missed calls in byte 10 (stock always sends 0 there, RideLink the count).
        val jupiter = ClusterProtocol.status(ClusterModel.NTORQ_U812, alert)
        assertEquals(80, jupiter[3].toInt())
        assertEquals(3, jupiter[10].toInt())
        // Older Ntorq: limit in byte 3 (0xFF = off), missed calls in byte 10.
        val ntorq = ClusterProtocol.status(ClusterModel.NTORQ_U577_PREMIUM, alert)
        assertEquals(80, ntorq[3].toInt())
        assertEquals(3, ntorq[10].toInt())
        assertEquals(0xFF, ClusterProtocol.status(ClusterModel.NTORQ_U577_PREMIUM, status)[3].toInt() and 0xFF)
    }

    @Test fun customTextLines() {
        assertEquals("5b 4c 52 69 64 65 20 73 61 66 65 00 00 00 00 00 00 00 00 ff", hex(ClusterProtocol.customLine1("Ride safe")))
        assertEquals("5b 63 4b 41 31 32 41 42 31 32 33 34 00 00 00 00 00 00 00 ff", hex(ClusterProtocol.customLine2("KA12AB1234")))
        // Never starts with 00, so it cannot be mistaken for the 5B 4C 00 <id> screen switch.
        assertEquals(0x4B, ClusterProtocol.customLine1("Kesari@").let { it[2].toInt() })
    }

    /** N109U347N251DataSenderToCluster.sendMobileData for the Race XP theme: temp 0, byte 3 = 2, network type 0. */
    @Test fun smartXonnectStatusFrame() {
        assertEquals(
            "5b 4a 35 78 00 02 09 05 07 01 00 00 04 0b 1a 00 00 00 00 ff",
            hex(ClusterProtocol.status(ClusterModel.NTORQ_SMARTXONNECT, status)),
        )
    }

    /** TVSMMapActivity.N251N109U347sendNavigationData: control first (byte 11 = 1, stage in byte 14), then text. */
    @Test fun smartXonnectNavigationFrames() {
        val frames = ClusterProtocol.navigation(
            ClusterModel.NTORQ_SMARTXONNECT,
            ClusterProtocol.NavStep(310, 600, 3_300, Maneuver.LEFT, "Mohan Khoper Rd"),
        )
        assertEquals(2, frames.size)
        assertEquals("5a 4e 01 2c 00 0a 00 0c e4 00 01 01 00 00 01 00 00 00 00 ff", hex(frames[0]))
        assertEquals("5b 4f 54 75 72 6e 20 6c 65 66 74 00 00 00 00 00 00 00 00 ff", hex(frames[1]))
        assertEquals(100L, ClusterProtocol.navGapMs(ClusterModel.NTORQ_SMARTXONNECT))
        assertEquals(2_200L, ClusterProtocol.navResendMs(ClusterModel.NTORQ_SMARTXONNECT))
    }

    /** While Maps reroutes, the display shows "Rerouting" (SmartXonnect: stage 0, text only) instead of the old turn. */
    @Test fun reroutingFrames() {
        val step = ClusterProtocol.NavStep(0, 600, 3_300, Maneuver.STRAIGHT, ClusterProtocol.REROUTING, rerouting = true)
        val (text, control) = ClusterProtocol.navigation(ClusterModel.NTORQ_U812, step)
        assertEquals("5b 4f 52 65 72 6f 75 74 69 6e 67 00 00 00 00 00 00 00 00 ff", hex(text))
        assertEquals(ClusterModel.NTORQ_U812.pictogram(Maneuver.STRAIGHT), control[9].toInt() and 0xFF)
        val sx = ClusterProtocol.navigation(ClusterModel.NTORQ_SMARTXONNECT, step)
        assertEquals(0, sx[0][14].toInt())
        assertEquals(72, sx[0][9].toInt())
        assertEquals("5b 4f 52 65 72 6f 75 74 69 6e 67 00 00 00 00 00 00 00 00 ff", hex(sx[1]))
    }

    @Test fun smartXonnectStageFollowsDistance() {
        fun nav(m: Maneuver, d: Int, stopped: Boolean = false) = ClusterProtocol.navigation(
            ClusterModel.NTORQ_SMARTXONNECT, ClusterProtocol.NavStep(d, 120, 2_000, m, "", stopped),
        )
        fun stage(f: List<ByteArray>) = f[0][14].toInt()
        fun code(f: List<ByteArray>) = f[0][9].toInt() and 0xFF
        fun text(f: List<ByteArray>) = String(f[1], 2, 17, Charsets.UTF_8).trimEnd('\u0000')

        // Chevron stages only at the junction (distance 0); with a distance in the frame the LCD flickered (issue #5).
        assertEquals(1, stage(nav(Maneuver.SHARP_LEFT, 50)))
        assertEquals(1, code(nav(Maneuver.SHARP_LEFT, 50)))
        assertEquals(1, stage(nav(Maneuver.RIGHT, 40)))
        assertEquals(3, stage(nav(Maneuver.SHARP_LEFT, 0)))
        assertEquals(4, stage(nav(Maneuver.RIGHT, 0)))
        assertEquals(1, stage(nav(Maneuver.U_TURN, 30)))
        assertEquals(19, code(nav(Maneuver.U_TURN, 30)))
        // Right family uses the 2025+ arrow ids: the raw 3 / 4 / 5 drew nothing on the rider's Race XP.
        assertEquals(10, code(nav(Maneuver.RIGHT, 300)))
        assertEquals(11, code(nav(Maneuver.SHARP_RIGHT, 300)))
        assertEquals(1, stage(nav(Maneuver.SLIGHT_RIGHT, 600)))
        assertEquals(12, code(nav(Maneuver.SLIGHT_RIGHT, 600)))
        assertEquals(17, code(nav(Maneuver.FORK_RIGHT, 600)))
        assertEquals(7, code(nav(Maneuver.FORK_LEFT, 600)))
        assertEquals(22, code(nav(Maneuver.DESTINATION, 600)))
        assertEquals(48, code(nav(Maneuver.ROUNDABOUT, 600)))
        assertEquals(28, code(nav(Maneuver.ROUNDABOUT_LEFT, 600)))
        assertEquals(32, code(nav(Maneuver.ROUNDABOUT_RIGHT, 600)))
        // A turn over 1 km away and plain straight both show "keep straight" (arrow 57, stage 5); 7 is keep-left.
        nav(Maneuver.RIGHT, 1_500).let { assertEquals(5, stage(it)); assertEquals(57, code(it)); assertEquals("STAY SAME RD", text(it)) }
        nav(Maneuver.STRAIGHT, 200).let { assertEquals(5, stage(it)); assertEquals(57, code(it)) }
        // Arrived: distance 0, stage 8. A cancelled route sends nothing, like stock.
        nav(Maneuver.DESTINATION, 20, stopped = true).let {
            assertEquals(8, stage(it)); assertEquals(0, it[0][2].toInt()); assertEquals(0, it[0][3].toInt()); assertEquals("You Arrived", text(it))
        }
        assertTrue(nav(Maneuver.LEFT, 200, stopped = true).isEmpty())
        // A 0 m straight step shows the route left, not a blank distance (2000 m here).
        nav(Maneuver.STRAIGHT, 0).let { assertEquals(2_000, ((it[0][2].toInt() and 0xFF) shl 8) or (it[0][3].toInt() and 0xFF)) }
    }

    @Test fun smartXonnectDistanceIsRoundedLikeStock() {
        assertEquals(10, ClusterProtocol.smartXonnectDistance(12))
        assertEquals(25, ClusterProtocol.smartXonnectDistance(23))
        assertEquals(100, ClusterProtocol.smartXonnectDistance(120))
        assertEquals(150, ClusterProtocol.smartXonnectDistance(130))
    }

    /** Frames from the rider's 2026 Race XP log: race stats 5A 16 and the display MAC 5B 42. */
    @Test fun detectsSmartXonnectFromRaceStatsOrMacFrame() {
        fun bytes(h: String) = h.split(" ").map { it.toInt(16).toByte() }.toByteArray()
        assertEquals(ClusterModel.NTORQ_SMARTXONNECT, ClusterModel.detect(bytes("5a 16 00 00 00 00 07 17 1e 00 45 00 00 42 96 23 00 00 00 ff")))
        assertEquals(ClusterModel.NTORQ_SMARTXONNECT, ClusterModel.detect(bytes("5b 42 00 00 00 00 00 00 a4 b0 f5 3a 2b b8 00 00 00 00 00 ff")))
        assertNull(ClusterModel.detect(bytes("5a 10 00 00 07 f5 05 00 00 00 09 69 00 00 00 00 00 00 00 ff")))
        assertEquals(false, ClusterModel.NTORQ_SMARTXONNECT.hasMusic)
        assertEquals(true, ClusterModel.NTORQ_SMARTXONNECT.hasLocation)
    }

    /** sendMobileDataNotificationAndAlert(getWhatsappByte(), getFBByte(), getInstaByte(), 0, 0, 0): no checksum. */
    @Test fun smartXonnectSocialFrame() {
        assertEquals(
            "5b 9c 28 30 09 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff",
            hex(ClusterProtocol.socialCounts(ClusterModel.NTORQ_SMARTXONNECT, ClusterProtocol.SocialCounts(5, 2, 3, 9))),
        )
        // Other families keep the stock checksummed layout.
        assertEquals(
            hex(ClusterProtocol.socialCounts(ClusterProtocol.SocialCounts(5, 2, 3, 9))),
            hex(ClusterProtocol.socialCounts(ClusterModel.NTORQ_U812, ClusterProtocol.SocialCounts(5, 2, 3, 9))),
        )
    }

    @Test fun arrowTestLabelsFitTheDisplay() {
        Maneuver.entries.forEach { m ->
            val label = "${ClusterProtocol.shortName(m)} ${ClusterModel.NTORQ_SMARTXONNECT.pictogram(m)}"
            assertTrue(label, label.length <= 17)
        }
        val (control, text) = ClusterProtocol.arrowProbe(ClusterModel.NTORQ_SMARTXONNECT, 10, "RIGHT 10")
        assertEquals(10, control[9].toInt())
        assertEquals(1, control[14].toInt())
        assertEquals("RIGHT 10", String(text, 2, 8, Charsets.UTF_8))
    }

    /** Stock onVehicleDataForU458 / createSendSMSNameArray / sendBirthDate layouts. */
    @Test fun smartXonnectExtras() {
        val day = java.time.LocalDate.of(2026, 11, 6)
        assertEquals("5a f1 04 00 00 00 00 00 00 06 0b 1a 00 00 01 00 00 00 00 ff", hex(ClusterProtocol.vehicleData(4, day)))
        assertEquals("5a f1 05 00 00 00 00 00 00 06 0b 1a 00 00 01 00 00 00 00 ff", hex(ClusterProtocol.vehicleData(9, day)))
        assertEquals("5b 53 39 38 37 36 35 34 33 32 31 30 00 00 00 00 00 00 00 ff", hex(ClusterProtocol.smsSender("+91 98765 43210")))
        assertEquals(
            "5a 7e 02 0f 08 62 00 00 00 00 00 00 00 00 00 00 00 00 00 ff",
            hex(ClusterProtocol.anniversary(ClusterProtocol.Anniversary.BIRTHDAY, java.time.LocalDate.of(1998, 8, 15))),
        )
    }

    @Test fun raceStatsFromTheRidersDisplay() {
        fun bytes(h: String) = h.split(" ").map { it.toInt(16).toByte() }.toByteArray()
        val t = DisplayTelemetry().merge(bytes("5a 16 00 00 00 00 07 17 1e 00 45 00 00 42 96 23 00 00 00 ff"))
        assertEquals(7 * 6000 + 23 * 100 + 30, t.raceBestLapCs)
        assertEquals(69, t.raceTopSpeedKmh)
        assertEquals(150, t.raceZeroTo60Tenths)
        assertEquals(35, t.raceAverageKmh)
        assertEquals(66, t.raceLapTenths)
    }

    /** Stock onClearCall / onClearSMS and the delivery + carbon bytes of sendMobileDataNotificationAndAlert. */
    @Test fun smartXonnectExperimentalFrames() {
        val day = java.time.LocalDate.of(2026, 11, 6)
        assertEquals("5a f1 05 00 00 00 00 00 00 06 0b 1a 01 00 01 00 00 00 00 ff", hex(ClusterProtocol.clearCallLed(day)))
        assertEquals("5a f1 04 00 00 02 aa 00 00 06 0b 1a 00 01 01 00 00 00 00 ff", hex(ClusterProtocol.clearSmsLed(4, day)))
        assertEquals(
            "5b 9c 28 30 09 03 0c 00 00 00 00 00 00 00 00 00 00 00 00 ff",
            hex(ClusterProtocol.socialCounts(ClusterModel.NTORQ_SMARTXONNECT, ClusterProtocol.SocialCounts(5, 2, 3, 9), delivery = 3, carbon = 12)),
        )
    }

    // Raider (N360DataSenderToCluster, RAIDER.md).

    @Test fun raiderStatusFrame() {
        assertEquals(
            "5b 4a 34 78 1e 02 09 05 07 01 00 04 04 0b 1a 00 00 00 00 ff",
            hex(ClusterProtocol.status(ClusterModel.RAIDER, status)),
        )
        val ringing = ClusterProtocol.status(ClusterModel.RAIDER, status.copy(callState = ClusterProtocol.CallState.ENDED))
        assertEquals(5, ringing[18].toInt())
        assertEquals(listOf(0, 0, 1, 1, 2, 2, 3, 3, 4), listOf(0, 10, 11, 24, 25, 49, 50, 74, 75).map(ClusterProtocol::raiderBattery))
    }

    @Test fun raiderNavigationUsesTheSmartXonnectFramesWithItsOwnArrows() {
        val (control, text) = ClusterProtocol.navigation(ClusterModel.RAIDER, ClusterProtocol.NavStep(300, 600, 70_000, Maneuver.RIGHT, ""))
        assertEquals("5a 4e 01 2c 00 0a 01 11 70 0a 01 01 00 00 01 00 00 00 00 ff", hex(control))
        assertEquals("Turn right", String(text, 2, 10, Charsets.US_ASCII))
        assertEquals(2, ClusterModel.RAIDER.pictogram(Maneuver.FORK_LEFT))
        assertEquals(9, ClusterModel.RAIDER.pictogram(Maneuver.U_TURN))
        assertEquals(ClusterProtocol.SMARTXONNECT_NAV_RESEND_MS, ClusterProtocol.navResendMs(ClusterModel.RAIDER))
    }

    @Test fun raiderTextLineAndArtist() {
        assertEquals("5b 4c 00 00 48 45 4c 4c 4f 00 00 00 00 00 00 00 00 00 00 ff", hex(ClusterProtocol.customLine1("HELLO", ClusterModel.RAIDER)))
        assertEquals("5b 4c 48 45 4c 4c 4f", hex(ClusterProtocol.customLine1("HELLO")).take(20))
        assertEquals(0x65, ClusterProtocol.artist("Band", ClusterModel.RAIDER)[1].toInt())
        assertEquals(0x63, ClusterProtocol.artist("Band")[1].toInt())
    }

    @Test fun raiderWeatherHasNoRainByte() {
        val f = ClusterProtocol.weather(ClusterModel.RAIDER, ClusterProtocol.Weather(WeatherKind.RAIN, 25, 300, 80, "Light rain"))
        assertEquals("5b 5d 05 01 2c 4c 69 67 68 74 20 72 61 69 6e 20 20 20 20 ff", hex(f))
    }

    @Test fun raiderFramesXorByKind() {
        val st = ClusterProtocol.status(ClusterModel.RAIDER, status)
        val nav = ClusterProtocol.navigation(ClusterModel.RAIDER, ClusterProtocol.NavStep(300, 600, 70_000, Maneuver.RIGHT, ""))
        val song = ClusterProtocol.song("Song")
        val r = ClusterModel.RAIDER
        assertTrue(FrameCrypto.encode(r, st) === st)
        nav.forEach { assertTrue(FrameCrypto.encode(r, it) === it) }
        assertEquals(hex(FrameCrypto.xor(song, 0xED)), hex(FrameCrypto.encode(r, song)))
        // A 2025 Raider (BLE name TVS2020810) sends plain frames (issue #81): 5A 10 speed 0, odometer 10191.0 km.
        val rx = byteArrayOf(0x5A, 0x10, 0x00, 0x01, 0x8E.toByte(), 0x16, 0x14)
        assertTrue(FrameCrypto.decode(r, rx) === rx)
    }

    @Test fun raiderPickIsNeverOverriddenByDetection() {
        assertEquals(ClusterModel.RAIDER, ClusterModel.resolve(ClusterModel.RAIDER, ClusterModel.NTORQ_SMARTXONNECT))
        assertEquals(ClusterModel.RAIDER, ClusterModel.resolve(ClusterModel.RAIDER, ClusterModel.NTORQ_U577_PREMIUM))
    }

    // Apache and Ronin (APACHE.md, RONIN.md).

    @Test fun apacheStatusFrames() {
        assertEquals("5b 4a 35 78 00 00 09 05 07 00 00 04 04 0b 1a 00 00 00 00 ff", hex(ClusterProtocol.status(ClusterModel.APACHE_U796, status)))
        assertEquals("5b 4a 35 78 00 02 09 05 07 01 00 00 04 0b 1a 00 00 00 00 ff", hex(ClusterProtocol.status(ClusterModel.APACHE_RR310, status)))
        val onCall = status.copy(callState = ClusterProtocol.CallState.ACCEPTED)
        assertEquals("5b 4a 35 78 00 02 09 05 07 01 00 00 04 0b 1a 01 00 00 00 ff", hex(ClusterProtocol.status(ClusterModel.APACHE_RTR310, onCall)))
        assertEquals(1, ClusterProtocol.status(ClusterModel.APACHE_U797, onCall)[18].toInt())
        assertEquals(1, ClusterProtocol.status(ClusterModel.APACHE_N597, onCall)[15].toInt())
    }

    /** U507SendDataToCluster.sendMobileData: U449 battery levels 1..5, PM 1, then missed SMS, voice assist, crash, 00. */
    @Test fun apacheU507StatusFrame() {
        assertEquals("5b 4a 35 78 00 00 09 05 07 01 00 00 04 0b 1a 00 00 00 00 ff", hex(ClusterProtocol.status(ClusterModel.APACHE_U507, status)))
        assertEquals(listOf(1, 1, 2, 3, 4, 5, 5), listOf(0, 20, 21, 60, 80, 81, 100).map(ClusterProtocol::u449Battery))
    }

    /** Issue #79: the RTR 160 4V display decodes with 0xEB (U368EncryptDecryptDataUtils); 0xEA text arrives XOR 0x01. */
    @Test fun apacheU507UsesKeyEb() {
        val name = ClusterProtocol.riderName("Abhijeet")
        val sent = FrameCrypto.encode(ClusterModel.APACHE_U507, name)
        assertEquals("Abhijeet", String(FrameCrypto.xor(sent, 0xEB), 2, 8))
        assertEquals(0xEB, ClusterModel.APACHE_U507.rxXor)
    }

    /** Stock low-fuel pop-up: U368 / U449 sendLowFuelAlertMessage, N360 sendAutoNavigationCommand. */
    @Test fun lowFuelAlertFrames() {
        val ronin = ClusterProtocol.lowFuelAlert(ClusterModel.RONIN, show = true)!!
        assertEquals("5b 4c 20 15 4c 6f 77 20 46 75 65 6c 20 41 6c 65 72 74 00 ff", hex(ronin.single()))
        assertEquals("5b 4c 20 00 4c 6f 77 20 46 75 65 6c 20 41 6c 65 72 74 00 ff", hex(ClusterProtocol.lowFuelAlert(ClusterModel.APACHE_U449, show = false)!!.single()))
        val raider = ClusterProtocol.lowFuelAlert(ClusterModel.RAIDER, show = true)!!
        assertEquals("5b 4c 00 43 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff", hex(raider[0]))
        assertEquals("5b 63 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff", hex(raider[1]))
        // The Raider pop-up goes away on its own; models without a stock pop-up get nothing.
        assertEquals(null, ClusterProtocol.lowFuelAlert(ClusterModel.RAIDER, show = false))
        assertEquals(null, ClusterProtocol.lowFuelAlert(ClusterModel.NTORQ_U458, show = true))
        assertEquals(null, ClusterProtocol.lowFuelAlert(ClusterModel.APACHE_U507, show = true))
    }

    @Test fun roninStatusFrame() {
        assertEquals("5b 4a 34 78 00 00 09 05 07 01 00 00 04 0b 1a 00 00 00 00 ff", hex(ClusterProtocol.status(ClusterModel.RONIN, status)))
        assertEquals(listOf(0, 1, 2, 3, 4), listOf(20, 40, 60, 80, 81).map(ClusterProtocol::roninBattery))
    }

    @Test fun apacheNavigationIsChecksummedThenXored() {
        val m = ClusterModel.APACHE_U449
        val (control, text) = ClusterProtocol.navigation(m, ClusterProtocol.NavStep(300, 600, 70_000, Maneuver.RIGHT, ""))
        assertEquals("5a 4e 01 2c 00 0a 01 11 70 0a 01 01 00 00 01 00 00 00 00 ff", hex(control))
        assertEquals("Turn right", String(text, 2, 10, Charsets.US_ASCII))
        val wire = FrameCrypto.encode(m, control)
        assertEquals(hex(FrameCrypto.xor(ClusterProtocol.checksummed(control), 0xEB)), hex(wire))
        assertEquals(hex(ClusterProtocol.checksummed(control)), hex(FrameCrypto.decode(m, wire)))
        // Status frames get the XOR but no checksum.
        val st = ClusterProtocol.status(m, status)
        assertEquals(hex(FrameCrypto.xor(st, 0xEB)), hex(FrameCrypto.encode(m, st)))
        assertEquals(9, m.pictogram(Maneuver.U_TURN))
        // N597 receives plain frames.
        assertTrue(FrameCrypto.decode(ClusterModel.APACHE_N597, st) === st)
    }

    @Test fun apacheNavigationStages() {
        val m = ClusterModel.APACHE_RR310
        fun nav(man: Maneuver, d: Int, left: Int = 5_000, stopped: Boolean = false) =
            ClusterProtocol.navigation(m, ClusterProtocol.NavStep(d, 600, left, man, "", stopped))
        assertEquals(3, nav(Maneuver.LEFT, 40)[0][14].toInt())
        assertEquals(4, nav(Maneuver.RIGHT, 40)[0][14].toInt())
        assertEquals(5, nav(Maneuver.LEFT, 1_500)[0][14].toInt())
        assertEquals(1, nav(Maneuver.LEFT, 0)[0][3].toInt())
        val arrived = nav(Maneuver.DESTINATION, 0, left = 10)[0]
        assertEquals(ClusterProtocol.APACHE_ARRIVED_ARROW, arrived[9].toInt())
        assertEquals(0, arrived[11].toInt())
        assertTrue(nav(Maneuver.LEFT, 100, stopped = true).isEmpty())
    }

    @Test fun roninNavigationUsesTvsShortCodes() {
        val m = ClusterModel.RONIN
        val (control, _) = ClusterProtocol.navigation(m, ClusterProtocol.NavStep(40, 60, 500, Maneuver.LEFT, ""))
        assertEquals("5a 4e 00 32 00 01 00 01 f4 00 01 01 00 00 03 00 00 00 00 ff", hex(control))
        val straight = ClusterProtocol.navigation(m, ClusterProtocol.NavStep(2_000, 60, 5_000, Maneuver.STRAIGHT, ""))[0]
        assertEquals(7, straight[9].toInt())
        assertEquals(5, straight[14].toInt())
        assertEquals(15, m.pictogram(Maneuver.SLIGHT_LEFT))
        assertEquals(41, m.pictogram(Maneuver.U_TURN))
        assertEquals(68, m.pictogram(Maneuver.ROUNDABOUT))
        assertEquals(hex(FrameCrypto.xor(ClusterProtocol.checksummed(control), 0xEB)), hex(FrameCrypto.encode(m, control)))
        assertEquals(null, m.mtu)
    }

    @Test fun apacheTextLineHasTheFeedbackPair() {
        assertEquals("5b 4c 00 00 48 49", hex(ClusterProtocol.customLine1("HI", ClusterModel.APACHE_U796)).take(17))
        assertEquals("5b 4c 48 49", hex(ClusterProtocol.customLine1("HI", ClusterModel.RONIN)).take(11))
    }

    // Jupiter and Zest (JUPITER_ZEST.md).

    @Test fun jupiterArrowTables() {
        Maneuver.entries.forEach {
            assertEquals(it.mappls, ClusterModel.JUPITER_U279.pictogram(it))
            assertEquals(it.mappls, ClusterModel.ZEST_U714.pictogram(it))
            assertEquals(ClusterModel.NTORQ_U577_PREMIUM.pictogram(it), ClusterModel.JUPITER_U566.pictogram(it))
            assertEquals(ClusterModel.NTORQ_SMARTXONNECT.pictogram(it), ClusterModel.JUPITER_U408.pictogram(it))
        }
        assertEquals(515, ClusterModel.JUPITER_U566.mtu)
    }

    @Test fun zestOverspeedOffIs70() {
        assertEquals(70, ClusterProtocol.status(ClusterModel.ZEST_U714, status)[3].toInt())
        assertEquals(120, ClusterProtocol.status(ClusterModel.JUPITER_U745, status)[3].toInt())
    }

    @Test fun findMyVehicleOnlyOnU279() {
        val ask = status.copy(findMe = true)
        assertEquals(1, ClusterProtocol.status(ClusterModel.JUPITER_U279, ask)[17].toInt())
        assertEquals(0, ClusterProtocol.status(ClusterModel.JUPITER_U279, status)[17].toInt())
        assertEquals(0, ClusterProtocol.status(ClusterModel.NTORQ_U812, ask)[17].toInt())
    }

    // iQube (EV.md).

    @Test fun iqubeStatusTails() {
        val onCall = status.copy(callState = ClusterProtocol.CallState.ACCEPTED)
        assertEquals("5b 4a 33 78 9d 02 09 05 07 01 00 04 01 00 00 00 00 00 00 ff", hex(ClusterProtocol.status(ClusterModel.IQUBE_U467_PLUS, onCall)))
        assertEquals("5b 4a 33 78 9d 02 09 05 07 01 00 04 00 00 00 00 00 00 01 ff", hex(ClusterProtocol.status(ClusterModel.IQUBE_U829, onCall)))
        assertEquals("5b 4a 33 78 9d 02 09 05 07 01 00 04 00 00 00 00 00 00 00 ff", hex(ClusterProtocol.status(ClusterModel.IQUBE_U347, onCall)))
        assertEquals(listOf(0, 0, 1, 3, 4), listOf(0, 9, 25, 99, 100).map(ClusterProtocol::iqubeBattery))
    }

    @Test fun iqubeNavigationAndKeys() {
        val m = ClusterModel.IQUBE_U467
        val (_, control) = ClusterProtocol.navigation(m, ClusterProtocol.NavStep(300, 600, 70_000, Maneuver.RIGHT, "", stopped = true))
        assertEquals(0, control[11].toInt())
        assertEquals(Maneuver.RIGHT.mappls, control[9].toInt())
        val st = ClusterProtocol.status(m, status)
        assertEquals(hex(FrameCrypto.xor(st, 0xEB)), hex(FrameCrypto.encode(m, st)))
        assertTrue(FrameCrypto.decode(m, st) === st)
        assertTrue(FrameCrypto.encode(ClusterModel.IQUBE_U546, st) === st)
        ClusterModel.entries.filter { it.family == ClusterFamily.IQUBE }.forEach {
            assertTrue(it.ev); assertTrue(it.capabilities.battery); assertEquals(false, it.capabilities.fuel)
        }
    }

    @Test fun calibrationTimerFrames() {
        // 30000 = 75 30 -> reversed 30 75; checksum -(8 + 18 + 4 + 0x75 + 0x30) mod 256 = 0x3d.
        assertEquals(
            "5b 73 08 12 02 00 00 30 75 3d 00 00 00 00 00 00 00 00 00 ff",
            hex(ClusterProtocol.calibration(ClusterProtocol.VehicleTimer.FOLLOW_ME_HEADLAMP, 30_000)),
        )
        // 200 = 00 c8 (sign byte kept, length 2) -> c8 00; stock sums signed bytes, same result mod 256.
        assertEquals(
            "5b 73 08 09 02 00 00 c8 00 23 00 00 00 00 00 00 00 00 00 ff",
            hex(ClusterProtocol.calibration(ClusterProtocol.VehicleTimer.IDLE_START_STOP, 200)),
        )
        assertEquals("5b 73 08 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00", hex(ClusterProtocol.calibrationWriteRequest()))
    }

    @Test fun nearestPumpFrame() {
        // U368SendDataToCluster.sendLowFuelAlert: under 1000 m metres x 10, else metres / 100.
        assertEquals("5a 4e 13 88 00 00 00 00 00 51 01 00 00 00 00 00 00 00 00 ff", hex(ClusterProtocol.nearestPump(500)))
        assertEquals("5a 4e 00 0f 00 00 00 00 00 51 01 00 00 00 00 00 00 00 00 ff", hex(ClusterProtocol.nearestPump(1500)))
        assertEquals(true, ClusterProtocol.hasPumpFrame(ClusterModel.RONIN))
        assertEquals(false, ClusterProtocol.hasPumpFrame(ClusterModel.RAIDER))
    }

    @Test fun followMeHeadlampFrames() {
        // Stock's checksum table: low byte 0x10 -> ab, 0x20 -> 74, anything else -> 3d.
        assertEquals("5b 73 0a 12 02 00 00 27 10 ab 00 00 00 00 00 00 00 00 00 ff", hex(ClusterProtocol.followMeHeadlamp(10)))
        assertEquals("5b 73 0a 12 02 00 00 4e 20 74 00 00 00 00 00 00 00 00 00 ff", hex(ClusterProtocol.followMeHeadlamp(20)))
        assertEquals("5b 73 0a 12 02 00 00 75 30 3d 00 00 00 00 00 00 00 00 00 ff", hex(ClusterProtocol.followMeHeadlamp(30)))
        assertTrue(runCatching { ClusterProtocol.followMeHeadlamp(15) }.isFailure)
        val timed = ClusterModel.entries.filter { it.capabilities.headlampTimer }.toSet()
        assertEquals(setOf(ClusterModel.NTORQ_U812, ClusterModel.NTORQ_N251, ClusterModel.NTORQ_U458, ClusterModel.NTORQ_U377,
            ClusterModel.JUPITER_U566, ClusterModel.JUPITER_U745, ClusterModel.ZEST_U714), timed)
    }
}
