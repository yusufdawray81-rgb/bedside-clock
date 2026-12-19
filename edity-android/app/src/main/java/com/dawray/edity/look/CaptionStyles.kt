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
    /** One of the Text tool's fonts. */
    val font: String = "classic",
    /** Most words shown at once. */
    val maxWords: Int = Captions.MAX_WORDS,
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

    /** The style a plan's captions use: a learned look if there is one, else the preset. */
    fun of(captions: com.dawray.edity.plan.Captions?): CaptionStyle =
        captions?.look?.let(::from) ?: byId(captions?.preset)

    fun from(look: com.dawray.edity.plan.CaptionLook): CaptionStyle = CaptionStyle(
        id = CUSTOM,
        name = "Mine",
        text = color(look.text, WHITE),
        active = color(look.active, GOLD),
        outline = look.outline,
        box = look.box?.let { color(it, BLACK) and 0xE6FFFFFF.toInt() },
        uppercase = look.uppercase,
        size = look.size.toFloat().coerceIn(0.035f, 0.11f),
        font = look.font,
        maxWords = look.maxWords.coerceIn(1, 6),
    )

    /** A preset's look in learned-look form, so a chosen preset can be remembered. */
    fun toLook(style: CaptionStyle): com.dawray.edity.plan.CaptionLook = com.dawray.edity.plan.CaptionLook(
        text = hex(style.text),
        active = hex(style.active),
        outline = style.outline,
        box = style.box?.let(::hex),
        uppercase = style.uppercase,
        size = style.size.toDouble(),
        font = style.font,
        maxWords = style.maxWords,
    )

    const val CUSTOM = "custom"

    /** "#RRGGBB" to opaque ARGB. */
    fun color(hex: String, fallback: Int): Int =
        hex.removePrefix("#").takeIf { it.length == 6 }?.toLongOrNull(16)?.let { (0xFF000000L or it).toInt() } ?: fallback

    fun hex(argb: Int): String = "#%06X".format(argb and 0xFFFFFF)
}
