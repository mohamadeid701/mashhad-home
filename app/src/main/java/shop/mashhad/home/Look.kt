package shop.mashhad.home

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable

/**
 * Shapes shared by every look: glass panels, hairline borders, the Cairo font, and gold where the remote is.
 * Colours come from [Palette]: the Mashhad navy and gold, or one of the Ramadan colours.
 */
class Look(context: Context) {
    private val density = context.resources.displayMetrics.density
    val regular: Typeface = font(context, R.font.cairo_regular, "cairo_regular")
    val bold: Typeface = font(context, R.font.cairo_bold, "cairo_bold")

    /** Amiri, a naskh face that carries every mark of the Quran text. For ayat, hadith and adhkar. */
    val naskh: Typeface = font(context, R.font.amiri_regular, "amiri_regular")

    fun dp(value: Int) = (value * density).toInt()

    /** A card or the settings panel. */
    fun panel(radius: Int = 18) = shape(radius, GLASS, 1, HAIRLINE)

    /** A list that opens over the home screen. Nearly solid, so the screen behind does not show through the rows. */
    fun sheet() = shape(22, SHEET, 1, HAIRLINE)

    /** A button: quiet glass until the remote is on it, then solid gold. */
    fun button(focused: Boolean) = if (focused) shape(999, GOLD, 0, 0) else shape(999, BUTTON, 1, HAIRLINE)

    /** A row inside a list. */
    fun row(focused: Boolean) = if (focused) shape(12, GOLD, 0, 0) else shape(12, BUTTON, 1, HAIRLINE)

    /** A card the remote can stand on: glass, then a gold frame. */
    fun card(focused: Boolean) = if (focused) shape(18, TILE_FOCUSED, 2, GOLD) else shape(18, GLASS, 1, HAIRLINE)

    /** The Mashhad tile wears a thin gold line even at rest, so it reads as ours among the apps. */
    fun ours(focused: Boolean) = if (focused) shape(14, TILE_FOCUSED, 2, GOLD) else shape(14, GLASS, 1, alpha(GOLD, 0x99))

    /** The small value shown beside a setting. */
    fun pill(focused: Boolean) = if (focused) shape(999, alpha(NIGHT, 0x33), 0, 0) else shape(999, alpha(GOLD, 0x22), 1, alpha(GOLD, 0x66))

    /** The frame around the live preview in settings. */
    fun frame() = shape(10, 0, 2, alpha(GOLD, 0xB0))

    /** An app tile keeps its picture visible, so focus is a gold frame instead of a gold fill. */
    fun tile(focused: Boolean) = if (focused) shape(14, TILE_FOCUSED, 2, GOLD) else shape(14, GLASS, 1, HAIRLINE)

    /** The prayer time we are in now: solid gold, so it is read from across the room. */
    fun nowPrayer() = shape(10, GOLD, 0, 0)

    fun bar() = shape(2, GOLD, 0, 0)

    private fun shape(radius: Int, fill: Int, strokeDp: Int, stroke: Int) = GradientDrawable().apply {
        cornerRadius = dp(radius).toFloat()
        setColor(fill)
        if (strokeDp > 0) setStroke(dp(strokeDp), stroke)
    }

    /** The colour of a palette as a small round sample, for the list the user picks from. */
    fun sample(palette: Palette) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(palette.dome.toInt())
        setStroke(dp(2), palette.gold.toInt())
        setSize(dp(22), dp(22))
    }

    companion object {
        /** The colours in use. The screen sets this before it draws, and draws itself again when it changes. */
        var palette = Palette.DEFAULT
        val NIGHT get() = palette.night.toInt()
        val IVORY get() = palette.ivory.toInt()
        val GOLD get() = palette.gold.toInt()
        val MUTED get() = palette.muted.toInt()
        /** Cards let the backdrop show through. */
        val GLASS get() = palette.between(0.10f, 0x9E)
        val SHEET get() = palette.between(0.20f, 0xF7)
        val BUTTON get() = palette.between(0.45f, 0xCC)
        val TILE_FOCUSED get() = palette.between(0.80f, 0xF0)
        const val HAIRLINE = 0x30FFFFFF
        val SCRIM get() = palette.between(0f, 0xD9)

        /**
         * A font from the app's own files. Android 8 and later read it directly. Older ones cannot,
         * so the file is copied out once and read from there. A box that fails even that gets its own font.
         */
        fun font(context: Context, id: Int, name: String): Typeface {
            if (android.os.Build.VERSION.SDK_INT >= 26) return context.resources.getFont(id)
            return try {
                val copy = java.io.File(context.cacheDir, "$name.ttf")
                if (!copy.exists() || copy.length() == 0L) {
                    context.resources.openRawResource(id).use { from -> copy.outputStream().use { to -> from.copyTo(to) } }
                }
                Typeface.createFromFile(copy)
            } catch (_: Exception) {
                Typeface.DEFAULT
            }
        }

        fun alpha(color: Int, alpha: Int) = (color and 0xFFFFFF) or (alpha shl 24)
    }
}

/** A small sign drawn in one colour, for the two tiles that are ours and not an app: settings and adhkar. */
class Glyph(private val star: Boolean, private val color: Int) : android.graphics.drawable.Drawable() {
    private val brush = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val path = android.graphics.Path()

    override fun draw(canvas: android.graphics.Canvas) {
        val box = bounds
        val size = minOf(box.width(), box.height()).toFloat()
        val x = box.exactCenterX()
        val y = box.exactCenterY()
        brush.color = color
        if (star) {
            // The eight-pointed star: one square on its corner, one lying flat.
            val r = size * 0.46f
            val k = r * 0.7071f
            path.reset()
            path.moveTo(x, y - r); path.lineTo(x + r, y); path.lineTo(x, y + r); path.lineTo(x - r, y); path.close()
            path.moveTo(x - k, y - k); path.lineTo(x + k, y - k); path.lineTo(x + k, y + k); path.lineTo(x - k, y + k); path.close()
            brush.style = android.graphics.Paint.Style.FILL
            canvas.drawPath(path, brush)
        } else {
            // Three sliders, each with its knob at another place.
            val half = size * 0.40f
            val gap = size * 0.26f
            listOf(-1 to 0.45f, 0 to -0.35f, 1 to 0.15f).forEach { (row, knob) ->
                val ly = y + row * gap
                brush.style = android.graphics.Paint.Style.STROKE
                brush.strokeWidth = size * 0.06f
                brush.strokeCap = android.graphics.Paint.Cap.ROUND
                canvas.drawLine(x - half, ly, x + half, ly, brush)
                brush.style = android.graphics.Paint.Style.FILL
                canvas.drawCircle(x + knob * half, ly, size * 0.09f, brush)
            }
        }
    }

    override fun setAlpha(alpha: Int) { brush.alpha = alpha }
    override fun setColorFilter(filter: android.graphics.ColorFilter?) { brush.colorFilter = filter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
}
