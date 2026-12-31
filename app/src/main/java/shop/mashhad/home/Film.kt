package shop.mashhad.home

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader

/**
 * The «مشهد» look. The name means a scene, so the day is a strip of film: every prayer is a frame with the sky of
 * its own hour in it, and the projector's lamp shines behind the frame that is playing now. That frame really plays:
 * its sky and its sun or moon are those of this very minute. The holes along the strip light up one by one as the
 * time passes them, by night from isha back to fajr. When the screen opens the strip runs in and stops on its frame.
 * Behind it the navy and gold of the Mashhad app, over the star lattice or over the app's own cinema picture.
 */
@SuppressLint("ViewConstructor")
class FilmScene(context: Context, palette: Palette, look: Look, private val cinema: Boolean) : Scene(context, palette, look) {
    override val places = Places(head = 26, band = 300, bandHeight = 98)
    private val lattice = Path()
    private val hill = Path()
    private val picture = if (cinema) BitmapFactory.decodeResource(resources, R.drawable.cinema_background) else null
    private val smooth = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

    init {
        weave()
    }

    override fun paint(canvas: Canvas, now: Moment?, minute: Float, bottom: Float) {
        back(canvas, minute, bottom)
        val current = now?.current?.takeIf { now.named } ?: -1
        // The strip comes in from the right, the way Arabic reads, and slows down onto its place.
        val run = if (opening) (1f - enter) * 420f else 0f
        strip(canvas, run, if (current >= 0) minute else Float.NaN)
        // The projector's lamp behind the frame that plays: its light spills over the strip and onto the screen, and
        // moves on little by little to the next frame.
        for (i in 0 until 6) glow(canvas, x(i), (TOP + LOW) / 2f, 260f, 0xFFDFA0, (0xA0 * lamp(i)).toInt())
        // Blank film before the first prayer and after the last, so the strip has no end.
        (listOf(-1) + (6..9)).forEach { blank(canvas, x(it) + run) }
        for (i in 0 until 6) if (i != current) frame(canvas, now, i, x(i) + run, rise(i), minute, plays = false)
        if (current >= 0) {
            frame(canvas, now, current, x(current) + run, rise(current), minute, plays = true)
            playhead(canvas, minute, run)
        }
        if (now != null) countLine(canvas, now, 480f, 282f)
    }

