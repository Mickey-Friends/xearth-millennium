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
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/** Cities and nicknames, one row each. */
class ConfigActivity : Activity() {
    private class Row(
        val city: AutoCompleteTextView,
        /** The choice the field's text stands for. */
        var picked: Choice,
        val nickname: EditText,
        val timePanel: LinearLayout,
        val minutes: IntArray,
    )

    private var useTimeUntil = false

    private val rows = mutableListOf<Row>()
    private lateinit var list: LinearLayout
    private val widgetId: Int
        get() = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
        page.addView(TextView(this).apply { text = "Type each city, or a US ZIP code, and pick from the list. Add a nickname if you like."; textSize = 16f })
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
        page.addView(TextView(this).apply {
            text = "City and ZIP data: GeoNames (geonames.org), CC BY 4.0."
            textSize = 12f
        })
        // Read the city list before the first keystroke needs it.
        val app = applicationContext
        kotlin.concurrent.thread { Gazetteer.get(app) }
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
        val shown = when {
            place.zone.isEmpty() -> HOME
            place.town.isNotEmpty() -> place.town
            else -> "${city(place.zone)} (${place.zone.substringBefore('/')})"
        }
        val city = AutoCompleteTextView(this).apply {
            setSingleLine()
            setText(shown)
            setAdapter(CityAdapter(this@ConfigActivity))
            threshold = 2
            dropDownWidth = resources.displayMetrics.widthPixels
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
        val row = Row(city, Choice(shown, place.town, place.zone, place.lat, place.lon), nickname, times, minutes)
        city.setOnItemClickListener { parent, _, position, _ ->
            row.picked = parent.getItemAtPosition(position) as Choice
            city.error = null
            city.setSelection(0)
        }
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
            val choice = if (typed.equals(row.picked.title, true)) row.picked
            else if (typed.equals(HOME, true) || typed.equals("home", true)) Choice(HOME, "", "")
            else Gazetteer.get(this).exact(typed, Locale.getDefault().country)
            if (choice == null) {
                row.city.error = "Pick a city or ZIP code from the list"
                return false
            }
            val minutes = row.minutes
            Place(choice.zone, row.nickname.text.toString().trim(), minutes[0], minutes[1], minutes[2],
                choice.town, choice.lat, choice.lon)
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
