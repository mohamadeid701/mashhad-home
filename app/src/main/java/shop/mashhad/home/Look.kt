package shop.mashhad.home

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable

/**
 * The look shared with the Mashhad app (its ui/Theme.kt): night navy, warm gold, glass panels,
 * hairline borders, and the Cairo font. Gold marks where the remote is.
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
    fun nextPrayer() = shape(10, 0x26E6BC6A, 1, 0x80E6BC6A.toInt())

    fun bar() = shape(2, GOLD, 0, 0)

    private fun shape(radius: Int, fill: Int, strokeDp: Int, stroke: Int) = GradientDrawable().apply {
        cornerRadius = dp(radius).toFloat()
        setColor(fill)
        if (strokeDp > 0) setStroke(dp(strokeDp), stroke)
    }

    companion object {
        const val NAVY = 0xFF020816.toInt()
        const val IVORY = 0xFFF5F6FA.toInt()
        const val GOLD = 0xFFE6BC6A.toInt()
        const val MUTED = 0xFF9AA6C0.toInt()
        const val GLASS = 0xB3091631.toInt()
        const val SHEET = 0xF5081428.toInt()
        const val BUTTON = 0xCC0D1A33.toInt()
        const val TILE_FOCUSED = 0xF012284A.toInt()
        const val HAIRLINE = 0x24FFFFFF
        const val SCRIM = 0xD9020816.toInt()
    }
}
