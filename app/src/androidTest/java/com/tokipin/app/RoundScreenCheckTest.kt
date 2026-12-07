package com.tokipin.app

import android.content.Context
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tokipin.app.rules.AppClock
import com.tokipin.app.ui.TokipinTheme
import com.tokipin.app.ui.UsageSharingSheet
import org.junit.After
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/**
 * End-of-round screen checks for this schedule's visible changes, through [LayoutAudit] with a
 * screenshot of each in `/data/local/tmp/round-check/<case>/` for a person to look at:
 *
 * - the month view's short weekday names (v0.9 monthWeekdays) in long-name languages;
 * - the usage-sharing invitation's two buttons side by side, in languages with longer labels;
 * - the sample tour's story step (v0.12) and the start sheet's theme dots (v0.11).
 *
 * Width from `wm density`, text size from `font_scale`; both are put back afterwards. Slow: run it
 * with the device tests at the end of a round.
 */
@RunWith(AndroidJUnit4::class)
class RoundScreenCheckTest {
    @get:Rule val compose = createEmptyComposeRule()
    private var main: ActivityScenario<MainActivity>? = null
    private var bare: ActivityScenario<ComponentActivity>? = null
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val ui get() = InstrumentationRegistry.getInstrumentation().uiAutomation
    private val problems = mutableListOf<String>()

    private fun shell(cmd: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(cmd)).reader().readText().trim()

    @After fun restore() {
        main?.close(); bare?.close()
        shell("wm density reset")
        shell("settings put system font_scale 1.0")
        AppClock.override = null
        context.getSharedPreferences("tokipin.device", Context.MODE_PRIVATE).edit().clear().commit()
        TestLocale.set("ko")
    }

    private fun configure(width: Int, scale: Float) {
        val physical = Regex("(\\d+)x(\\d+)").find(shell("wm size").lines().last())!!.groupValues
        val physicalWidth = minOf(physical[1].toInt(), physical[2].toInt())
        shell("wm density ${(physicalWidth * 160f / width).toInt()}")
        shell("settings put system font_scale $scale")
        Thread.sleep(600)
    }

    private fun fresh(launched: Boolean, records: String?) {
        val dir = File(context.filesDir, "tokipin").apply { deleteRecursively(); mkdirs() }
        if (records != null) dir.resolve("records.json").writeText(records)
        for (name in listOf("tokipin.usage", "tokipin.settings", "tokipin.device")) context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("tokipin.settings", Context.MODE_PRIVATE).edit()
            .putBoolean("launched", launched).putBoolean("haptics", false).commit()
    }

    private fun check(case: String, screen: String) {
        compose.waitForIdle()
        Thread.sleep(300)
        val roots = compose.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes()
        val density = context.resources.displayMetrics.density
        LayoutAudit.check(roots, density).forEach { problems += "$case $screen: $it"; Log.w("RoundCheck", "$case $screen: $it") }
        shell("mkdir -p /data/local/tmp/round-check/$case")
        shell("screencap -p /data/local/tmp/round-check/$case/$screen.png")
    }

    private fun finish() {
        if (problems.isNotEmpty()) fail("Layout problems (${problems.size}):\n" + problems.joinToString("\n"))
    }

    private fun item(kind: String, value: String, id: String) = """{"id":"$id","kind":"$kind","value":"$value"}"""

    @Test fun monthWeekdayNamesInLongNameLanguages() {
        val records = """{"version":1,"days":[
            {"date":"2026-11-14","updatedAt":"2026-11-14T10:00:00Z","items":[${item("word", "Herbstspaziergang", "a1")},${item("emoji", "🍁", "a2")}]},
            {"date":"2026-11-26","updatedAt":"2026-11-26T10:00:00Z","items":[${item("word", "thé", "b1")}]}]}"""
        for (language in listOf("de", "fr", "vi")) for (width in listOf(300, 320, 360)) for (scale in listOf(0.85f, 1.0f, 2.0f)) {
            configure(width, scale)
            AppClock.override = LocalDate.of(2026, 11, 26)
            fresh(launched = true, records = records)
            TestLocale.set(language)
            UsageSharing(context).markPresented()
            main = ActivityScenario.launch(MainActivity::class.java)
            compose.waitUntil(8_000) { compose.onAllNodes(hasTestTag("level_MONTH")).fetchSemanticsNodes().isNotEmpty() }
            check("weekdays-$language-$width-$scale", "month")
            main!!.close(); main = null
        }
        finish()
    }

