package com.tokipin.app

import com.tokipin.app.rules.LargeText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Large-text stage 3 (calendar-large-text.md): layouts switch by measured width. */
class LargeTextTest {
    @Test fun miniMonthTurnsToDotsOnceTheWidestNumberIsWiderThanItsCell() {
        assertTrue(LargeText.miniMonthDigits(10f, 10f))
        assertFalse(LargeText.miniMonthDigits(10f, 10.1f))
    }

    @Test fun monthCellsShowACountOnceTwoCharactersNoLongerFit() {
        assertTrue(LargeText.monthCellPreviews(37f, 20f))
        assertFalse(LargeText.monthCellPreviews(37f, 38f))
    }

    @Test fun theMonthNumberStopsGrowingWhenItFillsTheCell() {
        assertEquals(1f, LargeText.fitScale(37f, 30f))
        assertEquals(0.755f, LargeText.fitScale(37f, 49f))
        assertEquals(1f, LargeText.fitScale(37f, 0f))
    }

    @Test fun theWeekRailShowsSevenFiveOrThreeDays() {
        val column = LargeText.weekRailColumn(LargeText.weekRailCircle(24f), 12f)
        assertEquals(36f, column) // 34 + 2
        // 300 pane less 12 + 12: 276 holds 7 × 36 at the default size.
        assertEquals(7, LargeText.weekRailDays(276f, column))
        assertEquals(5, LargeText.weekRailDays(276f, 50f))
        assertEquals(3, LargeText.weekRailDays(276f, 60f))
        assertEquals(3, LargeText.weekRailDays(276f, 200f))
        assertEquals(47f, LargeText.weekRailCircle(40.2f))
    }

    @Test fun fiveAndThreeDaysCentreTheSelectedDateAndPageByWhatIsShown() {
        val date = LocalDate.of(2026, 11, 25)
        val week = LocalDate.of(2026, 11, 22)
        assertEquals(week, LargeText.weekRailStart(date, 7, week))
        assertEquals(LocalDate.of(2026, 11, 23), LargeText.weekRailStart(date, 5, week))
        assertEquals(LocalDate.of(2026, 11, 24), LargeText.weekRailStart(date, 3, week))
        assertEquals(LocalDate.of(2026, 12, 2), LargeText.weekRailStep(date, 7, 1))
        assertEquals(LocalDate.of(2026, 11, 20), LargeText.weekRailStep(date, 5, -1))
        assertEquals(LocalDate.of(2026, 11, 28), LargeText.weekRailStep(date, 3, 1))
    }

    @Test fun cardSeparatorAndIconFollowTheFragmentText() {
        assertEquals(1f, LargeText.cardScale(15f))
        assertEquals(2f, LargeText.cardScale(30f))
        assertEquals(1f, LargeText.cardScale(12f))
    }
}
