package io.github.mickey_friends.worldclock

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.graphics.Bitmap
import android.graphics.Canvas
import kotlin.math.roundToInt
import android.graphics.Paint
import android.graphics.Typeface
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.appwidget.SizeMode
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.height
import java.time.Instant
import java.time.ZoneId
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.floor

abstract class ClockWidget(private val across: Boolean, private val until: Boolean = false) : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val flow = Store.places(context)
        val bright = Store.timesBright(context)
        val looks = Store.look(context)
        provideContent {
            val look by looks.collectAsState()
            val places by flow.collectAsState()
            val timesBright by bright.collectAsState()
            Clocks(context, places ?: DEFAULT_PLACES, timesBright ?: true, look ?: Look.NAVY)
        }
    }

    @Composable
    private fun Clocks(context: Context, places: List<Place>, timesBright: Boolean, look: Look) {
        val home = ZoneId.systemDefault()
        val now = Instant.now()
        val receiver = when {
            across -> HorizontalReceiver::class.java
            until -> UntilReceiver::class.java
            else -> VerticalReceiver::class.java
        }
        androidx.compose.runtime.SideEffect { tickLater(context, receiver, places, home, now, until) }
        val open = actionStartActivity(Intent().setComponent(ComponentName(context, ConfigActivity::class.java)))
        val pad = if (until) 6f else 2f
        val size = LocalSize.current
        val count = places.size.coerceAtLeast(1)
        val layout = if (across) R.layout.cell_across else if (until) R.layout.cell_until else R.layout.cell_down
        val rowWidth = if (across) (size.width.value - 8f) / count else size.width.value - if (until) 28f else DOWN_INSETS
        val contentHeight = (size.height.value - 2 * pad).coerceAtLeast(1f)
        val rowHeight = when {
            across -> minOf(contentHeight, 42f)
            until -> contentHeight / count
            // The column's times fill its width; a row is only as tall as that takes.
            else -> minOf(contentHeight / count, downRowHeight(context, rowWidth, look))
        }
        val height = if (across) rowHeight + 2 * pad else size.height.value
        val box = GlanceModifier.fillMaxWidth().height(height.dp).background(Color(look.card))
            .cornerRadius(if (across) 14.dp else 20.dp).padding(horizontal = 4.dp, vertical = pad.dp).clickable(open)
        val timeSize = clockSize(context, layout, rowWidth, rowHeight, look = look)
        if (across) {
            Row(box) {
                places.forEach { AndroidRemoteViews(cell(context, it, layout, false, timesBright, home, now, timeSize, look), GlanceModifier.defaultWeight().fillMaxHeight()) }
            }
        } else {
            Column(box.padding(horizontal = if (until) 10.dp else 4.dp)) {
                val first = if (until) soonest(places, home, now) else -1
                places.forEachIndexed { i, place ->
                    val view = cell(context, place, layout, i == first, timesBright, home, now, timeSize, look)
                    if (until) {
                        AndroidRemoteViews(view, GlanceModifier.defaultWeight().fillMaxWidth())
                    } else {
                        val row = GlanceModifier.height(rowHeight.dp).fillMaxWidth()
                        if (i == places.lastIndex) {
                            AndroidRemoteViews(view, row)
                        } else {
                            // The first N-1 containers share all space above the last row.
                            // Their rows sit at the top, so any extra room falls between cities.
                            Column(GlanceModifier.defaultWeight().fillMaxWidth()) {
                                AndroidRemoteViews(view, row)
                            }
                        }
                    }
                }
            }
        }
    }

}

/** What the vertical widget's own padding takes from its width, both sides together. */
internal const val DOWN_INSETS = 16f

/** The row that lets a column time be as large as its width allows. */
internal fun downRowHeight(
    context: Context, widthDp: Float, look: Look, use24Hour: Boolean = DateFormat.is24HourFormat(context),
): Float {
    val size = clockSize(context, R.layout.cell_down, widthDp, 10_000f, use24Hour, look)
    val density = context.resources.displayMetrics.density
    val font = clockPaint(look).fontMetrics.run { descent - ascent } / 100f
    // The inverse of the height limit in clockSize, with a pixel to spare for rounding.
    return (size * font + 2f * density + 3f) / (DOWN_SHARE * density) + 2f
}

