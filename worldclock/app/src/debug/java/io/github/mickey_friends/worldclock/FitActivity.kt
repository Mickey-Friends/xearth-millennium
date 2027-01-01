package io.github.mickey_friends.worldclock

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.widget.LinearLayout

/** The three widgets at the sizes seen on a real phone, and one tighter still. */
class FitActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val places = listOf(
            Place(""), Place("Pacific/Honolulu"), Place("Europe/London", "Uncle Bob"), Place("Africa/Addis_Ababa"),
        )
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        fun card(width: Int, height: Int, layout: Int, across: Boolean, bright: Boolean = true) = LinearLayout(this).apply {
            orientation = if (across) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(16, 22, 34))
            setPadding(dp(if (across) 4 else 10), dp(6), dp(if (across) 4 else 10), dp(6))
            val first = soonest(places, java.time.ZoneId.systemDefault(), java.time.Instant.now())
            places.forEachIndexed { i, place ->
                val until = layout == R.layout.cell_until
                val view = cell(context, place, layout, until && i == first, bright).apply(context, this)
                addView(
                    view,
                    if (across) LinearLayout.LayoutParams(0, -1, 1f) else LinearLayout.LayoutParams(-1, 0, 1f),
                )
            }
            layoutParams = LinearLayout.LayoutParams(dp(width), dp(height)).apply { setMargins(dp(6), dp(6), 0, 0) }
        }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            setBackgroundColor(Color.DKGRAY)
        }
        page.addView(card(235, 82, R.layout.cell_across, true))
        page.addView(card(200, 60, R.layout.cell_across, true))
        // The same strip and column with the switch off.
        page.addView(card(235, 82, R.layout.cell_across, true, false))
        page.addView(LinearLayout(this).apply {
            addView(card(108, 275, R.layout.cell_down, false, false))
            addView(card(108, 275, R.layout.cell_down, false))
            addView(card(170, 275, R.layout.cell_until, false))
        })
        setContentView(page)
    }
}
