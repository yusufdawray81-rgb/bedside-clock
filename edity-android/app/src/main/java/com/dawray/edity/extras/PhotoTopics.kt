package com.dawray.edity.extras

import com.dawray.edity.look.TimedWord
import com.dawray.edity.plan.CleanCut

/**
 * What people talk about, and the photos that show it. [id] is also the name
 * of the hand-picked photos for it in assets/photos.json ([PhotoIndex]).
 */
data class PhotoTopic(
    val id: String,
    /** 4 faith, 3 a thing you can point at, 2 something you do, 1 an idea or a time. The highest one said wins. */
    val rank: Int,
    val words: Set<String>,
    val queries: List<String>,
) {
    /** Prayer and faith: no pictures of people's faces. */
    val sacred: Boolean get() = rank == FAITH

    companion object {
        const val FAITH = 4
    }
}

object PhotoTopics {
    private fun t(id: String, rank: Int, words: String, vararg q: String) = PhotoTopic(id, rank, words.split(" ").toSet(), q.toList())

    /**
     * "I read a good book every morning" is about a book, not a morning: a
     * thing beats an activity, and an activity beats a time or an idea.
     */
    val all = listOf(
        t("quran", 4, "quran koran surah ayah ayat recite recitation", "open quran", "quran book"),
        t("beads", 4, "dhikr zikr tasbih remembrance istighfar", "prayer beads", "misbaha"),
        t("mosque", 4, "mosque masjid salah salat pray prayer prayers praying fajr dhuhr asr maghrib isha jumuah imam", "mosque interior", "mosque arches"),
        t("rug", 4, "sujood sujud wudu prostrate", "prayer rug", "mosque carpet"),
        t("kaaba", 4, "hajj umrah makkah mecca madinah medina kaaba", "kaaba mecca", "medina mosque"),
        t("ramadan", 4, "ramadan iftar suhoor fast fasting eid", "ramadan lantern", "dates fruit bowl"),
        t("dua", 4, "dua supplication", "mosque window light", "mosque silhouette"),
        t("islam", 4, "islam islamic muslim muslims deen allah prophet prophets muhammad sunnah hadith hadiths faith god iman tawheed ummah jannah akhirah tahajjud jihad sahaba sheikh shaykh bismillah alhamdulillah inshallah mashallah subhanallah hijab", "islamic architecture", "minaret sunset"),

        t("dumbbells", 3, "gym dumbbell dumbbells barbell weights muscle muscles", "gym dumbbells", "barbell weights"),
        t("bed", 3, "bed pillow blanket bedroom", "bed pillows", "bedroom night"),
        t("alarm", 3, "alarm alarms snooze", "alarm clock", "alarm clock bed"),
        t("phone", 3, "phone phones smartphone screen screentime notifications iphone android", "smartphone table", "phone screen dark"),
        t("camera", 3, "camera cameras tripod", "video camera", "camera tripod"),
        t("laptop", 3, "laptop computer website websites app apps software macbook", "laptop desk", "laptop night"),
        t("code", 3, "code coding programming programmer developer", "code screen", "laptop code"),
        t("robot", 3, "ai robot robots chatgpt claude", "robot", "robot hand"),
        t("shop", 3, "shop store shops stores", "small shop", "market stall"),
        t("money", 3, "money cash rand rands dollar dollars salary income paycheck rich wealth", "cash money", "coins stack"),
        t("stocks", 3, "stocks shares crypto bitcoin trading", "stock market chart", "trading screen"),
        t("book", 3, "book books novel page pages author", "open book", "stack of books"),
        t("library", 3, "library university college campus degree", "university library", "library shelves"),
        t("school", 3, "school classroom teacher teachers class classes", "classroom", "blackboard"),
        t("writing", 3, "journal journaling notebook diary pen", "writing notebook", "journal pen"),
        t("planner", 3, "planner checklist list lists", "planner notebook", "checklist paper"),
        t("clock", 3, "clock timer stopwatch hourglass", "clock", "hourglass"),
        t("calendar", 3, "calendar", "calendar desk", "calendar page"),
        t("food", 3, "food meal meals breakfast lunch dinner diet", "healthy meal plate", "food table"),
        t("water", 3, "water hydrate hydrated", "glass of water", "water bottle"),
        t("coffee", 3, "coffee caffeine espresso", "cup of coffee", "coffee morning"),
        t("tea", 3, "tea", "cup of tea", "teapot"),
        t("junk", 3, "sugar junk burger burgers candy sweets chocolate snacks pizza", "burger fries", "donuts"),
        t("fruit", 3, "fruit fruits vegetables veggies salad apple", "fruit bowl", "fresh vegetables"),
        t("shower", 3, "shower showers ice", "shower water", "ice cubes"),
        t("mother", 3, "mother mom mum mama mothers", "mother and child hands", "grandmother hands"),
        t("baby", 3, "baby babies newborn", "baby hand", "baby feet"),
        t("travel", 3, "airport flight flights plane passport suitcase", "airplane window", "airport"),
        t("car", 3, "car cars highway traffic", "car road", "highway night"),
        t("train", 3, "train trains subway bus station", "train station", "train window"),
        t("mountain", 3, "mountain mountains hike hiking", "mountain landscape", "mountain fog"),
        t("forest", 3, "forest woods tree trees", "forest fog", "forest"),
        t("ocean", 3, "ocean sea beach waves", "ocean waves", "beach sunset"),
        t("rain", 3, "rain raining storm umbrella", "rain window", "storm clouds"),
        t("music", 3, "headphones guitar piano song songs music podcast", "headphones", "vinyl record"),
        t("football", 3, "football soccer goalkeeper rugby", "football stadium", "soccer ball grass"),
        t("cricket", 3, "cricket wicket batsman", "cricket bat ball", "cricket stadium"),
        t("gaming", 3, "gaming playstation xbox controller videogames fortnite", "game controller", "gaming setup"),
        t("clothes", 3, "clothes outfit outfits shoes sneakers shirt", "clothes rack", "sneakers"),
        t("medicine", 3, "doctor doctors hospital medicine nurse pills", "stethoscope", "medicine pills"),
        t("news", 3, "newspaper news headlines", "newspaper", "world map"),
        t("photos", 3, "photo photos photography pictures lens", "camera lens", "polaroid photos"),
        t("art", 3, "paint painting drawing sketch artist", "paint brushes", "sketchbook"),
        t("science", 3, "science laboratory lab chemistry experiment", "laboratory", "microscope"),
        t("history", 3, "ancient ruins empire", "ancient ruins", "old manuscript"),
        t("cat", 3, "cat cats kitten", "cat", "kitten"),
        t("dog", 3, "dog dogs puppy", "dog", "puppy"),
        t("plant", 3, "plant plants garden flower flowers", "plant pot", "garden"),
        t("fire", 3, "fire flames flame candle", "fire flames", "campfire"),
        t("tools", 3, "tools hammer construction workshop", "tools workshop", "construction site"),
        t("city", 3, "city skyscraper downtown streets", "city skyline", "city street"),
        t("crowd", 3, "crowd concert audience", "crowd concert", "audience"),
        t("speaking", 3, "microphone speech stage", "microphone", "stage microphone"),
        t("eyes", 3, "glasses eyes", "eye close up", "glasses"),
        t("gift", 3, "gift gifts present presents", "gift box", "present ribbon"),
        t("door", 3, "door doors key keys lock", "door", "key lock"),
        t("game_plan", 3, "chess strategy", "chess", "chess pieces"),
        t("home", 3, "house home apartment kitchen", "living room", "house"),
        t("rug", 3, "carpet", "carpet"),

        t("running", 2, "running jog jogging marathon sprint", "running shoes road", "runner silhouette"),
        t("walking", 2, "walk walks walking steps stroll", "forest path", "footpath walk"),
        t("dumbbells", 2, "workout workouts exercise exercising train training lift lifting", "gym dumbbells", "barbell weights"),
        t("bed", 2, "sleep sleeping bedtime", "bedroom night", "bed pillows"),
        t("sleepy", 2, "tired exhausted yawn yawning", "tired desk", "yawn"),
        t("social", 2, "instagram tiktok youtube snapchat scrolling scroll followers social", "smartphone social media", "phone in hand"),
        t("camera", 2, "filming content creator video videos record recording", "video camera", "camera tripod"),
        t("workspace", 2, "build building project projects startup working create creating making side-hustle hustle", "desk workspace", "laptop night"),
        t("meeting", 2, "business company client clients customer customers sell selling sales office boss interview", "business meeting table", "handshake"),
        t("savings", 2, "save saving savings budget invest investing investment", "piggy bank", "coins jar"),
        t("book", 2, "read reading reader", "reading book", "open book"),
        t("study", 2, "study studying exam exams homework student students revise revision learning learn grades", "studying desk notebook", "student desk books"),
        t("writing", 2, "write writing written", "writing notebook", "handwriting paper"),
        t("planner", 2, "plan plans planning goal goals organise organize schedule resolutions", "planner notebook", "to do list"),
        t("focus", 2, "focus focused concentrate concentration", "desk lamp notebook", "headphones desk"),
        t("food", 2, "eat eating cook cooking", "cooking kitchen", "healthy meal plate"),
        t("water", 2, "drink drinking thirsty", "glass of water", "water bottle"),
        t("tidy", 2, "clean cleaning tidy declutter", "tidy room", "minimal room"),
        t("family", 2, "family parents father dad brother sister siblings kids children", "family hands", "family dinner table"),
        t("friends", 2, "friend friends friendship", "friends silhouette", "friends sunset"),
        t("love", 2, "marriage married wife husband wedding relationship", "holding hands", "wedding rings"),
        t("travel", 2, "travel travelling traveling trip holiday vacation", "airplane window", "suitcase travel"),
        t("car", 2, "drive driving", "steering wheel", "highway night"),
        t("gaming", 2, "game games", "game controller", "arcade"),
        t("charity", 2, "charity donate donating zakat sadaqah volunteer giving", "helping hands", "donation box"),
        t("team", 2, "team teamwork teammates community together", "teamwork hands", "rowing team"),
        t("speaking", 2, "speak speaking talk presentation", "microphone", "podcast microphone"),

        t("sunrise", 1, "morning mornings sunrise early wake waking dawn", "sunrise window", "morning light curtains"),
        t("night", 1, "night nights midnight evening evenings late", "city night", "street night rain"),
        t("sun", 1, "sun sunlight summer sunset", "sunlight", "golden hour field"),
        t("clock", 1, "time hour hours minute minutes deadline", "clock", "hourglass"),
        t("calendar", 1, "month months week weeks year years daily", "calendar page", "calendar desk"),
        t("technology", 1, "technology tech internet online digital", "circuit board", "server room"),
        t("growth", 1, "grow growing growth progress improve improving habit habits consistent consistency routine", "seedling", "plant growing"),
        t("focus", 1, "discipline disciplined distraction distractions deep", "candle desk dark", "desk lamp notebook"),
        t("mind", 1, "mind mindset brain mental thinking thoughts", "chess board", "head silhouette"),
        t("stress", 1, "stress stressed anxiety anxious worry worried overwhelmed sad depression depressed lonely", "foggy road", "person alone silhouette"),
        t("success", 1, "success successful win winning achieve achievement summit", "mountain summit", "stairs up"),
        t("fail", 1, "fail failed failing failure mistake mistakes quit quitting", "crumpled paper", "empty road"),
        t("future", 1, "future dream dreams vision tomorrow", "road horizon", "night sky stars"),
        t("fire", 1, "motivation motivated energy burn passion passionate", "match flame", "campfire"),
        t("door", 1, "opportunity opportunities", "open door light", "door"),
        t("workspace", 1, "work job career busy productive productivity", "desk workspace", "home office desk"),
        t("crowd", 1, "everybody world society", "crowd street", "world map"),
    )

    private val faith = all.filter { it.sacred }.flatMap { it.words }.toSet()

    /**
     * Searching open libraries for faith words brings up pictures that mock or
     * attack it, so an edit only ever uses the hand-picked ones for these.
     */
    fun isFaith(query: String): Boolean = query.split(" ").map(CleanCut::normalize).any { it in faith || it.removeSuffix("s") in faith }

    /** The word in [sentence] worth showing, and the topic it belongs to. */
    fun best(sentence: List<TimedWord>): Pair<TimedWord, PhotoTopic>? {
        var found: Pair<TimedWord, PhotoTopic>? = null
        for (w in sentence) {
            val k = CleanCut.normalize(w.text)
            val topic = all.firstOrNull { k in it.words } ?: all.firstOrNull { k.endsWith("s") && k.dropLast(1) in it.words } ?: continue
            if (found == null || topic.rank > found.second.rank) found = w to topic
        }
        return found
    }
}
