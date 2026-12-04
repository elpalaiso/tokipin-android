package com.tokipin.app

import android.content.Context
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tokipin.app.data.JournalStore
import com.tokipin.app.rules.Level
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/**
 * 이날 기록 삭제, end to end with real taps: the confirmation, what the screen and records.json
 * show afterwards, undo, a relaunch, and the kept draft that used to bring deleted records back
 * into the editor (QA 2026-12-03).
 */
@RunWith(AndroidJUnit4::class)
class DayDeleteDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()
    private var scenario: ActivityScenario<MainActivity>? = null
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val dir get() = File(context.filesDir, "tokipin")
    private val day = LocalDate.of(2026, 11, 25)

    private fun item(kind: String, value: String, id: String) = """{"id":"$id","kind":"$kind","value":"$value"}"""
    private val records = """
        {"version":1,"days":[
          {"date":"2026-11-24","updatedAt":"2026-11-24T10:00:00Z","items":[${item("word", "오르막길", "k")}]},
          {"date":"2026-11-25","updatedAt":"2026-11-25T10:00:00Z","items":[${item("word", "살구잼", "a")},${item("place", "연남동", "b")},${item("time", "16:20", "c")}]}
        ]}
    """.trimIndent()

    @Before fun prepare() {
        com.tokipin.app.rules.AppClock.override = LocalDate.of(2026, 11, 27)
        dir.apply { deleteRecursively(); mkdirs() }.resolve("records.json").writeText(records)
        context.getSharedPreferences("tokipin.settings", Context.MODE_PRIVATE).edit().putBoolean("launched", true).commit()
        TestLocale.set("ko")
        UsageSharing(context).markPresented()
    }

    @After fun close() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(true)
        scenario?.close()
        com.tokipin.app.rules.AppClock.override = null
    }

    private fun launch() {
        scenario?.close()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitUntil(5_000) { exists("level_MONTH") || exists("level_DAILY") }
    }

    private fun exists(tag: String) = compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    private fun existsText(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    private fun saved() = JournalStore.decode(dir.resolve("records.json").readText())

    private fun openDay() {
        scenario!!.onActivity { it.vm.openDay(day) }
        compose.waitUntil(3_000) { exists("dayMore") }
    }

    private fun deleteFromDayMenu() {
        compose.onNodeWithTag("dayMore").performClick()
        compose.waitUntil(3_000) { exists("deleteDay") }
        compose.onNodeWithTag("deleteDay").performClick()
        compose.waitUntil(3_000) { exists("undoAction") }
    }

    /** As if a hardware keyboard were in use: no touch mode, so input focus is shown. */
    private fun keyboardMode() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        compose.waitForIdle()
    }

    /** v0.5 deleteDaySheet cases, on the real sheet from either way in. */
    private fun assertSheetMatches(caseId: String) {
        val spec = kotlinx.serialization.json.Json.parseToJsonElement(
            InstrumentationRegistry.getInstrumentation().context.assets.open("Tokipin-Native-UX-v0.12.json").reader().readText(),
        ).let { it as kotlinx.serialization.json.JsonObject }
        val case = (spec["tests"] as kotlinx.serialization.json.JsonArray).map { it as kotlinx.serialization.json.JsonObject }
            .first { (it["id"] as kotlinx.serialization.json.JsonPrimitive).content == caseId }
        val e = case["expected"] as kotlinx.serialization.json.JsonObject
        val title = (e["title"] as kotlinx.serialization.json.JsonPrimitive).content
        compose.waitUntil(3_000) { exists("deleteDay") }
        assertTrue("title $title", existsText(title))
        val density = context.resources.displayMetrics.density
        fun height(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.height / density
        assertTrue("delete ≥ 52", height("deleteDay") >= 51.5f)
        assertTrue("cancel ≥ 48", height("cancelDayDelete") >= 47.5f)
        assertFalse("no ×", compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("닫기") and
            androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.isDialog())).fetchSemanticsNodes().isNotEmpty())
        // Input focus exists with a keyboard (not in touch mode): a stray Enter lands on 취소.
        compose.waitUntil(3_000) { compose.onNodeWithTag("cancelDayDelete").fetchSemanticsNode().config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Focused) == true }
    }

    @Test fun theSheetFollowsTheSharedCaseFromTheDayMenu() {
        launch()
        openDay()
        keyboardMode()
        compose.onNodeWithTag("dayMore").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        assertSheetMatches("deleteDaySheet.fromDayMore")
    }

    @Test fun theSheetFollowsTheSharedCaseFromARecordedDaysCard() {
        scenario?.close()
        dir.resolve("records.json").writeText("""{"version":1,"days":[{"date":"2017-05-14","updatedAt":"2017-05-14T10:00:00Z","items":[${item("word", "봄", "z")}]}]}""")
        launch()
        scenario!!.onActivity { it.vm.changeLevel(Level.RECORDS) }
        // 기록한 날 opens on this month (v0.7): go to May 2017 first.
        scenario!!.onActivity { it.vm.recorded { tap(java.time.YearMonth.of(2017, 5)) } }
        compose.waitUntil(3_000) { exists("card_2017-05-14") }
        keyboardMode()
        compose.onNodeWithTag("card_2017-05-14").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnLongClick)
        assertSheetMatches("deleteDaySheet.fromRecordedDayLongPress")
    }

    @Test fun deleteFromTheDayRemovesItOnScreenAndOnDisk() {
        launch()
        openDay()
        assertTrue(existsText("살구잼"))
        deleteFromDayMenu()
        compose.waitUntil(3_000) { !existsText("살구잼") }
        assertTrue(existsText("이날 기록 3개를 삭제했어요."))
        assertFalse("the ⋯ of an empty day", exists("dayMore"))
        compose.waitUntil(3_000) { saved().itemsOn(day).isEmpty() }
        assertEquals(listOf("오르막길"), saved().itemsOn(day.minusDays(1)).map { it.value })
        // A new launch reads the file: still deleted.
        launch()
        scenario!!.onActivity { assertTrue(it.vm.journal.itemsOn(day).isEmpty()) }
    }

    @Test fun cancelKeepsEverything() {
        launch()
        openDay()
        compose.onNodeWithTag("dayMore").performClick()
        compose.waitUntil(3_000) { exists("cancelDayDelete") }
        compose.onNodeWithTag("cancelDayDelete").performClick()
        compose.waitUntil(3_000) { !exists("deleteDay") }
        assertTrue(existsText("살구잼"))
        assertEquals(3, saved().itemsOn(day).size)
    }

    @Test fun undoPutsTheDayBackInItsOrder() {
        launch()
        openDay()
        deleteFromDayMenu()
        compose.onNodeWithTag("undoAction").performClick()
        compose.waitUntil(3_000) { existsText("살구잼") }
        compose.waitUntil(3_000) { saved().itemsOn(day).size == 3 }
        assertEquals(listOf("a", "b", "c"), saved().itemsOn(day).map { it.id })
        assertFalse(exists("undoAction"))
    }

    @Test fun deleteFromARecordedDaysCard() {
        launch()
        scenario!!.onActivity { it.vm.changeLevel(Level.RECORDS) }
        compose.waitUntil(3_000) { exists("card_$day") }
        compose.onNodeWithTag("card_$day").performTouchInput { longClick() }
        compose.waitUntil(3_000) { exists("deleteDay") }
        compose.onNodeWithTag("deleteDay").performClick()
        compose.waitUntil(3_000) { !exists("card_$day") }
        compose.waitUntil(3_000) { saved().itemsOn(day).isEmpty() }
        assertTrue(exists("card_${day.minusDays(1)}"))
    }

    @Test fun aKeptDraftNeverBringsDeletedRecordsBack() {
        // The QA path: pencil, type something, back (the draft is kept with the saved fragments).
        launch()
        openDay()
        compose.onNodeWithTag("editDay").performClick()
        compose.waitUntil(3_000) { exists("editorTopBar") }
        compose.onNode(hasSetTextAction()).performTextInput("오후")
        scenario!!.onActivity { it.vm.leaveEditor() }
        compose.waitUntil(3_000) { exists("dayMore") }
        scenario!!.onActivity { assertEquals(3, it.vm.keptDraftFor(day)!!.items.size) }

        deleteFromDayMenu()
        scenario!!.onActivity {
            val kept = it.vm.keptDraftFor(day)!!
            assertTrue(kept.items.isEmpty())
            assertEquals("오후", kept.raw)
        }
        // The editor opens with only what was being typed; saving adds just that.
        compose.onNodeWithTag("addRecord").performClick()
        compose.waitUntil(3_000) { exists("editorTopBar") }
        assertFalse(existsText("살구잼"))
        assertFalse(existsText("연남동"))
        compose.onNodeWithTag("editorSave").performClick()
        compose.waitUntil(3_000) { exists("level_DAILY") }
        compose.waitUntil(3_000) { saved().itemsOn(day).map { it.value } == listOf("오후") }
        assertFalse(existsText("살구잼"))
    }

    @Test fun anEditorOpenedWhileTheDeleteIsWrittenLosesTheDeletedRecords() {
        launch()
        openDay()
        // Same main-thread turn: the editor's draft is made before the file write has finished.
        scenario!!.onActivity {
            it.vm.deleteDay(day)
            it.vm.openEditor(day)
            assertEquals("made from the records still in memory", 3, it.vm.draft!!.items.size)
        }
        compose.waitUntil(3_000) { saved().itemsOn(day).isEmpty() }
        compose.waitUntil(3_000) { exists("editorTopBar") }
        compose.waitUntil(3_000) { !existsText("살구잼") }
        scenario!!.onActivity { assertTrue(it.vm.draft!!.items.isEmpty()) }
        compose.onNode(hasSetTextAction()).performTextInput("오후")
        compose.onNodeWithTag("editorSave").performClick()
        compose.waitUntil(3_000) { saved().itemsOn(day).map { e -> e.value } == listOf("오후") }
    }

    @Test fun aDraftOfOnlyTheSavedFragmentsGoesWithTheDay() {
        dir.resolve("draft.json").writeText(
            """{"active":null,"drafts":[{"date":"2026-11-25","items":[${item("word", "살구잼", "a")},${item("place", "연남동", "b")},${item("time", "16:20", "c")}],"kind":"word","raw":"","changed":true}]}""",
        )
        launch()
        openDay()
        deleteFromDayMenu()
        scenario!!.onActivity { assertNull(it.vm.keptDraftFor(day)) }
        compose.onNodeWithTag("addRecord").performClick()
        compose.waitUntil(3_000) { exists("editorTopBar") }
        assertFalse(existsText("살구잼"))
    }

    @Test fun undoAlsoBringsBackTheKeptDraft() {
        dir.resolve("draft.json").writeText(
            """{"active":null,"drafts":[{"date":"2026-11-25","items":[${item("word", "살구잼", "a")},${item("place", "연남동", "b")},${item("time", "16:20", "c")},${item("emoji", "🍊", "n")}],"kind":"word","raw":"","changed":true}]}""",
        )
        launch()
        openDay()
        deleteFromDayMenu()
        scenario!!.onActivity { assertEquals(listOf("n"), it.vm.keptDraftFor(day)!!.items.map { e -> e.id }) }
        compose.onNodeWithTag("undoAction").performClick()
        compose.waitUntil(3_000) { existsText("살구잼") }
        scenario!!.onActivity { assertEquals(listOf("a", "b", "c", "n"), it.vm.keptDraftFor(day)!!.items.map { e -> e.id }) }
    }
}
