package io.github.mickey_friends.worldclock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import java.io.DataInputStream
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The phosphor shades of one tube. */
private class Tube(val bg: Int, val bright: Int, val soft: Int, val faint: Int, val grid: Int,
                   val day: Int, val coastDay: Int, val coastDusk: Int, val coastNight: Int)

private val GREEN = Tube(0xFF010A07.toInt(), 0xFF8CFFD2.toInt(), 0xFF3FC795.toInt(), 0xFF2E8F6C.toInt(),
    0xFF103A2C.toInt(), 0xFF062A1D.toInt(), 0xFF60E6B2.toInt(), 0xFF3CA07A.toInt(), 0xFF20644C.toInt())
private val ORANGE = Tube(0xFF0A0400.toInt(), 0xFFFF9A45.toInt(), 0xFFD06422.toInt(), 0xFF95491A.toInt(),
    0xFF3A1D0A.toInt(), 0xFF2A1305.toInt(), 0xFFE8853A.toInt(), 0xFFA65A26.toInt(), 0xFF6A3614.toInt())

/** 5x7 dots, set narrow. Two hex digits a row. */
private val GLYPHS = mapOf(
    'A' to "0E11111F111111", 'B' to "1E11111E11111E", 'C' to "0E11101010110E", 'D' to "1E11111111111E",
    'E' to "1F10101E10101F", 'F' to "1F10101E101010", 'G' to "0E11101711110F", 'H' to "1111111F111111",
    'I' to "0E04040404040E", 'J' to "0702020202120C", 'K' to "11121418141211", 'L' to "1010101010101F",
    'M' to "111B1515111111", 'N' to "11191915131311", 'O' to "0E11111111110E", 'P' to "1E11111E101010",
    'Q' to "0E11111115120D", 'R' to "1E11111E141211", 'S' to "0F10100E01011E", 'T' to "1F040404040404",
    'U' to "1111111111110E", 'V' to "11111111110A04", 'W' to "1111111515150A", 'X' to "11110A040A1111",
    'Y' to "11110A04040404", 'Z' to "1F01020408101F", '0' to "0E11131519110E", '1' to "040C040404040E",
    '2' to "0E11010204081F", '3' to "1F02040201110E", '4' to "02060A121F0202", '5' to "1F101E0101110E",
    '6' to "0608101E11110E", '7' to "1F010204080808", '8' to "0E11110E11110E", '9' to "0E11110F01020C",
    ':' to "000C0C000C0C00", '+' to "0004041F040400", '-' to "0000001F000000", '.' to "00000000000C0C",
    '/' to "00010204081000", '*' to "0004150E150400", '\u00b0' to "0C12120C000000", '\'' to "04040800000000",
)

/** Dot-matrix capitals: accents are dropped, anything unknown is a space. */
private fun plain(text: String): String =
    java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
        .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
        .uppercase(Locale.ROOT)

private class Type(val canvas: Canvas) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)

    fun width(text: String, p: Float) = max(0f, plain(text).length * 6 * p * 0.82f - p * 0.82f)

    /** p is the dot pitch down; align is -1 left, 0 centre, 1 right. */
    fun draw(text: String, x: Float, y: Float, p: Float, color: Int, align: Int = -1): Float {
        val s = plain(text)
        val w = width(s, p)
        val left = x - w * (align + 1) / 2f
        val r = p * 0.47f
        paint.color = color
        glow.color = (color and 0x00FFFFFF) or 0x60000000
        glow.maskFilter = BlurMaskFilter(p * 1.2f, BlurMaskFilter.Blur.NORMAL)
        for (pass in listOf(glow, paint)) {
            s.forEachIndexed { i, ch ->
                val rows = GLYPHS[ch] ?: return@forEachIndexed
                for (ry in 0 until 7) {
                    val bits = rows.substring(ry * 2, ry * 2 + 2).toInt(16)
                    for (cx in 0 until 5) {
                        if (bits shr (4 - cx) and 1 == 1) {
                            canvas.drawCircle(left + (i * 6 + cx) * p * 0.82f + r, y + ry * p + r, r, pass)
                        }
                    }
                }
            }
        }
        return w
    }
}

