package com.dawray.edity.data

/** Edi's voice: a cheeky hype-man. Short lines, never mean. */
object EdiLines {
    val greetings = listOf(
        "Morning, superstar. Got raw clips? I've got scissors.",
        "Drop your clips, I'll do the boring bits. You do the famous bits.",
        "Another day, another banger. Let's cook.",
        "I've been staring at the sky all day. Show me something better.",
    )
    const val pickEmpty = "Tap + and grab your clips in the order you filmed them."
    const val pickReady = "Ooh, footage. Pick a style and hand it over."
    const val notYet = "I'm still learning to cut. That trick lands in the next build!"
    const val done = "Boom. All the dead air is gone. Have a look."
    const val failed = "Okay, that one tripped me up."
    const val exported = "Saved to your gallery. Go be famous."

    private val jokes = listOf(
        "Warming up my sunbeams…",
        "Watching your favourite videos very closely.",
        "Lining your clips up like a little parade.",
        "Ears on. Every word, every um. No judgement. Okay, a little judgement.",
        "Snip snip. Those pauses never stood a chance.",
        "Making your words pop. You're welcome.",
        "Finding pictures that match what you said.",
        "Wrapping it up with a bow.",
    )

    fun progressJoke(step: Int): String = jokes.getOrElse(step) { jokes.last() }

    const val settingsSaved = "Saved. Only this phone knows."
}
