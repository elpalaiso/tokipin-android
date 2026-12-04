package com.tokipin.app

import com.tokipin.app.data.SampleData
import com.tokipin.app.data.SampleGenerator
import com.tokipin.app.data.SamplePack
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

/**
 * Debug sample data must equal the homepage generator (../tokipin trial.js) day for day, stories
 * included. The web output is dumped by node at test time (:app:dumpWebSamples, tools/web-samples.js).
 */
class SampleDataTest {
    private val res = File("src/main/res")
    private val korean = SamplePack.parse(File(res, "raw-ko/sample_scenes.json").readText())

    @Test fun everyDayKindValueAndStoryMatchesTheWeb() {
        val resource = javaClass.classLoader!!.getResource("web-samples.json")
        assumeTrue("node not available", resource != null)
        val web = Json.parseToJsonElement(resource!!.readText()).jsonObject
        val today = LocalDate.parse(web["today"]!!.jsonPrimitive.content)
        // The web's `start` is now its calendar range (from the first of the month); the generated
        // days themselves still begin on firstDay, the day after the same date three years earlier.
        val firstWebDay = web["days"]!!.jsonArray.minOf { it.jsonObject["date"]!!.jsonPrimitive.content }
        val journal = SampleData.journal(korean, today)
        assertEquals(firstWebDay, journal.dates.last().toString())

        val days = web["days"]!!.jsonArray.map { it.jsonObject }
        val expected = days.associate { day ->
            day["date"]!!.jsonPrimitive.content to day["items"]!!.jsonArray.map {
                it.jsonObject["kind"]!!.jsonPrimitive.content + ":" + it.jsonObject["value"]!!.jsonPrimitive.content
            }
        }
        val actual = journal.days.mapValues { (_, items) -> items.map { it.kind.name.lowercase() + ":" + it.value } }
        assertEquals(expected.keys.sorted(), actual.keys.sorted())
        expected.forEach { (date, items) -> assertEquals(date, items, actual[date]) }

        val webStories = days.mapNotNull { day ->
            day["story"]?.takeIf { it != JsonNull }?.let { day["date"]!!.jsonPrimitive.content to it.jsonPrimitive.content }
        }.toMap()
        assertTrue("web sample days carry stories", webStories.isNotEmpty())
        assertEquals(webStories, journal.stories)
    }

    @Test fun idsMatchIos() {
        val date = LocalDate.of(2026, 11, 25)
        val items = SampleData.itemsOn(date, korean)
        items.forEachIndexed { i, e -> assertEquals("00000000-0000-4000-8000-%012x".format(date.toEpochDay() * 16 + i), e.id) }
    }

    /** Every language fills the same scene slots, and every story scene has a story. */
    @Test fun everyLocaleSetHasTheSharedSlots() {
        val sets = res.listFiles()!!.filter { it.name.startsWith("raw") }.map { File(it, "sample_scenes.json") }
        assertEquals(17, sets.size)
        for (file in sets) {
            val pack = SamplePack.parse(file.readText())
            assertEquals(file.path, SampleGenerator.sceneOrder.toSet(), pack.scenes.keys)
            assertEquals(file.path, SampleGenerator.storyScenes.toSet(), pack.stories.keys)
            assertTrue(file.path, pack.stories.values.all { it.isNotBlank() })
            assertTrue(file.path, pack.firstWord.isNotBlank() && pack.searchPlace.isNotBlank())
            pack.scenes.values.forEach { assertEquals(2, it.hours.size); assertTrue(it.words.isNotEmpty()) }
        }
    }

    /** As on the web: each month's first sample day is a full day with a story (the tour's story step opens it). */
    @Test fun eachMonthsFirstSampleDayCarriesAStory() {
        val today = LocalDate.of(2026, 12, 5)
        val journal = SampleData.journal(korean, today)
        var month = YearMonth.from(SampleData.start(today)).plusMonths(1)
        while (!month.isAfter(YearMonth.from(today))) {
            val first = journal.datesIn(month).minOrNull()
            if (first != null) {
                assertEquals("$first", 4, journal.itemsOn(first).size)
                assertNotNull("$first", journal.storyOn(first))
            }
            month = month.plusMonths(1)
        }
    }

    /** The large seed shared with iOS: same per-day rules over ten years ending 2026-11-26
     *  (3,064 days, 9,989 fragments, 612 stories with the scene sets of tokipin#55). */
    @Test fun largeSeedHasTheSharedShape() {
        val large = SampleData.large(korean)
        assertEquals("2016-11-27", SampleData.start(SampleData.LARGE_REFERENCE, 10).toString())
        assertEquals("2016-11-27", large.dates.last().toString())
        assertEquals("2026-11-26", large.dates.first().toString())
        assertEquals(3064, large.days.size)
        assertEquals(9989, large.days.values.sumOf { it.size })
        assertEquals(612, large.stories.size)
    }
}
