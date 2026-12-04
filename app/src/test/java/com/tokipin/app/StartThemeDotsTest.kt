package com.tokipin.app

import com.tokipin.app.rules.Chrome
import com.tokipin.app.rules.ThemeRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Themes proposal "처음 시작할 때": the colour dots on '내 기록 시작' (Figma 740:685). */
class StartThemeDotsTest {
    @Test fun dotsAreAtLeastATouchTargetAndTheRingClearsItsNeighbours() {
        assertEquals(48f, ThemeRules.START_DOT)
        assertTrue(ThemeRules.START_RING >= 48f)
        // The ring is drawn outside the dot and still leaves a gap before the next dot's ring.
        assertTrue(ThemeRules.START_RING > ThemeRules.START_DOT + 2 * ThemeRules.START_RING_WIDTH)
        assertTrue(ThemeRules.START_DOT_CENTRE_GAP > ThemeRules.START_RING)
        assertTrue(ThemeRules.START_DOT_ACCENT < ThemeRules.START_DOT)
    }

    @Test fun theSheetStillHasNoCloseAndNothingDismissesIt() {
        val chrome = Chrome.sheet(Chrome.Sheet.START_OWN_RECORDS)
        assertFalse(chrome.closeButton)
        assertFalse(chrome.handle)
        assertTrue(chrome.dismiss.isEmpty())
    }
}
