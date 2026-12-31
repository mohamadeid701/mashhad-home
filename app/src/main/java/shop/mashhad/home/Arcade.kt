package shop.mashhad.home

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader

/**
 * The «المسجد» look: standing in the arcade around the courtyard, looking out. Six pointed arches, one for each
 * prayer, open onto the sky of this hour, in the weather of this hour. A lamp hangs in every arch, and the lamp of
 * the prayer we are in burns and lights the floor under it. It hands its light over slowly to the next one, and along
 * the edge of the floor a light goes from the one to the other, by night all the way from isha back to fajr.
 * The clock stands in the middle, as in the picture the owner sent (2026-12-31).
 */
@SuppressLint("ViewConstructor")
class ArcadeScene(context: Context, palette: Palette, look: Look) : Scene(context, palette, look) {
    override val places = Places(head = 18, clockInMiddle = true, band = 312, bandHeight = 88)
    private val openings = Path()
    private val wall = Path()
    private val stones = Path()
    private val rims = Path()
    private val town = Path()
    private val lattice = Path()
    private val bond = DashPathEffect(floatArrayOf(9f, 9f), 0f)

    init {
        build()
    }

    override fun paint(canvas: Canvas, now: Moment?, minute: Float, bottom: Float) {
        val air = now?.air ?: Air.CLEAR
        // Outside: the sky, and the town across the courtyard.
        gradient(canvas, 0f, APEX - 6f, 960f, FLOOR, skyAt(minute, air), floatArrayOf(0f, 0.62f, 1f))
        val stars = path.starlight(minute) * (1f - air.cover)
        if (stars > 0f) {
            canvas.save()
            canvas.translate(0f, APEX)
            stars(canvas, 80, 110f, stars)
            canvas.restore()
        }
        twilight(canvas, minute, x(0) + 20f, x(5) - 20f, FLOOR - 16f, 1f - 0.6f * air.cover)
        brush.color = mix(palette.night.toInt(), skyAt(minute, air)[0], 0.35f)
        canvas.drawPath(town, brush)

        // The wall takes the light of the hour.
        val wallTone = lit(palette.dusk.toInt(), minute)
        // The wall of the arcade, with the arches cut out of it.
        fillWith(LinearGradient(0f, 0f, 0f, FLOOR, intArrayOf(wallTone, mix(wallTone, palette.night.toInt(), 0.55f)), null, Shader.TileMode.CLAMP))
        canvas.drawPath(wall, brush)
        brush.shader = null
        canvas.save()
        canvas.clipPath(wall)
        brush.style = Paint.Style.STROKE
        brush.strokeWidth = 0.8f
        brush.color = shade(palette.gold, 0x1C)
        canvas.drawPath(lattice, brush)
        canvas.restore()
        // Stones of two colours around every arch, and a gold line inside and outside them.
        brush.strokeWidth = 11f
        brush.color = mix(wallTone, palette.night.toInt(), 0.50f)
        canvas.drawPath(stones, brush)
        brush.pathEffect = bond
        brush.color = mix(wallTone, palette.gold.toInt(), 0.42f)
        canvas.drawPath(stones, brush)
        brush.pathEffect = null
        brush.strokeWidth = 1.2f
        brush.color = shade(palette.gold, 0xB4)
        canvas.drawPath(rims, brush)
        brush.style = Paint.Style.FILL
        for (i in 0..6) column(canvas, 480f + (i - 3) * STEP)

        // The floor.
        gradient(canvas, 0f, FLOOR, 960f, bottom, intArrayOf(mix(palette.dome.toInt(), palette.night.toInt(), 0.15f), palette.night.toInt()), floatArrayOf(0f, 1f))
        brush.color = shade(palette.gold, 0x4C)
        canvas.drawRect(0f, FLOOR, 960f, FLOOR + 1f, brush)

        for (i in 0 until 6) lamp(canvas, x(i), lamp(i))
        // By day the sun is brighter than any lamp.
        val strong = 0.55f + 0.45f * path.moonlight(minute)
        for (i in 0 until 6) light(canvas, x(i), lamp(i) * strong)
        if (now != null && now.named) edge(canvas, minute)
        if (now == null) return
        if (now.named) now.names.indices.forEach { prayer(canvas, now, it, x(it), 214f) }
        countLine(canvas, now, 480f, 300f)
    }

