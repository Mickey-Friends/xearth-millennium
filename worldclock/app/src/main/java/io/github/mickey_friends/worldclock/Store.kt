package io.github.mickey_friends.worldclock

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow

/** The chosen places, kept in preferences; the flow redraws a widget that is already composing. */
object Store {
    private val current = MutableStateFlow<List<Place>?>(null)

    private fun prefs(context: Context) = context.getSharedPreferences("places", Context.MODE_PRIVATE)

    fun places(context: Context): MutableStateFlow<List<Place>?> {
        if (current.value == null) current.value = decode(prefs(context).getString("places", null))
        return current
    }

    private val bright = MutableStateFlow<Boolean?>(null)

    /** Whether times are drawn brighter than place names; on until switched off. */
    fun timesBright(context: Context): MutableStateFlow<Boolean?> {
        if (bright.value == null) bright.value = prefs(context).getBoolean("timesBright", true)
        return bright
    }

    fun setTimesBright(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("timesBright", on).apply()
        bright.value = on
    }

    private val chosenLook = MutableStateFlow<Look?>(null)

    fun look(context: Context): MutableStateFlow<Look?> {
        if (chosenLook.value == null) {
            val name = prefs(context).getString("look", null)
            chosenLook.value = Look.entries.firstOrNull { it.name == name } ?: Look.NAVY
        }
        return chosenLook
    }

    fun setLook(context: Context, look: Look) {
        prefs(context).edit().putString("look", look.name).apply()
        chosenLook.value = look
    }

    fun useTimeUntil(context: Context): Boolean = prefs(context).getBoolean("useTimeUntil", false)

    fun setUseTimeUntil(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("useTimeUntil", on).apply()
    }

    fun save(context: Context, places: List<Place>) {
        prefs(context).edit().putString("places", encode(places)).apply()
        current.value = places
    }
}
