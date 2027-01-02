package io.github.mickey_friends.worldclock

import android.content.Context
import java.text.Normalizer
import java.time.ZoneId
import java.util.Locale

/** One thing the city field can offer. An empty zone is Home. */
data class Choice(
    val title: String, val town: String, val zone: String,
    val lat: Double? = null, val lon: Double? = null,
) {
    override fun toString() = title
}

const val HOME = "Home (phone)"

/**
 * Offline lookup of cities by name and US places by ZIP code, from GeoNames
 * (CC BY 4.0). See tools/make_cities.py for the file columns.
 */
class Gazetteer(cityLines: Sequence<String>, zipLines: Sequence<String>) {
    private val known = ZoneId.getAvailableZoneIds()

    private class City(val f: List<String>) {
        val name = fold(f[0])
        val ascii = fold(f[1])
        val within = listOf(fold(f[2]), fold(f[3]), fold(f[4]))
        val people = f[9].toLongOrNull() ?: 0L
    }

    private val cities = cityLines.map { City(it.split('\t')) }.toList()

    /** Sorted by code, which is how the file is written. */
    private val zips = zipLines.toList()

    /** Zone names newer than an older phone knows. */
    private fun usable(zone: String): String? =
        (if (zone in known) zone else OLDER[zone])?.takeIf { it in known }

    /**
     * Digits search ZIP codes. Anything else matches the start of a city name, with
     * text after a comma narrowing by region or country ("Portland, OR"). Exact names
     * come first, then larger places, counting those in [country] three times over.
     */
    fun search(query: String, country: String = "", limit: Int = 40): List<Choice> {
        val text = fold(query)
        if (text.length < 2) return emptyList()
        if (text.all { it.isDigit() || it == '-' }) return zip(text.substringBefore('-'), limit)
        val parts = text.split(',').map { it.trim() }
        val wanted = parts[0]
        if (wanted.length < 2) return emptyList()
        val narrow = parts.drop(1).filter { it.isNotEmpty() }
        val found = cities.filter { city ->
            (city.name.startsWith(wanted) || city.ascii.startsWith(wanted)) &&
                narrow.all { part -> city.within.any { it.startsWith(part) } }
        }.sortedWith(
            // A short exact name, such as San in Mali, should not jump ahead of everything.
            compareBy<City> { if (wanted.length >= 4 && (it.name == wanted || it.ascii == wanted)) 0 else 1 }
                .thenByDescending { it.people * if (it.f[5] == country) 3 else 1 },
        ).asSequence().mapNotNull { city ->
            val f = city.f
            val zone = usable(f[8]) ?: return@mapNotNull null
            val region = if (f[2].isEmpty() || f[2] == f[0]) "" else ", " + f[2]
            Choice("${f[0]}$region, ${f[4]}", f[1].ifBlank { f[0] }, zone, f[6].toDouble(), f[7].toDouble())
        }.take(limit).toMutableList()
        if ("home".startsWith(wanted)) found.add(0, Choice(HOME, "", ""))
        // Zones named for places too small for the city list, such as Pacific islands.
        val listed = found.map { fold(it.town) }.toSet()
        found += known.filter { '/' in it && !it.startsWith("Etc/") && !it.startsWith("SystemV/") }
            .filter { fold(city(it)).startsWith(wanted) && fold(city(it)) !in listed && narrow.isEmpty() }
            .sorted()
            .map { Choice("${city(it)} (time zone, ${it.substringBefore('/')})", city(it), it) }
        return found
    }

    private fun zip(digits: String, limit: Int): List<Choice> {
        if (digits.length < 3) return emptyList()
        var at = zips.binarySearch { it.substring(0, 5).compareTo(digits) }
        if (at < 0) at = -at - 1
        return zips.asSequence().drop(at).takeWhile { it.startsWith(digits) }.mapNotNull { line ->
            val f = line.split('\t')
            val zone = usable(f[5]) ?: return@mapNotNull null
            Choice("${f[0]} ${f[1]}, ${f[2]}", f[1], zone, f[3].toDouble(), f[4].toDouble())
        }.take(limit).toList()
    }

    /** What to save for text typed without picking from the list; null when unsure. */
    fun exact(typed: String, country: String = ""): Choice? {
        val text = fold(typed)
        val found = search(typed, country)
        if (text.length >= 5 && text.take(5).all { it.isDigit() }) {
            return found.firstOrNull { it.title.startsWith(text.take(5)) }
        }
        val name = text.substringBefore(',').trim()
        return found.firstOrNull { fold(it.town) == name }
    }

    companion object {
        private val OLDER = mapOf(
            "Europe/Kyiv" to "Europe/Kiev", "America/Nuuk" to "America/Godthab",
            "America/Ciudad_Juarez" to "America/Denver", "Pacific/Kanton" to "Pacific/Enderbury",
        )
        private val MARKS = Regex("\\p{M}")

        fun fold(s: String): String {
            val plain = if (s.any { it.code > 127 }) MARKS.replace(Normalizer.normalize(s, Normalizer.Form.NFD), "") else s
            return plain.lowercase(Locale.ROOT).trim()
        }

        private var loaded: Gazetteer? = null

        /** Takes a moment the first time; call it off the main thread where that matters. */
        @Synchronized
        fun get(context: Context): Gazetteer = loaded ?: Gazetteer(
            context.assets.open("cities.tsv").bufferedReader().readLines().asSequence(),
            context.assets.open("zips.tsv").bufferedReader().readLines().asSequence(),
        ).also { loaded = it }
    }
}
