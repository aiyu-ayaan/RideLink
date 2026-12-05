package com.aiyu.ridelink.core.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VirtualDisplayTest {
    private val state = VirtualDisplay.Ride(speedKmh = 42, odometerTenths = 12_345, fuelStep = 4, tripTenths = 87, economyKmpl = 48)

    /** Every BLE model's frames, read back the way the app reads a real display, give the values the ride holds. */
    @Test fun telemetryRoundTripsForEveryBleModel() {
        ClusterModel.entries.filter { it.family != ClusterFamily.SPP }.forEach { m ->
            var t = DisplayTelemetry()
            VirtualDisplay(m).frames(state).forEach { t = t.merge(FrameCrypto.decode(m, it), m.family) }
            assertEquals(m.name, 42, t.speedKmh)
            assertEquals(m.name, 12_345, t.odometerTenths)
            assertEquals(m.name, 87, t.tripTenths)
            if (m.family == ClusterFamily.IQUBE) assertEquals(m.name, 60, t.evBatteryPercent)
            else if (m.fuelPercent) assertEquals(m.name, 4 * 100 / 6, t.fuelPercent(m))
            else assertEquals(m.name, 4, t.fuelBars(m))
            // No distance to empty, so the app's estimate is what the rider sees (EVs send their own).
            if (m.family != ClusterFamily.IQUBE) assertEquals(m.name, 0, t.rangeKm ?: 0)
        }
    }

    @Test fun readsTextTheWayTheDisplayDoes() {
        val m = ClusterModel.APACHE_U507
        val sent = FrameCrypto.encode(m, ClusterProtocol.riderName("Rider"))
        assertEquals("TEXT rider 'Rider'", VirtualDisplay(m).receive(sent))
    }

    /** Every BLE model's own display reads the app's text for that model as sent. */
    @Test fun everyModelReadsItsOwnText() {
        val bad = ClusterModel.entries.filter { it.family != ClusterFamily.SPP }.mapNotNull { m ->
            val shown = VirtualDisplay(m).receive(FrameCrypto.encode(m, ClusterProtocol.riderName("Rider")))
            if (shown == "TEXT rider 'Rider'") null else "${m.name}: $shown"
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    /** Issue #79 on the emulator: the app set to a 0xEA Apache, the display a U507 (0xEB), text arrives XOR 0x01. */
    @Test fun wrongModelPickGarblesText() {
        val sent = FrameCrypto.encode(ClusterModel.APACHE_U796, ClusterProtocol.riderName("Test caller"))
        val shown = VirtualDisplay(ClusterModel.APACHE_U507).receive(sent)!!
        assertNotEquals("TEXT rider 'Test caller'", shown)
        assertTrue(shown, shown.startsWith("TEXT rider 'Udru!b`mmds"))
    }

    @Test fun addressCarriesTheModel() {
        ClusterModel.entries.forEach { assertEquals(it, VirtualDisplay.modelOf(VirtualDisplay.address(it))) }
        assertNull(VirtualDisplay.modelOf("AA:BB:CC:DD:EE:FF"))
        assertTrue(VirtualDisplay.isVirtual(VirtualDisplay.address(ClusterModel.RAIDER)))
    }

    @Test fun rideMovesOn() {
        val next = state.next()
        assertTrue(next.odometerTenths >= state.odometerTenths)
        assertTrue(next.speedKmh in 0..90)
    }
}