    /** The edge of the floor: lit as far as the time has come, with the light itself at its head. */
    private fun edge(canvas: Canvas, minute: Float) {
        val head = along(minute) { x(it) }
        val night = path.step(minute).from == 5
        val old = (1f - path.sinceTurn(minute) / 60f).coerceIn(0f, 1f)
        if (old > 0f) {
            brush.color = shade(palette.gold, (0xD8 * old).toInt())
            canvas.drawRect(0f, FLOOR - 0.6f, 960f, FLOOR + 1.6f, brush)
        }
        brush.color = shade(palette.gold, 0xD8)
        if (night) canvas.drawRect(0f, FLOOR - 0.6f, head, FLOOR + 1.6f, brush) else canvas.drawRect(head, FLOOR - 0.6f, 960f, FLOOR + 1.6f, brush)
        glow(canvas, head, FLOOR + 0.5f, 54f, 0xFFDFA0, 0xD8)
        brush.color = 0xFFFFF8E4.toInt()
        canvas.drawCircle(head, FLOOR + 0.5f, 3.9f, brush)
    }

    /** The light of the burning lamp: in the arch, on its stones, and across the floor in front of it. */
    private fun light(canvas: Canvas, x: Float, strength: Float) {
        if (strength <= 0f) return
        glow(canvas, x, 168f, 170f, 0xFFC46A, (0xA0 * strength).toInt())
        // A pool of it lies on the floor, flat as a floor is seen from standing height.
        canvas.save()
        canvas.clipRect(0f, FLOOR + 1f, 960f, FLOOR + 90f)
        canvas.translate(x, FLOOR + 4f)
        canvas.scale(1f, 0.36f)
        glow(canvas, 0f, 0f, 190f, 0xFFC46A, (0xC8 * strength).toInt())
        canvas.restore()
    }

    /** A glass mosque lamp on its chain: wide neck, round body, small foot. */
    private fun lamp(canvas: Canvas, x: Float, burn: Float) {
        val brass = mix(palette.gold.toInt(), palette.night.toInt(), 0.50f - 0.50f * burn)
        brush.color = brass
        canvas.drawRect(x - 0.6f, APEX + 2f, x + 0.6f, 148f, brush)
        trace.reset()
        trace.moveTo(x - 10f, 150f)
        trace.quadTo(x - 5f, 158f, x - 6f, 161f)
        trace.cubicTo(x - 17f, 166f, x - 15f, 183f, x - 5f, 186f)
        trace.lineTo(x - 7f, 191f); trace.lineTo(x + 7f, 191f); trace.lineTo(x + 5f, 186f)
        trace.cubicTo(x + 15f, 183f, x + 17f, 166f, x + 6f, 161f)
        trace.quadTo(x + 5f, 158f, x + 10f, 150f)
        trace.close()
        val glassLow = mix(mix(0x2E7F86, palette.night.toInt(), 0.45f), 0xFFB650, burn)
        val glassHigh = mix(mix(0x7FC4C4, palette.night.toInt(), 0.35f), 0xFFF3CB, burn)
        fillWith(RadialGradient(x, 172f, 20f, glassHigh, glassLow, Shader.TileMode.CLAMP))
        canvas.drawPath(trace, brush)
        brush.shader = null
        brush.style = Paint.Style.STROKE
        brush.strokeWidth = 1.1f
        brush.color = brass
        canvas.drawPath(trace, brush)
        canvas.drawLine(x - 12f, 173f, x + 12f, 173f, brush)
        brush.style = Paint.Style.FILL
    }

