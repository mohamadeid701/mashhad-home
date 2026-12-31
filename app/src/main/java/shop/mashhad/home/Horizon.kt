package shop.mashhad.home

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import java.util.Random

/**
 * The way of the light over the day and the night, on a canvas 960 wide. The day runs right to left, as Arabic reads:
 * sunrise and sunset stand on the horizon, dhuhr at the top, fajr and isha under the horizon, where the sun really is.
 * The night leads back, from isha to fajr, low over the roofs. So the light never stands still: it is always on its
 * way from the prayer that came in to the next one (owner, 2026-12-31).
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

    /** Between two prayers: the one that came in, the one on its way, and how far the time has gone between them. */
    class Step(val from: Int, val to: Int, val share: Float)

    fun step(minute: Float): Step {
        val m = since(minute)
        val i = at.indexOfLast { m >= it }.coerceAtLeast(0)
        val end = if (i == at.lastIndex) DAY else at[i + 1]
        return Step(i, (i + 1) % at.size, ((m - at[i]) / (end - at[i]).coerceAtLeast(1)).coerceIn(0f, 1f))
    }

    /** Minutes since the light set out on the way it is on now: since fajr by day, since isha by night. */
    fun sinceTurn(minute: Float): Float = since(minute).let { if (it < isha) it else it - isha }

    /** How far the night has come, from 0 at isha to 1 at fajr. By day it is 0. */
    fun night(minute: Float): Float = since(minute).let { if (it < isha) 0f else ((it - isha) / (DAY - isha).coerceAtLeast(1)).coerceIn(0f, 1f) }

    fun x(minute: Float): Float {
        val m = since(minute)
        return if (m < isha) FAJR_X + (ISHA_X - FAJR_X) * m / isha else ISHA_X + (FAJR_X - ISHA_X) * night(minute)
    }

    fun y(minute: Float): Float {
        val m = since(minute)
        return when {
            m >= isha -> HORIZON + UNDER - NIGHT_HIGH * sin(night(minute).toDouble())
            m < sunrise -> HORIZON + UNDER * sin(0.5 * (sunrise - m) / sunrise.coerceAtLeast(1))
            m <= maghrib -> HORIZON - HIGH * sin((m - sunrise).toDouble() / (maghrib - sunrise).coerceAtLeast(1))
            else -> HORIZON + UNDER * sin(0.5 * (m - maghrib) / (isha - maghrib).coerceAtLeast(1))
        }
    }

    /** The sun's light: whole by day, and gone within half an hour after it sets. The same before it rises. */
    fun sunlight(minute: Float): Float {
        val m = since(minute)
        return when {
            m < sunrise -> 1f - (sunrise - m) / DUSK
            m <= maghrib -> 1f
            else -> 1f - (m - maghrib) / DUSK
        }.coerceIn(0f, 1f)
    }

    /** Stars come out between maghrib and isha, and go out between fajr and sunrise. */
    fun starlight(minute: Float): Float {
        val m = since(minute)
        val half = (sunrise / 2f).coerceAtLeast(1f)
        return when {
            m < half -> 0.4f * (1f - m / half)
            m < maghrib -> 0f
            m < isha -> 0.4f * (m - maghrib) / (isha - maghrib).coerceAtLeast(1)
            else -> 0.4f + 0.6f * minOf((m - isha) / 60f, (DAY - m) / 60f, 1f)
        }
    }

    /** The light in the east. It begins with fajr and not before it, is whole at sunrise, and fades into the day. */
    fun dawn(minute: Float): Float {
        val m = since(minute)
        return if (m < sunrise) m / sunrise.coerceAtLeast(1) else (1f - (m - sunrise) / AFTERGLOW).coerceAtLeast(0f)
    }

    /** The light in the west: it gathers before sunset and is gone by isha. */
    fun dusk(minute: Float): Float {
        val m = since(minute)
        return if (m < maghrib) (1f - (maghrib - m) / AFTERGLOW).coerceAtLeast(0f)
        else (1f - (m - maghrib) / (isha - maghrib).coerceAtLeast(1)).coerceAtLeast(0f)
    }

    /** How high the sun is, from 0 on the horizon to 1 at its highest. */
    fun daylight(minute: Float): Float {
        val m = since(minute)
        return if (m < sunrise || m > maghrib) 0f else sin((m - sunrise).toDouble() / (maghrib - sunrise).coerceAtLeast(1))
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
        // The night changes all the way too: darkest before its middle, and then slowly less until fajr.
        val night = DAY - isha
        val marks = listOf(0, sunrise / 2, sunrise, sunrise + (at[2] - sunrise) / 3, at[2], at[3], maghrib, isha, isha + night * 45 / 100, isha + night * 85 / 100, DAY)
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
        /** The way of the night: over the roofs, and under the words that say how long is left. */
        const val NIGHT_HIGH = 66f
        const val APART = 60f
        const val EDGE = 64f
        const val DUSK = 32f
        const val AFTERGLOW = 75f
    }
}

