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

/**
 * The backdrop of the mosque look: deep teal, with two large rosettes of Islamic geometry on either side
 * of the clock, in faint gold. Painted once.
 */
@SuppressLint("ViewConstructor")
class Rosettes(context: Context, private val palette: Palette) : View(context) {
    private var picture: Bitmap? = null
    private val stretch = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val whole = android.graphics.Rect()

    override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) {
        if (w <= 0 || h <= 0) return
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
        brush.shader = RadialGradient(480f, 170f, 420f, 0x2EE9C987, 0x00E9C987, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, 960f, 540f, brush)

        val gold = palette.gold.toInt() and 0xFFFFFF
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        // Each rosette: sixteen long petals turned around one centre, and three rings.
        listOf(300f to 0x3A, 660f to 0x3A).forEach { (cx, alpha) ->
            line.color = gold or (alpha shl 24)
            val petal = android.graphics.RectF(cx - 22f, 170f - 120f, cx + 22f, 170f)
            repeat(16) { i ->
                canvas.save()
                canvas.rotate(i * 22.5f, cx, 170f)
                canvas.drawOval(petal, line)
                canvas.restore()
            }
            canvas.drawCircle(cx, 170f, 120f, line)
            canvas.drawCircle(cx, 170f, 62f, line)
            line.color = gold or (0x22 shl 24)
            canvas.drawCircle(cx, 170f, 134f, line)
        }
    }
}

/**
 * A mosque at dusk, for the prayer card of the mosque look: sky, crescent, stars, domes and minarets in
 * silhouette with lit windows. Drawn here from plain shapes, so it weighs nothing and belongs to us.
 */
class MosqueArt(context: Context) : View(context) {
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val path = Path()

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        brush.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(0xFF1B1446.toInt(), 0xFF5B2A6E.toInt(), 0xFFE08A4A.toInt(), 0xFFF6C36B.toInt()), floatArrayOf(0f, 0.45f, 0.85f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, brush)
        brush.shader = null
        // Design space 300 x 200, as wide as the picture and standing on its bottom edge.
        val s = w / 300f
        canvas.save()
        canvas.translate((w - 300f * s) / 2f, h - 200f * s)
        canvas.scale(s, s)

        brush.color = 0xFFFFF3D6.toInt()
        val random = Random(7)
        repeat(26) {
            brush.alpha = 90 + random.nextInt(150)
            canvas.drawCircle(random.nextFloat() * 300f, -260f + random.nextFloat() * 350f, 1.2f + random.nextFloat() * 1.4f, brush)
        }
        // The crescent: a pale disc with a sky-coloured disc over its side.
        brush.color = 0xFFFFF0C2.toInt()
        canvas.drawCircle(210f, -120f, 22f, brush)
        brush.color = 0xFF3A1F5E.toInt()
        canvas.drawCircle(220f, -126f, 19f, brush)

        val stone = 0xFF1A1238.toInt()
        brush.color = stone
        // Four minarets, the outer two taller.
        listOf(38f to 60f, 92f to 86f, 208f to 86f, 262f to 60f).forEach { (x, top) ->
            canvas.drawRect(x - 5f, top + 14f, x + 5f, 200f, brush)
            canvas.drawRect(x - 8f, top + 30f, x + 8f, top + 35f, brush)
            path.reset()
            path.moveTo(x - 6f, top + 14f); path.lineTo(x, top); path.lineTo(x + 6f, top + 14f); path.close()
            canvas.drawPath(path, brush)
        }
        // The wall, the great dome on its drum, and a smaller dome on each side.
        canvas.drawRect(50f, 150f, 250f, 200f, brush)
        canvas.drawRect(112f, 118f, 188f, 152f, brush)
        canvas.drawOval(108f, 76f, 192f, 160f, brush)
        canvas.drawRect(148.5f, 62f, 151.5f, 80f, brush)
        canvas.drawOval(60f, 128f, 108f, 176f, brush)
        canvas.drawOval(192f, 128f, 240f, 176f, brush)

        // Lit door and windows, pointed at the top.
        brush.color = 0xFFFFC56B.toInt()
        fun arch(cx: Float, bottom: Float, half: Float, height: Float) {
            path.reset()
            path.moveTo(cx - half, bottom)
            path.lineTo(cx - half, bottom - height * 0.6f)
            path.quadTo(cx - half, bottom - height, cx, bottom - height)
            path.quadTo(cx + half, bottom - height, cx + half, bottom - height * 0.6f)
            path.lineTo(cx + half, bottom)
            path.close()
            canvas.drawPath(path, brush)
        }
        arch(150f, 200f, 13f, 40f)
        listOf(72f, 96f, 204f, 228f).forEach { arch(it, 192f, 6f, 24f) }
        listOf(124f, 176f).forEach { arch(it, 192f, 6f, 28f) }
        listOf(132f, 150f, 168f).forEach { arch(it, 146f, 4f, 16f) }
        canvas.restore()
    }
}
