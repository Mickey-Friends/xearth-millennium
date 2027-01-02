package io.github.mickey_friends.worldclock

import android.content.Context

/** Where a banner goes, if anywhere. */
enum class Banner(val label: String) { OFF("Off"), ABOVE("Above the map"), BELOW("Below the map") }

/** Every part of the map clock, each one optional. One design for all map widgets. */
data class MapOptions(
    val header: Boolean = true,
    val hours24: Boolean = true,
    val date: Boolean = true,
    val utc: Boolean = true,
    val sun: Boolean = true,
    val moon: Boolean = true,
    val awake: Boolean = true,
    val map: Boolean = true,
    val projection: Projection = Projection.MILLER,
    val dots: Boolean = true,
    val names: Boolean = true,
    val terminator: Boolean = true,
    val hourBanner: Banner = Banner.OFF,
    val offsetBanner: Banner = Banner.BELOW,
    val table: Boolean = true,
    val green: Boolean = true,
) {
    fun save(context: Context) {
        prefs(context).edit()
            .putBoolean("header", header).putBoolean("hours24", hours24).putBoolean("date", date)
            .putBoolean("utc", utc).putBoolean("sun", sun).putBoolean("moon", moon)
            .putBoolean("awake", awake).putBoolean("map", map).putString("projection", projection.name)
            .putBoolean("dots", dots).putBoolean("names", names).putBoolean("terminator", terminator)
            .putString("hourBanner", hourBanner.name).putString("offsetBanner", offsetBanner.name)
            .putBoolean("table", table).putBoolean("green", green)
            .apply()
    }

    companion object {
        private fun prefs(context: Context) = context.getSharedPreferences("mapclock", Context.MODE_PRIVATE)

        private inline fun <reified T : Enum<T>> named(name: String?, other: T): T =
            enumValues<T>().firstOrNull { it.name == name } ?: other

        fun load(context: Context): MapOptions {
            val p = prefs(context)
            val d = MapOptions()
            fun flag(key: String, other: Boolean) = p.getBoolean(key, other)
            return MapOptions(
                flag("header", d.header), flag("hours24", d.hours24), flag("date", d.date),
                flag("utc", d.utc), flag("sun", d.sun), flag("moon", d.moon), flag("awake", d.awake),
                flag("map", d.map), named(p.getString("projection", null), d.projection),
                flag("dots", d.dots), flag("names", d.names), flag("terminator", d.terminator),
                named(p.getString("hourBanner", null), d.hourBanner),
                named(p.getString("offsetBanner", null), d.offsetBanner),
                flag("table", d.table), flag("green", d.green),
            )
        }
    }
}