/**
 * The «الأفق» look: the whole screen is the sky of this hour. Its colours follow the real prayer times of the
 * chosen city, the prayers stand on the sun's way, and the sun is where it is now.
 * The weather lights it: clouds hide the sun, rain and snow fall, fog lies over the city, heat and cold tint
 * the horizon. Under the horizon the ground is dark, so the text and the apps read the same at every hour.
 *
 * It moves with the time: every minute the sun takes its step and the colours theirs. By night the crescent does the
 * same on its own way, from isha back to fajr, and the light comes with fajr from the side where the sun will rise.
 * When the screen opens, or comes back after a while in an app, the light is seen going from where it was to now.
 */
@SuppressLint("ViewConstructor")
class HorizonSky(context: Context, palette: Palette, look: Look) : Scene(context, palette, look) {
    override val places = Places(head = 26, band = 288, bandHeight = 110)
    private val city = Path()
    private val cloud = Path()
    private val falling = Falling(context).also { it.still = calm }

    init {
        skyline()
        puff()
        addView(falling, LayoutParams(LayoutParams.MATCH_PARENT, look.dp(SunPath.HORIZON.toInt() - 6)))
        falling.visibility = GONE
    }

    override fun changed(before: Moment?, now: Moment) = falling.show(now.air)

    override fun paint(canvas: Canvas, now: Moment?, minute: Float, bottom: Float) {
        val air = now?.air ?: Air.CLEAR
        val colours = skyAt(minute, air)
        gradient(canvas, 0f, 0f, 960f, SunPath.HORIZON, colours, floatArrayOf(0f, 0.72f, 1f))
        stars(canvas, 78, 236f, path.starlight(minute) * (1f - air.cover))

        val sunlight = path.sunlight(minute)
        val moonlight = path.moonlight(minute)
        twilight(canvas, minute, path.x(east()), path.x(west()), SunPath.HORIZON + 4f, 1f - 0.6f * air.cover)
        val x = path.x(minute)
        val y = path.y(minute)
        if (sunlight > 0f) glow(canvas, x, y, 170f, 0xFFD27A, (0xB4 * sunlight * (1f - 0.62f * air.cover)).toInt())
        clouds(canvas, minute, air, colours, sunlight)
        if (now != null && now.named) way(canvas, now, minute, under = false)
        if (sunlight > 0f) {
            // Behind full cloud the sun is still told by a pale disc: it says what time it is.
            brush.color = mix(0xFFE7B0, 0xD7DEE4, air.cover)
            brush.alpha = (255 * (1f - 0.45f * air.cover)).toInt()
            canvas.drawCircle(x, y, 12f, brush)
            brush.alpha = 255
        }
        fog(canvas, air, colours)
        ground(canvas, bottom, moonlight)
        if (now == null) return
        if (now.named) {
            way(canvas, now, minute, under = true)
            nightWay(canvas, minute)
            points(canvas, now)
        }
        // From sunset to dawn the crescent leads the line, in front of the roofs so it is seen at every minute.
        if (moonlight > 0f) {
            val near = ((path.night(minute) - 0.6f) / 0.4f).coerceIn(0f, 1f)
            glow(canvas, x, y, 74f, mix(0xCFE0FF, 0xFFDCA6, near), (0x82 * moonlight).toInt())
            crescent(canvas, x, y, 11f, 0xFFFFF1CF.toInt(), (255 * moonlight).toInt())
        }
        count(canvas, now, 480f, 172f)
    }

    private fun east() = moment?.times?.getOrNull(1) ?: PLAIN_DAY[1]
    private fun west() = moment?.times?.getOrNull(4) ?: PLAIN_DAY[4]

    /** The way of the night shows itself after isha, and goes out within the hour after fajr. */
    private fun nightSeen(minute: Float): Float {
        val gone = path.sinceTurn(minute)
        return (if (path.step(minute).from == 5) gone / 25f else 1f - gone / 60f).coerceIn(0f, 1f)
    }

    /**
     * The way of the night, from isha back to fajr: what has passed of it in light, the rest faint. The light is
     * the moon's at its beginning and turns to gold toward fajr.
     */
    private fun nightWay(canvas: Canvas, minute: Float) {
        val share = path.night(minute)
        val night = path.step(minute).from == 5
        val seen = nightSeen(minute)
        if (seen <= 0f) return
        fun part(to: Float) {
            trace.reset()
            var s = 0f
            while (true) {
                val x = SunPath.ISHA_X + (SunPath.FAJR_X - SunPath.ISHA_X) * s
                val y = SunPath.HORIZON + SunPath.UNDER - SunPath.NIGHT_HIGH * kotlin.math.sin(Math.PI * s).toFloat()
                if (s == 0f) trace.moveTo(x, y) else trace.lineTo(x, y)
                if (s >= to) break
                s = minOf(s + 0.01f, to)
            }
        }
        brush.style = Paint.Style.STROKE
        brush.strokeCap = Paint.Cap.ROUND
        brush.strokeJoin = Paint.Join.ROUND
        part(1f)
        brush.color = palette.ivory.toInt()
        brush.alpha = (74 * seen).toInt()
        brush.strokeWidth = 1.4f
        canvas.drawPath(trace, brush)
        part(if (night) share else 1f)
        fillWith(android.graphics.LinearGradient(SunPath.ISHA_X, 0f, SunPath.FAJR_X, 0f, intArrayOf(0xFF9FB9F2.toInt(), 0xFFCFE0FF.toInt(), palette.gold.toInt()), floatArrayOf(0f, 0.55f, 1f), android.graphics.Shader.TileMode.CLAMP))
        brush.alpha = (225 * seen).toInt()
        brush.strokeWidth = 2.4f
        canvas.drawPath(trace, brush)
        brush.shader = null
        brush.style = Paint.Style.FILL
        brush.alpha = 255
    }

