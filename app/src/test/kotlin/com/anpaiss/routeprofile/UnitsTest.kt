package com.anpaiss.routeprofile

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class UnitsTest {
    @After fun metric() { Units.imperialDistance = false; Units.imperialElevation = false }

    @Test fun `metric as before`() {
        assertEquals("350 m", Units.distance(347.0))
        assertEquals("1.0 km", Units.distance(996.0))
        assertEquals("245 m", Units.heightText(245.0))
        assertEquals("NEXT 10 KM", Zoom.AHEAD_10.label())
        assertEquals("500 m", Units.span(500.0))
        assertEquals("Cat 4 — climbs from 80 m of ascent (e.g. 1 km at 8 %)", ClimbCategory.CAT4.description)
    }

    @Test fun `miles and feet, the two settings apart`() {
        Units.imperialDistance = true
        assertEquals("800 ft", Units.distance(244.0))
        assertEquals("0.2 mi", Units.distance(400.0))
        assertEquals("2.3 mi", Units.long1(3_700.0))
        assertEquals("NEXT 6.2 MI", Zoom.AHEAD_10.label())
        assertEquals("245 m", Units.heightText(245.0))      // elevation still metric
        Units.imperialElevation = true
        assertEquals("804 ft", Units.heightText(245.0))
        assertEquals("Cat 4 — climbs from 262 ft of ascent (e.g. 0.6 mi at 8 %)", ClimbCategory.CAT4.description)
    }
}
