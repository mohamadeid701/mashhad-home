package shop.mashhad.home

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.view.View
import java.util.concurrent.Executors

/**
 * The real photographs of the «صور» look. Every one is free to use and to publish under the Unsplash License: its
 * page and the day it was checked are in docs/PHOTOS.md, and a photo without a line there does not go in. The files
 * are cut for a TV: the subject stands in the clear part of the screen, and the foot sinks into [ground].
 */
enum class Photo(
    /** Saved on devices and the name of the file, so an id is never renamed. */
    val id: String,
    val title: String,
    val by: String,
    /** The dark of the photo's own colour, under the words and the apps. */
    val ground: Long,
    val hour: Hour,
    /** Much detail behind the clock and the weather, so they get a darker ground. */
    val busy: Boolean = false,
) {
    MAKKAH_NIGHT("makkah_night", "مكة ليلاً", "Mseesquare Shahiq", 0xFF100D0C, Hour.NIGHT, busy = true),
    MAKKAH_DAY("makkah_day", "مكة نهاراً", "tasnim umar", 0xFF0C0D10, Hour.DAY, busy = true),
    MADINAH_GOLD("madinah_gold", "المدينة وقت الشروق", "Sulthan Auliya", 0xFF110D0B, Hour.LOW, busy = true),
    MADINAH_SUNSET("madinah_sunset", "ساحة المسجد النبوي", "Haidan", 0xFF100C10, Hour.LOW),
    QUDS_DAY("quds_day", "قبة الصخرة", "Damir", 0xFF0C0F10, Hour.DAY),
    QUDS_CITY("quds_city", "القدس القديمة", "Raimond Klavins", 0xFF110E0B, Hour.DAY, busy = true),
    DAMASCUS("damascus", "الجامع الأموي، دمشق", "T Foz", 0xFF100E0C, Hour.DAY),
    CAIRO("cairo", "القاهرة القديمة", "Dione Film", 0xFF110D0B, Hour.DAY),
    ISTANBUL_MOON("istanbul_moon", "إسطنبول ليلاً", "Dmitriy K.", 0xFF100E0C, Hour.NIGHT),
    ISTANBUL_SUNSET("istanbul_sunset", "جامع السليمانية", "adam hilles", 0xFF110B0E, Hour.LOW),
    ISTANBUL_RED("istanbul_red", "غروب إسطنبول", "Osman Köycü", 0xFF150707, Hour.LOW),
    LAHORE_STARS("lahore_stars", "جامع بادشاهي، لاهور", "Nouman Younas", 0xFF0C0715, Hour.NIGHT),
    DESERT_NIGHT("desert_night", "كثبان الليل", "Mike Iukhtenko", 0xFF0A0D12, Hour.NIGHT),
    WADI_RUM("wadi_rum", "وادي رم", "Daniele Colucci", 0xFF150A07, Hour.LOW),
    ;

    /** When it was taken. A photo of the day is darkened at night, one of the night stays as it is. */
    enum class Hour { DAY, LOW, NIGHT }

    companion object {
        /** A photo of its own hour for each of the six times, from fajr to isha. */
        val OF_PRAYER = listOf(ISTANBUL_MOON, MADINAH_GOLD, QUDS_DAY, DAMASCUS, ISTANBUL_SUNSET, MAKKAH_NIGHT)

        /** Null means the photo changes with the prayers. So does an id this version does not know. */
        fun byId(id: String): Photo? = entries.firstOrNull { it.id == id }
    }
}

/** Reads photos off the main thread, and keeps the last two, for going back and forth between them. */
object PhotoFiles {
    private val reader = Executors.newSingleThreadExecutor { Thread(it, "photos").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())
    private val kept = object : LinkedHashMap<String, Bitmap>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?) = size > 2
    }

    /** [part] is how many times smaller it is read: 1 for the screen, more for a small tile or a weak box. */
    fun read(context: Context, photo: Photo, part: Int, ready: (Bitmap) -> Unit) {
        val key = "${photo.id} $part"
        kept[key]?.let { return ready(it) }
        val assets = context.applicationContext.assets
        reader.execute {
            val map = try {
                assets.open("photos/${photo.id}.webp").use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = part }) }
            } catch (_: java.io.IOException) {
                null
            } catch (_: OutOfMemoryError) {
                // The screen stays on the photo's own dark colour, with everything on it readable.
                null
            }
            if (map != null) main.post {
                if (part <= 2) kept[key] = map
                ready(map)
            }
        }
    }
}

