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
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout

/**
 * A look is a scene: one picture over the whole screen that carries the prayer times and the time left in its own
 * way. The clock, the weather, the text of the day and the apps stand on it, the same for every look.
 *
 * Everything is drawn from plain shapes of our own on a canvas 960 wide, so nothing is loaded and nothing is kept
 * in memory. A scene redraws once a minute, and for a moment when it opens. A weak box skips the moving part.
 */
@SuppressLint("ViewConstructor")
abstract class Scene(context: Context, protected val palette: Palette, protected val look: Look) : FrameLayout(context) {
    /** What the scene shows. Without a city there are no prayers and no count, and [hint] says where to choose one. */
    class Moment(
        val times: List<Int>,
        val names: List<String>,
        val shown: List<String>,
        val minute: Int,
        val current: Int,
        val leftFor: String,
        val left: String,
        val named: Boolean,
        val hint: String = "",
        val air: Air = Air.CLEAR,
    )

    /** Where the home screen puts its own things on this scene, on the 960 x 540 canvas. */
    class Places(
        /** Top of the line with the clock and the weather. */
        val head: Int,
        /** The clock in the middle, with the dates on the right, instead of the clock in the right corner. */
        val clockInMiddle: Boolean = false,
        val band: Int,
        val bandWidth: Int = 596,
        val bandHeight: Int,
    )

    abstract val places: Places

    protected var moment: Moment? = null
    protected var path = SunPath(PLAIN_DAY)

    /** The minute drawn now. It follows the clock, and runs after it when the two are apart. */
    protected var at = Float.NaN

    /** From 0 to 1 while the scene, or a new prayer in it, comes in. */
    protected var enter = 1f

    /** Whether it is the whole scene that comes in, and not only the next prayer in it. */
    protected var opening = true

