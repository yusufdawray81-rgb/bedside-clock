package com.dawray.edity.extras

import com.dawray.edity.look.Box
import com.dawray.edity.look.Layout
import com.dawray.edity.look.TimedWord
import com.dawray.edity.plan.CleanCut

/** Two or three photos that build up side by side while one sentence is said. */
data class ClusterPlan(
    /** What to search for, best first. */
    val queries: List<String>,
    /** When each photo pops in (its size is how many photos there are). */
    val at: List<Double>,
    /** When they all go. */
    val end: Double,
    /** The word they illustrate. */
    val word: TimedWord,
    /** Prayer and faith: no pictures of people's faces. */
    val sacred: Boolean = false,
)

/**
 * The owner's way of using photos: small groups of two or three real photos
 * under the chin that match the sentence, one popping in after another, gone
 * when the sentence is. None on the title or on "follow me".
 */
object Clusters {
    private class Topic(val words: Set<String>, val queries: List<String>, val sacred: Boolean = false)

    private fun t(words: String, vararg q: String, sacred: Boolean = false) = Topic(words.split(" ").toSet(), q.toList(), sacred)

    /** Things people talk about, and photos that show them. Checked in order, so the clearer picture wins. */
    private val topics = listOf(
        t("quran koran surah ayah", "quran book", "open quran", sacred = true),
        t("dhikr zikr tasbih remembrance", "prayer beads", "misbaha", sacred = true),
        t("salah salat prayer pray praying fajr dhuhr asr maghrib isha mosque masjid", "mosque interior", "prayer rug", sacred = true),
        t("dua supplication allah god faith islam muslim deen", "mosque interior", "islamic architecture", sacred = true),
        t("ramadan iftar suhoor fasting", "ramadan lantern", "dates fruit bowl", sacred = true),
        t("gym workout exercise lift lifting weights muscle muscles training", "gym dumbbells", "barbell gym"),
        t("run running jog jogging marathon", "running shoes road", "runner road"),
        t("walk walking steps", "walking path forest", "footpath"),
        t("sleep sleeping bed bedtime tired", "bed pillow", "bedroom night"),
        t("alarm wake waking early morning mornings sunrise", "sunrise window", "alarm clock"),
        t("night late midnight", "city night lights", "desk lamp night"),
        t("phone phones scrolling screen screentime notifications", "smartphone table", "mobile phone dark"),
        t("social instagram tiktok youtube content videos video camera film filming creator", "camera tripod", "video camera"),
        t("code coding programming developer software app apps website websites", "code laptop screen", "laptop keyboard"),
        t("ai robot robots artificial technology tech", "circuit board", "server room"),
        t("build building project projects startup create creating make making passion passionate", "laptop desk", "workspace laptop night"),
        t("business company client clients customers sell selling sales brand", "office desk meeting", "handshake business"),
        t("money cash rich income dollars rands salary wealth pay paid", "money cash", "coins stack"),
        t("save saving savings budget invest investing investment stocks", "piggy bank coins", "stock chart"),
        t("book books read reading pages page author", "open book", "stack of books"),
        t("study studying exam exams school homework class student students", "notebook study desk", "library books"),
        t("university college degree lecture", "university library", "lecture hall"),
        t("write writing journal journaling notes notebook diary", "writing notebook", "journal pen"),
        t("goal goals plan plans planning resolutions list checklist", "planner notebook", "checklist paper"),
        t("time hour hours minutes clock deadline schedule", "clock", "hourglass"),
        t("calendar year month week days", "calendar desk", "calendar"),
        t("focus deep concentration distraction distractions discipline consistency habit habits routine", "desk notebook lamp", "minimal desk"),
        t("work working job office career", "office desk", "laptop desk"),
        t("food eat eating meal meals diet cooking cook dinner lunch breakfast", "healthy meal plate", "cooking kitchen"),
        t("water hydrate drink", "glass of water", "water bottle"),
        t("coffee caffeine tea", "cup of coffee", "coffee beans"),
        t("sugar junk snacks fast-food burger", "fast food burger", "candy"),
        t("fruit vegetables healthy health protein", "fresh vegetables", "fruit bowl"),
        t("shower cold ice", "shower water", "ice cubes"),
        t("family mother mom mum father dad parents brother sister kids children", "family hands", "family dinner table"),
        t("friends friend friendship together people community", "friends silhouette sunset", "group of friends"),
        t("love relationship marriage married wife husband", "holding hands", "wedding rings"),
        t("travel trip flight plane airport holiday vacation", "airplane window", "airport"),
        t("car cars drive driving road", "car road", "highway night"),
        t("house home apartment rent room", "living room", "house"),
        t("nature mountain mountains hike forest outside", "mountain landscape", "forest path"),
        t("beach ocean sea waves", "ocean waves", "beach"),
        t("sun sunlight summer", "sunlight", "sunset"),
        t("rain storm weather winter", "rain window", "storm clouds"),
        t("music song songs headphones podcast listen", "headphones", "vinyl record"),
        t("football soccer basketball cricket rugby sport sports", "football stadium", "sports field"),
        t("game games gaming", "game controller", "gaming setup"),
        t("clothes outfit fashion shoes sneakers", "clothes rack", "sneakers"),
        t("clean cleaning tidy organise organize declutter", "tidy desk", "clean room"),
        t("doctor hospital medicine sick pain", "stethoscope", "medicine"),
        t("brain mind mental thinking mindset", "head silhouette", "chess board"),
        t("stress anxiety anxious worry overwhelmed sad depression", "foggy forest", "rain window"),
        t("success win winning growth progress", "mountain summit", "stairs up"),
        t("fail failure mistake mistakes quit", "crumpled paper", "broken glass"),
        t("future dream dreams vision", "road horizon", "night sky stars"),
        t("news newspaper world politics", "newspaper", "world map"),
        t("charity donate giving zakat sadaqah help", "helping hands", "donation box"),
        t("photo photos picture pictures photography", "camera lens", "photo prints"),
        t("art draw drawing painting design", "paint brushes", "sketchbook"),
        t("science research experiment", "laboratory", "microscope"),
        t("history ancient", "ancient ruins", "old books"),
        t("cat cats dog dogs pet animal animals", "dog", "cat"),
        t("tree trees garden plants plant", "plant pot", "garden"),
        t("fire burn motivation energy", "fire flames", "matches flame"),
        t("door opportunity start", "open door light", "starting line track"),
    )

