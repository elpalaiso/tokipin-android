package com.tokipin.app

import android.content.Context
import android.view.KeyEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.window.layout.FoldingFeature as Fold
import androidx.window.layout.WindowLayoutInfo
import androidx.window.testing.layout.FoldingFeature
import androidx.window.testing.layout.WindowLayoutInfoPublisherRule
import com.tokipin.app.rules.Level
import com.tokipin.app.ui.Screen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/**
 * UX v0.4 §6.3 on a two-pane window: hardware-keyboard shortcuts, the right-click menu, Ctrl+wheel
 * level changes, and bottom sheets that stay on one side of a separating fold.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class Step3DeviceTest {
    private val publisher = WindowLayoutInfoPublisherRule()
    private val compose = createEmptyComposeRule()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(publisher).around(compose)
    private var scenario: ActivityScenario<MainActivity>? = null
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before fun launch() {
        com.tokipin.app.rules.AppClock.override = LocalDate.of(2026, 11, 27)
        File(context.filesDir, "tokipin").apply { deleteRecursively(); mkdirs() }.resolve("records.json").writeText(
            """{"version":1,"days":[
              {"date":"2026-11-12","updatedAt":"2026-11-12T10:00:00Z","items":[{"id":"a","kind":"word","value":"단풍"}]},
              {"date":"2026-11-25","updatedAt":"2026-11-25T10:00:00Z","items":[{"id":"f","kind":"word","value":"살구잼"}]}
            ]}""",
        )
        context.getSharedPreferences("tokipin.settings", Context.MODE_PRIVATE).edit().putBoolean("launched", true).commit()
        TestLocale.set("ko")
        UsageSharing(context).markPresented()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitUntil(5_000) { exists("level_MONTH") }
        scenario!!.onActivity { it.vm.startOnRecordedDaysForTest() } // v0.7 opens on the month
        compose.waitUntil(5_000) { exists("level_RECORDS") }
        assumeTrue("needs a two-pane window", exists("calendarPane"))
    }

    @After fun close() {
        scenario?.close()
        com.tokipin.app.rules.AppClock.override = null
    }

    private fun exists(tag: String) = compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    private fun vm(block: (com.tokipin.app.ui.AppViewModel) -> Unit) = scenario!!.onActivity { block(it.vm) }

    private fun key(code: Int, ctrl: Boolean = false, shift: Boolean = false) {
        val meta = (if (ctrl) KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON else 0) or (if (shift) KeyEvent.META_SHIFT_ON else 0)
        scenario!!.onActivity {
            it.dispatchKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, code, 0, meta))
            it.dispatchKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_UP, code, 0, meta))
        }
        compose.waitForIdle()
    }

    @Test fun shortcutsOpenSearchChangeViewsMoveDaysAndClose() {
        key(KeyEvent.KEYCODE_F, ctrl = true)
        vm { assertEquals(Screen.Search, it.screen) }
        key(KeyEvent.KEYCODE_ESCAPE)
        vm { assertEquals(Screen.Browse, it.screen) }
        key(KeyEvent.KEYCODE_2, ctrl = true)
        vm { assertEquals(Level.MONTH, it.calendarLevel) }
        key(KeyEvent.KEYCODE_1, ctrl = true)
        vm { assertEquals(Level.YEAR, it.calendarLevel) }
        key(KeyEvent.KEYCODE_ESCAPE) // the year view: nothing above, the app stays
        vm { assertEquals(Level.YEAR, it.calendarLevel) }
        vm { it.openDay(LocalDate.of(2026, 11, 12)) }
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        vm { assertEquals(LocalDate.of(2026, 11, 13), it.selectedDate) }
        key(KeyEvent.KEYCODE_DPAD_LEFT, shift = true)
        vm { assertEquals(LocalDate.of(2026, 11, 6), it.selectedDate) }
        key(KeyEvent.KEYCODE_T, ctrl = true)
        vm { assertEquals(LocalDate.of(2026, 11, 27), it.selectedDate) }
        key(KeyEvent.KEYCODE_COMMA, ctrl = true)
        vm { assertTrue(it.settingsOpen) }
    }

    @Test fun ctrlNWritesAndCtrlEnterSaves() {
        // Two panes: like "+", Ctrl+N opens the date the day pane shows.
        vm { it.openDay(LocalDate.of(2026, 11, 27)) }
        key(KeyEvent.KEYCODE_N, ctrl = true)
        vm { assertEquals(Screen.Editor, it.screen); assertEquals("2026-11-27", it.draft?.date) }
        compose.onNode(hasSetTextAction()).performTextInput("새벽")
        key(KeyEvent.KEYCODE_ENTER, ctrl = true)
        compose.waitUntil(3_000) { var s: Screen? = null; vm { s = it.screen }; s == Screen.Browse }
        vm { assertEquals(listOf("새벽"), it.journal.itemsOn(LocalDate.of(2026, 11, 27)).map { e -> e.value }) }
        key(KeyEvent.KEYCODE_N, ctrl = true)
        key(KeyEvent.KEYCODE_ESCAPE)
        vm { assertEquals(Screen.Browse, it.screen) }
    }

    @Test fun rightClickOnADateOffersOpenEditAndDelete() {
        vm { it.changeLevel(Level.MONTH) }
        compose.waitUntil(3_000) { exists("day_2026-11-25") }
        compose.onNode(hasTestTag("day_2026-11-25") and hasAnyAncestor(hasTestTag("calendarPane"))).performMouseInput { rightClick(center) }
        compose.waitUntil(3_000) { exists("contextOpen") }
        assertTrue(exists("contextEdit") && exists("contextDelete"))
        compose.onNodeWithTag("contextOpen").performClick()
        vm { assertEquals(LocalDate.of(2026, 11, 25), it.selectedDate) }
    }

    @Test fun ctrlWheelChangesTheCalendarLevelOneStepPerGesture() {
        vm { it.changeLevel(Level.YEAR) }
        compose.waitUntil(3_000) { compose.onAllNodes(hasTestTag("level_YEAR") and hasAnyAncestor(hasTestTag("calendarPane"))).fetchSemanticsNodes().isNotEmpty() }
        val box = compose.onNode(hasTestTag("level_YEAR") and hasAnyAncestor(hasTestTag("calendarPane"))).fetchSemanticsNode().boundsInWindow
        // Two wheel notches away from the user with Ctrl held, from a real mouse source.
        scenario!!.onActivity { activity ->
            repeat(2) { i ->
                val props = arrayOf(android.view.MotionEvent.PointerProperties().apply { id = 0; toolType = android.view.MotionEvent.TOOL_TYPE_MOUSE })
                val coords = arrayOf(android.view.MotionEvent.PointerCoords().apply { x = box.center.x; y = box.center.y; setAxisValue(android.view.MotionEvent.AXIS_VSCROLL, 1f) })
                val t = android.os.SystemClock.uptimeMillis() + i * 30
                val e = android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_SCROLL, 1, props, coords,
                    KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON, 0, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_MOUSE, 0)
                activity.window.decorView.dispatchGenericMotionEvent(e)
                e.recycle()
            }
        }
        compose.waitForIdle()
        vm { assertEquals("one level per wheel gesture", Level.MONTH, it.calendarLevel) }
    }

    @Test fun sheetsStayOnOneSideOfABookFold() {
        var foldX = 0f
        scenario!!.onActivity { activity ->
            val center = activity.window.decorView.width / 2
            foldX = center.toFloat()
            publisher.overrideWindowLayoutInfo(WindowLayoutInfo(listOf(
                FoldingFeature(activity = activity, center = center, size = 0, state = Fold.State.HALF_OPENED, orientation = Fold.Orientation.VERTICAL),
            )))
        }
        compose.waitForIdle()
        vm { it.openSettings() }
        compose.waitUntil(3_000) { exists("feedbackRow") }
        val settings = compose.onNodeWithTag("feedbackRow").fetchSemanticsNode().boundsInWindow
        assertTrue("settings sheet left of the fold: $settings / $foldX", settings.right <= foldX + 1)
        vm { it.closeSettings() }
        vm { it.openDay(LocalDate.of(2026, 11, 25)) }
        compose.waitForIdle()
        compose.onNode(hasTestTag("dayPane")).performMouseInput { rightClick(Offset(center.x, center.y)) }
        compose.waitUntil(3_000) { exists("contextDelete") }
        compose.onNodeWithTag("contextDelete").performClick()
        compose.waitUntil(3_000) { exists("deleteDay") }
        val dayMenu = compose.onNodeWithTag("deleteDay").fetchSemanticsNode().boundsInWindow
        assertTrue("day menu right of the fold: $dayMenu / $foldX", dayMenu.left >= foldX - 1)
    }
}