    private fun back(canvas: Canvas, minute: Float, bottom: Float) {
        val map = picture
        if (map != null) {
            val scale = maxOf(960f / map.width, bottom / map.height)
            val w = map.width * scale
            val h = map.height * scale
            box.set((960f - w) / 2f, (bottom - h) / 2f, (960f + w) / 2f, (bottom + h) / 2f)
            canvas.drawBitmap(map, null, box, smooth)
            val veil = (0x24 * (path.daylight(minute) - 0.6f)).toInt()
            gradient(canvas, 0f, 0f, 960f, bottom, intArrayOf(shade(palette.night, 0x66 - veil), shade(palette.night, 0x99 - veil), shade(palette.night, 0xC8)))
            twilight(canvas, minute, 900f, 60f, (TOP + LOW) / 2f, 0.9f)
            return
        }
        gradient(canvas, 0f, 0f, 960f, bottom, intArrayOf(lit(palette.dusk.toInt(), minute), mix(lit(palette.dusk.toInt(), minute), palette.night.toInt(), 0.62f), palette.night.toInt()), floatArrayOf(0f, 0.5f, 1f))
        // The room follows the hour: gold high up while the sun is up, warm low down when it rises and sets.
        glow(canvas, 850f, 10f, 420f, palette.gold.toInt(), (0x1C + 0x40 * path.daylight(minute)).toInt())
        twilight(canvas, minute, 900f, 60f, (TOP + LOW) / 2f, 1f)
        glow(canvas, 90f, 500f, 420f, 0x3F86FF, 0x3A)
        val gold = palette.gold.toInt() and 0xFFFFFF
        brush.style = Paint.Style.STROKE
        brush.strokeWidth = 0.9f
        brush.alpha = 255
        brush.shader = LinearGradient(0f, 0f, 0f, bottom, intArrayOf(gold or (0x34 shl 24), gold or (0x16 shl 24), gold or (0x07 shl 24)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        canvas.drawPath(lattice, brush)
        brush.shader = null
        brush.style = Paint.Style.FILL
    }

    private fun strip(canvas: Canvas, run: Float, minute: Float) {
        brush.color = 0xF2070B14.toInt()
        canvas.drawRect(0f, TOP, 960f, LOW, brush)
        brush.color = shade(palette.gold, 0x40)
        canvas.drawRect(0f, TOP, 960f, TOP + 0.8f, brush)
        canvas.drawRect(0f, LOW - 0.8f, 960f, LOW, brush)
        var x = (run % 19f) - 19f
        while (x < 970f) {
            brush.color = 0x3DDCE6F5
            box.set(x, TOP + 5f, x + 9f, TOP + 11.5f)
            canvas.drawRoundRect(box, 1.8f, 1.8f, brush)
            if (!minute.isNaN()) {
                val on = passed(x + 4.5f, minute) { x(it) + run }
                brush.color = (mix(0xDCE6F5, palette.gold.toInt(), on) and 0xFFFFFF) or ((0x3D + 0xB4 * on).toInt() shl 24)
            }
            box.set(x, LOW - 11.5f, x + 9f, LOW - 5f)
            canvas.drawRoundRect(box, 1.8f, 1.8f, brush)
            x += 19f
        }
    }

    /** The light on its way to the next frame, over the frames, so it is never hidden behind the one that plays. */
    private fun playhead(canvas: Canvas, minute: Float, run: Float) {
        val head = along(minute) { x(it) } + run
        glow(canvas, head, LOW - 8.2f, 52f, 0xFFDFA0, 0xD8)
        brush.color = 0xFFFFF8E4.toInt()
        box.set(head - 6f, LOW - 12.6f, head + 6f, LOW - 3.8f)
        canvas.drawRoundRect(box, 2.6f, 2.6f, brush)
    }

    private fun blank(canvas: Canvas, x: Float) {
        brush.color = 0xFF0E1626.toInt()
        box.set(x - HALF, TOP + 17f, x + HALF, LOW - 17f)
        canvas.drawRoundRect(box, 4f, 4f, brush)
    }

    private fun frame(canvas: Canvas, now: Moment?, i: Int, x: Float, rise: Float, minute: Float, plays: Boolean) {
        val size = 1f + 0.16f * rise
        canvas.save()
        canvas.translate(x, (TOP + LOW) / 2f)
        canvas.scale(size, size)
        val high = (LOW - TOP) / 2f - 17f
        if (plays) {
            brush.color = 0xFF070B14.toInt()
            box.set(-HALF - 4f, -high - 4f, HALF + 4f, high + 4f)
            canvas.drawRoundRect(box, 7f, 7f, brush)
        }
        trace.reset()
        box.set(-HALF, -high, HALF, high)
        trace.addRoundRect(box, 4f, 4f, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(trace)
        if (plays) playing(canvas, minute, high) else scene(canvas, i, high)
        // The writing stands on the dark foot of the picture.
        gradient(canvas, -HALF, -6f, HALF, high, intArrayOf(0x00050A14, 0xC4050A14.toInt()))
        if (!plays) {
            brush.color = 0x33050A14
            canvas.drawRect(-HALF, -high, HALF, high, brush)
        }
        canvas.restore()
        if (plays) {
            brush.style = Paint.Style.STROKE
            brush.strokeWidth = 2.4f
            brush.color = palette.gold.toInt()
            canvas.drawRoundRect(box, 4f, 4f, brush)
            brush.style = Paint.Style.FILL
        }
        if (now != null && now.named) {
            write(canvas, now.names[i], 0f, high - 27f, 13f, if (plays) palette.gold.toInt() else palette.ivory.toInt(), bold = plays)
            write(canvas, now.shown[i], 0f, high - 8f, 18f, if (plays) palette.gold.toInt() else palette.ivory.toInt(), bold = true)
        }
        canvas.restore()
    }

    /** A small picture of each prayer's hour: its sky, where the sun is, and the same town under it. */
    private fun scene(canvas: Canvas, i: Int, high: Float) {
        val sky = HOURS[intArrayOf(1, 2, 4, 5, 6, 8)[i]]
        gradient(canvas, -HALF, -high, HALF, 16f, intArrayOf(sky[0] or OPAQUE, sky[1] or OPAQUE, sky[2] or OPAQUE), floatArrayOf(0f, 0.62f, 1f))
        when (i) {
            0 -> { glow(canvas, 30f, 16f, 54f, 0xFFB58A, 0xA0); crescent(canvas, -34f, -high + 17f, 7f, 0xFFFFF1CF.toInt()) }
            1 -> disc(canvas, 36f, 1f)
            2 -> disc(canvas, 0f, -high + 20f)
            3 -> disc(canvas, -28f, -12f)
            4 -> disc(canvas, -40f, 2f)
            else -> {
                sparks(canvas, high, 1f)
                crescent(canvas, 26f, -high + 22f, 9f, 0xFFFFF1CF.toInt())
            }
        }
        town(canvas, high)
    }

    /** The frame that plays: the same town under the sky of this minute, with the sun or the moon where it is now. */
    private fun playing(canvas: Canvas, minute: Float, high: Float) {
        gradient(canvas, -HALF, -high, HALF, 16f, skyAt(minute, Air.CLEAR), floatArrayOf(0f, 0.62f, 1f))
        sparks(canvas, high, path.starlight(minute))
        glow(canvas, 40f, 14f, 60f, 0xFFAE78, (0xA0 * path.dawn(minute)).toInt())
        glow(canvas, -40f, 14f, 60f, 0xFF9058, (0xA0 * path.dusk(minute)).toInt())
        val sun = path.sunlight(minute)
        if (sun > 0f) {
            // The same way as on the horizon look, in the measure of the frame.
            val x = (path.x(minute) - 480f) / 366f * (HALF - 12f)
            val y = 12f + (path.y(minute) - SunPath.HORIZON) / SunPath.HIGH * (high - 6f)
            glow(canvas, x, y, 50f, 0xFFD27A, (0xC8 * sun).toInt())
            brush.color = 0xFFFFE7B0.toInt()
            canvas.drawCircle(x, y, 7f, brush)
        }
        val moon = path.moonlight(minute)
        if (moon > 0f) {
            val night = path.night(minute)
            // Low in the west after sunset, across the frame by night, and in the east at fajr.
            val from = path.step(minute).from
            val x = if (from == 5) -44f + 88f * night else if (from >= 3) -44f else 44f
            val y = -high + 34f - 18f * kotlin.math.sin(Math.PI * night).toFloat()
            glow(canvas, x, y, 34f, 0xCFE0FF, (0x70 * moon).toInt())
            crescent(canvas, x, y, 8f, 0xFFFFF1CF.toInt(), (255 * moon).toInt())
        }
        town(canvas, high)
    }

    private fun sparks(canvas: Canvas, high: Float, strength: Float) {
        if (strength <= 0f) return
        brush.color = 0xFFFFFFFF.toInt()
        for (k in 0 until 16) {
            brush.alpha = ((90 + k * 31 % 140) * strength).toInt()
            canvas.drawCircle(-HALF + (k * 0.618f % 1f) * HALF * 2f, -high + (k * 0.414f + 0.1f) % 1f * high * 1.05f, 0.6f + k % 3 * 0.25f, brush)
        }
        brush.alpha = 255
    }

    private fun town(canvas: Canvas, high: Float) {
        brush.color = 0xFF070D1A.toInt()
        canvas.drawPath(hill, brush)
        canvas.drawRect(-HALF, 14f, HALF, high, brush)
    }

    private fun disc(canvas: Canvas, x: Float, y: Float) {
        glow(canvas, x, y, 50f, 0xFFD27A, 0xC8)
        brush.color = 0xFFFFE7B0.toInt()
        canvas.drawCircle(x, y, 7f, brush)
    }

    private fun weave() {
        val step = 60f
        val r = step / 2f
        val k = r * 0.7071f
        var y = 0f
        while (y <= 600f) {
            var x = 0f
            while (x <= 960f + step) {
                lattice.moveTo(x, y - r); lattice.lineTo(x + r, y); lattice.lineTo(x, y + r); lattice.lineTo(x - r, y); lattice.close()
                lattice.addRect(x - k, y - k, x + k, y + k, Path.Direction.CW)
                x += step
            }
            y += step
        }
        // The town in every frame: a few roofs, a dome and a minaret.
        listOf(-60f to 6f, -44f to 9f, -30f to 5f, 14f to 7f, 28f to 5f, 42f to 9f).forEach { (x, up) -> hill.addRect(x, 15f - up, x + 15f, 16f, Path.Direction.CW) }
        hill.addCircle(-6f, 14f, 11f, Path.Direction.CW)
        hill.addRect(-6.6f, -2f, -5.4f, 6f, Path.Direction.CW)
        hill.addRect(10f, -8f, 13f, 16f, Path.Direction.CW)
        hill.moveTo(9.4f, -8f); hill.lineTo(11.5f, -14f); hill.lineTo(13.6f, -8f); hill.close()
    }

    private fun x(i: Int) = 480f + (2.5f - i) * STEP

    private companion object {
        const val TOP = 104f
        const val LOW = 240f
        const val HALF = 66f
        const val STEP = 145f
        const val OPAQUE = 0xFF shl 24
    }
}
