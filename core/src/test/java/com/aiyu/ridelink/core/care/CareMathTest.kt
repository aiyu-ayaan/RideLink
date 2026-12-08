package com.aiyu.ridelink.core.care

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CareMathTest {
    private fun fill(odoKm: Int, litres: Double?, full: Boolean = true, cost: Double? = null, id: Long = odoKm.toLong()) =
        Fill(id, "bike", id, odoKm * 10, litres, cost, full, auto = false)

    @Test fun fullToFullMileage() {
        // 0 km full, 150 km partial 2 l, 300 km full 4 l: 300 km on 6 l = 50 km/l.
        val spans = CareMath.spans(listOf(fill(300, 4.0), fill(0, 5.0), fill(150, 2.0, full = false)))
        assertEquals(1, spans.size)
        assertEquals(300.0, spans[0].km, 0.001)
        assertEquals(6.0, spans[0].litres, 0.001)
        assertEquals(50.0, spans[0].kmpl, 0.001)
        assertEquals(50.0, CareMath.averageKmpl(spans)!!, 0.001)
    }

    @Test fun spanWithUnknownLitresIsSkipped() {
        val spans = CareMath.spans(listOf(fill(0, 5.0), fill(100, null), fill(250, 3.0)))
        // 0 -> 100 has an unknown fill; 100 -> 250 is measured from the auto-detected full fill.
        assertEquals(1, spans.size)
        assertEquals(150.0, spans[0].km, 0.001)
        assertEquals(50.0, spans[0].kmpl, 0.001)
    }

    @Test fun noMileageWithOneFill() {
        assertTrue(CareMath.spans(listOf(fill(0, 5.0))).isEmpty())
        assertNull(CareMath.averageKmpl(emptyList()))
    }

    @Test fun costPerKm() {
        val spans = CareMath.spans(listOf(fill(0, 5.0, cost = 500.0), fill(200, 4.0, cost = 420.0)))
        assertEquals(2.1, CareMath.costPerKm(spans)!!, 0.001)
        // A fill without a price makes the span unpriced.
        assertNull(CareMath.costPerKm(CareMath.spans(listOf(fill(0, 5.0), fill(200, 4.0)))))
    }

    @Test fun distanceItemStatus() {
        val oil = CareRecord(CareItem.ENGINE_OIL, everyKm = 3000, doneOdometerTenths = 10_000)
        val today = LocalDate.of(2026, 11, 6)
        assertEquals(Urgency.OK, CareMath.status(oil, 20_000, today).urgency)
        assertEquals(2000, CareMath.status(oil, 20_000, today).kmLeft)
        assertEquals(Urgency.SOON, CareMath.status(oil, 38_500, today).urgency)
        assertEquals(Urgency.OVERDUE, CareMath.status(oil, 41_000, today).urgency)
        assertEquals(Urgency.UNKNOWN, CareMath.status(CareRecord(CareItem.ENGINE_OIL), 41_000, today).urgency)
        assertEquals(Urgency.UNKNOWN, CareMath.status(oil, null, today).urgency)
    }

    @Test fun paperStatus() {
        val today = LocalDate.of(2026, 11, 6)
        fun puc(d: LocalDate) = CareMath.status(CareRecord(CareItem.PUC, due = d), null, today)
        assertEquals(Urgency.OK, puc(today.plusDays(40)).urgency)
        assertEquals(Urgency.SOON, puc(today.plusDays(15)).urgency)
        assertEquals(Urgency.OVERDUE, puc(today.minusDays(1)).urgency)
        assertEquals(-1L, puc(today.minusDays(1)).daysLeft)
    }

    @Test fun refuelNeedsAJumpHeldWhileStanding() {
        val d = RefuelDetector(level = 2)
        assertFalse(d.feed(5, standing = true, now = 0))
        assertFalse(d.feed(5, standing = true, now = 5_000))
        assertTrue(d.feed(5, standing = true, now = 10_000))
        // Reported once.
        assertFalse(d.feed(5, standing = true, now = 20_000))
        assertEquals(5, d.baseline)
    }

    @Test fun refuelIgnoresWobbleAndShortSpikes() {
        val d = RefuelDetector(level = 3)
        assertFalse(d.feed(4, standing = true, now = 0))
        assertFalse(d.feed(4, standing = true, now = 60_000))
        // A short spike falls back before the hold ends.
        assertFalse(d.feed(6, standing = true, now = 61_000))
        assertFalse(d.feed(3, standing = true, now = 65_000))
        assertFalse(d.feed(6, standing = true, now = 66_000))
        assertFalse(d.feed(3, standing = true, now = 80_000))
        assertEquals(3, d.baseline)
    }

    @Test fun refuelWaitsUntilStanding() {
        val d = RefuelDetector(level = 1)
        assertFalse(d.feed(5, standing = false, now = 0))
        assertFalse(d.feed(5, standing = false, now = 20_000))
        assertTrue(d.feed(5, standing = true, now = 25_000))
    }

    @Test fun fuelDropSettlesAndAShortZeroIsIgnored() {
        val d = RefuelDetector(level = 5)
        assertFalse(d.feed(0, standing = true, now = 0))
        assertFalse(d.feed(5, standing = true, now = 2_000))
        assertEquals(5, d.baseline)
        assertFalse(d.feed(3, standing = false, now = 3_000))
        assertFalse(d.feed(3, standing = false, now = 14_000))
        assertEquals(3, d.baseline)
    }

    @Test fun firstReadingSetsTheBaseline() {
        val d = RefuelDetector(level = null)
        assertFalse(d.feed(4, standing = true, now = 0))
        assertEquals(4, d.baseline)
    }

    @Test fun lowFuelByRangeOnceThenRearms() {
        val w = LowFuelWatch(limitKm = 25)
        assertFalse(w.feed(30, null, 0))
        assertFalse(w.feed(24, null, 1_000))
        assertTrue(w.feed(24, null, 31_000))
        assertFalse(w.feed(20, null, 90_000))
        // Refuelled, then low again.
        assertFalse(w.feed(150, null, 100_000))
        assertFalse(w.feed(22, null, 200_000))
        assertTrue(w.feed(22, null, 230_000))
    }

    @Test fun lowFuelFallsBackToStockBarRule() {
        val w = LowFuelWatch(limitKm = 25)
        assertFalse(w.feed(null, 2, 0))
        assertFalse(w.feed(0, 1, 1_000))
        assertTrue(w.feed(0, 1, 31_000))
    }

    @Test fun displayTextFitsTheTextFrame() {
        val today = LocalDate.of(2026, 11, 6)
        val oil = CareMath.status(CareRecord(CareItem.ENGINE_OIL, 3000, 10_000), 38_800, today)
        assertEquals("OIL IN 120 KM", careDisplayText(oil))
        val ins = CareMath.status(CareRecord(CareItem.INSURANCE, due = today.minusDays(2)), null, today)
        assertEquals("INSURANCE EXPIRED", careDisplayText(ins))
        // Only SOON / OVERDUE items reach the display: at most SOON_KM km or SOON_DAYS days left.
        CareItem.entries.forEach { item ->
            val soon = CareMath.status(CareRecord(item, CareMath.SOON_KM, 0, today.plusDays(CareMath.SOON_DAYS)), 0, today)
            val late = CareMath.status(CareRecord(item, 1, 0, today.minusDays(1)), 100, today)
            assertTrue(careDisplayText(soon).length <= 17)
            assertTrue(careDisplayText(late).length <= 17)
        }
    }

    @Test fun evCareItemsSkipEngineAndPuc() {
        assertEquals(listOf(CareItem.BRAKES, CareItem.INSURANCE), CareItem.entries.filter { it.forEv })
    }

    @Test fun estimatedRangeFromGaugeTankAndMileage() {
        // 3 of 6 bars on a 6 l tank at 45 km/l: 3 l left = 135 km.
        assertEquals(135, CareMath.estimatedRangeKm(CareMath.fuelFraction(bars = 3, gaugeSize = 6, percent = null), 6.0, 45.0))
        // Percent displays (Ronin, RR310): 25 % of 14 l at 35 km/l.
        assertEquals(123, CareMath.estimatedRangeKm(CareMath.fuelFraction(bars = null, gaugeSize = 9, percent = 25), 14.0, 35.0))
        // A reading past the gauge is a full tank, not more.
        assertEquals(1.0, CareMath.fuelFraction(bars = 7, gaugeSize = 5, percent = null)!!, 0.001)
    }

    /** Raider road log (#19): DTE comes as 00 00, so the estimate fills in from the gauge, the tank and the display's mileage. */
    @Test fun raiderZeroRangeFallsBackToTheEstimate() {
        fun f(hex: String) = hex.split(' ').map { it.toInt(16).toByte() }.toByteArray()
        val t = com.aiyu.ridelink.core.protocol.DisplayTelemetry()
            .merge(f("5a 10 00 01 91 cc 13 1e 00 6f 00 00 00 3b 28 2e 00 00 06 ff"), com.aiyu.ridelink.core.protocol.ClusterFamily.N360)
            .merge(f("5a 19 00 00 00 00 03 00 00 03 00 00 00 00 00 00 00 00 86 ff"), com.aiyu.ridelink.core.protocol.ClusterFamily.N360)
        assertNull(t.rangeKm)
        val est = CareMath.rangeEstimate(t, com.aiyu.ridelink.core.protocol.ClusterModel.RAIDER, null, null, null)
        assertTrue("estimate $est", est != null && est > 0)
    }

    @Test fun estimatedRangeNeedsEveryInput() {
        assertNull(CareMath.estimatedRangeKm(null, 6.0, 45.0))
        assertNull(CareMath.estimatedRangeKm(0.5, 6.0, null))
        assertNull(CareMath.estimatedRangeKm(0.5, 6.0, 0.0))
        assertNull(CareMath.estimatedRangeKm(0.5, 0.0, 45.0))
        assertNull(CareMath.fuelFraction(bars = null, gaugeSize = 6, percent = null))
        assertNull(CareMath.fuelFraction(bars = null, gaugeSize = 6, percent = 140))
    }

    @Test fun rangeEstimateUsesTheDisplayReading() {
        val m = com.aiyu.ridelink.core.protocol.ClusterModel.NTORQ_U458
        val t = com.aiyu.ridelink.core.protocol.DisplayTelemetry(fuelLevel = 3, averageEconomy = 50)
        // 3 of 5 bars of 5.8 l at the log's 40 km/l; the display's 50 km/l only without a log.
        assertEquals(139, CareMath.rangeEstimate(t, m, gaugeBars = null, tankLitres = null, logKmpl = 40.0))
        assertEquals(174, CareMath.rangeEstimate(t, m, gaugeBars = null, tankLitres = null, logKmpl = null))
        assertEquals(120, CareMath.rangeEstimate(t, m, gaugeBars = null, tankLitres = 5.0, logKmpl = 40.0))
        assertNull(CareMath.rangeEstimate(t, com.aiyu.ridelink.core.protocol.ClusterModel.IQUBE_U347, null, null, 40.0))
    }

    @Test fun distanceOnEachFill() {
        // Fills at 100, 250 and 400 km, odometer now 455 km; newest first like the log.
        val tanks = CareMath.tanks(listOf(fill(250, 4.0), fill(100, 5.0), fill(400, 3.0)), odometerTenths = 4_550)
        assertEquals(listOf(400, 250, 100), tanks.map { it.fill.odometerTenths / 10 })
        assertEquals(55.0, tanks[0].km!!, 0.001)
        assertTrue(tanks[0].open)
        assertEquals(150.0, tanks[1].km!!, 0.001)
        assertFalse(tanks[1].open)
        assertEquals(150.0, tanks[2].km!!, 0.001)
        // No odometer now: the open tank has no distance yet; an odometer behind the fill (typo) gives none either.
        assertNull(CareMath.tanks(listOf(fill(100, 5.0)), null)[0].km)
        assertNull(CareMath.tanks(listOf(fill(100, 5.0)), 900)[0].km)
    }

    @Test fun fuelSummary() {
        val day = 86_400_000L
        val fills = listOf(
            Fill(1, "b", 0, 1_000, 5.0, 500.0, full = true, auto = false),
            Fill(2, "b", 10 * day, 3_000, 4.0, 420.0, full = true, auto = false),
            // No price: left out of the price per litre, still counted in litres.
            Fill(3, "b", 20 * day, 5_000, 2.0, null, full = false, auto = false),
        )
        val s = CareMath.summary(fills, CareMath.tanks(fills, 5_500))
        assertEquals(3, s.fills)
        assertEquals(11.0, s.litres, 0.001)
        assertEquals(920.0, s.spent, 0.001)
        assertEquals(920.0 / 9.0, s.pricePerLitre!!, 0.001)
        assertEquals(200.0, s.kmPerFill!!, 0.001)
        assertEquals(10.0, s.daysPerFill!!, 0.001)
        val empty = CareMath.summary(emptyList(), emptyList())
        assertNull(empty.pricePerLitre)
        assertNull(empty.kmPerFill)
        assertNull(empty.daysPerFill)
    }

    @Test fun monthlySpend() {
        val zone = java.time.ZoneOffset.UTC
        fun at(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).atStartOfDay(zone).toInstant().toEpochMilli()
        val fills = listOf(
            Fill(1, "b", at(2026, 10, 3), 0, 5.0, 500.0, full = true, auto = false),
            Fill(2, "b", at(2026, 10, 20), 100, 4.0, 400.0, full = true, auto = false),
            Fill(3, "b", at(2026, 12, 1), 200, 4.0, null, full = true, auto = false),
        )
        val spend = CareMath.monthlySpend(fills, java.time.YearMonth.of(2026, 12), 3, zone)
        assertEquals(listOf(10, 11, 12), spend.map { it.first.monthValue })
        assertEquals(listOf(900.0, 0.0, 0.0), spend.map { it.second })
    }

    @Test fun serviceProgress() {
        val oil = CareRecord(CareItem.ENGINE_OIL, everyKm = 3000, doneOdometerTenths = 10_000)
        assertEquals(0.5, CareMath.status(oil, 25_000, LocalDate.of(2026, 1, 1)).used!!, 0.001)
        assertNull(CareMath.status(CareRecord(CareItem.PUC, due = LocalDate.of(2026, 2, 1)), null, LocalDate.of(2026, 1, 1)).used)
    }
}
