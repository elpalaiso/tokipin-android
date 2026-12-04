package com.tokipin.app

import com.tokipin.app.data.DayStory
import com.tokipin.app.data.Entry
import com.tokipin.app.data.EntryKind
import com.tokipin.app.data.Journal
import com.tokipin.app.data.JournalStore
import com.tokipin.app.data.RecordImport
import com.tokipin.app.rules.Chrome
import com.tokipin.app.rules.DateHeaders
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

/** The v0.8 이야기 groups (day-story.cjs) against the Android rules; called from [UxSpecCasesTest]. */
object DayStorySpec {
    private fun JsonObject.s(key: String) = this[key]!!.jsonPrimitive.content
    private fun JsonObject.str(key: String): String? = this[key]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
    private fun JsonObject.i(key: String) = this[key]!!.jsonPrimitive.int
    private fun JsonObject.f(key: String) = this[key]!!.jsonPrimitive.float
    private fun JsonObject.b(key: String) = this[key]?.jsonPrimitive?.booleanOrNull ?: false

    fun run(group: String, id: String, g: JsonObject, e: JsonObject) = when (group) {
        "storyEntry" -> {
            val entry = DayStory.entry(g.i("itemCount"), g.str("story"), g.str("storyDraft"))
            assertEquals(id, e.s("row"), entry.row.name.lowercase())
            assertEquals(id, e.str("opens"), entry.opens?.name?.lowercase())
        }
        "storyCounter" -> {
            val c = DayStory.counter(g.s("text"))
            assertEquals(id, e.i("count"), c.count)
            assertEquals(id, e.b("visible"), c.visible)
            assertEquals(id, e.b("atLimit"), c.atLimit)
            assertEquals(id, e.b("over"), c.over)
        }
        "storyInput" -> {
            // The field sees the text before and after the insertion at the end.
            val before = DayStory.unifyBreaks(g.s("text"))
            val after = before + g.s("insert")
            val text = DayStory.limit(before, after)?.text ?: after
            assertEquals(id, e.s("text"), text)
            assertEquals(id, e.b("truncated"), text != DayStory.unifyBreaks(after))
        }
        "storyCommit" -> {
            val c = DayStory.commit(g.s("text"), g.str("saved"))
            assertEquals(id, e.s("action"), c.action.name.lowercase())
            assertEquals(id, e.str("story"), c.story)
            assertEquals(id, e.b("clearDraft"), c.clearsDraft)
            assertEquals(id, e.b("touchUpdatedAt"), c.touchesUpdatedAt)
        }
        "storyBack" -> {
            assertEquals(id, e.str("draft"), DayStory.backDraft(g.s("text"), g.str("saved")))
            assertEquals(id, e.str("story"), g.str("saved")) // the saved story never changes on ‹
        }
        "storyEditorHeader" -> {
            val day = LocalDate.parse(g.s("day"))
            assertEquals(id, e.s("title"), DateHeaders.editor(day))
            val want = g["capsuleWidth"]?.jsonPrimitive?.float ?: Chrome.DATE_CAPSULE_WIDTH
            val h = Chrome.editorHeader(g.f("width"), false, want, g["capsuleMinWidth"]?.jsonPrimitive?.float ?: want)
            val cap = e["dateCapsule"]!!.jsonObject
            assertEquals(id, cap.f("x"), h.dateX, 1e-3f)
            assertEquals(id, cap.f("width"), h.dateWidth, 1e-3f)
            assertEquals(id, cap.f("centerX"), h.dateCenterX, 1e-3f)
            assertEquals(id, cap.i("row"), h.row)
            assertEquals(id, cap.b("shifted"), h.shifted)
            assertEquals(id, cap.b("narrowed"), h.narrowed)
            assertNull(id, h.moreX)
            assertTrue(id, e["more"] is JsonNull)
            assertEquals(id, e.f("check"), h.checkX, 1e-3f)
            // The writing screen has no date picker and no fragment tools (StoryScreen).
            assertEquals(id, false, e.b("datePicker"))
            assertEquals(id, false, e.b("tools"))
        }
        "storyDeleteSheet" -> deleteSheet(id, g, e)
        "storySearch" -> search(id, g, e)
        "storySnippet" -> assertEquals(id, e.s("text"), DayStory.snippet(g.s("story"), g.s("query")))
        "storyImport" -> import(id, g, e)
        "storyExport" -> {
            val day = Json.parseToJsonElement(JournalStore.exportDayJson(g.s("date"), g.s("updatedAt"), emptyList(), g.str("story")))
            assertEquals(id, e["day"], day)
        }
        else -> error("unknown group $group")
    }

