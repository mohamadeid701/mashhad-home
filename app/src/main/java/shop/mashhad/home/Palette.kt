package shop.mashhad.home

/** Colours of the Ramadan look. The user picks one in settings; [DEFAULT] is the one a fresh install opens with. */
enum class Palette(
    /** Saved on devices, so an id is never renamed. */
    val id: String,
    val night: Long,
    val dusk: Long,
    val dome: Long,
    val gold: Long,
    val ivory: Long,
    val muted: Long,
) {
    PURPLE("purple", 0xFF190A2C, 0xFF43195C, 0xFF5B2472, 0xFFF4C766, 0xFFFFF4E2, 0xFFD3B9DC),
    GREEN("green", 0xFF031D17, 0xFF0B4A3A, 0xFF11604C, 0xFFF2C763, 0xFFFFF6E4, 0xFFB3D6C8),
    NAVY("navy", 0xFF040B20, 0xFF123069, 0xFF1A4288, 0xFFF2C360, 0xFFFFF6E4, 0xFFB2C3E6),
    WINE("wine", 0xFF24060F, 0xFF64162C, 0xFF81203C, 0xFFF6CB6E, 0xFFFFF4E4, 0xFFE3BCC2),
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
        val DEFAULT = PURPLE

        fun byId(id: String): Palette = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}