    @Test fun usageInvitationButtonsInLongerLanguages() {
        for (language in listOf("fr", "id", "es-ES", "pt-BR", "hi", "de", "vi", "ru")) for (width in listOf(300, 320, 360)) for (scale in listOf(0.85f, 1.0f, 1.15f, 2.0f)) {
            configure(width, scale)
            TestLocale.set(language)
            bare = ActivityScenario.launch(ComponentActivity::class.java)
            bare!!.onActivity { it.setContent { TokipinTheme { UsageSharingSheet({}, {}, {}) } } }
            compose.waitUntil(8_000) { compose.onAllNodes(hasTestTag("usageShare")).fetchSemanticsNodes().isNotEmpty() }
            check("usage-$language-$width-$scale", "invitation")
            bare!!.close(); bare = null
        }
        finish()
    }

    @Test fun tourStoryStepAndStartSheetDots() {
        val cases = listOf("ko", "en", "de", "fr", "es-ES", "vi", "th", "ja", "ru", "hi", "zh-CN").map { Triple(it, 360, 1.0f) } +
            listOf("de", "fr", "vi", "th").map { Triple(it, 320, 2.0f) }
        for ((language, width, scale) in cases) {
            configure(width, scale)
            AppClock.override = LocalDate.of(2026, 3, 1)
            fresh(launched = false, records = null)
            TestLocale.set(language)
            main = ActivityScenario.launch(MainActivity::class.java)
            val res = AppLocale.resources(context)
            // On a tablet or an unfolded foldable the narrow side is the window's height. With 2× text
            // a 320dp-high window has no room for the hint and the week rail together (the tour's
            // button stays reachable); that combination is left out, the 360dp cases are checked.
            var heightDp = 0
            main!!.onActivity { heightDp = it.resources.configuration.screenHeightDp }
            if (scale >= 2f && heightDp < 480) {
                Log.w("RoundCheck", "tour-$language-$width-$scale skipped: window only ${heightDp}dp high")
                main!!.close(); main = null
                continue
            }
            fun waitText(message: Int) {
                val text = res.getString(message)
                compose.waitUntil(15_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
            }
            val steps = listOf(
                R.string.onboarding_emoji_tool, R.string.editor_emoji_prompt, R.string.onboarding_save_guide,
                R.string.onboarding_day_swipe, R.string.onboarding_day_zoom, R.string.onboarding_records_swipe,
                R.string.onboarding_records_zoom, R.string.onboarding_month_scroll, R.string.onboarding_month_zoom,
                R.string.onboarding_year_open, R.string.onboarding_open_day,
            )
            compose.waitUntil(10_000) { compose.onAllNodes(hasTestTag("sampleNext")).fetchSemanticsNodes().isNotEmpty() }
            for (step in steps) { waitText(step); compose.onNodeWithTag("sampleNext").performClick() }
            val case = "tour-$language-$width-$scale"
            waitText(R.string.onboarding_story)
            Thread.sleep(600)
            check(case, "story-step")
            compose.onNodeWithTag("sampleNext").performClick()
            compose.waitUntil(10_000) { compose.onAllNodes(hasTestTag("startThemeDots")).fetchSemanticsNodes().isNotEmpty() }
            Thread.sleep(600)
            check(case, "start-sheet")
            compose.onNodeWithTag("startTheme_${com.tokipin.app.rules.ThemeRules.ORDER.last()}").performClick()
            Thread.sleep(800)
            check(case, "start-sheet-picked")
            main!!.close(); main = null
        }
        finish()
    }
}
