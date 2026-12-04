package com.tokipin.app.rules

import java.time.LocalDate
import java.time.YearMonth

/**
 * Native UX v0.12 `tourStory` (tour-story.cjs): the 이야기 step of the sample tour, after `pickDay`
 * and before the end ('내 기록 시작'). Proposal story-guide-step (A), Figma 750:286.
 */
object TourStory {
    const val HIGHLIGHT_WIDTH = 2f
    const val HIGHLIGHT_RADIUS = 12f
    /** Space between a saved story's text and the highlight. */
    const val STORY_INSET = 8f
    /** The faint row is highlighted at its tap area: this wide (at most), the row's height. */
    const val PROMPT_WIDTH = 338f
    /** Space kept below (and above) the highlight when the step scrolls it into view. */
    const val REVEAL_MARGIN = 16f

    enum class Step { STORY, END }

    /** `tourAfterPickDay`: a day without moments has no story row, so the tour ends as before. */
    fun afterPickDay(itemCount: Int): Step = if (itemCount > 0) Step.STORY else Step.END

    data class PickDay(val open: LocalDate, val storyDay: Boolean)

    /**
     * `tourPickDayNext`: the latest day of [month] with a story; else its latest recorded day; else
     * today in today's month, or the 1st.
     */
    fun pickDayNext(month: YearMonth, today: LocalDate, days: List<LocalDate>, hasStory: (LocalDate) -> Boolean): PickDay {
        val inMonth = days.filter { YearMonth.from(it) == month }.sorted()
        inMonth.lastOrNull(hasStory)?.let { return PickDay(it, true) }
        inMonth.lastOrNull()?.let { return PickDay(it, false) }
        return PickDay(if (YearMonth.from(today) == month) today else month.atDay(1), false)
    }

    enum class Target { STORY, PROMPT }

    /** `tourStoryTarget`: null on a day without moments. */
    fun target(itemCount: Int, hasStory: Boolean): Target? =
        when (com.tokipin.app.data.DayStory.entry(itemCount, if (hasStory) "x" else null, null).row) {
            com.tokipin.app.data.DayStory.Row.NONE -> null
            com.tokipin.app.data.DayStory.Row.STORY -> Target.STORY
            com.tokipin.app.data.DayStory.Row.PROMPT -> Target.PROMPT
        }

    enum class Event { NEXT, TAP_STORY, WRITER_BACK, WRITER_COMMIT, OTHER_DAY, LEAVE_DAY }
    data class Outcome(val step: Step, val opensWriter: Boolean)

    /** `tourStoryEvent`: 다음 and leaving 일간 end the tour; nothing but a tap opens the writer. */
    fun event(event: Event): Outcome = when (event) {
        Event.NEXT, Event.LEAVE_DAY -> Outcome(Step.END, false)
        Event.TAP_STORY -> Outcome(Step.STORY, true)
        Event.WRITER_BACK, Event.WRITER_COMMIT, Event.OTHER_DAY -> Outcome(Step.STORY, false)
    }

    data class Reveal(val scrollBy: Float, val animated: Boolean)

    /**
     * `tourStoryReveal`, in the day scroll view's coordinates: one downward scroll that shows the
     * highlight with [REVEAL_MARGIN] below it, never pushing its top above the margin.
     */
    fun reveal(targetTop: Float, targetBottom: Float, viewTop: Float, viewBottom: Float, reduceMotion: Boolean): Reveal {
        val by = maxOf(0f, minOf(targetBottom + REVEAL_MARGIN - viewBottom, targetTop - REVEAL_MARGIN - viewTop))
        return Reveal(by, by > 0f && !reduceMotion)
    }
}
