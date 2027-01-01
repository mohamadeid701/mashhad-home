package shop.mashhad.home

/**
 * A look the user picks in settings. [MASHHAD] is the Mashhad app's own navy and gold, a strip of film, and the one a
 * fresh install opens with. [HORIZON] is the sky of this hour, [MOSQUE] an arcade, [PHOTOS] real photographs, and the
 * other four are one Ramadan look in four colours. Each is drawn by its own [Scene].
 */
enum class Palette(
    /** Saved on devices, so an id is never renamed. */
    val id: String,
    val night: Long,
    val dusk: Long,
    val dome: Long,
    val gold: Long,
    val ivory: Long,
    val muted: Long,
    /** The street of lanterns, one for each prayer. */
    val ramadan: Boolean = true,
    /** The arcade around the courtyard, a lamp in every arch. */
    val mosque: Boolean = false,
    /** The horizon look: the screen is the sky of this hour, the prayers stand on the sun's way. */
    val horizon: Boolean = false,
    /** Real photographs behind everything. */
    val photos: Boolean = false,
) {
    MASHHAD("mashhad", 0xFF020816, 0xFF1B3460, 0xFF0D1A33, 0xFFE6BC6A, 0xFFF5F6FA, 0xFF9AA6C0, ramadan = false),
    HORIZON("horizon", 0xFF060D1C, 0xFF1D3A66, 0xFF0B1830, 0xFFF0C674, 0xFFFBF7EC, 0xFFA9B6CE, ramadan = false, horizon = true),
    PURPLE("purple", 0xFF190A2C, 0xFF43195C, 0xFF5B2472, 0xFFF4C766, 0xFFFFF4E2, 0xFFD3B9DC),
    GREEN("green", 0xFF031D17, 0xFF0B4A3A, 0xFF11604C, 0xFFF2C763, 0xFFFFF6E4, 0xFFB3D6C8),
    NAVY("navy", 0xFF040B20, 0xFF123069, 0xFF1A4288, 0xFFF2C360, 0xFFFFF6E4, 0xFFB2C3E6),
    WINE("wine", 0xFF24060F, 0xFF64162C, 0xFF81203C, 0xFFF6CB6E, 0xFFFFF4E4, 0xFFE3BCC2),
    MOSQUE("mosque", 0xFF05121A, 0xFF12384A, 0xFF0E2A36, 0xFFE9C987, 0xFFFBF3E0, 0xFFA9BDC2, ramadan = false, mosque = true),
    PHOTOS("photos", 0xFF0B0E14, 0xFF1C2638, 0xFF121926, 0xFFF2CB7C, 0xFFFFFAF0, 0xFFC9CED8, ramadan = false, photos = true),
    ;

    /** A colour on the way from night to dusk, with its own transparency. */
    fun between(share: Float, alpha: Int): Int {
        fun channel(shift: Int): Int {
            val a = (night shr shift and 0xFF).toInt()
            val b = (dusk shr shift and 0xFF).toInt()
            return (a + (b - a) * share).toInt()
        }
        return (alpha shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    companion object {
        val DEFAULT = MASHHAD

        /** The Ramadan look in its four colours. */
        val RAMADAN = entries.filter { it.ramadan }

        /** The looks as the user goes through them. Ramadan is one of them, whatever its colour. */
        val LOOKS = listOf(MASHHAD, HORIZON, PHOTOS, RAMADAN.first(), MOSQUE)

        fun byId(id: String): Palette = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}
