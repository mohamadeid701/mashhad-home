package shop.mashhad.home

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable

/**
 * The Ramadan look the owner chose on a trial stream: a night sky, warm gold, glass panels, hairline borders,
 * and the Cairo font. Colours come from [Palette]. Gold marks where the remote is.
 */
class Look(context: Context) {
    private val density = context.resources.displayMetrics.density
    val regular: Typeface = context.resources.getFont(R.font.cairo_regular)
    val bold: Typeface = context.resources.getFont(R.font.cairo_bold)

    fun dp(value: Int) = (value * density).toInt()

    /** A card or the settings panel. */
    fun panel(radius: Int = 18) = shape(radius, GLASS, 1, HAIRLINE)

    /** A list that opens over the home screen. Nearly solid, so the screen behind does not show through the rows. */
    fun sheet() = shape(22, SHEET, 1, HAIRLINE)

    /** A button: quiet glass until the remote is on it, then solid gold. */
    fun button(focused: Boolean) = if (focused) shape(999, GOLD, 0, 0) else shape(999, BUTTON, 1, HAIRLINE)

    /** A row inside a list. */
    fun row(focused: Boolean) = if (focused) shape(12, GOLD, 0, 0) else shape(12, BUTTON, 1, HAIRLINE)

    /** An app tile keeps its picture visible, so focus is a gold frame instead of a gold fill. */
    fun tile(focused: Boolean) = if (focused) shape(14, TILE_FOCUSED, 2, GOLD) else shape(14, GLASS, 1, HAIRLINE)

    /** The prayer that comes next. */
    fun nextPrayer() = shape(10, alpha(GOLD, 0x26), 1, alpha(GOLD, 0x80))

    fun bar() = shape(2, GOLD, 0, 0)

    private fun shape(radius: Int, fill: Int, strokeDp: Int, stroke: Int) = GradientDrawable().apply {
        cornerRadius = dp(radius).toFloat()
        setColor(fill)
        if (strokeDp > 0) setStroke(dp(strokeDp), stroke)
    }

    companion object {
        val PALETTE = Palette.CURRENT
        val NIGHT = PALETTE.night.toInt()
        val IVORY = PALETTE.ivory.toInt()
        val GOLD = PALETTE.gold.toInt()
        val MUTED = PALETTE.muted.toInt()
        val GLASS = PALETTE.between(0.10f, 0xCC)
        val SHEET = PALETTE.between(0.20f, 0xF7)
        val BUTTON = PALETTE.between(0.45f, 0xCC)
        val TILE_FOCUSED = PALETTE.between(0.80f, 0xF0)
        const val HAIRLINE = 0x30FFFFFF
        val SCRIM = PALETTE.between(0f, 0xD9)

        fun alpha(color: Int, alpha: Int) = (color and 0xFFFFFF) or (alpha shl 24)
    }
}
