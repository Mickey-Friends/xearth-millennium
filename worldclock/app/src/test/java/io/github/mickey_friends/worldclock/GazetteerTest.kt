package io.github.mickey_friends.worldclock

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GazetteerTest {
    private fun lines(name: String) = File("src/main/assets/$name").readLines().asSequence()
    private val places = Gazetteer(lines("cities.tsv"), lines("zips.tsv"))

    @Test fun sanOffersSanFrancisco() {
        val top = places.search("san", "US").take(6).map { it.town }
        assertTrue(top.toString(), "San Francisco" in top)
        assertTrue(top.toString(), "San" !in top)
        val first = places.search("san francisco, ca", "US").first()
        assertEquals("San Francisco, California, United States", first.title)
        assertEquals("America/Los_Angeles", first.zone)
    }

    @Test fun zipCodes() {
        val found = places.search("94501").single()
        assertEquals("94501 Alameda, CA", found.title)
        assertEquals("America/Los_Angeles", found.zone)
        assertEquals("Alameda", places.exact("94501-1234")?.town)
        assertTrue(places.search("945").size > 5)
        assertEquals("America/Phoenix", places.exact("85001")?.zone)
    }

    @Test fun typedWithoutPicking() {
        assertEquals("America/Los_Angeles", places.exact("San Francisco", "US")?.zone)
        assertNull(places.exact("san fr", "US"))
        assertEquals("Pacific/Kiritimati", places.exact("Kiritimati")?.zone)
    }

    @Test fun chosenCitySurvivesSaving() {
        val saved = listOf(Place("America/Los_Angeles", town = "San Francisco", lat = 37.7749, lon = -122.4194))
        assertEquals(saved, decode(encode(saved)))
        assertEquals("San Francisco", decode(encode(saved)).single().name)
        assertEquals("London", decode("Europe/London\t").single().name)
    }
}
