package com.dawray.edity.look

/** How captions look. Colours are ARGB. */
data class CaptionStyle(
    val id: String,
    val name: String,
    val text: Int,
    /** Colour of the word being said right now. */
    val active: Int,
    val outline: Boolean,
    /** A rounded box behind the line, like a label. */
    val box: Int? = null,
    val uppercase: Boolean = false,
    /** Letter size as a fraction of the frame width. */
    val size: Float = 0.075f,
)

object CaptionStyles {
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val BLACK = 0xFF000000.toInt()
    private const val GOLD = 0xFFF5B82E.toInt()
    private const val YELLOW = 0xFFFFE14D.toInt()

    val all = listOf(
        CaptionStyle("bold-white-gold", "Bold", WHITE, GOLD, outline = true),
        CaptionStyle("clean", "Clean", WHITE, WHITE, outline = false, size = 0.062f),
        CaptionStyle("label", "Label", WHITE, YELLOW, outline = false, box = 0xE6000000.toInt(), size = 0.058f),
        CaptionStyle("loud", "Loud", WHITE, YELLOW, outline = true, uppercase = true, size = 0.08f),
        CaptionStyle("light", "Light", BLACK, BLACK, outline = false, box = 0xF2FFFFFF.toInt(), size = 0.058f),
    )

    fun byId(id: String?): CaptionStyle = all.firstOrNull { it.id == id } ?: all.first()
}
