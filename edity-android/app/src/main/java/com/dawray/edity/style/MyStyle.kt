package com.dawray.edity.style

import com.dawray.edity.look.FramingStyle
import com.dawray.edity.plan.CaptionLook

/**
 * "My style": the owner's own look, measured frame by frame from an edit they
 * said is exactly how they want theirs to look, plus their written rules.
 * It's the default, so an edit looks right before any reference video is
 * added. Their fixes still nudge it.
 */
object MyStyle {
    /** Three words at most, white, grey until said, broken where a person would break the line. */
    val captions = CaptionLook(
        text = "#FFFFFF",
        active = "#FFFFFF",
        outline = true,
        stroke = 0.055,
        strokeColor = "#0A0A0A",
        shadow = 0.55,
        size = 0.0635,
        font = "inter",
        weight = 700,
        maxWords = 3,
        lines = 1,
        animation = "none",
        highlight = "fill",
        dim = "#9A9A9A",
        phrases = true,
        keepStops = true,
        letterSpacing = -0.005,
    )

    /** Big, white, lowercase serif, gone when the hook sentence is. */
    val title = TextStyle(
        look = CaptionLook(text = "#FFFFFF", active = "#FFFFFF", outline = false, stroke = 0.0, shadow = 0.6, size = 0.0845, font = "tinos", weight = 400, lines = 1, animation = "none", highlight = "none"),
        y = 0.167,
        seconds = 3.3,
        lowercase = true,
        withHook = true,
    )

    val profile = StyleProfile(
        builtIn = true,
        caption = captions,
        captionY = 0.745,
        shotLength = 1.35,
        introShot = 1.3,
        middleShot = 1.35,
        outroShot = 1.4,
        zoomsPerMinute = 0.0,
        zoomScale = 1.18,
        framing = FramingStyle(scales = listOf(1.0, 1.17, 1.0, 1.15, 1.0, 1.22, 1.12), shot = 1.35, pushOpening = true),
        pause = 0.12,
        title = title,
        ending = null,
        pictures = PictureStyle(perMinute = 14.0, cluster = 3, seconds = 2.0),
        mood = "punchy",
        music = false,
        transitions = TransitionStyle(),
        popups = PopupStyle(),
        sfx = SfxStyle(learned = true, rate = mapOf("picture" to 1.0), sound = mapOf("picture" to "pop")),
        feel = "Tight cuts with no dead air, three-word captions that fill in as you say them, a lowercase serif title and little groups of real photos.",
    )
}