    /** "Follow me for more", "subscribe", "link in bio": the goodbye, which stays clean. */
    private val goodbye = Regex("\\b(follow|subscribe|like and|comment below|link in|share this|see you|let me know)\\b")

    /** Sentences on the output timeline: split at full stops and long breaths. */
    fun sentences(words: List<TimedWord>): List<List<TimedWord>> {
        val out = mutableListOf<MutableList<TimedWord>>()
        for (w in words) {
            val last = out.lastOrNull()
            val p = last?.lastOrNull()
            if (last == null || p!!.text.trimEnd().lastOrNull()?.let { it in ".?!" } == true || w.start - p.end > 0.7) out += mutableListOf(w) else last += w
        }
        return out
    }

    /**
     * Which sentences get photos, what of, and when each photo pops in.
     * [picks] are moments Edi's brain chose, used for sentences the topic list
     * doesn't know. [size] is how many photos a group has at most.
     */
    fun plan(
        words: List<TimedWord>,
        duration: Double,
        hookEnd: Double,
        size: Int = 3,
        picks: List<PhotoPick> = emptyList(),
        most: Int = Int.MAX_VALUE,
        /** Where the picture cuts, so photos leave with the shot. */
        cuts: List<Double> = emptyList(),
    ): List<ClusterPlan> {
        val list = sentences(words)
        val out = mutableListOf<ClusterPlan>()
        list.forEachIndexed { i, s ->
            val from = s.first().start
            val next = list.getOrNull(i + 1)?.first()?.start ?: duration
            // The cut into the next sentence, a touch before its first word.
            val end = cuts.lastOrNull { it in s.last().end - 0.1..next + 0.01 } ?: minOf(next, s.last().end + 0.3)
            if (from < hookEnd - 0.05 || end - from < 0.9) return@forEachIndexed
            val said = s.joinToString(" ") { it.text.lowercase() }
            if (goodbye.containsMatchIn(said) && i >= list.size - 2) return@forEachIndexed
            val (word, queries, sacred) = subject(s, picks) ?: return@forEachIndexed
            // Long enough to see each one: a photo needs about half a second before the next lands.
            val count = minOf(size, ((end - from) / 0.65).toInt()).coerceAtLeast(1)
            val first = minOf(word.start, end - 0.45 * count - 0.3).coerceAtLeast(from)
            val starts = s.map { it.start }
            var t = starts.lastOrNull { it <= first + 1e-6 } ?: from
            val at = mutableListOf(t)
            while (at.size < count) {
                t = starts.firstOrNull { it >= at.last() + 0.32 && it <= end - 0.4 } ?: break
                at += t
            }
            out += ClusterPlan(queries, at.map(::r), r(end), word, sacred)
        }
        if (out.size <= most) return out
        // Too many for the length: keep them spread out.
        return (0 until most).map { out[it * out.size / most] }
    }

