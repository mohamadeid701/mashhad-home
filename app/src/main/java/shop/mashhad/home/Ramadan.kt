package shop.mashhad.home

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import java.util.Random

/**
 * The still part of the background: night sky, stars, and domes. It is painted once into a picture,
 * so a weak box draws one bitmap and nothing else. Sizes are in dp on the 960 x 540 TV canvas.
 * The picture is soft shapes only, so it is kept at half the screen size and stretched: a quarter of the memory.
 */
@SuppressLint("ViewConstructor")
class NightSky(context: Context, private val palette: Palette) : View(context) {
    private var picture: Bitmap? = null

    override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) {
        if (w <= 0 || h <= 0) return
        val pw = (w / 2).coerceIn(1, 960)
        val ph = (h / 2).coerceIn(1, 540)
        picture = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888).also { paint(Canvas(it), pw, ph) }
    }

    private val stretch = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val whole = android.graphics.Rect()

    override fun onDraw(canvas: Canvas) {
        whole.set(0, 0, width, height)
        picture?.let { canvas.drawBitmap(it, null, whole, stretch) }
    }

    private fun paint(canvas: Canvas, w: Int, h: Int) {
        val brush = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        brush.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), palette.night.toInt(), palette.dusk.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), brush)
        canvas.scale(w / 960f, h / 540f)

        brush.shader = null
        brush.color = palette.ivory.toInt()
        val random = Random(33)
        repeat(60) {
            brush.alpha = 60 + random.nextInt(140)
            canvas.drawCircle(random.nextFloat() * 960f, random.nextFloat() * 320f, 0.7f + random.nextFloat() * 1.1f, brush)
        }

        brush.color = palette.dome.toInt()
        canvas.drawOval(360f, 398f, 600f, 558f, brush)
        canvas.drawOval(170f, 430f, 330f, 534f, brush)
        canvas.drawOval(630f, 430f, 790f, 534f, brush)
        canvas.drawRect(0f, 476f, 960f, 540f, brush)

        brush.shader = RadialGradient(704f, 250f, 200f, 0x40FFD98A, 0x00FFD98A, Shader.TileMode.CLAMP)
        canvas.drawCircle(704f, 250f, 200f, brush)
    }
}

/** A lantern hanging from the top edge. Only its rotation changes, which the box's graphics chip does alone. */
@SuppressLint("ViewConstructor")
class Lantern(context: Context, private val palette: Palette, period: Long) : View(context) {
    private val gold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.gold.toInt() }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.gold.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 1.8f
        strokeJoin = Paint.Join.ROUND
    }
    private val thin = Paint(line).apply { strokeWidth = 1f }
    private val glass = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x7335B8B0 }
    private val flame = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFE7B0.toInt() }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 44f, 62f, 0x6BFFD98A, 0x00FFD98A, Shader.TileMode.CLAMP)
    }
    private val cap = Path().apply { moveTo(-10f, 13f); quadTo(0f, -1f, 10f, 13f); close() }
    private val body = Path().apply {
        moveTo(-13f, 17f); lineTo(13f, 17f); lineTo(17f, 45f); lineTo(10f, 67f); lineTo(-10f, 67f); lineTo(-17f, 45f); close()
    }
    private val bars = Path().apply {
        moveTo(-4f, 17f); lineTo(-6f, 45f); lineTo(-4f, 67f)
        moveTo(4f, 17f); lineTo(6f, 45f); lineTo(4f, 67f)
        moveTo(-17f, 45f); lineTo(17f, 45f)
    }
    private val tip = Path().apply { moveTo(-5f, 71f); lineTo(5f, 71f); lineTo(0f, 82f); close() }

    private val swing = ObjectAnimator.ofFloat(this, ROTATION, -8f, 8f).apply {
        duration = period
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        interpolator = AccelerateDecelerateInterpolator()
    }

    init {
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) {
        pivotX = w / 2f
        pivotY = 0f
    }

    fun start() {
        if (swing.isStarted) swing.resume() else swing.start()
    }

    fun stop() = swing.pause()

    /** Hangs straight and costs the box nothing. */
    fun still() {
        swing.cancel()
        rotation = 0f
    }

    override fun onDraw(canvas: Canvas) {
        val unit = width / WIDTH
        canvas.translate(width / 2f, 0f)
        canvas.scale(unit, unit)
        canvas.drawCircle(0f, 44f, 62f, glow)
        canvas.drawLine(0f, 0f, 0f, 8f, line)
        canvas.drawPath(cap, gold)
        canvas.drawRect(-13f, 13f, 13f, 17f, gold)
        canvas.drawPath(body, glass)
        canvas.drawPath(body, line)
        canvas.drawPath(bars, thin)
        canvas.drawOval(-4f, 37f, 4f, 55f, flame)
        canvas.drawRect(-10f, 67f, 10f, 71f, gold)
        canvas.drawPath(tip, gold)
    }

    companion object {
        const val WIDTH = 128f
        const val HEIGHT = 108f
    }
}

/**
 * A golden arch with one short dhikr inside, changing slowly. Nothing ever covers the words.
 * They are few, well known, and written without vowel marks, so there is nothing to misspell.
 */
