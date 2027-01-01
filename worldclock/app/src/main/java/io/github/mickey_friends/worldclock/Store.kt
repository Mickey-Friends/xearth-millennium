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

    fun save(context: Context, places: List<Place>) {
        prefs(context).edit().putString("places", encode(places)).apply()
        current.value = places
    }
}
