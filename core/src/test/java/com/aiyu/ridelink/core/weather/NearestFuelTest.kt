package com.aiyu.ridelink.core.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NearestFuelTest {
    @Test fun closestOfNodesAndWayCentres() {
        // 0.009 deg of latitude is about 1001 m; the way's centre is about 500 m away.
        val json = """{"elements":[
            {"type":"node","id":1,"lat":12.979,"lon":77.59},
            {"type":"way","id":2,"center":{"lat":12.9745,"lon":77.59}},
            {"type":"relation","id":3}
        ]}"""
        assertEquals(500.0, WeatherRepository.nearestFuel(json, 12.97, 77.59)!!.toDouble(), 2.0)
    }

    @Test fun noneFound() {
        assertNull(WeatherRepository.nearestFuel("""{"elements":[]}""", 12.97, 77.59))
    }
}
