package com.aiyu.ridelink.core.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class DisplayTelemetryTest {
    private fun frame(hex: String) = hex.split(" ").map { it.toInt(16).toByte() }.toByteArray()

    @Test fun speedometer1() {
        // speed 62, odo 0x0030 39 = 12345, fuel 7, avg 41, trip-status 0, top 88, throttle 0, backlight 0,
        // switch 1, 0-60 0, trip 0x00 00 7b = 123, rpm 0x1f40 = 8000.
        val t = DisplayTelemetry().merge(frame("5a 10 3e 00 30 39 07 29 00 58 00 00 01 00 00 00 7b 1f 40 ff"))
        assertEquals(62, t.speedKmh)
        assertEquals(12345, t.odometerTenths)
        assertEquals(1234.5, t.odometerKm!!, 0.001)
        assertEquals(7, t.fuelLevel)
        assertEquals(41, t.averageSpeedKmh)
        assertEquals(88, t.topSpeedKmh)
        assertEquals(1, t.switchStatus)
        assertEquals(123, t.tripTenths)
        assertEquals(12.3, t.tripKm!!, 0.001)
        assertEquals(8000, t.rpm)
    }

    @Test fun speedometer2And3MergeWithoutLosingSpeed() {
        val t = DisplayTelemetry(speedKmh = 30)
            .merge(frame("5a 11 00 00 02 00 00 00 00 27 00 00 03 00 00 00 00 00 00 ff"))
            .merge(frame("5a 19 00 00 00 00 00 00 34 30 00 00 b4 00 00 00 00 00 00 ff"))
        assertEquals(30, t.speedKmh)
        assertEquals(2, t.serviceReminder)
        assertEquals(0x27, t.vehicleModel)
        assertEquals(3, t.turnIndicators)
        assertEquals(52, t.averageEconomy)
        assertEquals(48, t.instantEconomy)
        assertEquals(180, t.rangeKm)
    }

    @Test fun speedometer2Diagnostics() {
        val t = DisplayTelemetry().merge(frame("5a 11 00 00 00 00 00 0c 05 27 00 00 00 00 00 00 00 00 00 ff"))
        assertEquals(12, t.softwareVersion)
        assertEquals(5, t.milCode)
        assertEquals(true, t.hasHealth)
    }

    @Test fun speedometer4Health() {
        // load 35, intake 0x2e, engine 0x5a, battery 0x7e = 126, run time 0x0258 = 600.
        val t = DisplayTelemetry().merge(frame("5a 18 23 00 00 00 00 2e 5a 00 00 7e 02 58 00 00 00 00 00 ff"))
        assertEquals(35, t.engineLoad)
        assertEquals(0x2e, t.intakeTemp)
        assertEquals(0x5a, t.engineTemp)
        assertEquals(126, t.batteryVoltage)
        assertEquals(600, t.engineRunTime)
        assertEquals(true, t.hasHealth)
        assertEquals(false, DisplayTelemetry().hasHealth)
    }

    @Test fun shortAndForeignFramesAreIgnored() {
        val t = DisplayTelemetry(speedKmh = 30)
        assertSame(t, t.merge(frame("5a 6b 01")))
        assertSame(t, t.merge(frame("5b 10 01 02")))
        // A truncated 5A 10 keeps what it cannot read.
        val partial = t.merge(frame("5a 10 28 00"))
        assertEquals(40, partial.speedKmh)
        assertEquals(null, partial.odometerTenths)
    }

    @Test fun riderOdometerReadsInTenths() {
        // The rider's display showed 171.8 km while the raw 3-byte value was 1718 (0x0006b6).
        val t = DisplayTelemetry().merge(frame("5a 10 00 00 06 b6 00 00 00 00 00 00 00 00 00 00 00 00 00 ff"))
        assertEquals(171.8, t.odometerKm!!, 0.001)
    }

    @Test fun fuelBarsUseLowNibbleOnSmartXonnect() {
        val t = DisplayTelemetry().merge(frame("5a 10 00 00 07 f5 35 00 00 00 09 69 00 00 00 00 00 00 00 ff"))
        assertEquals(5, t.fuelBars(ClusterModel.NTORQ_SMARTXONNECT))
        assertEquals(5, t.fuelBars(ClusterModel.NTORQ_U716))
        assertEquals(5, t.fuelBars(ClusterModel.RAIDER))
        assertEquals(5, t.fuelBars(ClusterModel.APACHE_U449))
        assertEquals(0x35, t.fuelBars(ClusterModel.NTORQ_U812))
        assertEquals(null, DisplayTelemetry().fuelBars(ClusterModel.NTORQ_U716))
    }

    /** A full tank sends step 6; the display lights min(step, its bars) (owner's manuals: 3 bars at half tank). */
    @Test fun fuelGaugeCapsTheStepAtTheGauge() {
        val steps = (0..6).map { DisplayTelemetry(fuelLevel = it).fuelGauge(ClusterModel.NTORQ_SMARTXONNECT) }
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 5), steps)
        assertEquals(6, DisplayTelemetry(fuelLevel = 0x36).fuelGauge(ClusterModel.NTORQ_U716))
        assertEquals(6, DisplayTelemetry(fuelLevel = 6).fuelGauge(ClusterModel.NTORQ_SMARTXONNECT, bars = 6))
        assertEquals(null, DisplayTelemetry(fuelLevel = 0x35).fuelGauge(ClusterModel.NTORQ_U812))
    }

    /** Gauge sizes from the TVS owner's manuals; the 2026 Race XP (vehicle 9) and the Raider were checked on photos. */
    @Test fun gaugeSizesFollowTheManuals() {
        assertEquals(5, ClusterModel.NTORQ_SMARTXONNECT.fuelGaugeBars)
        assertEquals(5, ClusterModel.NTORQ_U812.fuelGaugeBars)
        assertEquals(6, ClusterModel.NTORQ_U577_PREMIUM.fuelGaugeBars)
        assertEquals(6, ClusterModel.JUPITER_U408.fuelGaugeBars)
        assertEquals(8, ClusterModel.APACHE_U449.fuelGaugeBars)
    }

    /** Raider LCD: one segment per step (issue #19: fuel byte 0x13 lit 3 of 5 segments on a Raider 125). */
    @Test fun raiderGaugeShowsEachStep() {
        val t = DisplayTelemetry().merge(frame("5a 10 00 01 8d d5 13 1a 00 6f 00 00 00 34 27 c8 00 00 73 ff"), ClusterFamily.N360)
        assertEquals(3, t.fuelGauge(ClusterModel.RAIDER))
        assertEquals(5, ClusterModel.RAIDER.fuelGaugeBars)
    }

    /** RR310 / RTR 310 (U399 / U400) and Ronin send a percentage: no bars. */
    @Test fun percentDisplaysReportPercent() {
        val t = DisplayTelemetry(fuelLevel = 75)
        for (m in listOf(ClusterModel.APACHE_RR310, ClusterModel.APACHE_RTR310, ClusterModel.RONIN)) {
            assertEquals(null, t.fuelGauge(m))
            assertEquals(75, t.fuelPercent(m))
        }
        assertEquals(null, t.fuelPercent(ClusterModel.APACHE_U449))
        assertEquals(null, DisplayTelemetry(fuelLevel = 0xFF).fuelPercent(ClusterModel.RONIN))
    }

    @Test fun callButtons() {
        assertEquals(CallButton.ACCEPT, CallButton.from(1))
        assertEquals(CallButton.REJECT, CallButton.from(2))
        assertEquals(CallButton.REJECT_WITH_SMS, CallButton.from(3))
        assertEquals(CallButton.VOICE_ASSISTANT, CallButton.from(4))
        // Ignition flag (64) does not hide the action.
        assertEquals(CallButton.REJECT, CallButton.from(64 or 2))
        assertEquals(null, CallButton.from(0))
        assertEquals(null, CallButton.from(128))
        assertEquals(null, CallButton.from(null))
    }

    /** RaiderFrameIdentifier layouts: switch at [11], average mileage [13], 2-byte trip [14..15], RPM [16..17], gear 5A 11 [5]. */
    @Test fun raiderSpeedometerLayout() {
        val t = DisplayTelemetry()
            .merge(frame("5a 10 3e 00 07 f5 05 20 00 50 00 81 00 2d 01 2c 0b b8 00 ff"), ClusterFamily.N360)
            .merge(frame("5a 11 00 00 00 03 00 07 00 e3 00 00 00 00 00 00 00 00 00 ff"), ClusterFamily.N360)
        assertEquals(62, t.speedKmh)
        assertEquals(203.7, t.odometerKm!!, 0.01)
        assertEquals(30.0, t.tripKm!!, 0.01)
        assertEquals(3000, t.rpm)
        assertEquals(45, t.averageEconomy)
        assertEquals(CallButton.ACCEPT, CallButton.from(t.switchStatus))
        assertEquals(3, t.gear)
        assertEquals(0xE3, t.vehicleModel)
    }

    /** ApacheSpeedOMeter1..4: Raider-style 5A 10, ride mode 5A 11 [17], lean and range in 5A 12, lap timer in 5A 16. */
    @Test fun apacheTelemetry() {
        val t = DisplayTelemetry()
            .merge(frame("5a 10 50 00 07 f5 0a 20 00 60 00 02 00 2d 00 64 1f 40 00 ff"), ClusterFamily.APACHE)
            .merge(frame("5a 11 00 00 00 04 00 07 00 00 00 00 00 00 00 00 00 02 00 ff"), ClusterFamily.APACHE)
            .merge(frame("5a 12 1e 00 c8 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff"), ClusterFamily.APACHE)
            .merge(frame("5a 16 00 00 00 03 01 05 32 00 00 00 00 00 00 00 00 00 00 ff"), ClusterFamily.APACHE)
        assertEquals(80, t.speedKmh)
        assertEquals(10.0, t.tripKm!!, 0.01)
        assertEquals(8000, t.rpm)
        assertEquals(CallButton.REJECT, CallButton.from(t.switchStatus))
        assertEquals(4, t.gear)
        assertEquals(2, t.rideMode)
        assertEquals(30, t.leanAngle)
        assertEquals(200, t.rangeKm)
        assertEquals(3, t.lapNumber)
        assertEquals(6550, t.raceBestLapCs)
        assertEquals(null, t.raceTopSpeedKmh)
    }

    @Test fun roninUsesTheApacheLayout() {
        val t = DisplayTelemetry().merge(frame("5a 11 00 00 00 05 00 00 00 00 00 00 00 00 00 00 00 00 00 ff"), ClusterFamily.RONIN)
        assertEquals(5, t.gear)
    }

    /** N360ClusterDataReceiver.readFrame19 (stock's Raider path): trip A [5..6], trip B [8..9], range [11..12]. */
    @Test fun raiderTripsAndRange() {
        val t = DisplayTelemetry().merge(frame("5a 19 00 00 00 04 d2 0c 00 7b 0d 00 c8 1e 1f 00 00 00 00 ff"), ClusterFamily.N360)
        assertEquals(1234, t.tripA)
        assertEquals(123, t.tripB)
        assertEquals(200, t.rangeKm)
        assertEquals(null, t.averageEconomy)
    }

    /** Road log from a Raider 125 (#19): a shift sets 0x20 in the gear byte, and DTE comes as 00 00 while the dash shows it. */
    @Test fun raiderGearDropsTheShiftFlagAndZeroRangeIsUnknown() {
        val t = DisplayTelemetry(rangeKm = 150)
            .merge(frame("5a 11 00 00 00 22 00 02 00 e3 00 00 00 00 00 40 00 00 4d ff"), ClusterFamily.N360)
            .merge(frame("5a 19 00 00 00 00 03 00 00 03 00 00 00 00 00 00 00 00 86 ff"), ClusterFamily.N360)
        assertEquals(2, t.gear)
        assertEquals(null, t.rangeKm)
    }

    /** U368DataParser: gear low nibble, mode [17] & 0x0F, 5A 19 trips in 0.1 km and range, fuel is a percentage. */
    @Test fun roninGearModeTripsAndRange() {
        val t = DisplayTelemetry()
            .merge(frame("5a 11 00 00 00 13 00 00 00 00 00 00 00 00 00 00 00 22 00 ff"), ClusterFamily.RONIN)
            .merge(frame("5a 19 00 00 00 04 d2 00 00 7b 00 00 c8 00 00 00 00 00 00 ff"), ClusterFamily.RONIN)
            .merge(frame("5a 10 28 00 00 64 4b 00 00 00 00 00 00 00 00 00 00 00 00 ff"), ClusterFamily.RONIN)
        assertEquals(3, t.gear)
        assertEquals(2, t.rideMode)
        assertEquals(123, t.tripA)
        assertEquals(12, t.tripB)
        assertEquals(200, t.rangeKm)
        assertEquals(40, t.speedKmh)
        assertEquals(null, t.fuelBars(ClusterModel.RONIN))
        assertEquals(75, t.fuelPercent(ClusterModel.RONIN))
    }

    /** U467BatteryPercentage (5A 13 / 5A 23) and U546TripData (5A 19). */
    @Test fun iqubeBatteryRangeAndTrips() {
        val t = DisplayTelemetry()
            .merge(frame("5a 13 4b 00 5a 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff"), ClusterFamily.IQUBE)
            .merge(frame("5a 19 00 00 64 00 00 00 01 2c 00 00 00 00 00 00 00 00 00 ff"), ClusterFamily.IQUBE)
        assertEquals(75, t.evBatteryPercent)
        assertEquals(90, t.rangeKm)
        assertEquals(100, t.tripA)
        assertEquals(300, t.tripB)
        assertEquals(null, t.averageEconomy)
    }

    @Test fun musicButtonsFrom5A6B() {
        fun f(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }
        assertEquals(MusicCommand.PLAY, MusicCommand.from(f(0x5A, 0x6B, 0x00)))
        assertEquals(MusicCommand.TOGGLE, MusicCommand.from(f(0x5A, 0x6B, 0x02, 0x00)))
        assertEquals(MusicCommand.PREVIOUS, MusicCommand.from(f(0x5A, 0x6B, 0x04)))
        assertEquals(MusicCommand.VOLUME_DOWN, MusicCommand.from(f(0x5A, 0x6B, 0x06)))
        assertEquals(null, MusicCommand.from(f(0x5A, 0x6B, 0x07)))
        assertEquals(null, MusicCommand.from(f(0x5A, 0x10, 0x00)))
        assertEquals(null, MusicCommand.from(f(0x5A, 0x6B)))
    }

    @Test fun calibrationReplyFrom5A37() {
        val f = ByteArray(20).also { b -> listOf(0x5A, 0x37, 0x0A, 0x12, 0x02, 0, 0, 0x30, 0x75, 0x33).forEachIndexed { i, v -> b[i] = v.toByte() } }
        assertEquals(CalibrationReply(0x0A, 18, 2, listOf(0, 0, 0x30, 0x75)), CalibrationReply.from(f))
        assertEquals(null, CalibrationReply.from(byteArrayOf(0x5A, 0x37, 0)))
    }
}
