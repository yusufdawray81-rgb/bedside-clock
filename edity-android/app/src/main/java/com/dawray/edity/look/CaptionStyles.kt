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
    val weight: Int = 800,
    /** Outline thickness as a fraction of the letter size. */
    val stroke: Float = 0.14f,
    val strokeColor: Int = 0xFF000000.toInt(),
    /** Drop shadow strength 0..1. */
    val shadow: Float = 0.4f,
    /** Most lines one caption wraps onto. */
    val lines: Int = 1,
    /** "pop", "none", "word", "fade" or "slide". */
    val animation: String = "pop",
    /** "color", "box", "scale", "fill" (words turn from [dim] to [text] as they're said) or "none". */
    val highlight: String = "color",
    val activeBox: Int? = null,
    val letterSpacing: Float = 0f,
    /** Colour of words not said yet, when [highlight] is "fill" (karaoke). */
    val dim: Int = 0xFF9A9A9A.toInt(),
    /** Break lines where a person would, rather than every few words. */
    val phrases: Boolean = false,
    /** Keep full stops. */
    val keepStops: Boolean = false,
)

object CaptionStyles {
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val BLACK = 0xFF000000.toInt()

    val all = listOf(
        // White, no coloured highlight by default (the owner asked for no yellow).
        CaptionStyle("bold-white-gold", "Bold", WHITE, WHITE, outline = true, size = 0.07f, font = "montserrat", weight = 800, stroke = 0.12f, shadow = 0.35f),
        CaptionStyle("clean", "Clean", WHITE, WHITE, outline = false, size = 0.062f, font = "montserrat", weight = 700, shadow = 0.6f),
        CaptionStyle("label", "Label", WHITE, WHITE, outline = false, box = 0xE6000000.toInt(), size = 0.058f, font = "montserrat", weight = 700, shadow = 0f),
        CaptionStyle("loud", "Loud", WHITE, WHITE, outline = true, uppercase = true, size = 0.08f, font = "montserrat", weight = 900, stroke = 0.14f),
        CaptionStyle("light", "Light", BLACK, BLACK, outline = false, box = 0xF2FFFFFF.toInt(), size = 0.058f, font = "montserrat", weight = 700, shadow = 0f),
    )

    fun byId(id: String?): CaptionStyle = all.firstOrNull { it.id == id } ?: all.first()

    /** The style a plan's captions use: a learned look if there is one, else the preset. */
    fun of(captions: com.dawray.edity.plan.Captions?): CaptionStyle =
        captions?.look?.let(::from) ?: byId(captions?.preset)

    fun from(look: com.dawray.edity.plan.CaptionLook): CaptionStyle = CaptionStyle(
        id = CUSTOM,
        name = "Mine",
        text = color(look.text, WHITE),
        active = color(look.active, WHITE),
        outline = look.outline,
        box = look.box?.let { color(it, BLACK) and 0xE6FFFFFF.toInt() },
        uppercase = look.uppercase,
        size = look.size.toFloat().coerceIn(0.035f, 0.11f),
        font = look.font,
        maxWords = look.maxWords.coerceIn(1, 8),
        weight = look.weight.coerceIn(100, 900),
        stroke = look.stroke.toFloat().coerceIn(0f, 0.35f),
        strokeColor = color(look.strokeColor, BLACK),
        shadow = look.shadow.toFloat().coerceIn(0f, 1f),
        lines = look.lines.coerceIn(1, 2),
        animation = look.animation,
        highlight = look.highlight,
        activeBox = look.activeBox?.let { color(it, WHITE) },
        letterSpacing = look.letterSpacing.toFloat().coerceIn(-0.1f, 0.3f),
        dim = color(look.dim, 0xFF9A9A9A.toInt()),
        phrases = look.phrases,
        keepStops = look.keepStops,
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
        weight = style.weight,
        stroke = style.stroke.toDouble(),
        strokeColor = hex(style.strokeColor),
        shadow = style.shadow.toDouble(),
        lines = style.lines,
        animation = style.animation,
        highlight = style.highlight,
        activeBox = style.activeBox?.let(::hex),
        letterSpacing = style.letterSpacing.toDouble(),
        dim = hex(style.dim),
        phrases = style.phrases,
        keepStops = style.keepStops,
    )

    const val CUSTOM = "custom"

    /** "#RRGGBB" to opaque ARGB. */
    fun color(hex: String, fallback: Int): Int =
        hex.removePrefix("#").takeIf { it.length == 6 }?.toLongOrNull(16)?.let { (0xFF000000L or it).toInt() } ?: fallback

    fun hex(argb: Int): String = "#%06X".format(argb and 0xFFFFFF)
}
