package shop.mashhad.home

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import java.util.WeakHashMap

/**
 * Apps bring icons of every shape: round, square, cut out, with and without a ground. Here each becomes the same
 * rounded square, so a row of thirty apps reads as one set. The icon itself is never redrawn or recoloured:
 *  - an icon made for Android 8+ comes with its own ground, which is carried out to the edges;
 *  - a full square picture fills the shape;
 *  - a cut-out icon stands on a dark ground taken from its own colour.
 */
object AppIcon {
    private val done = WeakHashMap<Drawable, Bitmap>()

    fun of(icon: Drawable, size: Int): Bitmap =
        done[icon]?.takeIf { it.width == size } ?: shaped(ground(icon, size), size).also { done[icon] = it }

    private fun ground(icon: Drawable, size: Int): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        // A copy, so the bounds set here do not move the same icon where another look shows it.
        val own = icon.constantState?.newDrawable()?.mutate() ?: icon
        if (android.os.Build.VERSION.SDK_INT >= 26 && own is AdaptiveIconDrawable) {
            // The outer sixth on each side of an adaptive icon is there to be cut away.
            val over = size / 4
            listOfNotNull(own.background, own.foreground).forEach {
                it.setBounds(-over, -over, size + over, size + over)
                it.draw(canvas)
            }
            return out
        }
        val plain = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        fit(own, Canvas(plain), size, 0f)
        if (fillsItsSquare(plain)) return plain
        val tone = tone(plain)
        val brush = Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, size.toFloat(), mix(tone, 0xFF16294A.toInt(), 0.60f), mix(tone, 0xFF0A1428.toInt(), 0.78f), Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), brush)
        fit(own, canvas, size, 0.16f)
        return out
    }

    private fun fit(icon: Drawable, canvas: Canvas, size: Int, inset: Float) {
        val room = size * (1f - inset * 2f)
        val iw = icon.intrinsicWidth.takeIf { it > 0 } ?: size
        val ih = icon.intrinsicHeight.takeIf { it > 0 } ?: size
        val scale = minOf(room / iw, room / ih)
        val w = (iw * scale).toInt()
        val h = (ih * scale).toInt()
        val x = (size - w) / 2
        val y = (size - h) / 2
        icon.setBounds(x, y, x + w, y + h)
        icon.draw(canvas)
    }

    private fun fillsItsSquare(map: Bitmap): Boolean {
        val near = (map.width * 0.05f).toInt()
        val far = map.width - 1 - near
        return listOf(near to near, far to near, near to far, far to far).all { (x, y) -> map.getPixel(x, y) ushr 24 > 200 }
    }

    /** The average of what is really drawn. */
    private fun tone(map: Bitmap): Int {
        var r = 0L; var g = 0L; var b = 0L; var n = 0L
        val step = (map.width / 16).coerceAtLeast(1)
        for (y in 0 until map.height step step) for (x in 0 until map.width step step) {
            val p = map.getPixel(x, y)
            if (p ushr 24 < 160) continue
            r += p shr 16 and 0xFF; g += p shr 8 and 0xFF; b += p and 0xFF; n++
        }
        if (n == 0L) return NAVY
        // A white, grey or black sign has no colour of its own to stand on: it gets the navy of the look.
        val most = maxOf(r, g, b) / n
        val least = minOf(r, g, b) / n
        if (most - least < 40) return NAVY
        return (0xFF shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
    }

    private fun shaped(map: Bitmap, size: Int): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val brush = Paint(Paint.ANTI_ALIAS_FLAG)
        brush.shader = BitmapShader(map, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val round = size * CORNER
        canvas.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), round, round, brush)
        // A hairline of light, so a black icon still has an edge on a dark screen.
        brush.shader = null
        brush.style = Paint.Style.STROKE
        brush.strokeWidth = size / 72f
        brush.color = 0x2EFFFFFF
        val half = brush.strokeWidth / 2f
        canvas.drawRoundRect(RectF(half, half, size - half, size - half), round, round, brush)
        return out
    }

    private fun mix(a: Int, b: Int, share: Float): Int {
        fun channel(shift: Int) = ((a shr shift and 0xFF) + ((b shr shift and 0xFF) - (a shr shift and 0xFF)) * share).toInt() shl shift
        return (0xFF shl 24) or channel(16) or channel(8) or channel(0)
    }

    const val CORNER = 0.27f
    private val NAVY = 0xFF1C355F.toInt()
}
