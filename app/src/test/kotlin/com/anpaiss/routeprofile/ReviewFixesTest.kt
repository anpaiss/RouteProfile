package com.anpaiss.routeprofile

import com.anpaiss.routeprofile.ProfileDataType.Companion.forDrawing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewFixesTest {

    @Test fun `996 m is 1 km, not 1000 m`() {
        assertEquals("990 m", ClimbFieldDataType.distance(994.0))
        assertEquals("1.0 km", ClimbFieldDataType.distance(996.0))
    }

    @Test fun `a Karoo climb aligned before the start is cut at 0`() {
        // flat 0-100 m, then +10 % to 1100 m: the Karoo says the climb starts at -30 m, 1130 m long, +100 m
        val elev = { m: Double -> if (m <= 100.0) 500.0 else 500.0 + (minOf(m, 1100.0) - 100.0) * 0.1 }
        val placed = ClimbDetector.align(listOf(ClimbSpan(-30.0, 1130.0, 0.0, 100.0)), emptyList(), elev, 1100.0)!!
        assertEquals(0.0, placed[0].startM, 0.0)
        assertEquals(1100.0, placed[0].lengthM, 1e-9)
    }

    @Test fun `no route draws the same whatever the grade and the position`() {
        val a = ProfileState(gradePct = 3.0, posM = 10.0, paused = true).forDrawing()
        val b = ProfileState(gradePct = 9.0, posM = 50.0, paused = true).forDrawing()
        assertEquals(a, b)
        val s = ProfileState.sample()
        assertNull(s.copy(betterTop = 60.0 to 500.0).forDrawing().betterTop)   // not the CLIMB view
    }

    @Test fun `a tap is urgent, a new position is not`() {
        val s = ProfileState.sample()
        assertTrue(ProfileDataType.urgent(s, s.copy(zoom = Zoom.CLIMB)))
        assertTrue(ProfileDataType.urgent(s, s.copy(paused = true)))
        assertFalse(ProfileDataType.urgent(s, s.copy(posM = 15_000.0, gradePct = 7.0)))
    }

    @Test fun `turning the location off redraws at once`() {
        val s = ProfileState.sample()
        assertTrue(ProfileDataType.urgent(s, s.copy(posM = null, locationOff = true)))
    }
}
