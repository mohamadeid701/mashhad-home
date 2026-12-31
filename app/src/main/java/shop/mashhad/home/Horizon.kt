package shop.mashhad.home

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import java.util.Random

/**
 * The sun's way over the day, for the «الأفق» look, on a canvas 960 wide. It runs right to left, as Arabic reads.
 * Sunrise and sunset stand on the horizon, dhuhr at the top, fajr and isha under the horizon, where the sun really is.
 */
class SunPath(times: List<Int>) {
    /** Minutes counted from fajr, so a night that passes midnight stays in order. */
    private val from = times.first()
    private val at = times.map { (it - from).mod(DAY) }
    private val sunrise = at[1]
    private val maghrib = at[4]
    private val isha = at[5].coerceAtLeast(1)

    fun x(minute: Int): Float = x(minute.toFloat())
    fun y(minute: Int): Float = y(minute.toFloat())

    private fun since(minute: Float) = (minute - from).mod(DAY.toFloat())

    fun x(minute: Float): Float {
        val m = since(minute)
        if (m <= isha) return FAJR_X + (ISHA_X - FAJR_X) * m / isha
        // The night: out over the left edge until its middle, and in again from the right toward fajr.
        val half = (DAY - isha) / 2f
        val gone = m - isha
        return if (gone < half) ISHA_X + (LEFT_X - ISHA_X) * gone / half
        else RIGHT_X + (FAJR_X - RIGHT_X) * (gone - half) / half
    }

    fun y(minute: Float): Float {
        val m = since(minute)
        return when {
            m > isha -> HORIZON + UNDER
            m < sunrise -> HORIZON + UNDER * sin(0.5 * (sunrise - m) / sunrise.coerceAtLeast(1))
            m <= maghrib -> HORIZON - HIGH * sin((m - sunrise).toDouble() / (maghrib - sunrise).coerceAtLeast(1))
            else -> HORIZON + UNDER * sin(0.5 * (m - maghrib) / (isha - maghrib).coerceAtLeast(1))
        }
    }

    fun night(minute: Int): Boolean = since(minute.toFloat()).let { it < sunrise || it >= maghrib }

    /** The sun's light: whole by day, and gone within half an hour after it sets. The same before it rises. */
    fun sunlight(minute: Float): Float {
        val m = since(minute)
        return when {
            m < sunrise -> 1f - (sunrise - m) / DUSK
            m <= maghrib -> 1f
            else -> 1f - (m - maghrib) / DUSK
        }.coerceIn(0f, 1f)
    }

    /** The crescent and the lit windows: they come as the sunlight goes. */
    fun moonlight(minute: Float): Float = 1f - sunlight(minute)

    /**
     * Where the sun starts from when the screen first opens, on its way to [minute]: the whole day so far by day,
     * the sunset by night, the last of the night at dawn.
     */
    fun opening(minute: Int): Float {
        val m = since(minute.toFloat())
        val start = when {
            m < sunrise -> -80f
            m <= maghrib -> sunrise - 15f
            else -> maghrib - 70f
        }
        return minute - (m - start)
    }

    /** Where each name is written: over its own point, pushed along only when two would touch. */
    fun labels(): List<Float> {
        val xs = at.map { x(from + it) }.toMutableList()
        for (i in 1 until xs.size) xs[i] = minOf(xs[i], xs[i - 1] - APART)
        xs[xs.lastIndex] = xs.last().coerceAtLeast(EDGE)
        for (i in xs.lastIndex - 1 downTo 0) xs[i] = maxOf(xs[i], xs[i + 1] + APART)
        return xs
    }

    /** How far the day has come, as the sky needs it: which of its colours, and the way to the next. */
    fun sky(minute: Int): Pair<Int, Float> = sky(minute.toFloat())