private var coast: List<FloatArray>? = null
private var zones: Map<String, Pair<Double, Double>>? = null

private fun coastlines(context: Context): List<FloatArray> = coast ?: context.assets.open("coast.bin").use { raw ->
    val data = DataInputStream(raw.buffered())
    buildList {
        while (true) {
            val n = data.readShort().toInt()
            if (n == 0) break
            add(FloatArray(n * 2) { data.readShort() / 100f })
        }
    }.also { coast = it }
}

/** Where a zone's name city is. */
private fun position(context: Context, zone: ZoneId): Pair<Double, Double>? {
    val all = zones ?: context.assets.open("zones.tsv").bufferedReader().readLines().associate {
        val f = it.split('\t')
        f[0] to (f[1].toDouble() to f[2].toDouble())
    }.also { zones = it }
    return all[zone.id]
}

private class Spot(
    val name: String, val time: String, val lat: Double?, val lon: Double, val day: Long,
    val offset: String, val awake: Boolean, val sunUp: Boolean, val event: String,
)

private fun spots(context: Context, places: List<Place>, options: MapOptions, home: ZoneId, now: Instant): List<Spot> =
    places.map { place ->
        val zone = place.zoneId(home)
        val local = now.atZone(zone)
        val minute = local.hour * 60 + local.minute
        val lat = place.lat
        val lon = place.lon
        val at = if (lat != null && lon != null) lat to lon else position(context, zone)
        val offset = offset(zone, home, now).removeSuffix("h").ifEmpty { "+0" }
        var up = true
        var event = ""
        if (at != null) {
            val next = sunEvent(at.first, at.second, now)
            up = next.first
            val wait: Duration? = next.second
            if (wait != null) {
                event = (if (up) "SET " else "RISE ") + "%dH%02d".format(wait.toHours(), wait.toMinutes() % 60)
            }
        }
        // Waking hours are the place's own, and may run past midnight.
        val awake = if (place.wake <= place.bed) minute >= place.wake && minute < place.bed
        else minute >= place.wake || minute < place.bed
        Spot(place.name.take(18), clock(local, options.hours24), at?.first, at?.second ?: 0.0,
            relativeDay(zone, home, now), offset, awake, up, event)
    }

private fun clock(t: ZonedDateTime, hours24: Boolean): String =
    if (hours24) "%02d:%02d".format(t.hour, t.minute)
    else "%d:%02d%s".format((t.hour + 11) % 12 + 1, t.minute, if (t.hour < 12) "A" else "P")

/**
 * The whole widget as one picture, so the preview in the settings is the widget itself.
 * When the room is short, the table gives up rows first, then the banners, and the map stays.
 */