    private fun subject(s: List<TimedWord>, picks: List<PhotoPick>): Triple<TimedWord, List<String>, Boolean>? {
        // The most telling topic in the sentence: the earliest in the list (clearest picture) wins.
        for (topic in topics) {
            val w = s.firstOrNull { key(it.text).let { k -> k in topic.words || (k.endsWith("s") && k.dropLast(1) in topic.words) } } ?: continue
            return Triple(w, topic.queries, topic.sacred)
        }
        picks.firstOrNull { p -> s.any { it.index == p.word.index } }?.let { return Triple(it.word, listOf(it.query), false) }
        // A thing being named: "a guitar", "my passport".
        for (k in 1 until s.size) {
            val w = key(s[k].text)
            if (key(s[k - 1].text) in setOf("a", "an", "my", "your", "the", "his", "her", "our") && w.length >= 5 && w !in vague && !w.endsWith("ly") && !w.endsWith("ing") && !w.endsWith("est")) {
                return Triple(s[k], listOf(w), false)
            }
        }
        return null
    }

    private val vague = setOf(
        "thing", "things", "stuff", "whole", "other", "first", "second", "third", "point", "reason", "problem", "answer", "question", "person", "people", "moment", "world",
        "same", "right", "wrong", "little", "great", "really", "actual", "entire", "version", "different", "truth", "trick", "tricks", "secret", "middle", "opposite", "matter", "start", "chance",
    )

    private fun key(s: String) = CleanCut.normalize(s)

    /**
     * Where a group sits: between the chin and the captions, inside the safe
     * zone, edges touching, a little tilted. Null if there's no room.
     * [face] is the face at its biggest (punched in).
     */
    fun boxes(count: Int, captionY: Double, face: Box?): List<Box>? {
        val aspect = 9.0 / 16.0
        val chin = face?.bottom ?: 0.5
        val bottom = captionY - 0.043
        val top = maxOf(chin + 0.015, bottom - 0.162)
        val h = bottom - top
        if (h < 0.085 || top < Layout.SAFE.top) return null
        // Portrait cards, 5 wide to 7 tall, in pixels.
        var w = h * 0.735 / aspect
        val room = Layout.SAFE.width - 0.04
        if (w * count > room) w = room / count
        val left = 0.5 - w * count / 2
        return (0 until count).map { k -> Box(left + k * w, top, left + (k + 1) * w, bottom) }
    }

    /** A small lean for each photo, so a group looks dropped there by hand. */
    fun tilt(k: Int): Double = listOf(-2.0, 1.2, 2.4)[k % 3]

    private fun r(x: Double) = Math.round(x * 1000) / 1000.0
}
