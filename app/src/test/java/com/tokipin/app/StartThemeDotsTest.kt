package com.tokipin.app

import com.tokipin.app.rules.Chrome
import com.tokipin.app.rules.ThemeRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Themes proposal "처음 시작할 때": the colour dots on '내 기록 시작' (Figma 740:685). */
class StartThemeDotsTest {
    @Test fun fourDotsAndTheirRingsFitA300Pane() {
        // Sheet side padding 20 on each side; the outer rings reach 5 beyond the first and last dot.
        val row = 4 * ThemeRules.START_DOT + 3 * ThemeRules.START_DOT_GAP + (ThemeRules.START_RING - ThemeRules.START_DOT)
        assertTrue(row <= 300f - 2 * 20f + (ThemeRules.START_RING - ThemeRules.START_DOT))
        // Neighbouring rings never touch: the ring sits 5 outside a dot and the gap is 16.
        assertTrue(ThemeRules.START_RING - ThemeRules.START_DOT < ThemeRules.START_DOT_GAP)
    }

    @Test fun theSheetStillHasNoCloseAndNothingDismissesIt() {
        val chrome = Chrome.sheet(Chrome.Sheet.START_OWN_RECORDS)
        assertFalse(chrome.closeButton)
        assertFalse(chrome.handle)
        assertTrue(chrome.dismiss.isEmpty())
        assertEquals(listOf(Chrome.Action.THEME_DOTS, Chrome.Action.START), chrome.actions)
    }
}
