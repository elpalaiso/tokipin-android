package com.tokipin.app

import com.tokipin.app.data.DayStory
import com.tokipin.app.data.Entry
import com.tokipin.app.data.EntryKind
import com.tokipin.app.data.Journal
import com.tokipin.app.data.JournalStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** v0.8 이야기: stored with the day, never alone, and written to the records file only when present. */
class DayStoryTest {
    private val day = LocalDate.of(2026, 11, 25)
    private val t0 = Instant.parse("2026-11-25T09:00:00Z")
    private val t1 = Instant.parse("2026-11-25T10:00:00Z")
    private val items = listOf(Entry(kind = EntryKind.WORD, value = "살구잼"))

    @Test fun aStoryNeedsFragmentsAndGoesWithTheLastOne() {
        val empty = Journal()
        assertSame(empty, empty.withStory(day, "글"))
        val j = Journal().withDay(day, items, t0).withStory(day, "  첫 줄\r\n둘째 줄 \n", t1)
        assertEquals("첫 줄\n둘째 줄", j.storyOn(day))
        assertEquals(t1.toString(), j.updatedAt[day.toString()])
        // The same text again changes nothing (no new updatedAt).
        assertSame(j, j.withStory(day, "첫 줄\n둘째 줄", Instant.parse("2026-11-26T00:00:00Z")))
        // Saving fragments keeps the story; removing them all removes it.
        assertEquals("첫 줄\n둘째 줄", j.withDay(day, items + Entry(kind = EntryKind.EMOJI, value = "🍊")).storyOn(day))
        assertNull(j.withDay(day, emptyList()).storyOn(day))
        // Blank removes it and stamps the day.
        val cleared = j.withStory(day, " \n ", t0.plusSeconds(7200))
        assertNull(cleared.storyOn(day))
        assertEquals("2026-11-25T11:00:00Z", cleared.updatedAt[day.toString()])
    }

    @Test fun undoKeepsAStorySavedMeanwhile() {
        val deleted = Journal()
        assertEquals("옛 글", deleted.withRestoredDay(day, items, "옛 글").storyOn(day))
        val rewritten = Journal().withDay(day, items).withStory(day, "새 글")
        assertEquals("새 글", rewritten.withRestoredDay(day, items, "옛 글").storyOn(day))
    }

    @Test fun recordsFileRoundTripsTheStoryAndOmitsItOtherwise() {
        val j = Journal().withDay(day, items, t0).withStory(day, "볕이 좋았다.", t1)
            .withDay(day.plusDays(1), items.map { it.copy(id = "x") }, t0)
        val text = JournalStore.exportJson(j)
        assertEquals(1, Regex("\"story\"").findAll(text).count())
        assertEquals(j, JournalStore.decode(text))
        // A blank or misplaced story in the stored file is no story.
        val odd = text.replace("\"볕이 좋았다.\"", "\" \\n \"")
        assertTrue(JournalStore.decode(odd).stories.isEmpty())
    }

    @Test fun lengthLimitAndPaste() {
        val family = "👨‍👩‍👧‍👦"
        assertEquals(1, DayStory.length(family))
        assertEquals(2, DayStory.length("a\n"))
        val full = "가".repeat(999)
        // A paste keeps only what fits and never splits an emoji sequence.
        val edit = DayStory.limit(full, full + family + "나")!!
        assertEquals(full + family, edit.text)
        assertEquals(edit.text.length, edit.cursor)
        // Typing in the middle at the limit is refused.
        val at = "가".repeat(1000)
        assertEquals(at, DayStory.limit(at, "가" + "나" + "가".repeat(999))!!.text)
        // Deleting from a longer imported story is allowed.
        val long = "가".repeat(1200)
        assertNull(DayStory.limit(long, long.dropLast(1)))
        assertFalse(DayStory.counterShown("가".repeat(899)))
    }

    /** The short-text fast paths agree with counting graphemes. */
    @Test fun shortTextsSkipCountingButLongEmojiTextsStillCount() {
        val family = "👨‍👩‍👧‍👦" // one character, eleven UTF-16 units
        val emojis = family.repeat(DayStory.LIMIT)
        assertNull(DayStory.limit(emojis.dropLast(family.length), emojis))
        assertEquals(emojis, DayStory.limit(emojis, emojis + family)!!.text)
        assertFalse(DayStory.longerThan(emojis, DayStory.LIMIT))
        assertTrue(DayStory.longerThan(emojis + family, DayStory.LIMIT))
        assertTrue(DayStory.counterShown(family.repeat(DayStory.COUNTER_FROM)))
        assertFalse(DayStory.counterShown(family.repeat(DayStory.COUNTER_FROM - 1)))
        assertEquals("가\n나", DayStory.limit("가", "가\r\n나")!!.text)
        assertEquals(DayStory.CommitAction.SAVE, DayStory.commit(emojis, null).action)
        assertEquals(DayStory.CommitAction.BLOCKED, DayStory.commit(emojis + family, null).action)
    }
}
