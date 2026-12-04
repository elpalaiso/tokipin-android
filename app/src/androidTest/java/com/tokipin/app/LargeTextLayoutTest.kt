package com.tokipin.app

import android.content.Context
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tokipin.app.data.EntryKind
import com.tokipin.app.rules.Level
import org.junit.After
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/**
 * Automatic screen check for large text (tokipin `native-spec/proposals/responsive-layout.md`,
 * stage 2): every main screen at window widths 300 · 320 · 360dp × system font scales 1.0 · 1.3 ·
 * 2.0, in Korean, and the long and the tall scripts (German, Thai) at the narrow widths. Each screen
 * goes through [LayoutAudit] (cut text, overlaps); a screenshot of each lands in
 * `/data/local/tmp/layout-audit/<language>-<width>-<scale>/` for a person to look at.
 *
 * The width comes from `wm density`, the text size from `font_scale`; both are put back afterwards.
 * It is slow (a launch per combination), so run it with the device tests after a larger change.
 */
@RunWith(AndroidJUnit4::class)
class LargeTextLayoutTest {
    @get:Rule val compose = createEmptyComposeRule()
    private var scenario: ActivityScenario<MainActivity>? = null
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val ui get() = InstrumentationRegistry.getInstrumentation().uiAutomation
    private val problems = mutableListOf<String>()

    private fun shell(cmd: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(cmd)).reader().readText().trim()

    private fun item(kind: String, value: String, id: String) = """{"id":"$id","kind":"$kind","value":"$value"}"""

    /** Short and long fragments, every kind, a day with many fragments, and months either side. */
    private val records = """
        {"version":1,"days":[
          {"date":"2026-10-03","updatedAt":"2026-10-03T10:00:00Z","items":[${item("word", "가을", "a1")}]},
          {"date":"2026-11-02","updatedAt":"2026-11-02T10:00:00Z","items":[${item("word", "단풍", "b1")},${item("emoji", "🍁", "b2")}]},
          {"date":"2026-11-14","updatedAt":"2026-11-14T10:00:00Z","items":[
            ${item("word", "아주오래기억하고싶은긴하루의기록", "c1")},${item("place", "서울특별시 마포구 연남동 골목 끝 작은 책방", "c2")},
            ${item("time", "16:20", "c3")},${item("word", "Donaudampfschifffahrtsgesellschaft", "c4")},${item("emoji", "🌿", "c5")}]},
          {"date":"2026-11-25","updatedAt":"2026-11-25T10:00:00Z","items":[${item("word", "살구잼", "d1")},${item("place", "연남동", "d2")}]},
          {"date":"2026-11-26","updatedAt":"2026-11-26T10:00:00Z","items":[${item("word", "귤", "e1")},${item("time", "09:05", "e2")}]}
        ]}
    """.trimIndent()
    private val today = LocalDate.of(2026, 11, 26)
    private val busyDay = LocalDate.of(2026, 11, 14)

    @After fun restore() {
        scenario?.close()
        shell("wm density reset")
        shell("settings put system font_scale 1.0")
        TestLocale.set("ko")
    }

    @Test fun koreanAtEveryWidthAndScale() = audit("ko", listOf(300, 320, 360), listOf(1.0f, 1.3f, 2.0f))

    @Test fun germanAtNarrowWidths() = audit("de", listOf(300, 320), listOf(1.3f, 2.0f))

    @Test fun thaiAtNarrowWidth() = audit("th", listOf(320), listOf(1.3f, 2.0f))

    private fun audit(language: String, widths: List<Int>, scales: List<Float>) {
        val physical = Regex("(\\d+)x(\\d+)").find(shell("wm size").lines().last())!!.groupValues
        val physicalWidth = minOf(physical[1].toInt(), physical[2].toInt())
        for (width in widths) for (scale in scales) {
            val config = "$language-$width-$scale"
            shell("wm density ${(physicalWidth * 160f / width).toInt()}")
            shell("settings put system font_scale $scale")
            Thread.sleep(600)
            launch(language)
            visitScreens(config)
            scenario?.close()
            scenario = null
        }
        if (problems.isNotEmpty()) fail("Layout problems (${problems.size}):\n" + problems.joinToString("\n"))
    }

    private fun launch(language: String) {
        com.tokipin.app.rules.AppClock.override = today
        File(context.filesDir, "tokipin").apply { deleteRecursively(); mkdirs() }.resolve("records.json").writeText(records)
        context.getSharedPreferences("tokipin.settings", Context.MODE_PRIVATE).edit()
            .putBoolean("launched", true).putBoolean("haptics", false).commit()
        TestLocale.set(language)
        UsageSharing(context).markPresented()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitUntil(8_000) { exists(compose.onNodeWithTag("level_MONTH")) }
    }

    private fun exists(node: SemanticsNodeInteraction) = runCatching { node.fetchSemanticsNode() }.isSuccess

    private fun vm(block: com.tokipin.app.ui.AppViewModel.() -> Unit) {
        scenario!!.onActivity { it.vm.block() }
        compose.waitForIdle()
    }

    private fun visitScreens(config: String) {
        shell("mkdir -p /data/local/tmp/layout-audit/$config")
        check(config, "month")
        clickPlaced("viewMenu")
        check(config, "view-menu")
        Thread.sleep(300)
        shell("input keyevent 4"); compose.waitForIdle()
        vm { changeLevel(Level.YEAR) }
        check(config, "year")
        vm { startOnRecordedDaysForTest() }
        vm { recorded { tap(java.time.YearMonth.from(busyDay)) } }
        check(config, "records")
        vm { openDay(busyDay) }
        check(config, "day")
        clickPlaced("dayMore")
        Thread.sleep(400)
        check(config, "delete-sheet")
        compose.onNodeWithTag("cancelDayDelete").performClick(); compose.waitForIdle()
        Thread.sleep(400)
        vm { openEditor(busyDay, focus = false) }
        check(config, "editor")
        vm { beginSelection() }
        check(config, "editor-selection")
        vm { endSelection(); setKind(EntryKind.TIME) }
        Thread.sleep(300)
        check(config, "editor-time")
        vm { leaveEditor() }
        vm { openSearch() }
        vm { updateSearch("연남") }
        check(config, "search")
        vm { updateSearch("없는말") }
        check(config, "search-none")
        vm { closeSearch() }
        vm { openSettings() }
        Thread.sleep(400)
        check(config, "settings")
    }

    /** A bar measured twice (one line, then tighter) keeps an unplaced copy in the tree; click the shown one. */
    private fun clickPlaced(tag: String) {
        val nodes = compose.onAllNodes(hasTestTag(tag))
        val i = nodes.fetchSemanticsNodes().indexOfFirst { it.layoutInfo.isPlaced }
        nodes[i].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    private fun check(config: String, screen: String) {
        compose.waitForIdle()
        val roots = compose.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes()
        var density = 1f
        scenario!!.onActivity { density = it.resources.displayMetrics.density }
        val found = LayoutAudit.check(roots, density)
        found.forEach { problems += "$config $screen: $it"; Log.w("LayoutAudit", "$config $screen: $it") }
        shell("screencap -p /data/local/tmp/layout-audit/$config/$screen.png")
    }
}
