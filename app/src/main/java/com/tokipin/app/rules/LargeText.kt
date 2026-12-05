package com.tokipin.app.rules

import java.time.LocalDate

/**
 * Large-text stage 3 (tokipin `native-spec/proposals/calendar-large-text.md`, decisions 1–5; Native UX v0.9 `calendarText`, calendar-text.cjs): the
 * calendars switch layout by measured width, never by a named text-size step (decision 6). Every
 * input is a slot size and a measured content size in dp, so the same rule holds on a wide phone
 * at a larger text size and on a narrow pane at a smaller one.
 */
object LargeText {

    // Native UX v0.9 `calendarText` (calendar-text.cjs).
    const val RECORDED_DOT = 6f
    const val OTHER_DOT = 2.5f
    const val OTHER_DOT_OPACITY = 0.35f
    const val MONTH_CELL_SIDE = 2f
    const val PREVIEW_SAMPLE = "가나"
    val WEEK_RAIL_COUNTS = intArrayOf(7, 5, 3)
    const val WEEK_RAIL_GAP = 2f
    const val WEEK_CIRCLE_MIN = 34f
    const val WEEK_CIRCLE_PADDING = 6f
    const val CAPSULE_MIN_WIDTH = 48f
    const val CAPSULE_MIN_HEIGHT = 34f
    const val CAPSULE_PADDING_X = 24f
    const val CAPSULE_PADDING_Y = 6f
    const val RAIL_SLOT_GAP = 12f
    const val RAIL_MAX_SHARE = 3

    private fun round3(v: Float) = Math.round(v * 1000.0) / 1000f

    /** min(1, room / needed), to three decimals. */
    /** From this system text size the tour's story step hides the day's floating buttons. */
    const val STORY_STEP_CLEAR_SCALE = 1.3f

    fun fit(room: Float, needed: Float): Float = if (needed <= room) 1f else round3(room / needed)

    /**
     * Y-C `miniMonthDays`: a mini month shows its day numbers only while the widest one (10–31)
     * fits a day column; otherwise every day is a dot in a square of the column width.
     */
    fun miniMonthDigits(cellWidth: Float, widestNumber: Float): Boolean = widestNumber <= cellWidth

    enum class CellContent { NONE, PREVIEW, COUNT }

    class MonthCell(val content: CellContent, val numberScale: Float, val countScale: Float?)

    /**
     * M-A `monthCell`: the inner width is the column less 2 each side. Previews while "가나" fits it,
     * else the count; the number (widest 10–31) and the count badge stop growing at the inner width.
     */
    fun monthCell(columnWidth: Float, numberWidth: Float, previewWidth: Float, itemCount: Int, countWidth: Float = 0f): MonthCell {
        val inner = columnWidth - 2 * MONTH_CELL_SIDE
        val content = when {
            itemCount == 0 -> CellContent.NONE
            previewWidth <= inner -> CellContent.PREVIEW
            else -> CellContent.COUNT
        }
        return MonthCell(content, fit(inner, numberWidth), if (content == CellContent.COUNT) fit(inner, countWidth) else null)
    }

    /** M-A `monthWeekdays`: short names while they fit a column, else the shortest, shrunk last. */
    fun monthWeekdays(columnWidth: Float, shortWidth: Float, veryShortWidth: Float): Pair<Boolean, Float> =
        if (shortWidth <= columnWidth) false to 1f else true to fit(columnWidth, veryShortWidth)

    /** W-B: the day circle, 34 at least, else the number's line height (rounded up) + 6. */
    fun weekRailCircle(numberLineHeight: Float): Float = maxOf(WEEK_CIRCLE_MIN, kotlin.math.ceil(numberLineHeight) + WEEK_CIRCLE_PADDING)

    /** W-B: one column, the circle or the widest weekday, + 2. */
    fun weekRailColumn(circle: Float, widestWeekday: Float): Float = maxOf(circle, widestWeekday) + WEEK_RAIL_GAP

    /** W-B: the most of 7, 5, 3 days whose columns fit the rail (side padding excluded); else 3. */
    fun weekRailDays(railWidth: Float, column: Float): Int =
        WEEK_RAIL_COUNTS.firstOrNull { it * column <= railWidth } ?: WEEK_RAIL_COUNTS.last()

    /** W-B: the first day shown: the week at 7, else the selected date in the middle. */
    fun weekRailStart(date: LocalDate, days: Int, weekStart: LocalDate): LocalDate =
        if (days >= 7) weekStart else date.minusDays(((days - 1) / 2).toLong())

    /** W-B: a swipe moves by what is shown: a week at 7 (keeping the weekday), else that many days. */
    fun weekRailStep(date: LocalDate, days: Int, dir: Int): LocalDate =
        if (days >= 7) date.plusWeeks(dir.toLong()) else date.plusDays(days.toLong() * dir)

    class RailCapsule(val width: Float, val height: Float)

    /** R-A `monthRail`: the capsule around the widest month (10–12) number. */
    fun railCapsule(numberWidth: Float, numberHeight: Float) = RailCapsule(
        maxOf(CAPSULE_MIN_WIDTH, kotlin.math.ceil(numberWidth) + CAPSULE_PADDING_X),
        maxOf(CAPSULE_MIN_HEIGHT, kotlin.math.ceil(numberHeight) + CAPSULE_PADDING_Y),
    )

    /**
     * R-A `monthRail`: a slot is the capsule + 12, at most a third of the rail, never narrower than
     * the capsule. (Android draws its rail with at least 64 per slot, [RecordedMonths.sideSlots].)
     */
    fun railSlot(railWidth: Float, capsuleWidth: Float): Float =
        maxOf(minOf(capsuleWidth + RAIL_SLOT_GAP, kotlin.math.floor(railWidth / RAIL_MAX_SHARE)), capsuleWidth)

    /**
     * Day cards, C-A: the " · " separator (9) and the place / time icon (13) follow the fragment
     * text: [fragmentDp] is the fragment's 15sp in dp at the current text size.
     */
    fun cardScale(fragmentDp: Float): Float = (fragmentDp / 15f).coerceAtLeast(1f)
}