fun renderMap(
    context: Context, places: List<Place>, options: MapOptions, width: Int, height: Int,
    home: ZoneId = ZoneId.systemDefault(), now: Instant = Instant.now(),
): Bitmap {
    val w = width.coerceIn(120, 1600)
    val h = height.coerceIn(80, 1600)
    val tube = if (options.green) GREEN else ORANGE
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val corner = 18f
    paint.color = tube.bg
    canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), corner * 2, corner * 2, paint)
    val type = Type(canvas)
    // Sizes are worked out for a widget 1080 pixels wide; small ones keep the dots readable.
    val u = (w / 1080f).coerceIn(0.66f, 1.4f)
    val pad = 12f * u
    val all = spots(context, places, options, home, now)
    val sun = Sun.at(now)

    // Header: as many items as are on, flowing onto a second line when they must.
    val items = mutableListOf<Pair<String, Int>>()
    if (options.header) {
        val local = now.atZone(home)
        if (options.date) {
            val day = local.format(DateTimeFormatter.ofPattern("EEE dd MMM", Locale.US))
            items += "$day ${clock(local, options.hours24)}" to tube.bright
        }
        if (options.utc) items += "UTC ${clock(now.atZone(ZoneOffset.UTC), options.hours24)}" to tube.soft
        if (options.sun) {
            items += "SUN %.1f\u00b0%s %.1f\u00b0%s".format(Locale.US, abs(sun.lat), if (sun.lat < 0) "S" else "N",
                abs(sun.lon), if (sun.lon < 0) "W" else "E") to tube.faint
        }
        if (options.moon) {
            val age = moonAge(now)
            items += "MOON %.0fD %s".format(Locale.US, age, if (age > 14.77) "WANING" else "WAXING") to tube.faint
        }
        if (options.awake) {
            val n = all.count { it.awake }
            items += "$n AWAKE/${all.size - n} ASLEEP" to tube.faint
        }
    }
    var headPitch = 3.1f * u
    val headLines = mutableListOf<MutableList<Pair<String, Int>>>()
    var used = 0f
    for (item in items) {
        val need = type.width(item.first, headPitch)
        if (headLines.isEmpty() || used + need > w - 2 * pad) {
            headLines += mutableListOf<Pair<String, Int>>()
            used = 0f
        }
        headLines.last() += item
        used += need + 30 * u
    }
    var headHeight = if (headLines.isEmpty()) 0f else headLines.size * headPitch * 10 + pad / 2
    val bannerHeight = 2.6f * u * 11
    var hourBanner = if (options.map) options.hourBanner else Banner.OFF
    var offsetBanner = if (options.map) options.offsetBanner else Banner.OFF

    var rowHeight = 36f * u
    var columns = if (w >= 760) 2 else 1
    var rows = if (options.table) (all.size + columns - 1) / columns else 0
    val natural = if (options.map) (w - 2 * pad) * options.projection.shape.toFloat() else 0f
    fun banners() = (if (hourBanner != Banner.OFF) bannerHeight else 0f) + (if (offsetBanner != Banner.OFF) bannerHeight else 0f)
    fun room() = h - headHeight - banners() - (if (rows > 0) rows * rowHeight + pad else 0f) - 2 * pad
    val least = if (options.map) min(natural, w * 0.28f) else 0f
    while (room() < least && rows > 0) rows--
    if (room() < least) hourBanner = Banner.OFF
    if (room() < least) offsetBanner = Banner.OFF
    if (room() < least) headHeight = 0f

    // Room to spare goes to the reader, not to blank space: first one place a line, which
    // brings back every column, then larger rows, and last a little more height for the map.
    var tablePitch = 3f * u
    if (rows > 0 && columns == 2) {
        val more = (all.size - rows) * rowHeight
        if (room() - more >= natural) {
            columns = 1
            rows = all.size
        }
    }
    if (rows > 0) {
        val grow = (1 + max(0f, room() - natural) / (rows * rowHeight)).coerceAtMost(1.45f)
        // Wider type only if the row still fits across.
        val across = if (columns == 1) (w - 2 * pad) / (600f * u) else 1f
        val size = min(grow, max(1f, across))
        rowHeight *= grow
        tablePitch *= size
    }

    var y = pad / 2
    if (headHeight > 0f) {
        headLines.forEach { line ->
            val total = line.sumOf { type.width(it.first, headPitch).toDouble() }.toFloat()
            val gap = if (line.size > 1) (w - 2 * pad - total) / (line.size - 1) else 0f
            var x = if (line.size > 1) pad else (w - total) / 2
            line.forEach {
                type.draw(it.first, x, y + 4 * u, headPitch, it.second)
                x += type.width(it.first, headPitch) + gap
            }
            y += headPitch * 10
        }
        y += pad / 2
    }

    if (options.map) {
        val mapHeight = min(natural * 1.3f, max(1f, room()))
        // Keep the projection's shape; a low widget gets a narrower map, centred.
        val mapWidth = if (mapHeight >= natural) w - 2 * pad else mapHeight / options.projection.shape.toFloat()
        val left = (w - mapWidth) / 2
        // Spare height goes above and below the map block, not into a gap before the table.
        y += max(0f, (room() - mapHeight) / 2)
        fun xOf(lon: Double) = left + ((lon + 180) / 360).toFloat() * mapWidth

        fun hours(top: Float) {
            val utc = now.atZone(ZoneOffset.UTC)
            val minutes = utc.hour * 60 + utc.minute
            val step = if (mapWidth >= 760) 15 else 30
            for (lon in -180 until 180 step step) {
                // The hour in the middle of the strip, by the Sun's clock.
                val hour = Math.floorMod(Math.floorDiv(minutes + (lon + step / 2) * 4, 60), 24)
                val shown = if (options.hours24) "%02d".format(hour) else "${(hour + 11) % 12 + 1}${if (hour < 12) "A" else "P"}"
                type.draw(shown, xOf(lon.toDouble() + step / 2.0), top + 5 * u, 2.3f * u, tube.soft, 0)
                paint.color = tube.grid
                canvas.drawRect(xOf(lon.toDouble()), top + 2 * u, xOf(lon.toDouble()) + 1.5f, top + bannerHeight - 3 * u, paint)
            }
        }
        fun offsets(top: Float) {
            // A ruler of hours from home by longitude; real zones wander, the table has the exact ones.
            val homeHours = home.rules.getOffset(now).totalSeconds / 3600.0
            for (off in -10..12 step 2) {
                val lon = wrap((homeHours + off) * 15)
                // A label hard against the edge would be cut in half.
                if (abs(lon) > 172) continue
                val text = if (off == 0) "HOME" else if (off > 0) "+$off" else "$off"
                type.draw(text, xOf(lon), top + 5 * u, 2.3f * u, if (off == 0) tube.bright else tube.soft, 0)
                paint.color = tube.faint
                canvas.drawRect(xOf(lon) - 1f, top, xOf(lon) + 1f, top + 3 * u, paint)
            }
        }
        if (hourBanner == Banner.ABOVE) { hours(y); y += bannerHeight }
        if (offsetBanner == Banner.ABOVE) { offsets(y); y += bannerHeight }
        drawWorld(context, canvas, RectF(left, y, left + mapWidth, y + mapHeight), options, tube, sun)
        drawSpots(canvas, type, RectF(left, y, left + mapWidth, y + mapHeight), options, tube, all, u)
        y += mapHeight
        if (offsetBanner == Banner.BELOW) { offsets(y + 2 * u); y += bannerHeight }
        if (hourBanner == Banner.BELOW) { hours(y); y += bannerHeight }
        y += max(0f, (room() - mapHeight) / 2)
    }

    if (rows > 0) {
        // With no map the table moves up under the header.
        y += pad
        val column = (w - 2 * pad) / columns
        all.take(rows * columns).forEachIndexed { i, spot ->
            val x = pad + (i / rows) * column
            val top = y + (i % rows) * rowHeight + 6 * u
            drawRow(canvas, type, spot, x, top, column - pad, tablePitch / 3f, tube)
        }
    }
    return bitmap
}