private const val DOWN_SHARE = 4.6f / 7.6f

private fun clockPaint(look: Look) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    textSize = 100f
    // The tube looks set fixed-width type, which runs wider.
    if (look.tek) typeface = Typeface.MONOSPACE
}

/** Set the live clock size before layout. It can then wrap to the time string,
 * and the matching hairline never has to compete with it for row height.
 */
internal fun clockSize(
    context: Context, layout: Int, widthDp: Float, heightDp: Float, use24Hour: Boolean = DateFormat.is24HourFormat(context),
    look: Look = Look.NAVY,
): Float {
    val density = context.resources.displayMetrics.density
    val (widthInset, fraction, maxSize) = when (layout) {
        R.layout.cell_across -> Triple(2f, 4f / 7f, 19f)
        R.layout.cell_until -> Triple(0f, 2.6f / 9.2f, 12f)
        else -> Triple(0f, DOWN_SHARE, 120f)
    }
    val sample = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
    // Fit both localized day periods before the clock starts ticking.
    val pattern = if (use24Hour) "HH:mm" else "h:mm a"
    val paint = clockPaint(look)
    val widest = listOf(11, 23).maxOf { hour ->
        sample.set(Calendar.HOUR_OF_DAY, hour)
        sample.set(Calendar.MINUTE, 58)
        paint.measureText(DateFormat.format(pattern, sample).toString())
    }.coerceAtLeast(1f)
    val fontHeight = paint.fontMetrics.run { descent - ascent }
    // A little spare for fixed-width type, whose advances round up at small sizes.
    val widthPx = (widthDp - widthInset) * density * (if (look.tek) 0.92f else 1f) - 1f
    val heightPx = (heightDp - if (layout == R.layout.cell_until) 6f else if (layout == R.layout.cell_down) 2f else 0f) *
        fraction * density - 2f * density - 2f
    return floor(minOf(widthPx * 100f / widest, heightPx * 100f / fontHeight, maxSize * density)).coerceAtLeast(1f)
}

/** A day mark drawn the way the tube type is: a stroke as heavy as a digit's, with the
 * same shadow layer for its glow. [top] says which edge of the time it sits on.
 */
private fun dayMark(context: Context, look: Look, color: Int, textSize: Float, top: Boolean): Bitmap {
    val density = context.resources.displayMetrics.density
    val height = (4f * density).roundToInt()
    val stroke = (textSize * 0.08f).coerceIn(1f, 2f * density)
    val y = if (top) 1.5f * density else height - 1.5f * density
    val bitmap = Bitmap.createBitmap(1, height, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        setShadowLayer(6f, 0f, 0f, (look.rule and 0x00FFFFFF) or (0xB0 shl 24))
    }
    // Run past both ends so stretching to the time's width keeps the line even.
    Canvas(bitmap).drawRect(-16f, y - stroke / 2f, 17f, y + stroke / 2f, paint)
    return bitmap
}

/**
 * One place, drawn with one of the three cell layouts. Each line shrinks to the
 * room it is given, so a small widget gets small type rather than broken words.
 */
