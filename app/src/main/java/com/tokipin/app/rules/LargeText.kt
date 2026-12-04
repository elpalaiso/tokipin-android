package com.tokipin.app.rules

import java.time.LocalDate

/**
 * Large-text stage 3 (tokipin `native-spec/proposals/calendar-large-text.md`, decisions 1–5): the
 * calendars switch layout by measured width, never by a named text-size step (decision 6). Every
 * input is a slot size and a measured content size in dp, so the same rule holds on a wide phone
 * at a larger text size and on a narrow pane at a smaller one.
 */
object LargeText {

    /**
     * Year view, Y-C: a mini month shows its day numbers only while the widest one (1–31) fits its
     * cell's width; otherwise the whole month becomes a dot grid. Three columns are kept either way.
     */
    fun miniMonthDigits(cellWidth: Float, widestNumber: Float): Boolean = widestNumber <= cellWidth

    /**
     * Month view, M-A: a cell lists previews while two Hangul characters of the preview text fit
     * inside it; past that it shows only the count of fragments (the day view has them all).
     */
    fun monthCellPreviews(cellInner: Float, twoCharacters: Float): Boolean = twoCharacters <= cellInner

    /** Month view: a cell's inner width, its column less 4. */
    const val MONTH_CELL_INSET = 4f

    /**
     * Month view, M-A: the day number (and the count) grows with the text until the widest one
     * (10–31) fills the cell, then stays there: min(1, inner / measured), to three decimals.
     */
    fun fitScale(inner: Float, measured: Float): Float =
        if (measured <= 0f) 1f else kotlin.math.floor(minOf(1f, inner / measured) * 1000f) / 1000f

    /** Week rail, W-B: the day counts it can show, widest first. */
    val WEEK_RAIL_COUNTS = intArrayOf(7, 5, 3)

    /** Room a week-rail column keeps beside its day circle (or weekday, if wider). */
    const val WEEK_RAIL_GAP = 2f

    /** Week rail: the day circle, 34 at least, else the number's line height (rounded up) + 6. */
    fun weekRailCircle(numberLineHeight: Float): Float = maxOf(34f, kotlin.math.ceil(numberLineHeight) + 6f)

    /** Week rail: one column, the circle or the widest weekday, + [WEEK_RAIL_GAP]. */
    fun weekRailColumn(circle: Float, widestWeekday: Float): Float = maxOf(circle, widestWeekday) + WEEK_RAIL_GAP

    /**
     * Week rail, W-B: the most of 7, 5, 3 days whose columns fit the rail (its side margins
     * excluded); 3 at any size past that.
     */
    fun weekRailDays(railWidth: Float, column: Float): Int =
        WEEK_RAIL_COUNTS.firstOrNull { it * column <= railWidth } ?: WEEK_RAIL_COUNTS.last()

    /**
     * Week rail, W-B: the first day shown. Seven days are the selected date's week (from
     * [weekStart]); five and three put the selected date in the middle.
     */
    fun weekRailStart(date: LocalDate, days: Int, weekStart: LocalDate): LocalDate =
        if (days >= 7) weekStart else date.minusDays(((days - 1) / 2).toLong())

    /**
     * Week rail, W-B: a swipe moves by what is shown: a week (keeping the weekday) at 7, else by
     * [days] days, so the selected date stays in the middle.
     */
    fun weekRailStep(date: LocalDate, days: Int, dir: Int): LocalDate =
        if (days >= 7) date.plusWeeks(dir.toLong()) else date.plusDays(days.toLong() * dir)

    /**
     * Day cards, C-A: the " · " separator (9) and the place / time icon (13) follow the fragment
     * text: [fragmentDp] is the fragment's 15sp in dp at the current text size.
     */
    fun cardScale(fragmentDp: Float): Float = (fragmentDp / 15f).coerceAtLeast(1f)
}
