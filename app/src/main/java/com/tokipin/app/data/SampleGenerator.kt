package com.tokipin.app.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate

/** One scene slot of a language's sample set (web locales/samples/<tag>.json). */
@Serializable
data class SampleScene(val hours: List<Int>, val words: List<String>, val places: List<String>, val emoji: List<String>)

/**
 * A language's sample set, copied as is from the web repo (locales/samples/<tag>.json) into
 * res/raw-<locale>/sample_scenes.json. Every language fills the same 28 scene slots, so a date
 * keeps its scene type, item kinds and item ids in every language.
 */
@Serializable
data class SamplePack(
    /** The word the guided editor fills in when the person goes on without typing. */
    val firstWord: String,
    /** The place the guided editor fills in (the web's search example place). */
    val searchPlace: String,
    val scenes: Map<String, SampleScene>,
    /** 이야기 for the story scenes, by scene id. */
    val stories: Map<String, String> = emptyMap(),
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun parse(text: String): SamplePack = json.decodeFromString(serializer(), text)

        /** The app language's set (res/raw-<locale>/sample_scenes.json; English by default). */
        fun load(resources: android.content.res.Resources): SamplePack =
            resources.openRawResource(com.tokipin.app.R.raw.sample_scenes).bufferedReader().use { parse(it.readText()) }
    }
}

/** Pure, deterministic port of trial.js. The caller owns the returned journal and decides where it lives. */
internal object SampleGenerator {
    /** trial-content.js `sceneOrder`: a date rolls one of these slots. */
    val sceneOrder = listOf(
        "commute", "lunch", "afternoonCoffee", "offWork", "lateWork", "dinnerOut", "soloDinner",
        "workout", "nightIn", "corner", "weekendOut", "chores", "family", "rainyDay", "eveningWalk",
        "homeCooking", "celebration", "movieNight", "hobbyClass", "cafeWork", "sleepless", "payday",
        "liveShow", "phoneCall", "sleepIn", "dayTrip", "tiredDay", "smallTreat",
    )

    /** trial-content.js `storyScenes`: some days of these scenes carry the language's story for it. */
    val storyScenes = listOf("offWork", "dinnerOut", "chores", "lateWork", "eveningWalk", "family", "sleepless")

    private val arrangements = listOf(
        listOf("word"), listOf("emoji"), listOf("place", "word"), listOf("word", "emoji"),
        listOf("word", "place", "emoji"), listOf("time", "place", "word"), listOf("emoji", "word", "time"),
        listOf("word", "emoji", "place", "time"), listOf("time", "word", "place", "emoji"),
        listOf("place", "word", "emoji", "word"), listOf("emoji", "time", "word", "place"),
        listOf("word", "place", "time", "word", "emoji"), listOf("time", "emoji", "word", "place", "word", "emoji"),
    )
    private val fullDay = listOf("word", "emoji", "place", "time")

    /** trial.js `random(seed)`: the same 32-bit integer mixer, with JS wrap-around semantics. */
    private class Roll(private var seed: Int) {
        operator fun invoke(limit: Int): Int {
            seed += 0x6d2b79f5
            var bits = (seed xor (seed ushr 15)) * (seed or 1)
            bits = bits xor (bits + (bits xor (bits ushr 7)) * (bits or 61))
            val unsigned = (bits xor (bits ushr 14)).toLong() and 0xFFFFFFFFL
            return Math.floor(unsigned / 4294967296.0 * limit).toInt()
        }
    }

    /** trial.js `hasSample`: one or two quiet days in every nine-day block. */
    fun hasSample(day: Long): Boolean {
        val block = Math.floorDiv(day, 9L)
        val offset = (day - block * 9).toInt()
        val roll = Roll(block.toInt())
        val first = 1 + roll(7)
        if (offset == first) return false
        if (roll(2) == 0) return true
        val candidates = (1..7).filter { kotlin.math.abs(it - first) > 1 }
        return offset != candidates[roll(candidates.size)]
    }

