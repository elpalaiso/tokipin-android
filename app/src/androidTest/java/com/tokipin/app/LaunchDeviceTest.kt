package com.tokipin.app

import android.content.Context
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tokipin.app.data.Draft
import com.tokipin.app.data.DraftsFile
import com.tokipin.app.data.JournalStore
import com.tokipin.app.rules.Level
import com.tokipin.app.ui.Screen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/**
 * Native UX v0.7 on the real app: a cold start opens the month view on today (a kept draft selects
 * its own date under the editor), and 기록한 날 lists a month from the 1st with this month opening
 * at today's nearest card.
 */
@RunWith(AndroidJUnit4::class)
class LaunchDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var scenario: ActivityScenario<MainActivity>? = null
    private val today = LocalDate.of(2026, 12, 19)

    private fun item(id: String, value: String) = """{"id":"$id","kind":"word","value":"$value"}"""

    /** Many cards in December so today's card needs scrolling; one November day. */
    private val records: String = buildString {
        append("""{"version":1,"days":[""")
        append("""{"date":"2026-11-02","updatedAt":"2026-11-02T10:00:00Z","items":[${item("n", "가을")}]}""")
        for (d in listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 20)) {
            val date = "2026-12-%02d".format(d)
            append(""",{"date":"$date","updatedAt":"${date}T10:00:00Z","items":[${item("d$d", "하루 $d 긴 기록 조각")}]}""")
        }
        append("]}")
    }

    private fun launch(drafts: DraftsFile? = null) {
        com.tokipin.app.rules.AppClock.override = today
        File(context.filesDir, "tokipin").apply { deleteRecursively(); mkdirs() }.resolve("records.json").writeText(records)
        drafts?.let { JournalStore(context).writeDrafts(it) }
        context.getSharedPreferences("tokipin.settings", Context.MODE_PRIVATE).edit().putBoolean("launched", true).commit()
        TestLocale.set("ko")
        UsageSharing(context).markPresented()
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After fun close() {
        scenario?.close()
        com.tokipin.app.rules.AppClock.override = null
    }

    private fun exists(tag: String) = compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    private fun box(tag: String) = compose.onNode(hasTestTag(tag)).fetchSemanticsNode().boundsInRoot

    @Test fun coldStartOpensTheMonthOnToday() {
        launch()
        compose.waitUntil(5_000) { exists("level_MONTH") }
        scenario!!.onActivity {
            assertEquals(Level.MONTH, if (it.vm.twoPane) it.vm.calendarLevel else it.vm.level)
            assertEquals(today, it.vm.selectedDate)
            assertEquals(java.time.YearMonth.of(2026, 12), it.vm.visibleMonth)
        }
        compose.waitUntil(3_000) { exists("day_$today") }
    }

    @Test fun recordedDaysReadFromTheFirstAndOpenNearToday() {
        launch()
        compose.waitUntil(5_000) { exists("level_MONTH") }
        scenario!!.onActivity { it.vm.changeLevel(Level.RECORDS) }
        compose.waitUntil(5_000) { exists("monthPage_2026-12") }
        // No card on the 19th: the nearest is the 20th (one day away; the 15th is four).
        compose.waitUntil(3_000) { exists("card_2026-12-20") }
        compose.waitForIdle()
        // Ascending: the 15th comes first, above the 20th or before it in the same bento row.
        if (exists("card_2026-12-15")) {
            val a = box("card_2026-12-15"); val b = box("card_2026-12-20")
            assertTrue("the 15th comes before the 20th ($a, $b)", a.top < b.top - 1f || (kotlin.math.abs(a.top - b.top) <= 1f && a.left < b.left))
        }
        // Swipe back to November and forth: an earlier month starts from its top.
        scenario!!.onActivity { it.vm.recorded { tap(java.time.YearMonth.of(2026, 11)) } }
        compose.waitUntil(3_000) { exists("card_2026-11-02") }
        scenario!!.onActivity { it.vm.recorded { tap(java.time.YearMonth.of(2026, 12)) } }
        compose.waitUntil(3_000) { exists("card_2026-12-20") }
    }

    @Test fun aKeptDraftSelectsItsDateUnderTheEditor() {
        val draft = Draft(date = "2026-11-30", raw = "unsent")
        launch(DraftsFile(draft.date, listOf(draft)))
        compose.waitUntil(8_000) {
            var ready = false
            scenario!!.onActivity { ready = it.vm.screen == Screen.Editor }
            ready
        }
        scenario!!.onActivity {
            assertEquals(LocalDate.of(2026, 11, 30), it.vm.selectedDate)
            assertEquals(java.time.YearMonth.of(2026, 11), it.vm.visibleMonth)
            it.vm.leaveEditor()
        }
        compose.waitUntil(5_000) { exists("level_MONTH") }
    }
}