    private fun deleteSheet(id: String, g: JsonObject, e: JsonObject) {
        val reason = if (g.s("reason") == "lastMoment") DayStory.DeleteReason.LAST_MOMENT else DayStory.DeleteReason.DELETE_DAY
        val sheet = DayStory.deleteSheet(reason, g.i("count"), g.str("story"), g.str("storyDraft"))
        if (!e.b("confirm")) { assertNull(id, sheet); return }
        sheet!!
        // Same chrome as 이날 기록 삭제 (Chrome.deleteDaySheet, already checked by deleteDaySheet).
        val chrome = Chrome.deleteDaySheet(LocalDate.parse(g.s("day")), g.i("count"))
        assertEquals(id, e.s("title"), chrome.title)
        assertEquals(id, false, e.b("closeButton"))
        assertEquals(id, "cancel", e.s("initialFocus"))
        val (delete, cancel) = e["buttons"]!!.jsonArray.map { it.jsonObject }
        val label = when (sheet.label) {
            DayStory.DeleteLabel.MOMENTS_AND_STORY -> "momentsAndStory"
            DayStory.DeleteLabel.DAY_AND_STORY -> "dayAndStory"
            DayStory.DeleteLabel.DAY -> "day"
        }
        assertEquals(id, delete.s("label"), label)
        assertEquals(id, delete.i("count"), sheet.count)
        assertEquals(id, delete.f("height"), Chrome.DELETE_BUTTON_HEIGHT)
        assertEquals(id, cancel.f("height"), Chrome.CANCEL_BUTTON_HEIGHT)
        val removes = e["removes"]!!.jsonObject
        assertEquals(id, removes.i("moments"), sheet.count)
        assertEquals(id, removes.b("story"), sheet.removesStory)
        assertEquals(id, removes.b("storyDraft"), sheet.removesStoryDraft)
        assertTrue(id, e.b("undo"))
    }

    private val koKinds = mapOf(
        EntryKind.WORD to "단어", EntryKind.EMOJI to "이모지", EntryKind.PLACE to "장소", EntryKind.TIME to "시간",
    )

    private fun search(id: String, g: JsonObject, e: JsonObject) {
        var journal = Journal()
        for (day in g["days"]!!.jsonArray.map { it.jsonObject }) {
            val date = LocalDate.parse(day.s("date"))
            val items = day["items"]!!.jsonArray.map { it.jsonObject }.map {
                Entry(kind = EntryKind.entries.first { k -> k.name.lowercase() == it.s("kind") }, value = it.s("value"))
            }
            journal = journal.withDay(date, items).withStory(date, day.str("story"))
        }
        val hits = com.tokipin.app.ui.search(journal, g.s("query"), koKinds, Locale.KOREAN, storyName = "이야기")
        val got = hits.map { h ->
            if (h.entry != null) Triple(h.date.toString(), h.entry!!.kind.name.lowercase(), h.entry!!.value)
            else Triple(h.date.toString(), "story", h.story!!)
        }
        val want = e["results"]!!.jsonArray.map { it.jsonObject }.map {
            Triple(it.s("date"), it.s("kind"), if (it.s("kind") == "story") it.s("text") else it.s("value"))
        }
        assertEquals(id, want, got)
    }

    private fun uuid(key: String) = UUID.nameUUIDFromBytes(key.toByteArray()).toString()

    private fun import(id: String, g: JsonObject, e: JsonObject) {
        val file = buildJsonObject {
            put("version", 1)
            put("days", buildJsonArray {
                for (day in g["file"]!!.jsonArray.map { it.jsonObject }) add(buildJsonObject {
                    put("date", day.s("date"))
                    put("updatedAt", "2026-01-01T00:00:00Z")
                    put("items", buildJsonArray {
                        day["items"]!!.jsonArray.forEach { add(buildJsonObject { put("id", uuid(it.jsonPrimitive.content)); put("kind", "word"); put("value", "v") }) }
                    })
                    day["story"]?.let { put("story", it) }
                })
            })
        }.toString()
        val read = runCatching { RecordImport.read(file.byteInputStream()) }
        if (e["accepted"]!!.jsonPrimitive.content == "false") { assertTrue(id, read.isFailure); return }
        val days = HashMap<String, List<Entry>>()
        val stories = HashMap<String, String>()
        val itemDrafts = HashSet<String>()
        val storyDrafts = HashSet<String>()
        for (day in g["device"]!!.jsonArray.map { it.jsonObject }) {
            val date = day.s("date")
            val items = day["items"]!!.jsonArray.map { Entry(uuid(it.jsonPrimitive.content), EntryKind.WORD, "v") }
            if (items.isNotEmpty()) days[date] = items
            day.str("story")?.let { stories[date] = it }
            if (day.b("itemDraft")) itemDrafts += date
            if (day["storyDraft"] != null) storyDrafts += date
        }
        val local = Journal(days, emptyMap(), stories)
        val merge = read.getOrThrow().merge(local, itemDrafts, storyDrafts)
        val summary = e["summary"]!!.jsonObject
        val c = merge.counts
        assertEquals(id, summary.i("added"), c.added)
        assertEquals(id, summary.i("existing"), c.existing)
        assertEquals(id, summary.i("draft"), c.drafted)
        assertEquals(id, summary.i("stories"), c.stories)
        assertEquals(id, summary.i("storiesKept"), c.storiesKept)
        assertEquals(id, summary.i("storiesDraft"), c.storiesDrafted)
        assertEquals(id, e.b("worthConfirming"), c.hasAdditions)
        val added = merge.journal.stories.filterKeys { it !in stories }
        assertEquals(id, e["stories"]!!.jsonObject.mapValues { it.value.jsonPrimitive.content }, added)
    }
}
