package shop.mashhad.home

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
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

/**
 * The «رمضان» look: a street hung for Ramadan. Six lanterns hang from a string of lights, one for each prayer,
 * and the lantern of the prayer we are in is lit and lights the scene around it. It hands its light over slowly to
 * the next one, and a light runs along the string between the two, by night all the way from isha back to fajr.
 * The evening behind them grows lighter and darker with the hour. In four colours, chosen in settings.
 */
@SuppressLint("ViewConstructor")
class LanternScene(context: Context, palette: Palette, look: Look) : Scene(context, palette, look) {
    override val places = Places(head = 252, band = 314, bandHeight = 86)
    private val lanterns = List(6) { Lantern(context, palette, GLASS[it], 4_200L + it * 370L) }
    private val town = Path()
    private var swinging = true

    init {
        lanterns.forEachIndexed { i, lantern ->
            val top = rope(XS[i]) - 2f
            addView(lantern, LayoutParams(look.dp((Lantern.WIDE * SIZE).toInt()), look.dp((CORDS[i] + Lantern.HIGH * SIZE).toInt())).apply {
                gravity = android.view.Gravity.TOP or android.view.Gravity.LEFT
                leftMargin = look.dp((XS[i] - Lantern.WIDE * SIZE / 2).toInt())
                topMargin = look.dp(top.toInt())
            })
            lantern.cord = CORDS[i] / SIZE
        }
        build()
    }

    override fun swing(on: Boolean) {
        swinging = on && !calm
        lanterns.forEach { it.swing(swinging) }
    }

    override fun changed(before: Moment?, now: Moment) {
        entered()
    }

    override fun entered() {
        val current = moment?.current
        // A wick catches with a flicker before it burns steady.
        val flicker = if (enter < 0.75f) 0.18f * kotlin.math.sin(enter * 46f) else 0f
        lanterns.forEachIndexed { i, lantern ->
            val burn = lamp(i)
            lantern.light = (burn + if (i == current && burn > 0f) flicker else 0f).coerceIn(0f, 1f)
            lantern.rise = rise(i)
        }
    }

    override fun paint(canvas: Canvas, now: Moment?, minute: Float, bottom: Float) {
        val night = palette.night.toInt()
        val dusk = lit(palette.dusk.toInt(), minute)
        gradient(canvas, 0f, 0f, 960f, bottom, intArrayOf(mix(night, dusk, 0.35f * path.daylight(minute)), mix(night, dusk, 0.62f), dusk, mix(night, dusk, 0.35f)), floatArrayOf(0f, 0.30f, 0.62f, 1f))
        stars(canvas, 90, 330f, 0.22f + 0.70f * path.starlight(minute))
        // The sun rises and sets behind the domes, on the side of fajr and on the side of isha.
        twilight(canvas, minute, 838f, 122f, 410f, 1f)
        // The lit lantern throws its light on everything near it, and the next one a little more every hour.
        for (i in 0 until 6) glow(canvas, XS[i], rope(XS[i]) + CORDS[i] + 82f * SIZE, 340f, 0xFFC065, (0x96 * lamp(i)).toInt())
        brush.color = palette.dome.toInt()
        brush.alpha = 150
        canvas.drawPath(town, brush)
        brush.alpha = 255
        gradient(canvas, 0f, 470f, 960f, bottom, intArrayOf(shade(palette.night, 0), shade(palette.night, 0xB0)))
        string(canvas, if (now != null && now.named) minute else Float.NaN)
        if (now == null) return
        if (now.named) now.names.indices.forEach { prayer(canvas, now, it, XS[it], 206f) }
        count(canvas, now, 480f, 268f, large = 34f)
    }