private fun dayMark(canvas: Canvas, type: Type, spot: Spot, x: Float, y: Float, p: Float, color: Int) {
    if (spot.day == 0L) return
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    val top = if (spot.day > 0) y + 7 * p + p * 0.7f else y - p * 1.4f
    canvas.drawRect(x, top, x + type.width(spot.time, p), top + p * 0.6f, paint)
}

private fun drawRow(canvas: Canvas, type: Type, spot: Spot, x: Float, y: Float, width: Float, u: Float, tube: Tube) {
    val p = 3f * u
    val main = if (spot.awake) tube.bright else tube.faint
    val soft = if (spot.awake) tube.soft else tube.faint
    // Columns in name-sized units; the last ones drop when the row is narrow.
    // A long name is set a little smaller before any of it is cut.
    val np = p * min(1f, 152 * u / type.width(spot.name, p)).coerceAtLeast(0.72f)
    var name = spot.name
    while (name.isNotEmpty() && type.width(name, np) > 152 * u + 1f) name = name.dropLast(1)
    type.draw(name, x, y + 3.5f * (p - np), np, soft)
    type.draw(spot.time, x + 160 * u, y, p, main)
    dayMark(canvas, type, spot, x + 160 * u, y, p, main)
    if (width >= 350 * u) type.draw(spot.offset, x + 342 * u, y, p, tube.faint, 1)
    val small = 2.3f * u
    if (width >= 440 * u) type.draw(if (spot.awake) "AWAKE" else "ASLEEP", x + 358 * u, y + 3 * u, small, soft)
    if (width >= 520 * u) type.draw(spot.event, x + width, y + 3 * u, small, if (spot.sunUp) tube.soft else tube.faint, 1)
}