    private fun clouds(canvas: Canvas, minute: Float, air: Air, colours: IntArray, sunlight: Float) {
        if (air.cover < 0.1f) return
        val many = if (air.cover < 0.3f) 2 else if (air.cover < 0.6f) 5 else CLOUDS.size
        // Between the colour of the sky and light, so a cloud is seen and the writing over it still reads.
        val light = if (sunlight > 0f) mix(0x8C97A8, 0xD8DEE6, sunlight * (1f - 0.55f * air.cover)) else 0x56617A
        val body = mix(colours[1], light, 0.50f)
        for (i in 0 until many) {
            val (cx, cy, size) = CLOUDS[i]
            // They drift with the hours, from right to left, and come in again on the other side.
            val x = (cx - minute * 0.55f).mod(1180f) - 110f
            canvas.save()
            canvas.translate(x, cy)
            canvas.scale(size, size)
            fillWith(android.graphics.LinearGradient(0f, -36f, 0f, 15f, body, body and 0xFFFFFF, android.graphics.Shader.TileMode.CLAMP))
            brush.alpha = if (air.cover < 0.6f) 150 else 190
            canvas.drawPath(cloud, brush)
            brush.shader = null
            brush.alpha = 255
            canvas.restore()
        }
    }

    private fun fog(canvas: Canvas, air: Air, colours: IntArray) {
        if (air.fog <= 0f) return
        val tone = mix(colours[2], 0xC9D2DC, 0.45f) and 0xFFFFFF
        val strong = (190 * air.fog).toInt()
        gradient(canvas, 0f, 150f, 960f, SunPath.HORIZON, intArrayOf(tone, tone or (strong shl 24)))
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
        val faint = if (under) (52 * (1f - nightSeen(minute))).toInt() else 92
        brush.style = Paint.Style.STROKE
        brush.strokeCap = Paint.Cap.ROUND
        brush.strokeJoin = Paint.Join.ROUND
        parts.forEach { (from, to) ->
            line(canvas, start, from.toFloat(), to.toFloat(), palette.ivory.toInt(), faint, 1.4f)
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

    private fun ground(canvas: Canvas, bottom: Float, lamps: Float) {
        val soil = palette.night.toInt()
        brush.color = soil
        canvas.drawPath(city, brush)
        gradient(canvas, 0f, SunPath.HORIZON - 0.5f, 960f, bottom, intArrayOf(soil, palette.dome.toInt()))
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
            val y = path.y(minute)
            val isNow = i == now.current
            brush.color = if (isNow) palette.gold.toInt() else palette.ivory.toInt()
            canvas.drawCircle(path.x(minute), y, if (isNow) 5f else 3.4f, brush)
            // Fajr and isha are written under their points, the others over them and a little outside the arc.
            val aside = when (i) { 1 -> 20f; 3 -> -26f; 4 -> -20f; else -> 0f }
            prayer(canvas, now, i, xs[i] + aside, if (i == 0 || i == 5) y + 12f else y - 50f)
        }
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

    /** One cloud: a few rounds on a flat base, joined into one shape so it has one even tone. */
    private fun puff() {
        val round = Path()
        listOf(Triple(-44f, 2f, 18f), Triple(-20f, -10f, 24f), Triple(10f, -16f, 29f), Triple(40f, -4f, 21f), Triple(62f, 6f, 13f)).forEach { (x, y, r) ->
            round.reset()
            round.addCircle(x, y, r, Path.Direction.CW)
            cloud.op(round, Path.Op.UNION)
        }
        round.reset()
        box.set(-60f, -2f, 74f, 20f)
        round.addRoundRect(box, 11f, 11f, Path.Direction.CW)
        cloud.op(round, Path.Op.UNION)
    }

    private companion object {
        val CLOUDS = listOf(
            Triple(250f, 120f, 1.25f), Triple(820f, 150f, 1.0f), Triple(560f, 62f, 1.1f), Triple(1050f, 88f, 1.35f), Triple(60f, 176f, 0.9f),
            Triple(400f, 46f, 1.7f), Triple(700f, 40f, 1.8f), Triple(930f, 44f, 1.6f), Triple(140f, 52f, 1.8f), Triple(480f, 170f, 1.2f), Triple(690f, 112f, 1.5f),
        )
        val WINDOWS = listOf(290f to 9f, 300f to 11f, 310f to 9f, 62f to 6f, 150f to 5f, 214f to 7f, 402f to 5f, 455f to 6f, 540f to 6f, 604f to 5f, 688f to 7f, 742f to 5f, 818f to 6f, 893f to 5f)
    }
}