@SuppressLint("ViewConstructor")
class DhikrArch(context: Context, private val palette: Palette, look: Look) : View(context) {
    private val outer = Path()
    private val inner = Path()
    private val ground = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.night.toInt(); alpha = 128 }
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.gold.toInt()
        style = Paint.Style.STROKE
        strokeWidth = look.dp(1) * 2f
    }
    private val hairline = Paint(border).apply { strokeWidth = look.dp(1).toFloat(); alpha = 115 }
    private val words = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.gold.toInt()
        textAlign = Paint.Align.CENTER
        typeface = Look.font(context, R.font.amiri_bold, "amiri_bold")
    }
    private val inset = look.dp(2).toFloat()
    private val gap = look.dp(10).toFloat()
    private var index = 0
    private var turned = false
    private var fade: ValueAnimator? = null

    init {
        isFocusable = false
        contentDescription = DHIKR[index]
    }

    override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) {
        arch(outer, inset, inset, w - inset, h - inset)
        arch(inner, inset + gap, inset + gap, w - inset - gap, h - inset - gap)
        // The longest dhikr fits between the inner lines, and every one is drawn at that size.
        words.textSize = h * 0.36f
        val widest = DHIKR.maxOf { words.measureText(it) }
        val room = w - 2 * (inset + gap) - 3 * gap
        if (widest > room) words.textSize *= room / widest
    }

    private fun arch(path: Path, left: Float, top: Float, right: Float, bottom: Float) {
        val middle = (left + right) / 2
        val shoulder = top + (bottom - top) * 0.46f
        path.reset()
        path.moveTo(left, bottom)
        path.lineTo(left, shoulder)
        path.quadTo(left, top + (bottom - top) * 0.10f, middle, top)
        path.quadTo(right, top + (bottom - top) * 0.10f, right, shoulder)
        path.lineTo(right, bottom)
        path.close()
    }

    /** Fades to the next dhikr. Called by the screen's own timer, so it stops when the screen is hidden. */
    fun next() {
        fade?.cancel()
        turned = false
        fade = ValueAnimator.ofFloat(1f, -1f).apply {
            duration = 1_200L
            addUpdateListener {
                val value = it.animatedValue as Float
                if (value <= 0f && !turned) turn()
                words.alpha = (Math.abs(value) * 255).toInt()
                invalidate()
            }
            start()
        }
    }

    private fun turn() {
        turned = true
        index = (index + 1) % DHIKR.size
        contentDescription = DHIKR[index]
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawPath(outer, ground)
        canvas.drawPath(outer, border)
        canvas.drawPath(inner, hairline)
        canvas.drawText(DHIKR[index], width / 2f, height * 0.68f, words)
    }

    companion object {
        val DHIKR = listOf("سبحان الله", "الحمد لله", "لا إله إلا الله", "الله أكبر", "أستغفر الله")
    }
}

/**
 * The backdrop of the Mashhad look: its own navy, with the eight-pointed star lattice of Islamic geometry
 * in faint gold, stronger toward the top and gone behind the app row. Painted once into a bitmap.
 * The lattice is plain geometry (two squares on every crossing), not a drawing of anything.
 */
@SuppressLint("ViewConstructor")
class StarLattice(context: Context, private val palette: Palette) : View(context) {
    private var picture: Bitmap? = null
    private val stretch = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val whole = android.graphics.Rect()

    override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) {
        if (w <= 0 || h <= 0) return
        // Thin lines need more than the half size the soft night sky gets, but never more than 1280 x 720.
        val pw = w.coerceIn(1, 1280)
        val ph = (pw * h.toLong() / w).toInt().coerceAtLeast(1)
        picture = Bitmap.createBitmap(pw, ph, Bitmap.Config.RGB_565).also { paint(Canvas(it), pw, ph) }
    }

    override fun onDraw(canvas: Canvas) {
        whole.set(0, 0, width, height)
        picture?.let { canvas.drawBitmap(it, null, whole, stretch) }
    }

    private fun paint(canvas: Canvas, w: Int, h: Int) {
        val brush = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        brush.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), palette.dusk.toInt(), palette.night.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), brush)
        canvas.scale(w / 960f, h / 540f)

        // A warm light behind the clock corner, and a cool one opposite, so the navy is not flat.
        brush.shader = RadialGradient(820f, 20f, 520f, 0x38E6BC6A, 0x00E6BC6A, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, 960f, 540f, brush)
        brush.shader = RadialGradient(120f, 500f, 460f, 0x30408CFF, 0x00408CFF, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, 960f, 540f, brush)

        val gold = palette.gold.toInt() and 0xFFFFFF
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.9f
            shader = LinearGradient(0f, 0f, 0f, 540f, intArrayOf(gold or (0x40 shl 24), gold or (0x1C shl 24), gold or (0x08 shl 24)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        }
        val step = 60f
        val r = step / 2f
        val k = r * 0.7071f
        val path = Path()
        var y = 0f
        while (y <= 540f + step) {
            var x = 0f
            while (x <= 960f + step) {
                // One square standing on its corner, one lying flat: together the eight-pointed star.
                path.moveTo(x, y - r); path.lineTo(x + r, y); path.lineTo(x, y + r); path.lineTo(x - r, y); path.close()
                path.moveTo(x - k, y - k); path.lineTo(x + k, y - k); path.lineTo(x + k, y + k); path.lineTo(x - k, y + k); path.close()
                x += step
            }
            y += step
        }
        canvas.drawPath(path, line)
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
