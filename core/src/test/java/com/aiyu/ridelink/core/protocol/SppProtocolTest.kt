package com.aiyu.ridelink.core.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Classic Bluetooth Ntorq lines (NTORQ.md, "Classic Bluetooth (SPP)"; SppSendDataToCluster, N251SppsendNavigationData). */
class SppProtocolTest {
    private fun str(b: ByteArray) = b.toString(Charsets.US_ASCII)
    private val status = ClusterProtocol.PhoneStatus(
        batteryPercent = 85, signalLevel = 3, networkType = 4,
        hour12 = 9, minute = 5, second = 7, isPm = true, day = 4, month = 11, year = 2026, missedCalls = 2,
    )

    @Test fun statusLines() {
        val (mobile, name) = SppProtocol.status(status, "Ayaan R.")
        assertEquals("M#-89#85#2", str(mobile))
        assertEquals("N1#Ayaan RX#09050701#120#", str(name))
        assertEquals("N1#Rider#09050701#60#", str(SppProtocol.status(status.copy(overSpeedKmh = 60), "")[1]))
    }

    @Test fun navigationLines() {
        fun nav(m: Maneuver, d: Int, stopped: Boolean = false) =
            SppProtocol.navigation(ClusterProtocol.NavStep(d, 600, 2_000, m, "", stopped))?.let(::str)
        assertEquals("G#Turn left#300#After#2000#10", nav(Maneuver.LEFT, 290))
        assertEquals("G#Turn right##-> -> ->#2000#10", nav(Maneuver.RIGHT, 40))
        assertEquals("G#Turn left##<- <- <-#2000#10", nav(Maneuver.LEFT, 40))
        assertEquals("G#Stay Same Rd#1500#For#2000#10", nav(Maneuver.LEFT, 1_510))
        assertEquals("G#You Arrived###2000#10", nav(Maneuver.DESTINATION, 0, stopped = true))
        assertNull(nav(Maneuver.LEFT, 100, stopped = true))
        assertEquals(1, ClusterProtocol.navigation(ClusterModel.NTORQ_SPP, ClusterProtocol.NavStep(290, 600, 2_000, Maneuver.LEFT, "")).size)
    }

    @Test fun binaryFramesAreTranslatedOrDropped() {
        assertEquals("CMom#", str(SppProtocol.translate(ClusterProtocol.caller("Mom")).single()))
        assertEquals("I9876543210#", str(SppProtocol.translate(ClusterProtocol.smsSender("+91 98765 43210")).single()))
        assertEquals("H#Pune##", str(SppProtocol.translate(ClusterProtocol.location("Pune")).single()))
        assertTrue(SppProtocol.translate(ClusterProtocol.status(ClusterModel.NTORQ_SPP, status)).isEmpty())
        assertTrue(SppProtocol.translate(ClusterProtocol.riderName("A")).isEmpty())
        val line = "M#-89#85#2".toByteArray()
        assertTrue(SppProtocol.translate(line).single() === line)
    }

    @Test fun sppPickIsKept() {
        assertEquals(ClusterModel.NTORQ_SPP, ClusterModel.resolve(ClusterModel.NTORQ_SPP, ClusterModel.NTORQ_SMARTXONNECT))
        assertNull(ClusterModel.NTORQ_SPP.mtu)
    }
}
