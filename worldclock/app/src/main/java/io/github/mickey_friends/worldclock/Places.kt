package io.github.mickey_friends.worldclock

import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

/** A place on the widget. An empty zone is Home: whatever zone the phone is in. */
data class Place(
    val zone: String,
    val nickname: String = "",
    /** Usual hours, in minutes after local midnight. Placeholders until edited. */
    val wake: Int = 7 * 60,
    val lunch: Int = 12 * 60 + 30,
    val bed: Int = 23 * 60,
    /** The city or ZIP place chosen, and where it is. Empty for a bare time zone. */
    val town: String = "",
    val lat: Double? = null,
    val lon: Double? = null,
) {
    val name: String
        get() = nickname.ifBlank { if (zone.isEmpty()) "Home" else town.ifBlank { city(zone) } }

    fun zoneId(home: ZoneId): ZoneId = if (zone.isEmpty()) home else ZoneId.of(zone)
}

const val MOST_PLACES = 6

val DEFAULT_PLACES = listOf(
    Place(""), Place("Pacific/Honolulu"), Place("Europe/London"), Place("Africa/Addis_Ababa"),
)

fun city(zone: String): String = zone.substringAfterLast('/').replace('_', ' ')

fun encode(places: List<Place>): String =
    places.joinToString("\n") {
        listOf(it.zone, plain(it.nickname), it.wake, it.lunch, it.bed, plain(it.town), it.lat ?: "", it.lon ?: "")
            .joinToString("\t")
    }

private fun plain(text: String) = text.replace('\t', ' ').replace('\n', ' ')

fun decode(text: String?): List<Place> {
    if (text == null) return DEFAULT_PLACES
    val known = ZoneId.getAvailableZoneIds()
    val places = text.split('\n').mapNotNull { line ->
        val part = line.split('\t')
        val zone = part[0]
        if (part.size >= 2 && (zone.isEmpty() || zone in known)) {
            val usual = Place(zone, part[1])
            fun at(i: Int, other: Int) = part.getOrNull(i)?.toIntOrNull()?.takeIf { it in 0 until 24 * 60 } ?: other
            usual.copy(
                wake = at(2, usual.wake), lunch = at(3, usual.lunch), bed = at(4, usual.bed),
                town = part.getOrNull(5).orEmpty(),
                lat = part.getOrNull(6)?.toDoubleOrNull(), lon = part.getOrNull(7)?.toDoubleOrNull(),
            )
        } else null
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

/** Calendar day relative to the phone, not the number of hours from it. */
fun relativeDay(place: ZoneId, home: ZoneId, at: Instant): Long =
    at.atZone(place).toLocalDate().toEpochDay() - at.atZone(home).toLocalDate().toEpochDay()

/** atStartOfDay follows zone rules, including a local midnight skipped by a clock change. */
fun nextDayBoundary(zone: ZoneId, now: Instant): Instant =
    now.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant()
