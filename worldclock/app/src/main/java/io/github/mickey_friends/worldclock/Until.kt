package io.github.mickey_friends.worldclock

import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** The next turn in someone's day, and how long until it. */
data class Next(val what: String, val minutes: Long)

private const val DAY = 24 * 60

fun next(place: Place, zone: ZoneId, now: Instant): Next {
    val local = now.atZone(zone)
    val turns = listOf(
        "wakes" to place.wake,
        "lunch" to place.lunch,
        "winds down" to (place.bed - 60 + DAY) % DAY,
        "bed" to place.bed,
    )
    return turns.map { (what, minute) ->
        val time = LocalTime.of(minute / 60, minute % 60)
        var at = ZonedDateTime.of(local.toLocalDate(), time, zone)
        if (!at.isAfter(local)) at = ZonedDateTime.of(local.toLocalDate().plusDays(1), time, zone)
        // Round up, so a wait never reads as over before it is.
        Next(what, (Duration.between(local, at).seconds + 59) / 60)
    }.minBy { it.minutes }
}

/** "in 40m", "in 2h", "in 2h 15m". Long waits are given to the quarter hour. */
fun phrase(next: Next): String {
    val m = if (next.minutes < 60) next.minutes else (next.minutes + 7) / 15 * 15
    val wait = when {
        m < 60 -> "${m}m"
        m % 60 == 0L -> "${m / 60}h"
        else -> "${m / 60}h ${m % 60}m"
    }
    return "${next.what} in $wait"
}

fun clockText(minute: Int): String = "%d:%02d".format(minute / 60, minute % 60)

/** Reads "7", "07:30" or "2300"; null when it is not a time. */
fun parseClock(text: String): Int? {
    val t = text.trim()
    val match = Regex("""(\d{1,2})(?::?(\d{2}))?""").matchEntire(t) ?: return null
    val hour = match.groupValues[1].toInt()
    val minute = match.groupValues[2].ifEmpty { "0" }.toInt()
    return if (hour < 24 && minute < 60) hour * 60 + minute else null
}

/** Whether someone's own hours make this a civilized time to ring them. */
enum class Call(val words: String) {
    GOOD("good to call"), EARLY("just up"), LATE("winding down"), ASLEEP("asleep")
}

/** The first hour up and the last before bed are for asking only if it matters. */
fun call(place: Place, zone: ZoneId, now: Instant): Call {
    val local = now.atZone(zone)
    val up = (local.hour * 60 + local.minute - place.wake + DAY) % DAY
    val day = (place.bed - place.wake + DAY) % DAY
    return when {
        up >= day -> Call.ASLEEP
        up < 60 -> Call.EARLY
        day - up <= 60 -> Call.LATE
        else -> Call.GOOD
    }
}

/** The place whose day turns next, if that is within the hour; otherwise -1. */
fun soonest(places: List<Place>, home: ZoneId, now: Instant): Int {
    val waits = places.map { next(it, it.zoneId(home), now).minutes }
    val least = waits.minOrNull() ?: return -1
    return if (least <= 60) waits.indexOf(least) else -1
}
