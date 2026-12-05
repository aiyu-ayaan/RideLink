package com.aiyu.ridelink.core.nav

import com.aiyu.ridelink.core.protocol.ClusterProtocol
import com.aiyu.ridelink.core.protocol.Maneuver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

/** Posts captured from Maps 26.49 (Live Update) on a Pune route, 2026-12-05. */
class MapsRouteTest {
    private val now = LocalTime.of(22, 0)
    private val route = MapsRoute()

    private fun post(title: String, progress: Int, max: Int, icon: Maneuver? = Maneuver.RIGHT, sub: String = "Arrive 10:44 PM") =
        route.update(MapsNotificationParser.parse(title, null, sub, icon, now), progress, max, icon != null)

    @Test fun routeLeftComesFromProgress() {
        val s = post("140 m · Turn right onto Someshwar Wadi Rd", 158, 19_787)!!
        assertEquals(140, s.distanceToTurnM)
        assertEquals(19_787 - 158, s.distanceLeftM)
        assertEquals(44 * 60L, s.etaSeconds)
    }

    /** Maps drops the distance for the last ~50 m; the countdown carries on from the turn's anchor, not 0 m. */
    @Test fun turnWithoutDistanceCountsDownFromItsAnchor() {
        post("60 m · Turn right onto Someshwar Wadi Rd", 235, 19_787)
        assertEquals(45, post("Turn right onto Someshwar Wadi Rd", 250, 19_787)!!.distanceToTurnM)
        assertEquals(30, post("Turn right onto Someshwar Wadi Rd", 265, 19_787)!!.distanceToTurnM)
        assertEquals(0, post("Turn right onto Someshwar Wadi Rd", 300, 19_787)!!.distanceToTurnM)
    }

    @Test fun anchorBelongsToOneTurn() {
        post("60 m · Turn right onto Someshwar Wadi Rd", 235, 19_787)
        assertEquals(0, post("Turn left onto Baner Rd", 250, 19_787, Maneuver.LEFT)!!.distanceToTurnM)
    }

    /** A reroute is a new route: a new progressMax drops the old anchor. */
    @Test fun rerouteShowsReroutingAndDropsTheAnchor() {
        post("60 m · Turn right onto Someshwar Wadi Rd", 235, 19_787)
        val r = post("Rerouting...", 0, 19_787, icon = null, sub = "Arrive ")!!
        assertTrue(r.rerouting)
        assertEquals(ClusterProtocol.REROUTING, r.instruction)
        assertEquals(19_787 - 235, r.distanceLeftM)
        assertEquals(0, post("Turn right onto Someshwar Wadi Rd", 10, 20_141)!!.distanceToTurnM)
    }

    @Test fun otherPostsStayIgnored() {
        assertNull(post("Starting navigation…", 0, 20_141, icon = null, sub = ""))
        post("140 m · Turn right onto Someshwar Wadi Rd", 158, 19_787)
        assertNull(post("Rerouting...", 40, 19_787, icon = null, sub = "Arrive "))
        assertNull(post("Location sharing", 0, 0, icon = null, sub = ""))
    }

    @Test fun olderMapsWithoutProgressPassesThrough() {
        val s = route.update(MapsNotificationParser.parse("300 m", "Turn right onto MG Road", "12 min · 4.5 km · 10:42 ETA"), 0, 0, true)!!
        assertEquals(300, s.distanceToTurnM)
        assertEquals(4_500, s.distanceLeftM)
    }
}
