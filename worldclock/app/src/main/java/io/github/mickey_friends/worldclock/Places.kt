package io.github.mickey_friends.worldclock

import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

/** A place on the widget. An empty zone is Home: whatever zone the phone is in. */
data class Place(val zone: String, val nickname: String = "") {
    val name: String
        get() = nickname.ifBlank { if (zone.isEmpty()) "Home" else city(zone) }

    fun zoneId(home: ZoneId): ZoneId = if (zone.isEmpty()) home else ZoneId.of(zone)
}

const val MOST_PLACES = 6

val DEFAULT_PLACES = listOf(
    Place(""), Place("Pacific/Honolulu"), Place("Europe/London"), Place("Africa/Addis_Ababa"),
)

fun city(zone: String): String = zone.substringAfterLast('/').replace('_', ' ')

fun encode(places: List<Place>): String =
    places.joinToString("\n") { it.zone + "\t" + it.nickname.replace('\t', ' ').replace('\n', ' ') }

fun decode(text: String?): List<Place> {
    if (text == null) return DEFAULT_PLACES
    val known = ZoneId.getAvailableZoneIds()
    val places = text.split('\n').mapNotNull { line ->
        val zone = line.substringBefore('\t')
        if ('\t' in line && (zone.isEmpty() || zone in known)) Place(zone, line.substringAfter('\t')) else null
    }.take(MOST_PLACES)
    return places.ifEmpty { DEFAULT_PLACES }
}

/** Hours ahead of or behind home, such as "+5h" or "-4:30". Empty when they agree. */
fun offset(place: ZoneId, home: ZoneId, at: Instant): String {
    val minutes = (place.rules.getOffset(at).totalSeconds - home.rules.getOffset(at).totalSeconds) / 60
    if (minutes == 0) return ""
    val sign = if (minutes > 0) "+" else "-"
    val hours = abs(minutes) / 60
    val rest = abs(minutes) % 60
    return if (rest == 0) "$sign${hours}h" else "$sign$hours:" + rest.toString().padStart(2, '0')
}
