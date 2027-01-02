package io.github.mickey_friends.worldclock

/** The widgets' colors. The two Tektronix ones are the phosphors of xearth's vector globe. */
enum class Look(val label: String, val tek: Boolean = false) {
    NAVY("Night blue"),
    GREEN("Tektronix green", true),
    ORANGE("Tektronix orange", true);

    val card: Long get() = when (this) { NAVY -> 0xE6101622; GREEN -> 0xF0010A07; ORANGE -> 0xF00A0400 }
    /** The brightest phosphor: times, and who turns next. */
    val bright: Int get() = when (this) { NAVY -> 0xFFFFFFFF; GREEN -> 0xFF8CFFD2; ORANGE -> 0xFFFF9A45 }.toInt()
    /** Place names while times are kept brighter. */
    val soft: Int get() = when (this) { NAVY -> 0xFFB8C4D6; GREEN -> 0xFF3FC795; ORANGE -> 0xFFD06422 }.toInt()
    /** Sleepers. */
    val faint: Int get() = when (this) { NAVY -> 0xFF7A879E; GREEN -> 0xFF2E8F6C; ORANGE -> 0xFF95491A }.toInt()
    /** The hairlines that mark the previous and next day. */
    val rule: Int get() = when (this) { NAVY -> 0xFFD5E1F0; GREEN -> 0xFF5AFABE; ORANGE -> 0xFFFF7422 }.toInt()

    /** The tube looks have their own layouts: fixed-width type with a phosphor glow. */
    fun layout(base: Int): Int = when (this) {
        NAVY -> base
        GREEN -> when (base) {
            R.layout.cell_across -> R.layout.cell_across_green
            R.layout.cell_until -> R.layout.cell_until_green
            else -> R.layout.cell_down_green
        }
        ORANGE -> when (base) {
            R.layout.cell_across -> R.layout.cell_across_orange
            R.layout.cell_until -> R.layout.cell_until_orange
            else -> R.layout.cell_down_orange
        }
    }
}