    private fun column(canvas: Canvas, x: Float) {
        val stone = mix(palette.dusk.toInt(), palette.ivory.toInt(), 0.30f)
        val dark = mix(palette.dusk.toInt(), palette.night.toInt(), 0.35f)
        fillWith(LinearGradient(x - 9f, 0f, x + 9f, 0f, intArrayOf(dark, stone, dark), floatArrayOf(0f, 0.40f, 1f), Shader.TileMode.CLAMP))
        canvas.drawRect(x - 7f, SPRING + 9f, x + 7f, FLOOR - 7f, brush)
        trace.reset()
        trace.moveTo(x - 13f, SPRING - 3f); trace.lineTo(x + 13f, SPRING - 3f); trace.lineTo(x + 7.5f, SPRING + 10f); trace.lineTo(x - 7.5f, SPRING + 10f); trace.close()
        canvas.drawPath(trace, brush)
        canvas.drawRect(x - 11f, FLOOR - 7f, x + 11f, FLOOR, brush)
        brush.shader = null
        brush.color = shade(palette.gold, 0xB4)
        canvas.drawRect(x - 13f, SPRING - 4.4f, x + 13f, SPRING - 3f, brush)
        canvas.drawRect(x - 7.5f, SPRING + 9.4f, x + 7.5f, SPRING + 10.6f, brush)
    }

    private fun build() {
        fun arch(into: Path, x: Float, grow: Float, close: Boolean) {
            val half = HALF + grow
            into.moveTo(x - half, if (close) FLOOR else SPRING)
            into.lineTo(x - half, SPRING)
            into.cubicTo(x - half - 1f, SPRING - 34f, x - half * 0.42f, APEX + 12f - grow, x, APEX - grow)
            into.cubicTo(x + half * 0.42f, APEX + 12f - grow, x + half + 1f, SPRING - 34f, x + half, SPRING)
            if (close) { into.lineTo(x + half, FLOOR); into.close() }
        }
        for (i in 0 until 6) {
            arch(openings, x(i), 0f, true)
            arch(stones, x(i), 7f, false)
            arch(rims, x(i), 1f, false)
            arch(rims, x(i), 13f, false)
        }
        wall.addRect(0f, 0f, 960f, FLOOR, Path.Direction.CW)
        wall.op(openings, Path.Op.DIFFERENCE)
        val step = 48f
        val r = step / 2f
        val k = r * 0.7071f
        var y = 0f
        while (y <= FLOOR) {
            var x = 0f
            while (x <= 984f) {
                lattice.moveTo(x, y - r); lattice.lineTo(x + r, y); lattice.lineTo(x, y + r); lattice.lineTo(x - r, y); lattice.close()
                lattice.addRect(x - k, y - k, x + k, y + k, Path.Direction.CW)
                x += step
            }
            y += step
        }
        // Across the courtyard: a low wall, a dome between two arches, and a minaret in another.
        town.addRect(0f, FLOOR - 20f, 960f, FLOOR + 1f, Path.Direction.CW)
        listOf(x(1) + 20f to 34f, x(3) - 16f to 26f, x(5) + 8f to 30f).forEach { (cx, half) ->
            box.set(cx - half, FLOOR - 20f - half * 1.05f, cx + half, FLOOR + half)
            town.addOval(box, Path.Direction.CW)
        }
        listOf(x(2) - 26f, x(4) + 30f).forEach { t ->
            town.addRect(t - 4f, FLOOR - 92f, t + 4f, FLOOR, Path.Direction.CW)
            town.addRect(t - 6.5f, FLOOR - 74f, t + 6.5f, FLOOR - 71f, Path.Direction.CW)
            town.moveTo(t - 4.6f, FLOOR - 92f); town.lineTo(t, FLOOR - 106f); town.lineTo(t + 4.6f, FLOOR - 92f); town.close()
        }
    }

    private fun x(i: Int) = 480f + (2.5f - i) * STEP

    private companion object {
        const val STEP = 148f
        const val HALF = 57f
        const val APEX = 100f
        const val SPRING = 172f
        const val FLOOR = 270f
    }
}
