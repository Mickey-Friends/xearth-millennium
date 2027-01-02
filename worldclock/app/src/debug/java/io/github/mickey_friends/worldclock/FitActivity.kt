package io.github.mickey_friends.worldclock

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.widget.LinearLayout
import android.view.View
import android.widget.TextClock
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** The three widgets at the sizes seen on a real phone, and one tighter still. */
class FitActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val home = ZoneId.of("America/Detroit")
        val now = Instant.parse("2027-01-01T10:30:00Z")
        val places = listOf(
            Place("", "Home"), Place("Pacific/Honolulu", "HNL"), Place("Europe/London", "LHR"),
            Place("Pacific/Pago_Pago", "PPG"), Place("Pacific/Kiritimati", "CXI"),
        )
        intent.getStringExtra("map")?.let { showMap(it, home, now); return }
        val look = Look.entries.firstOrNull { it.name == intent.getStringExtra("look") } ?: Look.NAVY
        val format = DateTimeFormatter.ofPattern("HH:mm")
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        fun card(width: Int, height: Int, layout: Int, across: Boolean, bright: Boolean = true) = LinearLayout(this).apply {
            orientation = if (across) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            setBackgroundColor(look.card.toInt())
            val pad = if (layout == R.layout.cell_until) 6 else 2
            val side = when { across -> 4; layout == R.layout.cell_until -> 10; else -> 4 }
            setPadding(dp(side), dp(pad), dp(side), dp(pad))
            val first = soonest(places, home, now)
            val cellHeight = when {
                across -> (height - 2 * pad).toFloat()
                layout == R.layout.cell_until -> (height - 2f * pad) / places.size
                else -> minOf((height - 2f * pad) / places.size, downRowHeight(context, width - DOWN_INSETS, look, true))
            }
            val cellWidth = when {
                across -> (width - 8f) / places.size
                layout == R.layout.cell_until -> width - 20f
                else -> width - DOWN_INSETS
            }
            val timeSize = clockSize(context, layout, cellWidth, cellHeight, true, look)
            places.forEachIndexed { i, place ->
                val until = layout == R.layout.cell_until
                val view = cell(context, place, layout, until && i == first, bright, home, now, timeSize, look).apply(context, this)
                // The debug fixture shows a fixed instant, including both sides of the date line.
                val shown = "'${format.format(now.atZone(place.zoneId(home)))}'"
                view.findViewById<TextClock>(R.id.time).apply { format12Hour = shown; format24Hour = shown }
                addView(
                    view,
                    when {
                        across -> LinearLayout.LayoutParams(0, -1, 1f)
                        until -> LinearLayout.LayoutParams(-1, 0, 1f)
                        else -> LinearLayout.LayoutParams(-1, dp(cellHeight.toInt()))
                    },
                )
                if (!across && !until && i < places.lastIndex) {
                    addView(View(context), LinearLayout.LayoutParams(-1, 0, 1f))
                }
            }
            layoutParams = LinearLayout.LayoutParams(dp(width), dp(height)).apply { setMargins(dp(6), dp(6), 0, 0) }
        }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            setBackgroundColor(Color.DKGRAY)
        }
        page.addView(card(235, 46, R.layout.cell_across, true))
        page.addView(card(160, 42, R.layout.cell_across, true))
        // The same strip and column with the switch off.
        page.addView(card(235, 46, R.layout.cell_across, true, false))
        page.addView(LinearLayout(this).apply {
            addView(card(108, 178, R.layout.cell_down, false, false))
            addView(card(108, 320, R.layout.cell_down, false))
            addView(card(170, 178, R.layout.cell_until, false))
        })
        setContentView(page)
    }

    /** The map clock at a large, a usual, a small and a short widget size, from the widget's own renderer. */
    private fun showMap(variant: String, home: ZoneId, now: Instant) {
        val places = listOf(
            Place("", "Home"), Place("Pacific/Honolulu", "HNL"), Place("Pacific/Pago_Pago", "PPG"),
            Place("Pacific/Kiritimati", "CXI"), Place("Europe/London", "LHR"), Place("Asia/Kolkata", "DEL"),
        )
        val options = when (variant) {
            "all" -> MapOptions(hours24 = false, projection = Projection.MERCATOR, green = false,
                hourBanner = Banner.ABOVE, offsetBanner = Banner.BELOW)
            "bare" -> MapOptions(header = false, terminator = false, table = false, names = false,
                offsetBanner = Banner.OFF, projection = Projection.PETERS)
            else -> MapOptions()
        }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            setBackgroundColor(Color.DKGRAY)
        }
        fun add(row: LinearLayout, w: Int, h: Int) = row.addView(
            android.widget.ImageView(this).apply { setImageBitmap(renderMap(context, places, options, w, h, home, now)) },
            LinearLayout.LayoutParams(w, h).apply { setMargins(12, 12, 0, 0) },
        )
        fun row() = LinearLayout(this).also { page.addView(it) }
        add(row(), 1056, 860)
        add(row(), 1056, 620)
        row().let { add(it, 522, 500); add(it, 522, 300) }
        setContentView(page)
    }
}
