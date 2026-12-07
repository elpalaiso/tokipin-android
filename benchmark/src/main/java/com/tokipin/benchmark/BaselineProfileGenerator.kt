package com.tokipin.benchmark

import android.content.Intent
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Writes the baseline profile (app/src/main/baseline-prof.txt) from the journeys people use most:
 * start, every view, scrolling the calendars, paging 기록한 날, search and the editor. Needs a
 * rooted emulator (google_apis image) or API 33+:
 *   ./gradlew :benchmark:connectedBenchmarkAndroidTest \
 *     -Pandroid.testInstrumentationRunnerArguments.class=com.tokipin.benchmark.BaselineProfileGenerator
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule val rule = BaselineProfileRule()

    @Test fun generate() = rule.collect(packageName = "com.tokipin.app", includeInStartupProfile = true) {
        // The steps find menu items by their Korean labels, whatever the emulator language.
        device.executeShellCommand("cmd locale set-app-locales com.tokipin.app --locales ko")
        pressHome()
        startActivityAndWait(Intent().setClassName(packageName, "$packageName.MainActivity").putExtra("tokipin.seed", "large"))
        device.wait(Until.hasObject(By.res(LAUNCH_LEVEL)), 30_000)
        device.wait(Until.findObject(By.res("usageLater")), 1_000)?.click()
        device.waitForIdle()

        device.findObject(By.res("recordsBody"))?.let { body ->
            body.setGestureMargin(device.displayWidth / 10)
            repeat(3) { body.swipe(Direction.RIGHT, 0.6f, 1800); device.waitForIdle() }
        }
        device.findObject(By.res("monthRail"))?.fling(Direction.RIGHT)
        device.waitForIdle()

        for (level in listOf("MONTH", "YEAR", "DAILY", "RECORDS")) {
            device.findObject(By.desc("탐색 보기"))?.click()
            device.wait(Until.hasObject(By.text(MENU_LABELS.getValue(level))), 5_000)
            device.findObject(By.text(MENU_LABELS.getValue(level)))?.click()
            device.wait(Until.hasObject(By.res("level_$level")), 10_000)
            device.waitForIdle()
            device.findObject(By.res("calendarList"))?.let { list ->
                list.setGestureMargin(device.displayWidth / 5)
                repeat(2) { list.fling(Direction.UP); device.waitForIdle() }
                list.fling(Direction.DOWN); device.waitForIdle()
            }
            if (level == "DAILY") {
                // Today may have no records: step back to a day that has some, then open the editor.
                repeat(14) {
                    if (device.hasObject(By.res("editDay"))) return@repeat
                    device.findObject(By.res("dayBody"))?.let { b -> b.setGestureMargin(device.displayWidth / 10); b.swipe(Direction.RIGHT, 0.6f, 1800) }
                    device.waitForIdle()
                }
                device.findObject(By.res("editDay"))?.click()
                device.wait(Until.hasObject(By.res("editorList")), 5_000)
                val rows = device.findObjects(By.res(java.util.regex.Pattern.compile("editRow_.*")))
                if (rows.size > 1) rows.first().drag(rows.last().visibleCenter, 1500)
                device.waitForIdle()
                device.pressBack()
                device.waitForIdle()
                // 이야기: the day's story (or the line to write one), a few characters, back as a draft.
                device.findObject(By.res(java.util.regex.Pattern.compile("(dayStory|writeStory)_.*")))?.let { row ->
                    row.click()
                    device.wait(Until.hasObject(By.res("storyField")), 5_000)
                    device.findObject(By.res("storyField"))?.let { f -> f.text = (f.text ?: "") + " 산책" }
                    device.waitForIdle()
                    // The first back may only close the keyboard.
                    repeat(2) { if (device.hasObject(By.res("storyField"))) { device.pressBack(); device.waitForIdle() } }
                }
            }
        }

        // Settings, where the colour themes are chosen.
        device.findObject(By.res("openSettings"))?.click()
        device.waitForIdle()
        device.pressBack()
        device.waitForIdle()

        device.findObject(By.desc("기록 검색"))?.click()
        device.wait(Until.hasObject(By.res("searchField")), 5_000)
        device.findObject(By.res("searchField"))?.let { f -> f.text = "산책"; device.waitForIdle(); f.text = "공원" }
        device.waitForIdle()
        device.pressBack()
    }
}
