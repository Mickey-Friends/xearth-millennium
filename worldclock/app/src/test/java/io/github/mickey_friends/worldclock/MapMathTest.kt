package io.github.mickey_friends.worldclock

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapMathTest {
    private val now = Instant.parse("2027-01-02T02:10:00Z")

    @Test fun sunOverAustraliaInEarlyJanuary() {
        val sun = Sun.at(now)
        assertEquals(-22.9, sun.lat, 0.3)
        assertEquals(148.4, sun.lon, 0.6)
    }

    @Test fun terminatorIsTheHorizon() {
        val sun = Sun.at(now)
        for (lon in -170..170 step 20) assertEquals(0.0, sun.altitude(sun.terminator(lon.toDouble()), lon.toDouble()), 0.01)
    }

    @Test fun delhiSetsAboutHalfPastFive() {
        val (up, wait) = sunEvent(28.57, 77.2, now)
        assertTrue(up)
        // 07:40 there; sunset is near 17:36.
        assertEquals(596.0, wait!!.toMinutes().toDouble(), 8.0)
    }

    @Test fun projectionsRunNorthToSouth() {
        for (p in Projection.entries) {
            assertEquals(p.north, p.latitude(0.0), 0.01)
            assertEquals(p.south, p.latitude(1.0), 0.01)
            assertTrue(p.shape > 0.3 && p.shape < 0.8)
        }
    }

    @Test fun longitudesWrap() {
        assertEquals(-170.0, wrap(190.0), 1e-9)
        assertEquals(170.0, wrap(-190.0), 1e-9)
    }
}