    fun sky(minute: Float): Pair<Int, Float> {
        val m = since(minute)
        val marks = listOf(0, sunrise, sunrise + (at[2] - sunrise) / 3, at[2], at[3], maghrib, isha, minOf(isha + 40, DAY - 45), DAY - 40, DAY)
        val i = (marks.indexOfLast { m >= it }).coerceIn(0, marks.lastIndex - 1)
        return i to ((m - marks[i]) / (marks[i + 1] - marks[i]).coerceAtLeast(1)).coerceIn(0f, 1f)
    }

    private fun sin(half: Double) = kotlin.math.sin(Math.PI * half).toFloat()

    companion object {
        const val DAY = 24 * 60
        const val HORIZON = 268f
        const val HIGH = 146f
        const val UNDER = 34f
        const val FAJR_X = 846f
        const val ISHA_X = 114f
        const val LEFT_X = 34f
        const val RIGHT_X = 926f
        const val APART = 60f
        const val EDGE = 64f
        const val DUSK = 32f
    }
}

/**
 * The «الأفق» look: the whole screen is the sky of this hour. Its colours follow the real prayer times of the
 * chosen city, the prayers stand on the sun's way, and the sun, or the crescent at night, is where it is now.
 * Under the horizon the ground is dark, so the text of the day and the apps read the same at every hour.
 *
 * It moves with the time: every minute the sun takes its step and the colours theirs. When the screen opens, or
 * comes back after a while in an app, the sun is seen going from where it was to where it is now.
 * Nothing is kept in memory for it: the sky is one gradient and a few shapes, which the box's graphics chip draws.
 */
@SuppressLint("ViewConstructor")
class HorizonSky(context: Context, private val palette: Palette, private val regular: Typeface, private val bold: Typeface) : View(context) {
    /** What the sky shows. Without a city there are no names and no count, only an ordinary day's sky. */
    class Moment(
        val times: List<Int>,
        val names: List<String>,
        val shown: List<String>,
        val minute: Int,
        val current: Int,
        val leftFor: String,
        val left: String,
        val named: Boolean,
    )

