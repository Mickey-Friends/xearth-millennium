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

    @Test fun timeUntil() {
        // 15:00Z is 10:00 in Detroit, 15:00 in London, 05:00 in Honolulu.
        assertEquals("lunch in 2h 30m", phrase(next(Place(""), home, winter)))
        assertEquals("wakes in 2h", phrase(next(Place("Pacific/Honolulu"), ZoneId.of("Pacific/Honolulu"), winter)))
        assertEquals("winds down in 7h", phrase(next(Place("Europe/London"), ZoneId.of("Europe/London"), winter)))
        // A bedtime after midnight.
        val owl = Place("", bed = 90)
        assertEquals("bed in 30m", phrase(next(owl, home, Instant.parse("2027-01-01T06:00:00Z"))))
    }

    @Test fun civilizedHours() {
        // 10:00 in Detroit, 05:00 in Honolulu, 15:00 in London.
        assertEquals(Call.GOOD, call(Place(""), home, winter))
        assertEquals(Call.ASLEEP, call(Place("Pacific/Honolulu"), ZoneId.of("Pacific/Honolulu"), winter))
        assertEquals(Call.EARLY, call(Place("", wake = 9 * 60 + 30), home, winter))
        assertEquals(Call.LATE, call(Place("", bed = 10 * 60 + 30), home, winter))
        assertEquals(Call.GOOD, call(Place("", bed = 90), home, winter))
        assertEquals(-1, soonest(listOf(Place("")), home, winter))
        assertEquals(1, soonest(listOf(Place(""), Place("", lunch = 10 * 60 + 20)), home, winter))
    }

    @Test fun typedTimes() {
        assertEquals(420, parseClock("7"))
        assertEquals(450, parseClock("07:30"))
        assertEquals(1380, parseClock("2300"))
        assertEquals(null, parseClock("25:00"))
    }

    @Test fun datesAcrossThePacific() {
        val hnl = ZoneId.of("Pacific/Honolulu")
        val cxi = ZoneId.of("Pacific/Kiritimati")
        val midnight = Instant.parse("2027-01-01T10:00:00Z")
        assertEquals(-1L, relativeDay(hnl, home, midnight.minusSeconds(1)))
        assertEquals(0L, relativeDay(hnl, home, midnight))
        assertEquals(1L, relativeDay(cxi, home, midnight))
        assertEquals(0L, relativeDay(home, home, midnight))
        assertEquals(midnight, nextDayBoundary(hnl, midnight.minusSeconds(1)))
        assertEquals(2L, relativeDay(cxi, ZoneId.of("Etc/GMT+12"), midnight))
    }

    @Test fun offsetsFromHome() {
        assertEquals("+5h", offset(ZoneId.of("Europe/London"), home, winter))
        assertEquals("-5h", offset(ZoneId.of("Pacific/Honolulu"), home, winter))
        assertEquals("+8h", offset(ZoneId.of("Africa/Addis_Ababa"), home, winter))
        assertEquals("+10:30", offset(ZoneId.of("Asia/Kolkata"), home, winter))
        assertEquals("", offset(home, home, winter))
    }
}
