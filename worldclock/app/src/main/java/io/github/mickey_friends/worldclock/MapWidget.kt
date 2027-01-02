package io.github.mickey_friends.worldclock

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import kotlin.math.roundToInt

private const val TICK = "io.github.mickey_friends.worldclock.MAP_TICK"

/**
 * The map clock. It is a picture, redrawn as each minute turns while the phone is awake:
 * the alarm does not wake a sleeping phone, and fires as soon as something else does.
 */
class MapWidget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == TICK || intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) redraw(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = redraw(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        redraw(context)

    override fun onDisabled(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(tick(context))
    }

    companion object {
        private fun tick(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, 7, Intent(context, MapWidget::class.java).setAction(TICK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        private fun ids(context: Context): IntArray =
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, MapWidget::class.java))

        /** The size in pixels of one placed widget, held upright. */
        @Suppress("DEPRECATION")
        fun size(context: Context, id: Int?): Pair<Int, Int> {
            val options = id?.let { AppWidgetManager.getInstance(context).getAppWidgetOptions(it) }
            var w = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) ?: 0
            var h = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) ?: 0
            if (Build.VERSION.SDK_INT >= 31) {
                val sizes = options?.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                // The upright size is the tallest.
                sizes?.maxByOrNull { it.height }?.let { w = it.width.roundToInt(); h = it.height.roundToInt() }
            }
            if (w <= 0 || h <= 0) { w = 380; h = 300 }
            val density = context.resources.displayMetrics.density
            return (w * density).roundToInt() to (h * density).roundToInt()
        }

        fun preview(context: Context): Pair<Int, Int> = size(context, ids(context).firstOrNull())

        fun redraw(context: Context) {
            val ids = ids(context)
            if (ids.isEmpty()) return
            val manager = AppWidgetManager.getInstance(context)
            val places = Store.places(context).value ?: DEFAULT_PLACES
            val options = MapOptions.load(context)
            val open = PendingIntent.getActivity(
                context, 8, Intent(context, MapConfigActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            for (id in ids) {
                val (w, h) = size(context, id)
                val views = RemoteViews(context.packageName, R.layout.map_widget)
                views.setImageViewBitmap(R.id.map_picture, renderMap(context, places, options, w, h))
                views.setOnClickPendingIntent(R.id.map_picture, open)
                manager.updateAppWidget(id, views)
            }
            val alarms = context.getSystemService(AlarmManager::class.java)
            val next = (System.currentTimeMillis() / 60_000 + 1) * 60_000
            if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
                alarms.setExact(AlarmManager.RTC, next, tick(context))
            } else {
                alarms.set(AlarmManager.RTC, next, tick(context))
            }
        }
    }
}
