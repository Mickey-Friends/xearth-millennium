package io.github.mickey_friends.worldclock

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.glance.appwidget.updateAll
import java.time.ZoneId
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

private const val HOME = "Home (this phone's time zone)"

/** Cities and nicknames, one row each. */
class ConfigActivity : Activity() {
    private class Row(val view: LinearLayout, val city: AutoCompleteTextView, val nickname: EditText, val hours: List<EditText>)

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
        page.addView(TextView(this).apply { text = "World clock: pick each city and, if you like, a nickname. Under each: usual wake, lunch and bed times (24-hour), used by the time-until widget."; textSize = 16f })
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
        page.addView(button("Add a city") { addRow(Place("Europe/Paris")) })
        page.addView(button("Save") { if (save()) finish() })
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
        val hours = listOf(place.wake, place.lunch, place.bed).map { minute ->
            EditText(this).apply { setSingleLine(); setText(clockText(minute)); textSize = 14f; setSelectAllOnFocus(true) }
        }
        val block = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val times = LinearLayout(this)
        listOf("wake", "lunch", "bed").zip(hours).forEach { (label, field) ->
            times.addView(TextView(this).apply { text = label; textSize = 12f })
            times.addView(field, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        block.addView(line)
        block.addView(times)
        val row = Row(block, city, nickname, hours)
        line.addView(city, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 3f))
        line.addView(nickname, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f))
        line.addView(button("x") { rows.remove(row); list.removeView(block) }.apply { minWidth = 0; minimumWidth = 0 })
        rows.add(row)
        list.addView(block)
    }

    private fun result() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)

    private fun redraw() {
        val app = applicationContext
        MainScope().launch {
            HorizontalClock().updateAll(app)
            VerticalClock().updateAll(app)
            UntilClock().updateAll(app)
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
            val minutes = row.hours.map { field ->
                parseClock(field.text.toString()) ?: run {
                    field.error = "A time such as 7:00 or 23:00"
                    return false
                }
            }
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
