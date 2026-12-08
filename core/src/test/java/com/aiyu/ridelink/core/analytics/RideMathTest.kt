package com.aiyu.ridelink.core.analytics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class RideMathTest {
    private val zone: ZoneId = ZoneOffset.UTC
    private val t0 = LocalDate.of(2026, 11, 3).atTime(8, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    /** 10 minutes at a steady [kmh], one sample every 5 s, odometer advancing to match. */
    private fun steady(kmh: Int, start: Long = t0, odo: Int = 17_180): List<RideSample> =
        (0..120).map { i ->
            RideSample(start + i * 5_000L, speedKmh = kmh, odometerTenths = odo + (kmh * i * 5 / 360), fuel = 6 - i / 100, instantEconomy = 45)
        }

    @Test fun steadyRideSummary() {
        val r = RideMath.summarize(steady(36), zone)!!
        // 36 km/h for 600 s = 6.0 km; the odometer agrees within 0.1 km.
        assertEquals(6.0, r.distanceKm, 0.15)
        assertEquals(600, r.durationS)
        assertEquals(600, r.movingS)
        assertEquals(36, r.maxSpeedKmh)
        assertEquals(36.0, r.avgMovingSpeedKmh, 2.0)
        assertEquals(45.0, r.avgEconomy!!, 0.01)
        assertEquals(1, r.fuelUsed)
        // All moving time in the 20-39 band, all at 08:00.
        assertEquals(listOf(0, 600, 0, 0, 0), r.speedBandS)
        assertEquals(600, r.hourS[8])
    }

    @Test fun standingStillAndGapsAreNotCounted() {
        val stopped = (0..12).map { RideSample(t0 + it * 5_000L, speedKmh = 0) }
        val afterGap = (0..12).map { RideSample(t0 + 600_000 + it * 5_000L, speedKmh = 40) }
        val r = RideMath.summarize(stopped + afterGap, zone)!!
        assertEquals(60, r.movingS)
        assertEquals(660, r.durationS)
    }

    @Test fun badOdometerFallsBackToSpeed() {
        val backwards = steady(36).mapIndexed { i, s -> s.copy(odometerTenths = 20_000 - i) }
        assertEquals(6.0, RideMath.summarize(backwards, zone)!!.distanceKm, 0.1)
        val stalled = steady(36).map { it.copy(odometerTenths = 17_180) }
        assertEquals(6.0, RideMath.summarize(stalled, zone)!!.distanceKm, 0.1)
        val missing = steady(36).map { it.copy(odometerTenths = null) }
        assertEquals(6.0, RideMath.summarize(missing, zone)!!.distanceKm, 0.1)
    }

    @Test fun noRouteMeansOdometer() {
        val r = RideMath.summarize(steady(36), zone)!!
        assertEquals(DistanceSource.ODOMETER, r.source)
        assertEquals(0, r.mapsM)
        assertEquals(r.distanceM, r.odometerM)
        assertEquals(0, r.navigatedS)
    }

    @Test fun routeProgressCountsAsMapsAndTheRestFromOdometer() {
        // First 5 minutes on a 3 km route counting down to 0 (Maps), the last 5 minutes without one (odometer).
        val ride = steady(36).mapIndexed { i, s -> if (i <= 60) s.copy(navLeftM = 3_000 - i * 50) else s }
        val r = RideMath.summarize(ride, zone)!!
        assertEquals(3_000, r.mapsM)
        assertEquals(3.0, r.odometerM / 1000.0, 0.15)
        assertEquals(6.0, r.distanceKm, 0.15)
        assertEquals(300, r.navigatedS)
        assertEquals(DistanceSource.MAPS, r.source)
    }

    @Test fun rerouteIsNotProgress() {
        // Distance left jumps up (new route) half way: that interval is not Maps progress, the odometer covers it.
        val ride = steady(36).mapIndexed { i, s -> s.copy(navLeftM = if (i < 60) 6_000 - i * 50 else 9_000 - (i - 60) * 50) }
        val r = RideMath.summarize(ride, zone)!!
        assertEquals(6.0, r.distanceKm, 0.2)
        assertTrue(r.mapsM in 5_900..6_000)
    }

    @Test fun distanceSeriesEndsAtTheRideDistance() {
        val series = RideMath.distanceSeries(steady(36))
        assertEquals(0.0, series.first().second, 0.0)
        assertEquals(6.0, series.last().second, 0.15)
    }

    @Test fun sampleWeekendRidesHaveRoutesAndTurns() {
        val rides = SampleRides.generate(LocalDate.of(2026, 11, 3), zone)
        val routed = rides.filter { r -> r.any { it.navLeftM != null } }
        assertTrue(routed.isNotEmpty())
        val turns = SampleRides.turnsFor(routed.first())
        assertEquals("DESTINATION", turns.last().maneuver)
        assertEquals(DistanceSource.MAPS, RideMath.summarize(routed.first(), zone)!!.source)
    }

    @Test fun emptyAndTinyRides() {
        assertNull(RideMath.summarize(emptyList(), zone))
        val tiny = RideMath.summarize(listOf(RideSample(t0, 0), RideSample(t0 + 5_000, 0)), zone)!!
        assertEquals(false, RideMath.worthKeeping(tiny))
        assertEquals(true, RideMath.worthKeeping(RideMath.summarize(steady(30), zone)!!))
    }

    private fun record(id: Long, daysAgo: Long, kmh: Int) =
        RideRecord(id, false, RideMath.summarize(steady(kmh, t0 - daysAgo * 86_400_000L), zone)!!)

    @Test fun dailyKmSumsRidesOfOneDay() {
        val rides = listOf(record(1, 0, 36), record(2, 0, 60), record(3, 2, 36))
        val days = RideMath.dailyKm(rides, zone)
        assertEquals(2, days.size)
        val day0 = java.time.Instant.ofEpochMilli(rides[0].summary.start).atZone(zone).toLocalDate()
        assertEquals(rides[0].summary.distanceKm + rides[1].summary.distanceKm, days[day0]!!, 0.001)
    }

    @Test fun weekStatsBucketsAndChange() {
        val today = LocalDate.of(2026, 11, 3)
        val rides = listOf(record(1, 0, 36), record(2, 1, 60), record(3, 3, 36), record(4, 9, 36))
        val s = RideMath.stats(rides, Period.WEEK, today, zone)
        assertEquals(3, s.rides)
        assertEquals(7, s.buckets.size)
        assertEquals(today, s.buckets.last().start)
        assertEquals(22.0, s.totalKm, 0.5)
        // Ride 4 (9 days ago) is in the previous week: 6 km -> change about +267%.
        assertEquals(6.0, s.previousKm!!, 0.2)
        assertTrue(s.change!! > 2.5)
        assertEquals(60, s.topSpeedKmh)
        assertEquals(2L, s.fastestRide!!.id)
        assertEquals(3, s.activeDays)
        assertEquals(2, s.longestStreakDays)
        assertEquals(7, s.weekdayKm.size)
        assertEquals(24, s.hourMinutes.size)
        assertEquals(30.0, s.hourMinutes[8], 0.1)
    }

    @Test fun todayComparesWithYesterdayAndSplitsByHour() {
        val today = LocalDate.of(2026, 11, 3)
        val rides = listOf(record(1, 0, 36), record(2, 1, 60), record(3, 3, 36))
        val s = RideMath.stats(rides, Period.TODAY, today, zone)
        assertEquals(1, s.rides)
        assertEquals(6.0, s.totalKm, 0.2)
        assertEquals(10.0, s.previousKm!!, 0.3)
        assertEquals(24, s.hourKm.size)
        assertEquals(s.totalKm, s.hourKm.sum(), 0.01)
        assertEquals(s.totalKm, s.hourKm[8], 0.01)
    }

    @Test fun yearAndAllAreMonthly() {
        val today = LocalDate.of(2026, 11, 3)
        val rides = listOf(record(1, 0, 36), record(2, 70, 36))
        val year = RideMath.stats(rides, Period.YEAR, today, zone)
        assertEquals(12, year.buckets.size)
        assertTrue(year.buckets.all { it.monthly })
        val all = RideMath.stats(rides, Period.ALL, today, zone)
        assertNull(all.previousKm)
        assertEquals(4, all.buckets.size) // first ride 25 Aug: Aug, Sep, Oct, Nov
        assertEquals(12.0, all.totalKm, 0.3)
    }

    @Test fun streaks() {
        val d = LocalDate.of(2026, 1, 1)
        assertEquals(0, RideMath.longestStreak(emptyList()))
        assertEquals(3, RideMath.longestStreak(listOf(d, d.plusDays(1), d.plusDays(2), d.plusDays(5))))
    }

    @Test fun downsampleKeepsShape() {
        val pts = (0 until 1_000).map { it.toLong() to it.toDouble() }
        val out = RideMath.downsample(pts, 100)
        assertEquals(100, out.size)
        assertTrue(out.first().second < 10)
        assertTrue(out.last().second > 990)
        assertEquals(pts.take(5), RideMath.downsample(pts.take(5), 100))
    }

    @Test fun sampleHistoryIsPlausible() {
        val today = LocalDate.of(2026, 11, 3)
        val rides = SampleRides.generate(today, zone).mapIndexedNotNull { i, s ->
            RideMath.summarize(s, zone)?.let { RideRecord(i.toLong(), true, it) }
        }
        val month = RideMath.stats(rides, Period.MONTH, today, zone)
        val info = "rides=${rides.size} km=${month.totalKm} top=${month.topSpeedKmh} avg=${month.avgSpeedKmh}"
        assertTrue(info, rides.size > 40)
        assertTrue(info, month.totalKm > 100)
        assertTrue(info, month.topSpeedKmh in 60..90)
    }

    private fun fuelRide(vararg bars: Int?) = bars.mapIndexed { i, b -> RideSample(t = i * 60_000L, fuel = b) }

    @Test fun fuelDropIgnoresTheGaugeWakingUpAtZero() {
        assertEquals(1, RideMath.fuelDrop(fuelRide(0, 5, 5, 5, 4, 4)))
    }

    @Test fun fuelDropIgnoresOneBarWobble() {
        val wobble = listOf(5, 5, 4, 5, 5, 5).mapIndexed { i, b -> RideSample(t = i * 5_000L, fuel = b) }
        assertEquals(0, RideMath.fuelDrop(wobble))
    }

    @Test fun fuelDropIsNullWithoutALevel() {
        assertEquals(null, RideMath.fuelDrop(fuelRide(null, 0, null)))
    }

    @Test fun tripCountsStepsAndSkipsAResetOrTripSwitch() {
        val trip = listOf(100, 101, 103, 0, 2, 900, 901).mapIndexed { i, v -> RideSample(t = i * 30_000L, tripTenths = v) }
        assertEquals(6, RideMath.tripCoveredTenths(trip))
    }

    @Test fun tripIsNullWhenTheMeterNeverMoves() {
        val trip = List(4) { RideSample(t = it * 5_000L, tripTenths = 0) }
        assertEquals(null, RideMath.tripCoveredTenths(trip))
    }

    @Test fun motionSpansMergeStretchesAndTreatAGapAsStopped() {
        val ride = listOf(0L to 30, 5_000L to 30, 10_000L to 0, 15_000L to 0, 20_000L to 40, 90_000L to 40)
            .map { (t, v) -> RideSample(t = t, speedKmh = v) }
        assertEquals(
            listOf(MotionSpan(0, 10_000, true), MotionSpan(10_000, 90_000, false)),
            RideMath.motionSpans(ride),
        )
    }

    @Test fun rpmBandsCountRunningMinutesOnly() {
        val ride = listOf(1_500, 2_500, 0, 2_500).mapIndexed { i, r -> RideSample(t = i * 30_000L, rpm = r) }
        assertEquals(listOf(0.5, 0.5, 0.0, 0.0, 0.0), RideMath.rpmBandMinutes(ride))
    }

    @Test fun economyBySpeedBandAveragesMovingReadings() {
        val ride = listOf(RideSample(0, speedKmh = 25, instantEconomy = 40), RideSample(5_000, speedKmh = 30, instantEconomy = 50), RideSample(10_000, speedKmh = 0, instantEconomy = 90))
        assertEquals(listOf(0.0, 45.0, 0.0, 0.0, 0.0), RideMath.economyBySpeedBand(ride))
    }
}
