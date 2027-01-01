package io.github.mickey_friends.worldclock

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class PlacesTest {
    private val home = ZoneId.of("America/Detroit")
    private val winter = Instant.parse("2027-01-01T15:00:00Z")

    @Test fun namesAndNicknames() {
        assertEquals("Home", Place("").name)
        assertEquals("Addis Ababa", Place("Africa/Addis_Ababa").name)
        assertEquals("Uncle Bob", Place("Europe/London", "Uncle Bob").name)
    }

    @Test fun savedPlacesComeBack() {
        val places = listOf(Place("", "Us"), Place("Europe/London", "Uncle Bob"), Place("Pacific/Honolulu"))
        assertEquals(places, decode(encode(places)))
        assertEquals(DEFAULT_PLACES, decode(null))
        assertEquals(DEFAULT_PLACES, decode("Nowhere/City\t"))
    }

    @Test fun offsetsFromHome() {
        assertEquals("+5h", offset(ZoneId.of("Europe/London"), home, winter))
        assertEquals("-5h", offset(ZoneId.of("Pacific/Honolulu"), home, winter))
        assertEquals("+8h", offset(ZoneId.of("Africa/Addis_Ababa"), home, winter))
        assertEquals("+10:30", offset(ZoneId.of("Asia/Kolkata"), home, winter))
        assertEquals("", offset(home, home, winter))
    }
}