    private var moment: Moment? = null
    private var path = SunPath(PLAIN_DAY)
    /** The minute drawn now. It follows the clock, and runs after it when the two are apart. */
    private var at = Float.NaN
    private var travel: ValueAnimator? = null
    private val calm = (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
    private val stars = FloatArray(STARS * 2)
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val city = Path()
    private val trace = Path()
    private val cut = Path()
    private val box = RectF()

    init {
        skyline()
        val random = Random(41)
        for (i in 0 until STARS) {
            stars[i * 2] = random.nextFloat() * 960f
            stars[i * 2 + 1] = random.nextFloat() * 235f
        }
    }

    fun show(next: Moment) {
        val before = moment
        moment = next
        path = SunPath(next.times)
        val now = next.minute.toFloat()
        // Another city, or the first opening: from the start of this part of the day. Otherwise from where it was.
        val from = if (before == null || at.isNaN() || before.times != next.times && before.names.isEmpty()) path.opening(next.minute) else at
        go(from, now)
    }

    private fun go(from: Float, to: Float) {
        travel?.cancel()
        val way = (to - from).mod(SunPath.DAY.toFloat())
        // A step of the clock is just taken. So is a turn of the clock backwards, which reads as nearly a whole day.
        if (calm || way < 3f || way > SunPath.DAY - 120f) {
            at = to
            invalidate()
            return
        }
        at = from
        travel = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = (900L + (way * 4f).toLong()).coerceAtMost(3_200L)
            startDelay = 250L
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                at = from + way * it.animatedFraction
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        travel?.cancel()
        moment?.let { at = it.minute.toFloat() }
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        val now = moment
        val minute = if (at.isNaN()) now?.minute?.toFloat() ?: (12 * 60f) else at
        canvas.save()
        val s = width / 960f
        canvas.scale(s, s)
        sky(canvas, height / s, minute)
        val sunlight = path.sunlight(minute)
        val moonlight = path.moonlight(minute)
        // The sun stands on its way and sets behind the city. The way is the sun's, so at night the crescent
        // keeps a clear place of its own in the sky and is never read as a prayer time.
        if (now != null && now.named) way(canvas, now, minute, under = false)
        if (moonlight > 0f) moon(canvas, moonlight)
        if (sunlight > 0f) sun(canvas, path.x(minute), path.y(minute), sunlight)
        ground(canvas, height / s, moonlight)
        if (now != null && now.named) {
            way(canvas, now, minute, under = true)
            points(canvas, now)
            count(canvas, now)
        }
        canvas.restore()
    }

    private fun sky(canvas: Canvas, bottom: Float, minute: Float) {
        val (at, share) = path.sky(minute)
        val a = HOURS[at]
        val b = HOURS[at + 1]
        val colours = IntArray(3) { mix(a[it], b[it], share) }
        brush.shader = LinearGradient(0f, 0f, 0f, SunPath.HORIZON, colours, floatArrayOf(0f, 0.72f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, 960f, bottom, brush)
        brush.shader = null
        // Stars come out after isha and are gone by fajr.
        val dark = when (at) { 6 -> share; 7 -> 1f; 8 -> 1f - share; else -> 0f }
        if (dark > 0f) {
            brush.color = palette.ivory.toInt()
            for (i in 0 until STARS) {
                brush.alpha = ((50 + i * 37 % 150) * dark).toInt()
                canvas.drawCircle(stars[i * 2], stars[i * 2 + 1], 0.6f + (i * 13 % 10) / 10f, brush)
            }
            brush.alpha = 255
        }
    }

    /**
     * The sun's way: what has passed of the day in gold, the rest faint. The part [under] the horizon, from fajr
     * to sunrise and from maghrib to isha, is drawn over the ground and quieter.
     */
    private fun way(canvas: Canvas, now: Moment, minute: Float, under: Boolean) {
        val start = now.times.first()
        val total = (now.times.last() - start).mod(SunPath.DAY)
        val gone = (minute - start).mod(SunPath.DAY.toFloat())
        // After isha the day's gold fades out within the hour, and the way waits for the next fajr.
        val gold = if (gone <= total) 1f else (1f - (gone - total) / 60f).coerceAtLeast(0f)
        val sunrise = (now.times[1] - start).mod(SunPath.DAY)
        val maghrib = (now.times[4] - start).mod(SunPath.DAY)
        val parts = if (under) listOf(0 to sunrise, maghrib to total) else listOf(sunrise to maghrib)
        brush.shader = null
        brush.style = Paint.Style.STROKE
        brush.strokeCap = Paint.Cap.ROUND
        brush.strokeJoin = Paint.Join.ROUND
        parts.forEach { (from, to) ->
            line(canvas, start, from.toFloat(), to.toFloat(), palette.ivory.toInt(), if (under) 52 else 92, 1.4f)
            if (gone > from && gold > 0f) line(canvas, start, from.toFloat(), minOf(gone, to.toFloat()), palette.gold.toInt(), ((if (under) 150 else 235) * gold).toInt(), 2.4f)
        }
        brush.style = Paint.Style.FILL
        brush.alpha = 255
    }

    private fun line(canvas: Canvas, start: Int, from: Float, to: Float, colour: Int, alpha: Int, wide: Float) {
        trace.reset()
        trace.moveTo(path.x(start + from), path.y(start + from))
        var m = from
        while (m < to) {
            m = minOf(m + 6f, to)
            trace.lineTo(path.x(start + m), path.y(start + m))
        }
        brush.color = colour
        brush.alpha = alpha
        brush.strokeWidth = wide
        canvas.drawPath(trace, brush)
    }

    private fun glow(canvas: Canvas, x: Float, y: Float, reach: Float, tone: Int, strength: Int) {
        // Falls off fast and then slowly, so the light has no edge.
        val colours = intArrayOf(tone or (strength shl 24), tone or (strength * 38 / 100 shl 24), tone or (strength * 12 / 100 shl 24), tone)
        brush.shader = RadialGradient(x, y, reach, colours, floatArrayOf(0f, 0.22f, 0.52f, 1f), Shader.TileMode.CLAMP)
        canvas.drawCircle(x, y, reach, brush)
        brush.shader = null
    }

    private fun sun(canvas: Canvas, x: Float, y: Float, light: Float) {
        glow(canvas, x, y, 170f, 0x00FFD27A, (0xB4 * light).toInt())
        brush.color = 0xFFFFE7B0.toInt()
        canvas.drawCircle(x, y, 12f, brush)
    }

    private fun moon(canvas: Canvas, light: Float) {
        glow(canvas, MOON_X, MOON_Y, 90f, 0x00CFE0FF, (0x5A * light).toInt())
        // A crescent: one disc, less another a little aside.
        trace.reset()
        trace.addCircle(MOON_X, MOON_Y, 17f, Path.Direction.CW)
        cut.reset()
        cut.addCircle(MOON_X + 7.5f, MOON_Y - 5f, 14.5f, Path.Direction.CW)
        trace.op(cut, Path.Op.DIFFERENCE)
        brush.color = 0xFFFFF1CF.toInt()
        brush.alpha = (255 * light).toInt()
        canvas.drawPath(trace, brush)
        brush.alpha = 255
    }

    private fun ground(canvas: Canvas, bottom: Float, lamps: Float) {
        val soil = palette.night.toInt()
        brush.color = soil
        canvas.drawPath(city, brush)
        brush.shader = LinearGradient(0f, SunPath.HORIZON, 0f, bottom, soil, palette.dome.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, SunPath.HORIZON - 0.5f, 960f, bottom, brush)
        brush.shader = null
        if (lamps > 0f) {
            brush.color = 0xFFFFC56B.toInt()
            brush.alpha = (255 * lamps).toInt()
            WINDOWS.forEach { (x, up) -> canvas.drawRect(x, SunPath.HORIZON - up, x + 2f, SunPath.HORIZON - up + 3f, brush) }
            brush.alpha = 255
        }
    }

    private fun points(canvas: Canvas, now: Moment) {
        val xs = path.labels()
        now.times.forEachIndexed { i, minute ->
            val x = path.x(minute)
            val y = path.y(minute)
            val isNow = i == now.current
            brush.color = if (isNow) palette.gold.toInt() else palette.ivory.toInt()
            canvas.drawCircle(x, y, if (isNow) 5f else 3.4f, brush)
            // Fajr and isha are written under their points, the others over them and a little outside the arc.
            val under = i == 0 || i == 5
            val lx = xs[i] + when (i) { 1 -> 20f; 3 -> -26f; 4 -> -20f; else -> 0f }
            val top = if (under) y + 12f else y - 50f
            if (isNow) {
                brush.color = palette.gold.toInt()
                box.set(lx - 33f, top - 1f, lx + 33f, top + 40f)
                canvas.drawRoundRect(box, 11f, 11f, brush)
            }
            ink.setShadowLayer(if (isNow) 0f else 3f, 0f, 1f, 0x99000000.toInt())
            ink.typeface = if (isNow) bold else regular
            ink.color = if (isNow) palette.night.toInt() else palette.ivory.toInt()
            ink.textSize = 13f
            canvas.drawText(now.names[i], lx, top + 14f, ink)
            ink.typeface = bold
            ink.textSize = 16.5f
            canvas.drawText(now.shown[i], lx, top + 33f, ink)
        }
        ink.clearShadowLayer()
    }

    private fun count(canvas: Canvas, now: Moment) {
        ink.setShadowLayer(4f, 0f, 1f, 0x80000000.toInt())
        ink.typeface = regular
        ink.color = palette.ivory.toInt()
        ink.textSize = 15f
        canvas.drawText(now.leftFor, 480f, 172f, ink)
        ink.typeface = bold
        ink.color = palette.gold.toInt()
        ink.textSize = 38f
        canvas.drawText(now.left, 480f, 214f, ink)
        ink.clearShadowLayer()
    }

    /** Low roofs along the horizon, with one mosque to the left of the middle. Plain shapes of our own. */
    private fun skyline() {
        val h = SunPath.HORIZON
        val random = Random(12)
        var x = -6f
        while (x < 966f) {
            val w = 14f + random.nextInt(26)
            val up = 5f + random.nextInt(9)
            city.addRect(x, h - up, x + w, h + 1f, Path.Direction.CW)
            if (random.nextInt(5) == 0) city.addCircle(x + w / 2f, h - up, w * 0.28f, Path.Direction.CW)
            x += w + random.nextInt(5)
        }
        // The mosque: a hall, its dome with a finial, and two slim minarets.
        val m = 300f
        city.addRect(m - 30f, h - 17f, m + 30f, h + 1f, Path.Direction.CW)
        box.set(m - 18f, h - 36f, m + 18f, h + 2f)
        city.addOval(box, Path.Direction.CW)
        city.addRect(m - 0.8f, h - 44f, m + 0.8f, h - 34f, Path.Direction.CW)
        listOf(m - 38f, m + 38f).forEach { t ->
            city.addRect(t - 2.4f, h - 46f, t + 2.4f, h + 1f, Path.Direction.CW)
            city.addRect(t - 4f, h - 34f, t + 4f, h - 32f, Path.Direction.CW)
            city.moveTo(t - 3f, h - 46f)
            city.lineTo(t, h - 55f)
            city.lineTo(t + 3f, h - 46f)
            city.close()
        }
    }

    private fun mix(a: Int, b: Int, share: Float): Int {
        fun channel(shift: Int) = ((a shr shift and 0xFF) + ((b shr shift and 0xFF) - (a shr shift and 0xFF)) * share).toInt() shl shift
        return (0xFF shl 24) or channel(16) or channel(8) or channel(0)
    }

    companion object {
        /** Clear of the weather, the dhuhr label and the way itself. */
        private const val MOON_X = 352f
        private const val MOON_Y = 76f
        private const val STARS = 70

        /** Used only to colour the sky while no city is chosen. */
        val PLAIN_DAY = listOf(5 * 60, 6 * 60 + 20, 12 * 60 + 10, 15 * 60 + 20, 18 * 60, 19 * 60 + 20)

        /** The sky at fajr, sunrise, morning, dhuhr, asr, maghrib, isha, night, end of night, fajr: top, middle, horizon. */
        private val HOURS = arrayOf(
            intArrayOf(0x0A1433, 0x24305F, 0x8E5863),
            intArrayOf(0x143058, 0x44547E, 0xCF8A60),
            intArrayOf(0x0C3762, 0x1A5586, 0x4C86AC),
            intArrayOf(0x0A3563, 0x175A8E, 0x3C7DA9),
            intArrayOf(0x103560, 0x2A5B84, 0x86887F),
            intArrayOf(0x1B1A47, 0x643262, 0xD56F4B),
            intArrayOf(0x080F2A, 0x18224C, 0x3A3560),
            intArrayOf(0x040817, 0x0A1534, 0x152850),
            intArrayOf(0x040817, 0x0A1534, 0x152850),
            intArrayOf(0x0A1433, 0x24305F, 0x8E5863),
        )

        private val WINDOWS = listOf(290f to 9f, 300f to 11f, 310f to 9f, 62f to 6f, 150f to 5f, 214f to 7f, 402f to 5f, 455f to 6f, 540f to 6f, 604f to 5f, 688f to 7f, 742f to 5f, 818f to 6f, 893f to 5f)
    }
}