    /**
     * trial.js `monthAnchor`: the first sample day of its month. It is a full day (four pieces) of a
     * story scene and always carries that scene's story, so the story tour step has one to open.
     */
    fun monthAnchor(date: LocalDate): Boolean {
        if (!hasSample(date.toEpochDay())) return false
        var earlier = date.minusDays(1)
        while (earlier.month == date.month && earlier.year == date.year) {
            if (hasSample(earlier.toEpochDay())) return false
            earlier = earlier.minusDays(1)
        }
        return true
    }

    /** trial.js `sceneOf`: consumes one roll. */
    private fun sceneOf(date: LocalDate, roll: Roll): String {
        val index = roll(sceneOrder.size)
        return if (monthAnchor(date)) storyScenes[index % storyScenes.size] else sceneOrder[index]
    }

    /** trial.js `sampleItems(key, starter)` in the pack's language. */
    fun itemsOn(date: LocalDate, pack: SamplePack, starter: Boolean = false): List<Entry> {
        val roll = Roll(date.toEpochDay().toInt())
        val anchor = !starter && monthAnchor(date)
        val scene = pack.scenes.getValue(sceneOf(date, roll))
        val sequence = if (starter || anchor) fullDay else arrangements[roll(arrangements.size)]
        val choices = mutableMapOf(
            "word" to scene.words.toMutableList(),
            "emoji" to scene.emoji.toMutableList(),
            "place" to scene.places.toMutableList(),
        )
        val items = mutableListOf<Entry>()
        for (kind in sequence) {
            val value = if (kind == "time") {
                val (from, to) = scene.hours
                val hour = from + roll(to - from + 1)
                "%02d:%02d".format(java.util.Locale.ROOT, hour, roll(12) * 5)
            } else {
                val pool = choices.getValue(kind)
                if (pool.isEmpty()) continue
                pool.removeAt(roll(pool.size))
            }
            val k = when (kind) {
                "word" -> EntryKind.WORD; "emoji" -> EntryKind.EMOJI; "place" -> EntryKind.PLACE; else -> EntryKind.TIME
            }
            // Same ids as iOS: a UUID built from (day number × 16 + index).
            val id = "00000000-0000-4000-8000-%012x".format((date.toEpochDay() * 16 + items.size) and 0xFFFFFFFFFFFFL)
            items += Entry(id = id, kind = k, value = value)
        }
        return items
    }

    /**
     * trial.js `sampleStory`: a month's first sample day always carries its scene's story; other days
     * of a story scene with two or more pieces carry it three times in four (a second seed, so the
     * pieces stay the same as on a day without a story).
     */
    fun storyOn(date: LocalDate, pack: SamplePack, items: List<Entry> = itemsOn(date, pack)): String? {
        val day = date.toEpochDay().toInt()
        val scene = sceneOf(date, Roll(day))
        if (scene !in storyScenes || items.size < 2) return null
        if (!monthAnchor(date) && Roll(day xor 0x5bd1e995)(4) == 0) return null
        return pack.stories[scene]?.takeIf { it.isNotBlank() }
    }

    /** trial.js `firstDay`: the day after the same date [years] years earlier (three on the homepage). */
    fun start(today: LocalDate, years: Long = 3): LocalDate = today.minusYears(years).plusDays(1)

    /** Every sample day from [start] to [today], with its story, as a journal. */
    fun journal(today: LocalDate, pack: SamplePack, years: Long = 3): Journal {
        // Built in one map: adding day by day with withDay copied the whole map each time.
        val days = LinkedHashMap<String, List<Entry>>()
        val stamps = LinkedHashMap<String, String>()
        val stories = LinkedHashMap<String, String>()
        val now = java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString()
        var day = start(today, years)
        while (!day.isAfter(today)) {
            if (hasSample(day.toEpochDay())) {
                val items = itemsOn(day, pack)
                if (items.isNotEmpty()) {
                    val key = day.toString()
                    days[key] = items; stamps[key] = now
                    storyOn(day, pack, items)?.let { stories[key] = it }
                }
            }
            day = day.plusDays(1)
        }
        return Journal(days, stamps, stories)
    }
}
