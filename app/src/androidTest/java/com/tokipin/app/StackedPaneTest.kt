package com.tokipin.app

import android.content.Context
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.window.layout.FoldingFeature as Fold
import androidx.window.layout.WindowLayoutInfo
import androidx.window.testing.layout.FoldingFeature
import androidx.window.testing.layout.WindowLayoutInfoPublisherRule
import org.junit.After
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
 * UX v0.4 §3, stacked layout (a horizontal separating fold, e.g. tabletop): the editor opens in the
 * day pane above the fold and the keyboard covers the calendar pane below. The upper pane must not
 * pad itself for the keyboard (or the navigation bar): its tool row stays just above the fold.
 * The fold is published with WindowLayoutInfoPublisherRule, so any wide enough emulator works.
 */
@RunWith(AndroidJUnit4::class)
class StackedPaneTest {
    private val publisher = WindowLayoutInfoPublisherRule()
    private val compose = createEmptyComposeRule()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(publisher).around(compose)
    private var scenario: ActivityScenario<MainActivity>? = null
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before fun launch() {
        com.tokipin.app.rules.AppClock.override = LocalDate.of(2026, 11, 27)
        File(context.filesDir, "tokipin").apply { deleteRecursively(); mkdirs() }.resolve("records.json").writeText(
            """{"version":1,"days":[{"date":"2026-11-25","updatedAt":"2026-11-25T10:00:00Z","items":[{"id":"f","kind":"word","value":"살구잼"}]}]}""",
        )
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

    private fun imeVisible(): Boolean {
        var visible = false
        scenario!!.onActivity { visible = ViewCompat.getRootWindowInsets(it.window.decorView)?.isVisible(WindowInsetsCompat.Type.ime()) == true }
        return visible
    }

    @Test fun theUpperPaneEditorStaysAboveTheFoldWithTheKeyboardUp() {
        var foldTopPx = 0f
        var density = 1f
        scenario!!.onActivity { activity ->
            density = activity.resources.displayMetrics.density
            val bounds = activity.window.decorView
            val center = bounds.height / 2
            val fold = FoldingFeature(activity = activity, center = center, size = 0, state = Fold.State.HALF_OPENED, orientation = Fold.Orientation.HORIZONTAL)
            assumeTrue("window too short for two stacked panes", bounds.height / 2 / density >= 300)
            foldTopPx = center.toFloat()
            publisher.overrideWindowLayoutInfo(WindowLayoutInfo(listOf(fold)))
        }
        compose.waitUntil(5_000) { exists("dayPane") && exists("calendarPane") }
        scenario!!.onActivity { it.vm.openDay(LocalDate.of(2026, 11, 27)) }
        compose.waitUntil(3_000) { compose.onAllNodes(hasTestTag("addRecord") and hasAnyAncestor(hasTestTag("dayPane"))).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasTestTag("addRecord") and hasAnyAncestor(hasTestTag("dayPane"))).performClick()
        compose.waitUntil(5_000) { imeVisible() }
        Thread.sleep(800)
        compose.waitForIdle()
        val tool = compose.onNode(hasContentDescription("시간") and hasAnyAncestor(hasTestTag("dayPane"))).fetchSemanticsNode().boundsInWindow
        val gapDp = (foldTopPx - tool.bottom) / density
        // Above the fold, and not lifted by the keyboard's height (which would be hundreds of dp).
        assertTrue("tool row ends ${gapDp}dp above the fold", tool.bottom <= foldTopPx + 1 && gapDp < 80)
    }
}