    /** The string of small lights the lanterns hang from. They light up one by one as the time passes under them. */
    private fun string(canvas: Canvas, minute: Float) {
        trace.reset()
        trace.moveTo(-10f, rope(-10f))
        var x = -10f
        while (x < 970f) { x += 20f; trace.lineTo(x, rope(x)) }
        brush.style = Paint.Style.STROKE
        brush.strokeWidth = 1.6f
        brush.color = mix(palette.gold.toInt(), palette.night.toInt(), 0.45f)
        canvas.drawPath(trace, brush)
        brush.style = Paint.Style.FILL
        for (i in 0 until 33) {
            val bx = 8f + i * 29.5f
            if (XS.any { kotlin.math.abs(it - bx) < 13f }) continue
            val by = rope(bx) + 5.5f
            val tone = BULBS[i % BULBS.size]
            val on = if (minute.isNaN()) 1f else passed(bx, minute) { XS[it] }
            glow(canvas, bx, by, 9f + 7f * on, tone, (0x2C + 0x98 * on).toInt())
            brush.color = mix(mix(tone, palette.night.toInt(), 0.50f), mix(tone, 0xFFFFFF, 0.55f), on)
            canvas.drawCircle(bx, by, 1.9f + 0.8f * on, brush)
        }
        if (minute.isNaN()) return
        // The light on its way to the next lantern.
        val head = along(minute) { XS[it] }
        glow(canvas, head, rope(head) + 5.5f, 58f, 0xFFDFA0, 0xD8)
        brush.color = 0xFFFFF8E4.toInt()
        canvas.drawCircle(head, rope(head) + 5.5f, 3.9f, brush)
    }

    private fun rope(x: Float): Float { val t = (x - 480f) / 490f; return 8f + 26f * (1f - t * t) }

    /** Domes and minarets far behind the apps, quiet enough to stand icons on. */
    private fun build() {
        fun dome(x: Float, half: Float, top: Float) {
            town.moveTo(x - half, 540f)
            town.lineTo(x - half, top + half * 0.95f)
            town.cubicTo(x - half * 1.12f, top + half * 0.35f, x - half * 0.25f, top + half * 0.25f, x, top - half * 0.22f)
            town.cubicTo(x + half * 0.25f, top + half * 0.25f, x + half * 1.12f, top + half * 0.35f, x + half, top + half * 0.95f)
            town.lineTo(x + half, 540f)
            town.close()
        }
        fun tower(x: Float, top: Float) {
            town.addRect(x - 7f, top, x + 7f, 700f, Path.Direction.CW)
            town.addRect(x - 11f, top + 22f, x + 11f, top + 27f, Path.Direction.CW)
            town.moveTo(x - 8f, top); town.lineTo(x, top - 24f); town.lineTo(x + 8f, top); town.close()
        }
        dome(480f, 92f, 398f); dome(330f, 56f, 432f); dome(630f, 56f, 432f)
        dome(140f, 66f, 440f); dome(838f, 66f, 440f)
        listOf(248f, 712f).forEach { tower(it, 392f) }
        listOf(46f, 924f).forEach { tower(it, 418f) }
        town.addRect(-5f, 508f, 965f, 700f, Path.Direction.CW)
    }

    private companion object {
        val XS = floatArrayOf(850f, 702f, 554f, 406f, 258f, 110f)
        val CORDS = intArrayOf(8, 24, 6, 20, 10, 24)
        const val SIZE = 1.17f
        /** Panes of coloured glass: middle and sides. */
        val GLASS = listOf(
            intArrayOf(0x2FA7A0, 0xE0A63C), intArrayOf(0xE2872F, 0xB3364B), intArrayOf(0xE6B23F, 0x2C86B8),
            intArrayOf(0xC94A3B, 0x2F9C76), intArrayOf(0x8E4FB0, 0xE0903A), intArrayOf(0x2E6FC0, 0xC43D5E),
        )
        val BULBS = intArrayOf(0xFFC45E, 0xFF7B6B, 0x6FD6C4, 0xFFE08A, 0x8FB8FF)
    }
}

/**
 * One brass lantern with panes of coloured glass, hanging by its own cord from the top of the view. Only its turn
 * around that point changes while it swings, which the box's graphics chip does alone.
 */
@SuppressLint("ViewConstructor")
class Lantern(context: Context, private val palette: Palette, private val glass: IntArray, private val period: Long) : View(context) {
    var cord = 20f