    protected val brush = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    protected val box = RectF()
    protected val trace = Path()
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cut = Path()
    private var travel: ValueAnimator? = null
    private var entering: ValueAnimator? = null
    protected val calm = (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true

    init {
        setWillNotDraw(false)
        isFocusable = false
        descendantFocusability = FOCUS_BLOCK_DESCENDANTS
    }

    fun show(next: Moment) {
        val before = moment
        moment = next
        path = SunPath(next.times)
        contentDescription = if (next.named) "${next.names.getOrElse(next.current) { "" }}. ${next.leftFor} ${next.left}" else next.hint
        // The first opening starts from the beginning of this part of the day, later ones from where the sun was.
        go(if (before == null || at.isNaN()) path.opening(next.minute) else at, next.minute.toFloat())
        if (before == null || before.current != next.current) comeIn(before == null)
        changed(before, next)
        invalidate()
    }

    /** One picture of the day played quickly: the light stands exactly at [minute], between two steps of the clock. */
    fun play(next: Moment, minute: Float) {
        val before = moment
        travel?.cancel()
        moment = next
        at = minute
        if (before?.current != next.current) comeIn(false)
        if (before !== next) changed(before, next)
        invalidate()
    }

    protected open fun changed(before: Moment?, now: Moment) = Unit

    /** Whether hanging things may swing. The user turns it off in settings. */
    open fun swing(on: Boolean) = Unit

    private fun go(from: Float, to: Float) {
        travel?.cancel()
        val way = (to - from).mod(SunPath.DAY.toFloat())
        // A step of the clock is just taken. So is a turn of the clock backwards, which reads as nearly a whole day.
        if (calm || way < 3f || way > SunPath.DAY - 120f) {
            at = to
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

    private fun comeIn(first: Boolean) {
        entering?.cancel()
        opening = first
        if (calm) {
            enter = 1f
            return
        }
        enter = 0f
        entering = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1_300L
            startDelay = 200L
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener {
                enter = it.animatedValue as Float
                entered()
                invalidate()
            }
            start()
        }
    }

    protected open fun entered() = Unit

    override fun onDetachedFromWindow() {
        travel?.cancel()
        entering?.cancel()
        moment?.let { at = it.minute.toFloat() }
        enter = 1f
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        val now = moment
        val minute = if (at.isNaN()) now?.minute?.toFloat() ?: (12 * 60f) else at
        val s = width / 960f
        canvas.save()
        canvas.scale(s, s)
        paint(canvas, now, minute, height / s)
        canvas.restore()
    }

    protected abstract fun paint(canvas: Canvas, now: Moment?, minute: Float, bottom: Float)

    // ---- The light on its way from one prayer to the next ----

    /**
     * The light of a prayer's lamp. The prayer that came in burns whole, and hands its light over little by little
     * to the next one, until that one comes in and takes the rest. The gold card still says which prayer we are in.
     */
    protected fun lamp(i: Int): Float {
        val now = moment ?: return 0f
        if (!now.named) return 0f
        val step = path.step(now.minute.toFloat())
        val given = HANDED * step.share
        val after = when (i) { step.from -> 1f - given; step.to -> given; else -> 0f }
        val before = when {
            opening -> 0f
            i == step.from -> HANDED
            i == (step.from + 5) % 6 -> 1f - HANDED
            else -> 0f
        }
        return before + (after - before) * enter
    }

    /** How large the lamp or frame of a prayer stands: the present one grows as it comes in, and the last one goes back. */
    protected fun rise(i: Int): Float {
        val now = moment?.takeIf { it.named } ?: return 0f
        return when {
            i == now.current -> enter
            !opening && i == (now.current + 5) % 6 -> 1f - enter
            else -> 0f
        }
    }

    /** Where the light stands on a look's own line, whose six places are given: on to the next, and by night back to fajr. */
    protected fun along(minute: Float, place: (Int) -> Float): Float {
        val step = path.step(minute)
        return place(step.from) + (place(step.to) - place(step.from)) * step.share
    }

    /** Whether the light has passed this point of the line, from 0 to 1. What the last way left lit goes out within the hour. */
    protected fun passed(x: Float, minute: Float, place: (Int) -> Float): Float {
        val head = along(minute, place)
        val night = path.step(minute).from == 5
        val reach = ((if (night) head - x else x - head) / 26f + 0.5f).coerceIn(0f, 1f)
        return maxOf(reach, (1f - path.sinceTurn(minute) / 60f).coerceIn(0f, 1f))
    }

    /** The light low in the east from fajr on, and in the west until isha. Wide and flat, as it lies on a horizon. */
    protected fun twilight(canvas: Canvas, minute: Float, east: Float, west: Float, y: Float, strength: Float) {
        fun low(x: Float, share: Float, tone: Int) {
            if (share <= 0f) return
            canvas.save()
            canvas.translate(x, y)
            canvas.scale(1f, 0.52f)
            glow(canvas, 0f, 0f, 330f, tone, (0xB0 * share * strength).toInt())
            canvas.restore()
        }
        low(east, path.dawn(minute), 0xFFAE78)
        low(west, path.dusk(minute), 0xFF9058)
    }

    /** The light in the air of this minute, for walls and backdrops: brighter as the sun climbs, deeper into the night. */
    protected fun lit(colour: Int, minute: Float): Int {
        val day = mix(colour, 0xBFD4EE, 0.17f * path.daylight(minute))
        val deep = kotlin.math.sin(Math.PI * path.night(minute)).toFloat()
        return mix(day, palette.night.toInt(), 0.42f * deep)
    }

    // ---- Things more than one scene draws ----

    /** The three colours of the sky at a minute, top to horizon, in the weather of that moment. */
    protected fun skyAt(minute: Float, air: Air): IntArray {
        val (from, share) = path.sky(minute)
        val sunlight = path.sunlight(minute)
        val grey = air.cover * 0.72f
        val warm = ((air.degrees - 29) / 12f).coerceIn(0f, 1f) * 0.34f * sunlight
        val cold = ((7 - air.degrees) / 14f).coerceIn(0f, 1f) * 0.38f
        return IntArray(3) { i ->
            var c = mix(HOURS[from][i], HOURS[from + 1][i], share)
            c = mix(c, overcast(c), grey)
            // Heat stands on the horizon and thins out upward. Cold does the same in pale blue.
            val low = floatArrayOf(0.12f, 0.45f, 1f)[i]
            c = mix(c, 0xE0924F, warm * low)
            mix(c, 0x8FB4D6, cold * low * (0.25f + 0.75f * sunlight))
        }
    }

    private fun overcast(c: Int): Int {
        val g = (c shr 16 and 0xFF) * 0.30f + (c shr 8 and 0xFF) * 0.59f + (c and 0xFF) * 0.11f
        return ((g * 0.86f).toInt() shl 16) or ((g * 0.95f).toInt() shl 8) or (g * 1.10f).toInt().coerceAtMost(255)
    }

    /** A shader is drawn through the brush's own transparency, so that is made whole first. */
    protected fun fillWith(shader: Shader) {
        brush.color = 0xFF000000.toInt()
        brush.shader = shader
    }

    protected fun gradient(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, colours: IntArray, stops: FloatArray? = null) {
        fillWith(LinearGradient(0f, top, 0f, bottom, colours, stops, Shader.TileMode.CLAMP))
        canvas.drawRect(left, top, right, bottom, brush)
        brush.shader = null
    }

    protected fun stars(canvas: Canvas, count: Int, below: Float, strength: Float) {
        if (strength <= 0f) return
        brush.color = palette.ivory.toInt()
        // Fixed places from a simple sequence, the same on every box and every evening.
        for (i in 0 until count) {
            val x = (i * 0.61803f % 1f) * 960f
            val y = (i * 0.41421f + i * i * 0.0137f) % 1f * below
            brush.alpha = ((50 + i * 37 % 150) * strength).toInt()
            canvas.drawCircle(x, y, 0.6f + (i * 13 % 10) / 10f, brush)
        }
        brush.alpha = 255
    }

    protected fun glow(canvas: Canvas, x: Float, y: Float, reach: Float, tone: Int, strength: Int) {
        if (strength <= 0) return
        val t = tone and 0xFFFFFF
        // Falls off fast and then slowly, so the light has no edge.
        val colours = intArrayOf(t or (strength shl 24), t or (strength * 38 / 100 shl 24), t or (strength * 12 / 100 shl 24), t)
        fillWith(RadialGradient(x, y, reach, colours, floatArrayOf(0f, 0.22f, 0.52f, 1f), Shader.TileMode.CLAMP))
        canvas.drawCircle(x, y, reach, brush)
        brush.shader = null
    }

    /** One disc, less another a little aside. */
    protected fun crescent(canvas: Canvas, x: Float, y: Float, r: Float, colour: Int, alpha: Int = 255) {
        trace.reset()
        trace.addCircle(x, y, r, Path.Direction.CW)
        cut.reset()
        cut.addCircle(x + r * 0.44f, y - r * 0.29f, r * 0.85f, Path.Direction.CW)
        trace.op(cut, Path.Op.DIFFERENCE)
        brush.color = colour
        brush.alpha = alpha
        canvas.drawPath(trace, brush)
        brush.alpha = 255
    }

    protected fun write(
        canvas: Canvas, value: String, x: Float, line: Float, size: Float, colour: Int,
        bold: Boolean = false, align: Paint.Align = Paint.Align.CENTER, shadow: Boolean = true,
    ): Float {
        ink.typeface = if (bold) look.bold else look.regular
        ink.textSize = size
        ink.textAlign = align
        ink.color = colour
        if (shadow) ink.setShadowLayer(3f, 0f, 1f, 0x99000000.toInt()) else ink.clearShadowLayer()
        canvas.drawText(value, x, line, ink)
        return ink.measureText(value)
    }

    protected fun widthOf(value: String, size: Float, bold: Boolean): Float {
        ink.typeface = if (bold) look.bold else look.regular
        ink.textSize = size
        return ink.measureText(value)
    }

    /** A prayer's name over its time. The one we are in stands on solid gold, to be read from across the room. */
    protected fun prayer(canvas: Canvas, now: Moment, i: Int, x: Float, top: Float) {
        val isNow = i == now.current
        if (isNow) {
            brush.color = palette.gold.toInt()
            box.set(x - 33f, top - 1f, x + 33f, top + 40f)
            canvas.drawRoundRect(box, 11f, 11f, brush)
        }
        val colour = if (isNow) palette.night.toInt() else palette.ivory.toInt()
        write(canvas, now.names[i], x, top + 14f, 13f, colour, bold = isNow, shadow = !isNow)
        write(canvas, now.shown[i], x, top + 33f, 16.5f, colour, bold = true, shadow = !isNow)
    }

    /** The time left: its words, and under them the length in large gold. */
    protected fun count(canvas: Canvas, now: Moment, x: Float, top: Float, large: Float = 38f) {
        if (!now.named) {
            if (now.hint.isNotEmpty()) write(canvas, now.hint, x, top + large * 0.8f, 18f, palette.gold.toInt(), bold = true)
            return
        }
        write(canvas, now.leftFor, x, top, 15f, palette.ivory.toInt())
        write(canvas, now.left, x, top + large + 4f, large, palette.gold.toInt(), bold = true)
    }

    /** The same on one line, for scenes with little height to spare. */
    protected fun countLine(canvas: Canvas, now: Moment, x: Float, line: Float) {
        if (!now.named) {
            if (now.hint.isNotEmpty()) write(canvas, now.hint, x, line, 18f, palette.gold.toInt(), bold = true)
            return
        }
        val words = widthOf(now.leftFor, 15f, false)
        val length = widthOf(now.left, 27f, true)
        val right = x + (words + 12f + length) / 2f
        write(canvas, now.leftFor, right, line - 2f, 15f, palette.ivory.toInt(), align = Paint.Align.RIGHT)
        write(canvas, now.left, right - words - 12f, line, 27f, palette.gold.toInt(), bold = true, align = Paint.Align.RIGHT)
    }

    protected fun mix(a: Int, b: Int, share: Float): Int {
        fun channel(shift: Int) = ((a shr shift and 0xFF) + ((b shr shift and 0xFF) - (a shr shift and 0xFF)) * share).toInt() shl shift
        return (0xFF shl 24) or channel(16) or channel(8) or channel(0)
    }

    protected fun shade(colour: Long, alpha: Int) = (colour.toInt() and 0xFFFFFF) or (alpha shl 24)

    companion object {
        /** Used only to colour the sky while no city is chosen. */
        val PLAIN_DAY = listOf(5 * 60, 6 * 60 + 20, 12 * 60 + 10, 15 * 60 + 20, 18 * 60, 19 * 60 + 20)

        /** How much of its light a lamp has handed on by the time the next prayer comes in. */
        const val HANDED = 0.5f

        /**
         * The sky at fajr, dawn, sunrise, morning, dhuhr, asr, maghrib, isha, the dark of the night, its end, and
         * fajr again: top, middle, horizon. The first light stands on the horizon at fajr, thin and pale.
         */
        val HOURS = arrayOf(
            intArrayOf(0x081029, 0x1A2A54, 0x4E5674),
            intArrayOf(0x0A1433, 0x24305F, 0x8E5863),
            intArrayOf(0x143058, 0x44547E, 0xCF8A60),
            intArrayOf(0x0C3762, 0x1A5586, 0x4C86AC),
            intArrayOf(0x0A3563, 0x175A8E, 0x3C7DA9),
            intArrayOf(0x103560, 0x2A5B84, 0x86887F),
            intArrayOf(0x1B1A47, 0x643262, 0xD56F4B),
            intArrayOf(0x080F2A, 0x18224C, 0x3A3560),
            intArrayOf(0x040817, 0x0A1534, 0x152850),
            intArrayOf(0x060C21, 0x0F1D44, 0x223763),
            intArrayOf(0x081029, 0x1A2A54, 0x4E5674),
        )
    }
}

/** The weather as a scene needs it: how covered the sky is, what falls from it, fog, and the warmth. */
class Air(val cover: Float, val rain: Float, val snow: Float, val fog: Float, val degrees: Int) {
    companion object {
        val CLEAR = Air(0f, 0f, 0f, 0f, 20)

        /** From the WMO weather code. An unknown code is a clear sky: better plain than wrong. */
        fun of(code: Int, degrees: Int): Air = when (code) {
            1 -> Air(0.14f, 0f, 0f, 0f, degrees)
            2 -> Air(0.45f, 0f, 0f, 0f, degrees)
            3 -> Air(0.90f, 0f, 0f, 0f, degrees)
            45, 48 -> Air(0.62f, 0f, 0f, 1f, degrees)
            51, 53, 55, 56, 57 -> Air(0.80f, 0.30f, 0f, 0.25f, degrees)
            61, 80 -> Air(0.82f, 0.50f, 0f, 0f, degrees)
            63, 66, 81 -> Air(0.92f, 0.75f, 0f, 0f, degrees)
            65, 67, 82 -> Air(1f, 1f, 0f, 0.15f, degrees)
            71, 77, 85 -> Air(0.80f, 0f, 0.50f, 0.15f, degrees)
            73 -> Air(0.90f, 0f, 0.75f, 0.25f, degrees)
            75, 86 -> Air(1f, 0f, 1f, 0.40f, degrees)
            95, 96, 97, 99 -> Air(1f, 1f, 0f, 0.10f, degrees)
            else -> Air(0f, 0f, 0f, 0f, degrees)
        }
    }
}

/**
 * Rain or snow over the sky. The drops are drawn once, on a sheet twice as high as the window it is seen through,
 * and only the sheet moves: the graphics chip does that alone. It rests whenever the screen is not seen.
 */
@SuppressLint("ViewConstructor")
class Falling(context: Context) : FrameLayout(context) {
    private var rain = 0f
    private var snow = 0f
    private val drop = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private var fall: ValueAnimator? = null

    private val sheet = object : View(context) {
        override fun onDraw(canvas: Canvas) {
            val s = width / 960f
            if (s <= 0f) return
            canvas.scale(s, s)
            val high = height / s / 2f
            val many = if (snow > 0f) (46 + 64 * snow).toInt() else (30 + 90 * rain).toInt()
            for (i in 0 until many) {
                val x = (i * 0.61803f + i / 7 * 0.031f) % 1f * 960f
                val y = (i * 0.75488f + i * i * 0.0071f) % 1f * high
                for (part in 0..1) {
                    val top = y + part * high
                    if (snow > 0f) {
                        drop.color = 0xFFFFFFFF.toInt()
                        drop.alpha = 90 + i * 29 % 110
                        canvas.drawCircle(x, top, 1.1f + (i * 7 % 10) / 7f, drop)
                    } else {
                        drop.color = 0xFFCFE2F5.toInt()
                        drop.alpha = 44 + i * 23 % 66
                        drop.strokeWidth = 0.9f + (i % 3) * 0.25f
                        val long = 11f + 9f * rain + i * 11 % 8
                        canvas.drawLine(x, top, x - long * 0.07f, top + long, drop)
                    }
                }
            }
        }
    }

    init {
        clipChildren = true
        addView(sheet)
    }

    fun show(air: Air) {
        if (air.rain == rain && air.snow == snow) return
        rain = air.rain
        snow = air.snow
        visibility = if (rain > 0f || snow > 0f) View.VISIBLE else View.GONE
        sheet.invalidate()
        run()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        sheet.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h * 2, MeasureSpec.EXACTLY))
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        sheet.layout(0, 0, right - left, (bottom - top) * 2)
        sheet.translationY = -(bottom - top).toFloat()
        if (changed) run()
    }

    private fun run() {
        fall?.cancel()
        fall = null
        val high = height.toFloat()
        if (high <= 0f || rain <= 0f && snow <= 0f || still || windowVisibility != View.VISIBLE || !isAttachedToWindow) return
        fall = ValueAnimator.ofFloat(-high, 0f).apply {
            duration = if (snow > 0f) (11_000L - (4_000L * snow).toLong()) else (1_500L - (500L * rain).toLong())
            repeatCount = ValueAnimator.INFINITE
            interpolator = android.view.animation.LinearInterpolator()
            addUpdateListener { sheet.translationY = it.animatedValue as Float }
            start()
        }
    }

    /** A weak box keeps the drops and leaves out the movement. */
    var still = false

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        run()
    }

    override fun onDetachedFromWindow() {
        fall?.cancel()
        fall = null
        super.onDetachedFromWindow()
    }
}
