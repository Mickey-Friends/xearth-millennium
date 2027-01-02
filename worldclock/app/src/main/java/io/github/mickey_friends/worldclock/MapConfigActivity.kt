package io.github.mickey_friends.worldclock

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/** The map clock's design: the picture stays on top while the choices scroll under it. */
class MapConfigActivity : Activity() {
    private lateinit var options: MapOptions
    private lateinit var preview: ImageView
    private val timer = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            draw()
            timer.postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000)
        }
    }

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        options = MapOptions.load(this)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; fitsSystemWindows = true }
        preview = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Preview of the map clock"
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        // The preview has a fixed share of the screen and never scrolls away.
        root.addView(preview, LinearLayout.LayoutParams(-1, (resources.displayMetrics.heightPixels * 0.4).toInt()))
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, dp(16), dp(24)) }
        root.addView(ScrollView(this).apply { addView(page) }, LinearLayout.LayoutParams(-1, 0, 1f))

        fun heading(text: String) = page.addView(TextView(this).apply { this.text = text; textSize = 18f; setPadding(0, dp(12), 0, 0) })
        fun toggle(label: String, on: Boolean, change: (Boolean) -> MapOptions) = page.addView(Switch(this).apply {
            text = label
            minHeight = dp(48)
            isChecked = on
            setOnCheckedChangeListener { _, value -> apply(change(value)) }
        })
        fun <T> choose(entries: List<T>, label: (T) -> String, chosen: T, change: (T) -> MapOptions) {
            val group = RadioGroup(this)
            entries.forEach { entry ->
                group.addView(RadioButton(this).apply {
                    this.id = View.generateViewId()
                    text = label(entry)
                    minHeight = dp(48)
                    isChecked = entry == chosen
                    setOnClickListener { apply(change(entry)) }
                })
            }
            page.addView(group)
        }

        heading("Color")
        choose(listOf(true, false), { if (it) "Tektronix green" else "Tektronix orange" }, options.green) { options.copy(green = it) }
        heading("Clock")
        choose(listOf(true, false), { if (it) "24-hour" else "12-hour" }, options.hours24) { options.copy(hours24 = it) }
        heading("Header")
        toggle("Show the header", options.header) { options.copy(header = it) }
        toggle("Date and local time", options.date) { options.copy(date = it) }
        toggle("UTC", options.utc) { options.copy(utc = it) }
        toggle("Where the Sun is overhead", options.sun) { options.copy(sun = it) }
        toggle("Moon's age", options.moon) { options.copy(moon = it) }
        toggle("Who is awake", options.awake) { options.copy(awake = it) }
        heading("Map")
        toggle("Show the map", options.map) { options.copy(map = it) }
        choose(Projection.entries, { it.label }, options.projection) { options.copy(projection = it) }
        toggle("City dots", options.dots) { options.copy(dots = it) }
        toggle("City names", options.names) { options.copy(names = it) }
        toggle("Day and night (terminator)", options.terminator) { options.copy(terminator = it) }
        heading("24-hour banner")
        choose(Banner.entries, { it.label }, options.hourBanner) { options.copy(hourBanner = it) }
        heading("Hours from home banner")
        choose(Banner.entries, { it.label }, options.offsetBanner) { options.copy(offsetBanner = it) }
        heading("Table")
        choose(listOf(false, true), { if (it) "Time, offset, awake, sunrise and sunset" else "Nothing" }, options.table) {
            options.copy(table = it)
        }
        heading("Places")
        page.addView(Button(this).apply {
            text = "Edit cities and nicknames"
            setOnClickListener { startActivity(Intent(this@MapConfigActivity, ConfigActivity::class.java)) }
        })
        page.addView(Button(this).apply {
            text = "Put map clock on home screen"
            setOnClickListener {
                val manager = getSystemService(AppWidgetManager::class.java)
                if (manager.isRequestPinAppWidgetSupported) {
                    manager.requestPinAppWidget(ComponentName(this@MapConfigActivity, MapWidget::class.java), null, null)
                } else {
                    Toast.makeText(this@MapConfigActivity, "Long-press the home screen and choose Widgets", Toast.LENGTH_LONG).show()
                }
            }
        })
        setContentView(root)
    }

    private fun apply(next: MapOptions) {
        options = next
        next.save(this)
        draw()
        MapWidget.redraw(applicationContext)
    }

    private fun draw() {
        val (w, h) = MapWidget.preview(this)
        preview.setImageBitmap(renderMap(this, Store.places(this).value ?: DEFAULT_PLACES, options, w, h))
    }

    override fun onResume() {
        super.onResume()
        tick.run()
    }

    override fun onPause() {
        timer.removeCallbacks(tick)
        super.onPause()
    }
}
