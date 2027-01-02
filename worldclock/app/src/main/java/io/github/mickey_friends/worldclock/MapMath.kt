package io.github.mickey_friends.worldclock

import java.time.Duration
import java.time.Instant
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.tan

/** Sun, Moon and projections for the map clock. No Android here, so it can be tested. */
private fun rad(d: Double) = Math.toRadians(d)

/** Latitude and longitude of the point with the Sun overhead. */
data class Sun(val lat: Double, val lon: Double) {
    /** The Sun's height in degrees as seen from a place. */
    fun altitude(atLat: Double, atLon: Double): Double {
        val a = rad(atLat)
        val b = rad(lat)
        val s = sin(a) * sin(b) + cos(a) * cos(b) * cos(rad(atLon - lon))
        return Math.toDegrees(asin(s.coerceIn(-1.0, 1.0)))
    }

    /** Latitude of the day and night line at a longitude. */
    fun terminator(atLon: Double): Double {
        val dec = if (kotlin.math.abs(lat) < 0.05) 0.05 else lat
        return Math.toDegrees(atan(-cos(rad(atLon - lon)) / tan(rad(dec))))
    }

    companion object {
        fun at(time: Instant): Sun {
            val d = (time.epochSecond - 946728000) / 86400.0
            val g = rad((357.529 + 0.98560028 * d) % 360)
            val q = (280.459 + 0.98564736 * d) % 360
            val l = rad(q + 1.915 * sin(g) + 0.020 * sin(2 * g))
            val e = rad(23.439 - 0.00000036 * d)
            val dec = Math.toDegrees(asin(sin(e) * sin(l)))
            val ra = Math.toDegrees(atan2(cos(e) * sin(l), cos(l)))
            val gmst = (280.46061837 + 360.98564736629 * d) % 360
            return Sun(dec, wrap(ra - gmst))
        }
    }
}

fun wrap(lon: Double): Double = ((lon + 180) % 360 + 360) % 360 - 180

/** Whether the Sun is up now, and how long until that changes; null if not within a day. */
fun sunEvent(lat: Double, lon: Double, now: Instant): Pair<Boolean, Duration?> {
    fun up(t: Instant) = Sun.at(t).altitude(lat, lon) > -0.833
    val first = up(now)
    var step = 10L
    while (step <= 25 * 60) {
        if (up(now.plusSeconds(step * 60)) != first) {
            var m = step - 10
            while (up(now.plusSeconds((m + 1) * 60)) == first) m++
            return first to Duration.ofMinutes(m + 1)
        }
        step += 10
    }
    return first to null
}

/** Days since the new Moon, to a few hours. */
fun moonAge(now: Instant): Double =
    (((now.epochSecond - 947182440) / 86400.0) % 29.530589 + 29.530589) % 29.530589

enum class Projection(val label: String) {
    MILLER("Miller"), MERCATOR("Mercator"), PETERS("Gall-Peters");

    /** Northing on a sphere of radius one. */
    fun y(lat: Double): Double = when (this) {
        MILLER -> 1.25 * ln(tan(Math.PI / 4 + 0.4 * rad(lat)))
        MERCATOR -> ln(tan(Math.PI / 4 + rad(lat) / 2))
        PETERS -> sin(rad(lat)) / cos(rad(45.0))
    }

    /** Width of the whole world on that sphere. */
    val width: Double get() = if (this == PETERS) 2 * Math.PI * cos(rad(45.0)) else 2 * Math.PI

    val north: Double get() = if (this == MERCATOR) 74.0 else 80.0
    val south: Double get() = -58.0

    /** Height over width of the part of the world shown. */
    val shape: Double get() = (y(north) - y(south)) / width

    /** The latitude that lies this fraction of the way down the map. */
    fun latitude(down: Double): Double {
        val want = y(north) - down * (y(north) - y(south))
        var low = -89.0
        var high = 89.0
        repeat(30) {
            val mid = (low + high) / 2
            if (y(mid) < want) low = mid else high = mid
        }
        return low
    }
}