private fun drawWorld(context: Context, canvas: Canvas, box: RectF, options: MapOptions, tube: Tube, sun: Sun) {
    val projection = options.projection
    val paint = Paint()
    val top = projection.y(projection.north)
    val span = top - projection.y(projection.south)
    fun x(lon: Double) = box.left + ((lon + 180) / 360).toFloat() * box.width()
    fun y(lat: Double) = box.top + ((top - projection.y(lat.coerceIn(projection.south, projection.north))) / span).toFloat() * box.height()
    canvas.save()
    canvas.clipRect(box)
    if (options.terminator) {
        // Daylight washed in, fading through twelve degrees of twilight.
        val cell = 3f
        var cy = box.top
        while (cy < box.bottom) {
            val lat = projection.latitude(((cy - box.top + cell / 2) / box.height()).toDouble())
            var cx = box.left
            while (cx < box.right) {
                val alt = sun.altitude(lat, ((cx - box.left + cell / 2) / box.width()) * 360.0 - 180)
                val level = if (alt > 0) 1.0 else max(0.0, 1 + alt / 12)
                if (level > 0) {
                    paint.color = blend(tube.bg, tube.day, level.toFloat())
                    canvas.drawRect(cx, cy, cx + cell, cy + cell, paint)
                }
                cx += cell
            }
            cy += cell
        }
    }
    paint.isAntiAlias = true
    paint.color = tube.grid
    for (lon in -150..150 step 30) canvas.drawRect(x(lon.toDouble()), box.top, x(lon.toDouble()) + 1f, box.bottom, paint)
    for (lat in listOf(-30.0, 0.0, 30.0, 60.0)) canvas.drawRect(box.left, y(lat), box.right, y(lat) + 1f, paint)
    paint.strokeWidth = max(1.2f, box.width() / 850f)
    val lines = Array(3) { Path() }
    for (ring in coastlines(context)) {
        var i = 0
        while (i + 3 < ring.size) {
            val a = ring[i].toDouble()
            val o = ring[i + 1].toDouble()
            val b = ring[i + 2].toDouble()
            val p = ring[i + 3].toDouble()
            i += 2
            if (abs(o - p) > 180 || a < projection.south || b < projection.south || a > projection.north || b > projection.north) continue
            val alt = if (options.terminator) sun.altitude((a + b) / 2, (o + p) / 2) else 90.0
            val path = lines[if (alt > 0) 0 else if (alt > -6) 1 else 2]
            path.moveTo(x(o), y(a))
            path.lineTo(x(p), y(b))
        }
    }
    paint.style = Paint.Style.STROKE
    listOf(tube.coastDay, tube.coastDusk, tube.coastNight).forEachIndexed { i, color ->
        paint.color = color
        canvas.drawPath(lines[i], paint)
    }
    if (options.terminator) {
        val edge = Path()
        var pen = false
        for (step in 0..720) {
            val lon = -180 + step / 2.0
            val lat = sun.terminator(lon)
            if (lat < projection.south || lat > projection.north) {
                pen = false
                continue
            }
            if (pen) edge.lineTo(x(lon), y(lat)) else edge.moveTo(x(lon), y(lat))
            pen = true
        }
        paint.color = tube.bright
        canvas.drawPath(edge, paint)
        // The Sun overhead, as a star so it is not taken for a city.
        val sx = x(sun.lon)
        val sy = y(sun.lat)
        val r = max(5f, box.width() / 110f)
        val d = r * 0.7f
        canvas.drawLine(sx - r, sy, sx + r, sy, paint)
        canvas.drawLine(sx, sy - r, sx, sy + r, paint)
        canvas.drawLine(sx - d, sy - d, sx + d, sy + d, paint)
        canvas.drawLine(sx - d, sy + d, sx + d, sy - d, paint)
    }
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 1.5f
    paint.color = tube.faint
    canvas.restore()
    canvas.drawRect(box, paint)
}