    /** How bright it burns, from 0 to 1. A change too small to see is not drawn. */
    var light = 0f
        set(value) { if (kotlin.math.abs(field - value) > 0.004f || value == 0f && field != 0f) { field = value; invalidate() } }

    /** From 0 to 1: the lantern of the present prayer stands a little larger than the others. */
    var rise = 0f
        set(value) { if (field != value) { field = value; invalidate() } }

    private val brush = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val shape = Path()
    private val box = RectF()
    private var swing: ObjectAnimator? = null
    private var wanted = false

    override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) {
        pivotX = w / 2f
        pivotY = 0f
    }

    fun swing(on: Boolean) {
        wanted = on
        run()
    }

    private fun run() {
        val seen = wanted && isAttachedToWindow && windowVisibility == VISIBLE
        if (!seen) {
            swing?.cancel()
            swing = null
            if (!wanted) rotation = 0f
            return
        }
        if (swing != null) return
        swing = ObjectAnimator.ofFloat(this, ROTATION, -2.6f, 2.6f).apply {
            duration = period
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            // Each starts at its own place in the swing, so they never move as one.
            currentPlayTime = period * 37 % (period * 2)
            start()
        }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); run() }
    override fun onWindowVisibilityChanged(visibility: Int) { super.onWindowVisibilityChanged(visibility); run() }
    override fun onDetachedFromWindow() { swing?.cancel(); swing = null; super.onDetachedFromWindow() }

    override fun onDraw(canvas: Canvas) {
        val s = width / WIDE.toFloat()
        canvas.scale(s, s)
        val burn = light
        // The metal catches the light of its own flame, and falls back into the evening without it.
        val dim = 0.46f - 0.46f * burn
        fun metal(c: Int) = mix(c, palette.night.toInt(), dim)
        val middle = WIDE / 2f
        brush.color = metal(0xA98340)
        brush.strokeWidth = 1.6f
        canvas.drawLine(middle, 0f, middle, cord + 4f, brush)

        canvas.translate(middle, cord)
        val size = 0.84f + 0.16f * rise
        canvas.scale(size, size)
        val brass = LinearGradient(-34f, 0f, 34f, 0f, intArrayOf(metal(0x7A5221), metal(0xF9DC95), metal(0xC4913D), metal(0x6A4519)), floatArrayOf(0f, 0.36f, 0.68f, 1f), Shader.TileMode.CLAMP)

        // The ring, the finial and the ribbed dome.
        brush.shader = brass
        brush.style = Paint.Style.STROKE
        brush.strokeWidth = 2.2f
        canvas.drawCircle(0f, 7f, 5f, brush)
        brush.style = Paint.Style.FILL
        canvas.drawCircle(0f, 15.5f, 3.2f, brush)
        shape.reset()
        shape.moveTo(-17f, 41f)
        shape.cubicTo(-21f, 28f, -5f, 29f, 0f, 17f)
        shape.cubicTo(5f, 29f, 21f, 28f, 17f, 41f)
        shape.close()
        canvas.drawPath(shape, brush)
        bar(canvas, 20f, 40f, 4f)
        slope(canvas, 18f, 44f, 29f, 53f)
        bar(canvas, 31f, 52.5f, 4.5f)
        // Under the glass: the foot.
        bar(canvas, 25f, 100f, 4f)
        slope(canvas, 20f, 104f, 28f, 113f)
        bar(canvas, 30f, 112f, 4.5f)
        canvas.drawCircle(0f, 120f, 2.6f, brush)
        brush.shader = null
        brush.strokeWidth = 0.9f
        brush.color = metal(0x6A4519)
        for (x in listOf(-8f, 0f, 8f)) canvas.drawLine(x, 40f, x * 0.35f, 24f, brush)

        // The glass: three panes, wider in their middle. Coloured by day, full of light when the lantern burns.
        shape.reset()
        shape.moveTo(-28f, 57f); shape.lineTo(-33f, 77f); shape.lineTo(-23f, 100f)
        shape.lineTo(23f, 100f); shape.lineTo(33f, 77f); shape.lineTo(28f, 57f); shape.close()
        pane(canvas, glass[1], burn)
        shape.reset()
        shape.moveTo(-13f, 100f)
        shape.lineTo(-14.5f, 74f)
        shape.quadTo(-14.5f, 63f, 0f, 58f)
        shape.quadTo(14.5f, 63f, 14.5f, 74f)
        shape.lineTo(13f, 100f)
        shape.close()
        pane(canvas, glass[0], burn)
        // The brass that holds the panes.
        brush.shader = brass
        brush.style = Paint.Style.STROKE
        brush.strokeWidth = 1.7f
        canvas.drawPath(shape, brush)
        shape.reset()
        shape.moveTo(-28f, 57f); shape.lineTo(-33f, 77f); shape.lineTo(-23f, 100f)
        shape.moveTo(28f, 57f); shape.lineTo(33f, 77f); shape.lineTo(23f, 100f)
        shape.moveTo(-33f, 77f); shape.lineTo(-14.5f, 77f)
        shape.moveTo(33f, 77f); shape.lineTo(14.5f, 77f)
        canvas.drawPath(shape, brush)
        brush.style = Paint.Style.FILL
        brush.shader = null

        if (burn > 0f) {
            // The flame, and the light that comes through the glass.
            brush.shader = RadialGradient(0f, 82f, 40f, intArrayOf(((235 * burn).toInt() shl 24) or 0xFFF4CC, ((110 * burn).toInt() shl 24) or 0xFFC662, 0x00FFB84A), floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP)
            canvas.drawCircle(0f, 82f, 40f, brush)
            brush.shader = null
        }
    }

    private fun pane(canvas: Canvas, colour: Int, burn: Float) {
        val dark = mix(colour, palette.night.toInt(), 0.52f - 0.52f * burn)
        val bright = mix(mix(colour, palette.night.toInt(), 0.30f - 0.30f * burn), 0xFFE6A8, 0.62f * burn)
        brush.shader = RadialGradient(0f, 82f, 36f, bright, dark, Shader.TileMode.CLAMP)
        canvas.drawPath(shape, brush)
        brush.shader = null
    }

    private fun bar(canvas: Canvas, half: Float, top: Float, high: Float) {
        box.set(-half, top, half, top + high)
        canvas.drawRoundRect(box, 1.8f, 1.8f, brush)
    }

    private fun slope(canvas: Canvas, upper: Float, top: Float, lower: Float, bottom: Float) {
        shape.reset()
        shape.moveTo(-upper, top); shape.lineTo(upper, top); shape.lineTo(lower, bottom); shape.lineTo(-lower, bottom); shape.close()
        canvas.drawPath(shape, brush)
    }

    private fun mix(a: Int, b: Int, share: Float): Int {
        fun channel(shift: Int) = ((a shr shift and 0xFF) + ((b shr shift and 0xFF) - (a shr shift and 0xFF)) * share).toInt() shl shift
        return (0xFF shl 24) or channel(16) or channel(8) or channel(0)
    }

    companion object {
        const val WIDE = 84
        const val HIGH = 126
    }
}

/** A small eight-pointed star in gold, used as the mark of the day card and in its divider. */
@SuppressLint("ViewConstructor")
class StarMark(context: Context, private val color: Int) : View(context) {
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val path = Path()

    override fun onDraw(canvas: Canvas) {
        val r = minOf(width, height) / 2f
        val k = r * 0.7071f
        val x = width / 2f
        val y = height / 2f
        path.reset()
        path.moveTo(x, y - r); path.lineTo(x + r, y); path.lineTo(x, y + r); path.lineTo(x - r, y); path.close()
        path.moveTo(x - k, y - k); path.lineTo(x + k, y - k); path.lineTo(x + k, y + k); path.lineTo(x - k, y + k); path.close()
        brush.color = color
        canvas.drawPath(path, brush)
    }
}
