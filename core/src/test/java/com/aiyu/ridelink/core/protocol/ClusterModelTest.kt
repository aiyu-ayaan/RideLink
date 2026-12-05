package com.aiyu.ridelink.core.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Families, capabilities, link options and model resolution (development/docs/vehicles/FEATURES.md, INVENTORY.md). */
class ClusterModelTest {
    @Test fun capabilityDefaultsPerFamily() {
        val sx = ClusterModel.NTORQ_SMARTXONNECT.capabilities
        assertFalse(sx.music); assertFalse(sx.weather); assertTrue(sx.location); assertTrue(sx.smsSender); assertTrue(sx.birthday)
        val ju = ClusterModel.NTORQ_U812.capabilities
        assertTrue(ju.music); assertTrue(ju.weather); assertTrue(ju.socialCounts); assertFalse(ju.smsSender)
        assertTrue(ClusterModel.NTORQ_U577_PREMIUM.hasTft)
        assertFalse(ClusterModel.NTORQ_U577_BASE.hasTft)
        assertFalse(ClusterModel.NTORQ_U716.hasLocation)
        ClusterModel.entries.forEach { assertEquals(it.name, !it.capabilities.fuel, it.capabilities.battery) }
    }

    @Test fun onlyNtorqModelsAreDetected() {
        val frames = listOf(byteArrayOf(0x5A, 0x16), byteArrayOf(0x5B, 0x42), byteArrayOf(0x5A, 0x6B), byteArrayOf(0x5A, 0x29))
        frames.forEach { f -> ClusterModel.detect(f)?.let { assertTrue(it.name, it.isNtorq) } }
    }

    @Test fun resolveKeepsSmartXonnectRuleForNtorq() {
        val sx = ClusterModel.NTORQ_SMARTXONNECT
        assertEquals(ClusterModel.DEFAULT, ClusterModel.resolve(null, null))
        assertEquals(sx, ClusterModel.resolve(null, sx))
        assertEquals(sx, ClusterModel.resolve(ClusterModel.NTORQ_U812, sx))
        assertEquals(ClusterModel.NTORQ_U716, ClusterModel.resolve(ClusterModel.NTORQ_U716, ClusterModel.NTORQ_U577_PREMIUM))
    }

    @Test fun nameRoundTripAndUnknownNamesAreAuto() {
        ClusterModel.entries.forEach { assertEquals(it, ClusterModel.byName(it.name)) }
        assertNull(ClusterModel.byName("MODEL_FROM_A_NEWER_APP"))
        assertNull(ClusterModel.byName(null))
    }

    @Test fun linkOptions() {
        ClusterModel.entries.filter { it.isNtorq && it.family != ClusterFamily.SPP }.forEach { assertEquals(it.name, ClusterProtocol.MTU, it.mtu) }
        assertEquals(ClusterProtocol.SMARTXONNECT_NAV_RESEND_MS, ClusterProtocol.navResendMs(ClusterModel.NTORQ_SMARTXONNECT))
        assertEquals(ClusterProtocol.NAV_RESEND_MS, ClusterProtocol.navResendMs(ClusterModel.NTORQ_U812))
    }

    @Test fun everyModelHasASeries() {
        assertTrue(ClusterModel.entries.filter { it.name.startsWith("NTORQ_") }.all { it.series == Series.NTORQ })
    }

    @Test fun tankSizesFromTheSpecSheets() {
        assertEquals(5.8, ClusterModel.NTORQ_U458.tankLitres!!, 0.01)
        assertEquals(10.0, ClusterModel.RAIDER.tankLitres!!, 0.01)
        assertEquals(12.0, ClusterModel.APACHE_U507.tankLitres!!, 0.01)
        assertEquals(14.0, ClusterModel.RONIN.tankLitres!!, 0.01)
        assertEquals(null, ClusterModel.IQUBE_U347.tankLitres)
        ClusterModel.entries.filter { it.capabilities.fuel }.forEach { assertTrue(it.name, (it.tankLitres ?: 0.0) > 0) }
    }
}