private fun blend(a: Int, b: Int, t: Float): Int {
    fun channel(shift: Int) = ((a shr shift and 255) + ((b shr shift and 255) - (a shr shift and 255)) * t).toInt() shl shift
    return (0xFF shl 24) or channel(16) or channel(8) or channel(0)
}

private fun drawSpots(canvas: Canvas, type: Type, box: RectF, options: MapOptions, tube: Tube, all: List<Spot>, u: Float) {
    if (!options.dots && !options.names) return
    val projection = options.projection
    val top = projection.y(projection.north)
    val span = top - projection.y(projection.south)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val radius = max(3f, 6f * u * box.width() / 1056f)
    val at = all.filter { it.lat != null }.map { spot ->
        val lat = spot.lat!!.coerceIn(projection.south, projection.north)
        Triple(spot, box.left + ((spot.lon + 180) / 360).toFloat() * box.width(),
            box.top + ((top - projection.y(lat)) / span).toFloat() * box.height())
    }
    val taken = at.map { RectF(it.second - radius, it.third - radius, it.second + radius, it.third + radius) }.toMutableList()
    if (options.names) {
        val p = 2.6f * u
        for ((spot, x, y) in at) {
            val w = type.width(spot.name, p)
            val tall = 7 * p
            val gap = radius + 5 * u
            // Beside the dot if it can be, else above or below; the least crowded wins.
            val tries = listOf(
                RectF(x + gap, y - tall / 2, x + gap + w, y + tall / 2),
                RectF(x - gap - w, y - tall / 2, x - gap, y + tall / 2),
                RectF(x - w / 2, y - gap - tall, x - w / 2 + w, y - gap),
                RectF(x - w / 2, y + gap, x - w / 2 + w, y + gap + tall),
                RectF(x + gap, y - gap - tall, x + gap + w, y - gap),
                RectF(x + gap, y + gap, x + gap + w, y + gap + tall),
                RectF(x - gap - w, y - gap - tall, x - gap, y - gap),
                RectF(x - gap - w, y + gap, x - gap, y + gap + tall),
            )
            val inside = RectF(box).apply { inset(2f, 2f) }
            val label = tries.minByOrNull { r ->
                var cost = if (inside.contains(r)) 0f else 1e7f
                for (other in taken) {
                    val both = RectF()
                    if (both.setIntersect(r, other)) cost += both.width() * both.height()
                }
                cost
            }!!
            taken += label
            paint.color = (tube.bg and 0x00FFFFFF) or (0xD0 shl 24)
            canvas.drawRect(label.left - 3 * u, label.top - 3 * u, label.right + 3 * u, label.bottom + 3 * u, paint)
            type.draw(spot.name, label.left, label.top, p, if (spot.awake) tube.bright else tube.faint)
        }
    }
    if (options.dots) {
        for ((spot, x, y) in at) {
            paint.style = Paint.Style.FILL
            paint.color = tube.bg
            canvas.drawCircle(x, y, radius + 2 * u, paint)
            // Filled where the Sun is up, hollow where it is down.
            paint.color = if (spot.sunUp) tube.bright else tube.soft
            paint.style = if (spot.sunUp) Paint.Style.FILL else Paint.Style.STROKE
            paint.strokeWidth = 2f * u
            canvas.drawCircle(x, y, if (spot.sunUp) radius else radius - u, paint)
        }
        paint.style = Paint.Style.FILL
    }
}
