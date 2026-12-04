package com.tokipin.app

import com.tokipin.app.rules.TourStory
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

/** The v0.12 `tourStory` groups (tour-story.cjs); called from [UxSpecCasesTest]. */
object TourStorySpec {
    val GROUPS = setOf("tourAfterPickDay", "tourPickDayNext", "tourStoryTarget", "tourStoryEvent", "tourStoryReveal")

    private fun JsonObject.f(key: String) = this[key]!!.jsonPrimitive.float
    private fun JsonObject.s(key: String) = this[key]!!.jsonPrimitive.content

    /** Values folder of each spec cue language. */
    private val FOLDERS = mapOf(
        "ko" to "values-ko", "en" to "values", "ja" to "values-ja", "zh-Hans" to "values-b+zh+Hans",
        "zh-Hant-TW" to "values-b+zh+Hant+TW", "zh-Hant-HK" to "values-b+zh+Hant+HK", "de" to "values-de",
        "fr" to "values-fr", "es-ES" to "values-es-rES", "es-419" to "values-b+es+419", "pt-BR" to "values-pt-rBR",
        "ru" to "values-ru", "tr" to "values-tr", "id" to "values-in", "vi" to "values-vi", "th" to "values-th",
        "hi" to "values-hi",
    )

    fun constants(spec: JsonObject) {
        val t = spec["tourStory"]!!.jsonObject
        assertEquals(listOf("pickDay", "story", "end"), t["order"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals(TourStory.HIGHLIGHT_WIDTH, t.f("highlightWidth"))
        assertEquals(TourStory.HIGHLIGHT_RADIUS, t.f("highlightRadius"))
        assertEquals("accent.fill", t.s("highlightRole"))
        assertEquals(TourStory.STORY_INSET, t.f("storyInset"))
        assertEquals(TourStory.PROMPT_WIDTH, t.f("promptWidth"))
        assertEquals(TourStory.REVEAL_MARGIN, t.f("revealMargin"))
        // Every cue language is in the app, word for word.
        val cues = t["cues"]!!.jsonObject
        assertEquals(FOLDERS.keys, cues.keys)
        for ((lang, cue) in cues) {
            val xml = File("src/main/res/${FOLDERS.getValue(lang)}/strings.xml").readText()
            val value = Regex("<string name=\"onboarding_story\">(.*?)</string>").find(xml)!!.groupValues[1].replace("\\'", "'")
            assertEquals(lang, cue.jsonPrimitive.content, value)
        }
    }

    fun run(group: String, id: String, given: JsonObject, expected: JsonObject) {
        when (group) {
            "tourAfterPickDay" -> assertEquals(id, expected.s("step"), TourStory.afterPickDay(given["itemCount"]!!.jsonPrimitive.int).name.lowercase())
            "tourPickDayNext" -> {
                val days = given["days"]!!.jsonArray.map { it.jsonObject }
                val stories = days.filter { it["story"]!!.jsonPrimitive.boolean }.map { LocalDate.parse(it.s("day")) }.toSet()
                val got = TourStory.pickDayNext(YearMonth.parse(given.s("month")), LocalDate.parse(given.s("today")),
                    days.map { LocalDate.parse(it.s("day")) }) { it in stories }
                assertEquals(id, expected.s("open"), got.open.toString())
                assertEquals(id, expected["storyDay"]!!.jsonPrimitive.boolean, got.storyDay)
            }
            "tourStoryTarget" -> {
                val got = TourStory.target(given["itemCount"]!!.jsonPrimitive.int, given["hasStory"]!!.jsonPrimitive.boolean)
                if (expected["target"] is JsonNull) { assertNull(id, got); return }
                assertEquals(id, expected.s("target"), got!!.name.lowercase())
                when (got) {
                    TourStory.Target.STORY -> assertEquals(id, expected.f("inset"), TourStory.STORY_INSET)
                    TourStory.Target.PROMPT -> assertEquals(id, expected.f("width"), TourStory.PROMPT_WIDTH)
                }
            }
            "tourStoryEvent" -> {
                val event = when (given.s("event")) {
                    "next" -> TourStory.Event.NEXT; "tapStory" -> TourStory.Event.TAP_STORY
                    "writerBack" -> TourStory.Event.WRITER_BACK; "writerCommit" -> TourStory.Event.WRITER_COMMIT
                    "otherDay" -> TourStory.Event.OTHER_DAY; "leaveDay" -> TourStory.Event.LEAVE_DAY
                    else -> error("event ${given.s("event")}")
                }
                val got = TourStory.event(event)
                assertEquals(id, expected.s("step"), got.step.name.lowercase())
                assertEquals(id, expected["opensWriter"]!!.jsonPrimitive.boolean, got.opensWriter)
            }
            "tourStoryReveal" -> {
                val got = TourStory.reveal(given.f("targetTop"), given.f("targetBottom"), given.f("viewTop"), given.f("viewBottom"),
                    given["reduceMotion"]!!.jsonPrimitive.boolean)
                assertEquals(id, expected.f("scrollBy"), got.scrollBy, 1e-3f)
                assertEquals(id, expected["animated"]!!.jsonPrimitive.boolean, got.animated)
            }
        }
    }
}
