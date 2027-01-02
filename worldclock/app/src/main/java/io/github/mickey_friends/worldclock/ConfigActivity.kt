package io.github.mickey_friends.worldclock

import android.app.Activity
import android.app.TimePickerDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.text.format.DateFormat
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.glance.appwidget.updateAll
import java.time.ZoneId
import java.util.Date
import java.util.TimeZone
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

private const val HOME = "Home (phone)"

/** Cities and nicknames, one row each. */
class ConfigActivity : Activity() {
    private class Row(
        val city: AutoCompleteTextView,
        val nickname: EditText,
        val timePanel: LinearLayout,
        val minutes: IntArray,
    )

    private var useTimeUntil = false

    private val rows = mutableListOf<Row>()
    private lateinit var list: LinearLayout
    private val choices: List<Pair<String, String>> by lazy {
        listOf(HOME to "") + ZoneId.getAvailableZoneIds()
            .filter { '/' in it && !it.startsWith("Etc/") && !it.startsWith("SystemV/") }
            .map { "${city(it)} (${it.substringBefore('/')})" to it }
            .sortedBy { it.first }
    }

    private val widgetId: Int
        get() = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
        page.addView(TextView(this).apply { text = "Pick each city and, if you like, a nickname."; textSize = 16f })
        useTimeUntil = Store.useTimeUntil(this)
        page.addView(Switch(this).apply {
            text = "Use time-until"
            minHeight = (48 * resources.displayMetrics.density).toInt()
            isChecked = useTimeUntil
            setOnCheckedChangeListener { _, on ->
                useTimeUntil = on
                Store.setUseTimeUntil(this@ConfigActivity, on)
                rows.forEach { it.timePanel.visibility = if (on) View.VISIBLE else View.GONE }
            }
        })
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(list)
        page.addView(Switch(this).apply {
            text = "Keep times brighter than place names"
            isChecked = Store.timesBright(this@ConfigActivity).value != false
            setOnCheckedChangeListener { _, on ->
                Store.setTimesBright(this@ConfigActivity, on)
                redraw()
            }
        })
        page.addView(TextView(this).apply { text = "Widget look"; textSize = 16f })
        val looks = RadioGroup(this)
        Look.entries.forEach { look ->
            looks.addView(RadioButton(this).apply {
                id = View.generateViewId()
                text = look.label
                minHeight = (48 * resources.displayMetrics.density).toInt()
                isChecked = Store.look(this@ConfigActivity).value == look
                setOnClickListener {
                    Store.setLook(this@ConfigActivity, look)
                    redraw()
                }
            })
        }
        page.addView(looks)
        page.addView(button("Add a city") { addRow(Place("Europe/Paris")) })
        page.addView(button("Save") { if (save()) finish() })
        page.addView(button("Map clock design") {
            if (save()) startActivity(Intent(this, MapConfigActivity::class.java))
        })
        page.addView(button("Put horizontal widget on home screen") { pin(HorizontalReceiver::class.java) })
        page.addView(button("Put vertical widget on home screen") { pin(VerticalReceiver::class.java) })
        page.addView(button("Put time-until widget on home screen") { pin(UntilReceiver::class.java) })
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(page) })
        Store.places(this).value!!.forEach(::addRow)
        if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) setResult(RESULT_CANCELED, result())
    }

    private fun button(label: String, action: () -> Unit) =
        Button(this).apply { text = label; setOnClickListener { action() } }

    private fun addRow(place: Place) {
        if (rows.size >= MOST_PLACES) {
            Toast.makeText(this, "Up to $MOST_PLACES places for now", Toast.LENGTH_SHORT).show()
            return
        }
        val city = AutoCompleteTextView(this).apply {
            setSingleLine()
            setText(choices.firstOrNull { it.second == place.zone }?.first ?: place.zone)
            setAdapter(ArrayAdapter(this@ConfigActivity, android.R.layout.simple_dropdown_item_1line, choices.map { it.first }))
            threshold = 2
            setSelectAllOnFocus(true)
        }
        val nickname = EditText(this).apply { setSingleLine(); hint = "nickname"; setText(place.nickname) }
        val line = LinearLayout(this)
        val block = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val times = LinearLayout(this).apply {
            visibility = if (useTimeUntil) View.VISIBLE else View.GONE
        }
        val minutes = intArrayOf(place.wake, place.lunch, place.bed)
        listOf("Wake", "Lunch", "Bed").forEachIndexed { i, label ->
            val slot = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER_HORIZONTAL
            }
            val timeButton = Button(this).apply {
                isAllCaps = false
                setPadding(0, paddingTop, 0, paddingBottom)
                minWidth = 0
                minimumWidth = 0
                textSize = 14f
            }
            fun refreshLabel() {
                val value = displayTime(minutes[i])
                timeButton.text = value
                timeButton.contentDescription = "${place.name}, $label, $value"
            }
            refreshLabel()
            timeButton.setOnClickListener {
                TimePickerDialog(
                    this,
                    { _, hour, minute -> minutes[i] = hour * 60 + minute; refreshLabel() },
                    minutes[i] / 60,
                    minutes[i] % 60,
                    DateFormat.is24HourFormat(this),
                ).show()
            }
            slot.addView(TextView(this).apply { text = label; textSize = 12f })
            slot.addView(timeButton, LinearLayout.LayoutParams(-1, -2))
            times.addView(slot, LinearLayout.LayoutParams(0, -2, 1f))
        }
        block.addView(line)
        block.addView(times)
        val row = Row(city, nickname, times, minutes)
        line.addView(city, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 3f))
        line.addView(nickname, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f))
        line.addView(button("x") { rows.remove(row); list.removeView(block) }.apply { minWidth = 0; minimumWidth = 0 })
        rows.add(row)
        list.addView(block)
    }

    // These are wall-clock values, not instants in a city. Use a fixed zone for
    // formatting so a DST gap cannot move a saved time forward by an hour.
    private fun displayTime(minute: Int): String = DateFormat.getTimeFormat(this).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }.format(Date(minute * 60_000L))

    private fun result() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)

    private fun redraw() {
        val app = applicationContext
        MainScope().launch {
            HorizontalClock().updateAll(app)
            VerticalClock().updateAll(app)
            UntilClock().updateAll(app)
            MapWidget.redraw(app)
        }
    }

    private fun save(): Boolean {
        val places = rows.map { row ->
            val typed = row.city.text.toString().trim()
            val zone = choices.firstOrNull { it.first.equals(typed, true) || city(it.second).equals(typed, true) }?.second
            if (zone == null) {
                row.city.error = "Pick a city from the list"
                return false
            }
            val minutes = row.minutes
            Place(zone, row.nickname.text.toString().trim(), minutes[0], minutes[1], minutes[2])
        }
        if (places.isEmpty()) {
            Toast.makeText(this, "Add at least one place", Toast.LENGTH_SHORT).show()
            return false
        }
        Store.save(this, places)
        redraw()
        if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) setResult(RESULT_OK, result())
        return true
    }

    private fun pin(receiver: Class<*>) {
        if (!save()) return
        val manager = getSystemService(AppWidgetManager::class.java)
        if (manager.isRequestPinAppWidgetSupported) {
            manager.requestPinAppWidget(ComponentName(this, receiver), null, null)
        } else {
            Toast.makeText(this, "Long-press the home screen and choose Widgets", Toast.LENGTH_LONG).show()
        }
    }
}