/** One photo small, or several side by side as slices, the first on the right. */
@SuppressLint("ViewConstructor")
class PhotoTile(context: Context, photos: List<Photo>) : View(context) {
    private val maps = arrayOfNulls<Bitmap>(photos.size)
    private val brush = Paint(Paint.FILTER_BITMAP_FLAG)
    private val from = Rect()
    private val to = Rect()

    init {
        photos.forEachIndexed { i, photo -> PhotoFiles.read(context, photo, 6) { maps[i] = it; invalidate() } }
    }

    override fun onDraw(canvas: Canvas) {
        maps.forEachIndexed { i, map ->
            to.set(width - width * (i + 1) / maps.size, 0, width - width * i / maps.size, height)
            if (map == null || to.width() <= 0 || height <= 0) return@forEachIndexed
            // The middle of the photo, as much of it as the slice is wide.
            val part = minOf(map.width, map.height * to.width() / height)
            val high = minOf(map.height, map.width * height / to.width())
            from.set((map.width - part) / 2, (map.height - high) / 2, (map.width + part) / 2, (map.height + high) / 2)
            canvas.drawBitmap(map, from, to, brush)
        }
    }
}

/**
 * The «صور» look: a real photograph over the whole screen, and the six prayers on a pane of dark glass under its
 * subject. The photo is the one the user chose, or changes by itself with every prayer. The hour lights it: a photo
 * of the day darkens after sunset and brightens after dawn. Along the edge of the glass the light goes from the
 * prayer that came in to the next one, by night all the way from isha back to fajr.
 */
@SuppressLint("ViewConstructor")
class PhotoScene(context: Context, palette: Palette, look: Look, private val chosen: Photo?) : Scene(context, palette, look) {
    override val places = Places(head = 20, band = 302, bandHeight = 92)
    private val smooth = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private var wanted: Photo? = null
    private var photo: Photo? = null
    private var map: Bitmap? = null
    private var lastPhoto: Photo? = null
    private var lastMap: Bitmap? = null

    /** From 0 to 1 while a new photo comes over the last one. */
    private var reveal = 1f
    private var revealing: ValueAnimator? = null

    override fun changed(before: Moment?, now: Moment) {
        val next = chosen ?: Photo.OF_PRAYER[now.current.coerceIn(0, 5)]
        if (next == wanted) return
        wanted = next
        PhotoFiles.read(context, next, if (calm) 2 else 1) { if (wanted == next) hang(next, it) }
    }

