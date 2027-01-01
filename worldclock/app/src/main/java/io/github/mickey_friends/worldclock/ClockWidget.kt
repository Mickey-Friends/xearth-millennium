package io.github.mickey_friends.worldclock

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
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
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import java.time.Instant
import java.time.ZoneId

private val card = Color(0xE6101622)

abstract class ClockWidget(private val across: Boolean, private val until: Boolean = false) : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val flow = Store.places(context)
        if (until) tickLater(context)
        provideContent {
            val places by flow.collectAsState()
            Clocks(context, places ?: DEFAULT_PLACES)
        }
    }

    @Composable
    private fun Clocks(context: Context, places: List<Place>) {
        val open = actionStartActivity(Intent().setComponent(ComponentName(context, ConfigActivity::class.java)))
        val box = GlanceModifier.fillMaxSize().background(card).cornerRadius(20.dp).padding(8.dp).clickable(open)
        if (across) {
            Row(box) {
                places.forEach { AndroidRemoteViews(cell(context, it), GlanceModifier.defaultWeight().fillMaxHeight()) }
            }
        } else {
            Column(box.padding(horizontal = 12.dp)) {
                places.forEach { AndroidRemoteViews(cell(context, it), GlanceModifier.defaultWeight().fillMaxWidth()) }
            }
        }
    }

    private fun cell(context: Context, place: Place): RemoteViews {
        val home = ZoneId.systemDefault()
        val zone = place.zoneId(home)
        val views = RemoteViews(context.packageName, if (across) R.layout.cell_across else if (until) R.layout.cell_until else R.layout.cell_down)
        if (until) views.setTextViewText(R.id.until, phrase(next(place, zone, Instant.now())))
        views.setTextViewText(R.id.name, place.name)
        views.setTextViewText(R.id.offset, offset(zone, home, Instant.now()))
        for (clock in intArrayOf(R.id.time, R.id.ampm, R.id.day)) views.setString(clock, "setTimeZone", zone.id)
        return views
    }
}

class HorizontalClock : ClockWidget(true)
class VerticalClock : ClockWidget(false)

class UntilClock : ClockWidget(false, true)

/**
 * "In 2h" goes stale, so ask to be redrawn at the next quarter hour. The alarm
 * does not wake a sleeping phone, and needs no permission.
 */
private fun tickLater(context: Context) {
    val ids = AppWidgetManager.getInstance(context)
        .getAppWidgetIds(ComponentName(context, UntilReceiver::class.java))
    if (ids.isEmpty()) return
    val update = Intent(context, UntilReceiver::class.java)
        .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
    val pending = PendingIntent.getBroadcast(
        context, 0, update, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val quarter = 15 * 60 * 1000L
    val at = (System.currentTimeMillis() / quarter + 1) * quarter
    context.getSystemService(AlarmManager::class.java).setWindow(AlarmManager.RTC, at, 60_000L, pending)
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