internal fun cell(
    context: Context,
    place: Place,
    layout: Int,
    soonest: Boolean = false,
    timesBright: Boolean = true,
    home: ZoneId = ZoneId.systemDefault(),
    now: Instant = Instant.now(),
    timeSize: Float = 0f,
    look: Look = Look.NAVY,
): RemoteViews {
    val zone = place.zoneId(home)
    val views = RemoteViews(context.packageName, look.layout(layout))
    var accessibleName = place.name
    views.setTextViewText(R.id.name, place.name)
    // Dimmed, the name steps back behind the time; otherwise they match.
    views.setTextColor(R.id.name, if (timesBright) look.soft else look.bright)
    views.setTextColor(R.id.time, look.bright)
    val day = relativeDay(zone, home, now)
    views.setViewVisibility(R.id.previous_day, if (day < 0) View.VISIBLE else View.INVISIBLE)
    views.setViewVisibility(R.id.next_day, if (day > 0) View.VISIBLE else View.INVISIBLE)
    views.setString(R.id.time, "setTimeZone", zone.id)
    if (timeSize > 0f) views.setTextViewTextSize(R.id.time, TypedValue.COMPLEX_UNIT_PX, timeSize)
    val until = layout == R.layout.cell_until
    if (until) {
        views.setTextViewText(R.id.until, phrase(next(place, zone, now)))
        // Who can be rung, and whose day turns next, stand out; sleepers recede.
        val state = call(place, zone, now)
        if (place.zone.isNotEmpty()) {
            accessibleName += " \u00b7 " + state.words
            views.setTextViewText(R.id.name, accessibleName)
            views.setTextColor(
                R.id.name,
                when (state) {
                    // A tube has one color, so brightness alone tells them apart.
                    Call.GOOD -> if (look.tek) look.bright else 0xFF7BD88F.toInt()
                    Call.EARLY, Call.LATE -> if (look.tek) look.soft else 0xFFE8B86B.toInt()
                    Call.ASLEEP -> if (look.tek) look.faint else 0xFF6B7890.toInt()
                },
            )
        }
        val main = when {
            soonest -> if (look.tek) look.bright else 0xFFFFC857.toInt()
            state == Call.ASLEEP -> look.faint
            else -> if (look.tek) look.soft else look.bright
        }
        views.setTextColor(R.id.until, main)
        views.setTextColor(R.id.time, when {
            state == Call.ASLEEP -> if (look.tek) look.faint else 0xFF8492AA.toInt()
            else -> look.soft
        })
    }
    // On a tube the day marks are drawn like the time they mark: same colour, same glow.
    val timeColor = when {
        !until -> look.bright
        call(place, zone, now) == Call.ASLEEP -> look.faint
        else -> look.soft
    }
    for (mark in intArrayOf(R.id.previous_day, R.id.next_day)) {
        if (look.tek) {
            val size = if (timeSize > 0f) timeSize else 12f * context.resources.displayMetrics.density
            views.setImageViewBitmap(mark, dayMark(context, look, timeColor, size, mark == R.id.previous_day))
        } else views.setInt(mark, "setBackgroundColor", look.rule)
    }
    if (day != 0L) {
        val days = kotlin.math.abs(day)
        val whenText = when (day) {
            -1L -> "previous day"
            1L -> "next day"
            else -> "$days days ${if (day < 0) "behind" else "ahead"}"
        }
        views.setContentDescription(R.id.name, "$accessibleName, $whenText")
    }
    return views
}

class HorizontalClock : ClockWidget(true)
class VerticalClock : ClockWidget(false)

class UntilClock : ClockWidget(false, true)

/** Refresh at the next relevant midnight (or quarter hour for countdowns).
 * This inexact alarm does not wake a sleeping phone. The normal widget refresh
 * also recomputes the lines if Android defers this alarm or the zone changes.
 */
private fun tickLater(
    context: Context, receiver: Class<*>, places: List<Place>, home: ZoneId, now: Instant, until: Boolean,
) {
    val manager = AppWidgetManager.getInstance(context)
    val ids = manager.getAppWidgetIds(ComponentName(context, receiver))
    if (ids.isEmpty()) return
    val update = Intent(context, receiver)
        .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
    val pending = PendingIntent.getBroadcast(
        context, 0, update, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val alarms = context.getSystemService(AlarmManager::class.java)
    val zones = places.map { it.zoneId(home) }.filter { it != home }.toSet()
    if (zones.isEmpty() && !until) {
        alarms.cancel(pending)
        return
    }
    val quarter = 15 * 60 * 1000L
    val midnight = (zones + home).minOf { nextDayBoundary(it, now).toEpochMilli() }
    val at = if (until) minOf(midnight, (now.toEpochMilli() / quarter + 1) * quarter) else midnight
    alarms.set(AlarmManager.RTC, at, pending)
}

class UntilReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = UntilClock()
}

class HorizontalReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HorizontalClock()
}

class VerticalReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = VerticalClock()
}