    private fun hang(next: Photo, picture: Bitmap) {
        revealing?.cancel()
        lastPhoto = photo
        lastMap = map
        photo = next
        map = picture
        reveal = 1f
        if (!calm && isAttachedToWindow) {
            reveal = 0f
            revealing = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1_100L
                addUpdateListener {
                    reveal = it.animatedValue as Float
                    if (reveal >= 1f) { lastMap = null; lastPhoto = null }
                    invalidate()
                }
                start()
            }
        } else {
            lastMap = null
            lastPhoto = null
        }
        invalidate()
    }

    override fun onDetachedFromWindow() {
        revealing?.cancel()
        reveal = 1f
        super.onDetachedFromWindow()
    }

    override fun paint(canvas: Canvas, now: Moment?, minute: Float, bottom: Float) {
        val next = photo ?: wanted
        val ground = mix(lastPhoto?.ground?.toInt() ?: palette.night.toInt(), next?.ground?.toInt() ?: palette.night.toInt(), reveal)
        brush.color = ground
        canvas.drawRect(0f, 0f, 960f, bottom, brush)
        lastPhoto?.let { picture(canvas, it, lastMap, 1f, minute, bottom) }
        photo?.let { picture(canvas, it, map, reveal, minute, bottom) }
        twilight(canvas, minute, 900f, 60f, GLASS_TOP - 20f, 0.55f)

        // The words need a quiet ground: a little of it behind the clock, and most of it from the glass down.
        val tone = ground and 0xFFFFFF
        val head = (lastPhoto?.busy == true).let { if (it) 1f - reveal else 0f } + if (next?.busy == true) reveal else 0f
        gradient(
            canvas, 0f, 0f, 960f, bottom,
            intArrayOf(tone or ((0x96 + 0x50 * head).toInt() shl 24), tone or ((0x40 + 0x72 * head).toInt() shl 24), tone or ((0x0C * head).toInt() shl 24), tone, tone or (0xB4 shl 24), tone or (0xE2 shl 24), tone or (0xF0 shl 24)),
            floatArrayOf(0f, 0.13f, 0.23f, 0.40f, 0.57f, 0.72f, 1f),
        )
        if (now == null || !now.named && now.hint.isEmpty()) return
        glass(canvas, ground)
        if (!now.named) {
            write(canvas, now.hint, 480f, GLASS_TOP + 33f, 18f, palette.gold.toInt(), bold = true)
            return
        }
        for (i in 0 until 6) {
            canvas.save()
            canvas.clipRect(LEFT, GLASS_TOP, RIGHT, GLASS_LOW)
            glow(canvas, x(i), GLASS_TOP + 22f, 92f, 0xFFC46A, (0x78 * lamp(i)).toInt())
            canvas.restore()
        }
        thread(canvas, minute)
        now.names.indices.forEach { prayer(canvas, now, it, x(it), GLASS_TOP + 6f) }
        brush.color = 0x33FFFFFF
        canvas.drawRect(LINE_FROM - 8f, GLASS_TOP + 10f, LINE_FROM - 7.2f, GLASS_LOW - 10f, brush)
        val middle = (LEFT + LINE_FROM - 8f) / 2f
        write(canvas, now.leftFor, middle, GLASS_TOP + 18f, 13f, palette.ivory.toInt())
        write(canvas, now.left, middle, GLASS_TOP + 42f, 23f, palette.gold.toInt(), bold = true)
    }

    private fun picture(canvas: Canvas, which: Photo, picture: Bitmap?, strength: Float, minute: Float, bottom: Float) {
        if (picture == null || strength <= 0f) return
        // It settles onto its place as the screen opens.
        val near = if (opening) 1f + 0.045f * (1f - enter) else 1f
        val scale = maxOf(960f / picture.width, bottom / picture.height) * near
        val w = picture.width * scale
        val h = picture.height * scale
        box.set((960f - w) / 2f, (bottom - h) / 2f, (960f + w) / 2f, (bottom + h) / 2f)
        smooth.alpha = (255 * strength).toInt()
        canvas.drawBitmap(picture, null, box, smooth)
        // The hour on it: night over a photo of the day, and the colour of dawn and dusk in between.
        val away = 1f - path.sunlight(minute)
        val low = maxOf(path.dawn(minute), path.dusk(minute))
        val night = mix(0x050B1E, 0x3A1E3C, 0.55f * low) and 0xFFFFFF
        val dark = when (which.hour) {
            Photo.Hour.DAY -> 0.08f * (1f - path.daylight(minute)) + 0.50f * away
            Photo.Hour.LOW -> 0.30f * away * (1f - low)
            Photo.Hour.NIGHT -> 0f
        }
        brush.color = night or ((255 * dark * strength).toInt() shl 24)
        canvas.drawRect(0f, 0f, 960f, bottom, brush)
    }

    private fun glass(canvas: Canvas, ground: Int) {
        box.set(LEFT, GLASS_TOP, RIGHT, GLASS_LOW)
        fillWith(LinearGradient(0f, GLASS_TOP, 0f, GLASS_LOW, (ground and 0xFFFFFF) or (0x9C shl 24), (ground and 0xFFFFFF) or (0xC8 shl 24), Shader.TileMode.CLAMP))
        canvas.drawRoundRect(box, 15f, 15f, brush)
        brush.shader = null
        brush.style = Paint.Style.STROKE
        brush.strokeWidth = 0.9f
        brush.color = 0x30FFFFFF
        canvas.drawRoundRect(box, 15f, 15f, brush)
        brush.style = Paint.Style.FILL
    }

    /** The upper edge of the glass: lit as far as the time has come, with the light itself at its head. */
    private fun thread(canvas: Canvas, minute: Float) {
        val head = along(minute) { x(it) }
        val night = path.step(minute).from == 5
        val old = (1f - path.sinceTurn(minute) / 60f).coerceIn(0f, 1f)
        fun lit(from: Float, to: Float, alpha: Int) {
            if (alpha <= 0) return
            brush.color = shade(palette.gold, alpha)
            canvas.drawRect(from, GLASS_TOP - 0.9f, to, GLASS_TOP + 0.9f, brush)
        }
        lit(LINE_FROM, LINE_TO, (0xE0 * old).toInt())
        if (night) lit(LINE_FROM, head, 0xE0) else lit(head, LINE_TO, 0xE0)
        glow(canvas, head, GLASS_TOP, 46f, 0xFFDFA0, 0xD8)
        brush.color = 0xFFFFF8E4.toInt()
        canvas.drawCircle(head, GLASS_TOP, 3.7f, brush)
    }

    private fun x(i: Int) = 866f - i * 112f

    private companion object {
        const val LEFT = 40f
        const val RIGHT = 920f
        const val GLASS_TOP = 244f
        const val GLASS_LOW = 297f
        const val LINE_FROM = 252f
        const val LINE_TO = 905f
    }
}
