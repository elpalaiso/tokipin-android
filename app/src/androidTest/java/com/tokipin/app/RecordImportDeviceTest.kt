package com.tokipin.app

import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tokipin.app.data.JournalStore
import com.tokipin.app.ui.Screen
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class RecordImportDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun pickerPreviewsAndOnlyConfirmationWritesToAnEmptyJournal() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        File(context.filesDir, "tokipin").deleteRecursively()
        context.getSharedPreferences("tokipin.settings", Context.MODE_PRIVATE).edit().putBoolean("launched", true).commit()
        UsageSharing(context).markPresented()
        TestLocale.set("ko")
        val backup = File(context.cacheDir, "import-v1.json")
        backup.writeText("""{"version":1,"days":[{"date":"2026-11-25","updatedAt":"2026-11-25T10:20:00Z","items":[{"id":"abcdef11-1111-1111-1111-111111111111","kind":"word","value":"창가"}]}]}""")
        val monitor = instrumentation.addMonitor(IntentFilter(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            addDataType("*/*")
        },
            Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(backup))), true)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                fun preview() {
                    compose.onNodeWithTag("importRecords").performScrollTo().performClick()
                    compose.waitUntil(8_000) {
                        var ready = false
                        scenario.onActivity { ready = it.vm.importCounts != null }
                        ready
                    }
                }
                compose.waitUntil(8_000) {
                    var ready = false
                    scenario.onActivity { ready = it.vm.screen == Screen.Browse }
                    ready
                }
                scenario.onActivity {
                    it.vm.openEditor(LocalDate.of(2026, 11, 25))
                    it.vm.updateRaw("미완성")
                    it.vm.openSettings()
                }
                preview()
                scenario.onActivity {
                    assertEquals(1, it.vm.importCounts?.drafted)
                    assertEquals(0, it.vm.importCounts?.added)
                    assertEquals("미완성", it.vm.draft?.raw)
                    it.vm.cancelImport()
                    it.vm.updateRaw("")
                }
                preview()
                compose.onNodeWithText("취소").performClick()
                assertTrue(runBlocking { JournalStore(context).loadJournal() }.isEmpty)
                preview()
                // The settings row is also "가져오기" now (Figma 561:7517): press the dialog's button.
                // The settings sheet is a dialog window too, so leave its row out.
                compose.onNode(hasText("가져오기") and hasAnyAncestor(isDialog()) and !androidx.compose.ui.test.hasTestTag("importRecords")).performClick()
                compose.waitUntil(8_000) {
                    var saved = false
                    scenario.onActivity { saved = !it.vm.journal.isEmpty && !it.vm.importWriting }
                    saved
                }
                assertEquals("창가", runBlocking { JournalStore(context).loadJournal() }.days["2026-11-25"]!!.single().value)
                scenario.onActivity { assertEquals("창가", it.vm.draft?.items?.single()?.value) }
                preview()
                compose.onNodeWithText("새로 가져올 조각이 없어요.").assertExists()
                assertEquals(4, monitor.hits)
            }
        } finally {
            instrumentation.removeMonitor(monitor)
            backup.delete()
            TestLocale.set("")
        }
    }
}
