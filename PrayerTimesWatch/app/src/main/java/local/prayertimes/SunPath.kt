package local.prayertimes

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import java.time.Duration
import java.time.Instant

/** The sun's height from before Fajr until after Isha, with a dot at each prayer, and at sunrise while it is next. */
object SunPath {
    fun draw(settings: Settings, accent: Int, now: Instant, width: Int, height: Int, density: Float): Bitmap {
        val calculator = settings.calculator
        val shown = settings.shown(now)
        val day = shown.day
        // Between Isha and Fajr the sun is off this path.
        val sunIsUp = now >= day[Prayer.FAJR] && now < day[Prayer.ISHA]
        val margin = Duration.ofMinutes(40)
        val start = day[Prayer.FAJR].minus(margin)
        val length = Duration.between(start, day[Prayer.ISHA].plus(margin)).seconds.toDouble()
        val samples = (0..100).map { start.plusSeconds((length * it / 100).toLong()) }
        val altitudes = samples.map(calculator::sunAltitude)
        val low = altitudes.min()
        val high = altitudes.max()

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        // Time runs from right to left in Arabic.
        if (settings.language == Language.ARABIC) canvas.scale(-1f, 1f, width / 2f, 0f)
        val inset = 13 * density

        fun point(time: Instant): PointF {
            val across = Duration.between(start, time).seconds / length
            val down = (high - calculator.sunAltitude(time)) / (high - low)
            return PointF(
                (inset + (width - inset * 2) * across).toFloat(),
                (inset + (height - inset * 2) * down).toFloat(),
            )
        }
        fun line(times: List<Instant>) = Path().apply {
            times.map(::point).forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
        }
        fun paint(alpha: Double, stroke: Float? = null) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            this.alpha = (alpha * 255).toInt()
            if (stroke != null) {
                style = Paint.Style.STROKE
                strokeWidth = stroke * density
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
        }
        val erase = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }

        val horizon = point(day[Prayer.MAGHRIB]).y
        canvas.drawLine(0f, horizon, width.toFloat(), horizon, paint(0.35, 0.75f))
        canvas.drawPath(line(samples), paint(0.4, 2.5f))
        val travelled = samples.filter { it < now }
        if (travelled.isNotEmpty()) {
            val end = minOf(now, samples.last())
            canvas.drawPath(line(travelled + end), paint(0.95, 2.5f))
        }

        for (prayer in Prayer.entries.filter { it.isPrayer || it == shown.prayer }) {
            val center = point(day[prayer])
            // Cut the line away so each dot reads on its own.
            canvas.drawCircle(center.x, center.y, 6 * density, erase)
            // Just after a prayer begins, the sun itself marks it.
            if (prayer == shown.prayer && !(sunIsUp && shown.time <= now)) {
                canvas.drawCircle(center.x, center.y, 4.5f * density, paint(1.0, 2.5f).apply { color = accent })
            } else {
                canvas.drawCircle(center.x, center.y, 3 * density, paint(if (day[prayer] <= now) 0.95 else 0.55))
            }
        }

        if (sunIsUp) {
            val sun = point(now)
            canvas.drawCircle(sun.x, sun.y, 8.5f * density, erase)
            canvas.drawCircle(
                sun.x, sun.y, 13 * density,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        sun.x, sun.y, 13 * density,
                        intArrayOf((accent and 0xFFFFFF) or (0x99 shl 24), accent and 0xFFFFFF), null, Shader.TileMode.CLAMP,
                    )
                },
            )
            canvas.drawCircle(sun.x, sun.y, 6 * density, paint(1.0).apply { color = accent })
        }
        return bitmap
    }
}
