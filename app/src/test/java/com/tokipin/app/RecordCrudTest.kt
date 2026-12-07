package com.tokipin.app

import com.tokipin.app.data.Commit
import com.tokipin.app.data.Draft
import com.tokipin.app.data.DraftRules
import com.tokipin.app.data.Entry
import com.tokipin.app.data.EntryKind
import com.tokipin.app.data.Journal
import com.tokipin.app.data.JournalStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/**
 * Record create / read / update / delete at the data level, and how the per-day drafts follow
 * them. The day-delete cases are the regression for "이날 기록 삭제" coming back through a kept draft.
 */
class RecordCrudTest {
    private val day = LocalDate.of(2026, 11, 25)
    private fun e(id: String, kind: EntryKind, v: String) = Entry(id = id, kind = kind, value = v)
    private val saved = listOf(e("a", EntryKind.WORD, "살구잼"), e("b", EntryKind.PLACE, "연남동"), e("c", EntryKind.TIME, "16:20"))
    private val savedIds = saved.mapTo(HashSet()) { it.id }

    // region Journal

    @Test fun createReadUpdateDelete() {
        val t = Instant.parse("2026-11-25T10:00:00.400Z")
        val created = Journal().withDay(day, saved, t)
        assertEquals(saved, created.itemsOn(day))
        assertEquals("2026-11-25T10:00:00Z", created.updatedAt[day.toString()])
        assertEquals(listOf(day), created.recordedDates())

        val updated = created.withDay(day, listOf(saved[2], saved[0].copy(value = "귤잼")), t.plusSeconds(60))
        assertEquals(listOf("c", "a"), updated.itemsOn(day).map { it.id })
        assertEquals("귤잼", updated.itemsOn(day)[1].value)
        assertEquals("2026-11-25T10:01:00Z", updated.updatedAt[day.toString()])

        val deleted = updated.withDay(day, emptyList())
        assertTrue(deleted.itemsOn(day).isEmpty())
        assertTrue(deleted.isEmpty)
        assertFalse(day.toString() in deleted.updatedAt)
        assertTrue(deleted.recordedDates().isEmpty())
        assertTrue(deleted.months.isEmpty())
    }

    @Test fun deletingOneDayLeavesTheOthers() {
        val other = LocalDate.of(2026, 10, 3)
        val j = Journal().withDay(day, saved).withDay(other, listOf(e("x", EntryKind.EMOJI, "🌿")))
        val after = j.withDay(day, emptyList())
        assertEquals(listOf(other), after.recordedDates())
        assertEquals(setOf(java.time.YearMonth.of(2026, 10)), after.months)
        assertEquals("🌿", after.itemsOn(other).single().value)
    }

    @Test fun deleteThenRestoreGivesTheSameDay() {
        val j = Journal().withDay(day, saved)
        val restored = j.withDay(day, emptyList()).withDay(day, j.itemsOn(day))
        assertEquals(j.days, restored.days)
    }

    @Test fun savedFileRoundTripsAndDropsEmptyDays() {
        val j = Journal().withDay(day, saved).withDay(LocalDate.of(2026, 11, 26), listOf(e("d", EntryKind.EMOJI, "🍊")))
        val text = JournalStore.exportJson(j.withDay(LocalDate.of(2026, 11, 26), emptyList()))
        assertFalse(text.contains("2026-11-26"))
        val decoded = decode(text)
        assertEquals(saved, decoded.itemsOn(day))
        assertEquals(1, decoded.days.size)
    }

    @Test fun aFileWithAnEmptyDayReadsAsNoRecordThere() {
        val decoded = decode("""{"version":1,"days":[{"date":"2026-11-25","updatedAt":"2026-11-25T10:00:00Z","items":[]}]}""")
        assertTrue(decoded.isEmpty)
    }

    private fun decode(text: String): Journal = JournalStore.decode(text)

    // endregion

    // region Drafts and day delete

    @Test fun dayDeleteDropsADraftThatOnlyHeldTheSavedFragments() {
        val kept = Draft(date = day.toString(), items = saved, raw = "")
        assertNull(DraftRules.withoutSaved(kept, savedIds))
        // A reorder alone is a change, but it only concerned deleted fragments.
        assertNull(DraftRules.withoutSaved(DraftRules.move(kept, 0, 2), savedIds))
    }

    @Test fun dayDeleteKeepsNewFragmentsAndTheTypedValueButNeverTheDeletedOnes() {
        val kept = Draft(date = day.toString(), items = saved + e("n", EntryKind.WORD, "새 조각"), raw = "쓰는 중", changed = true)
        val left = DraftRules.withoutSaved(kept, savedIds)!!
        assertEquals(listOf("n"), left.items.map { it.id })
        assertEquals("쓰는 중", left.raw)
        assertTrue(left.changed)
        assertTrue(left.items.none { it.id in savedIds })
    }

    @Test fun dayDeleteKeepsOnlyTypedText() {
        val kept = Draft(date = day.toString(), items = saved, raw = "zzz")
        val left = DraftRules.withoutSaved(kept, savedIds)!!
        assertTrue(left.items.isEmpty())
        assertEquals("zzz", left.raw)
        assertFalse(left.changed)
        // Saving it later adds only the typed value: the deleted fragments stay deleted.
        val committed = (DraftRules.commit(left) as Commit.Ok).draft
        assertEquals(listOf("zzz"), committed.items.map { it.value })
    }

    @Test fun dayDeleteTurnsAnEditOfADeletedFragmentIntoANewValue() {
        val kept = Draft(date = day.toString(), items = saved, kind = EntryKind.WORD, raw = "살구", editId = "a")
        val left = DraftRules.withoutSaved(kept, savedIds)!!
        assertNull(left.editId)
        val committed = (DraftRules.commit(left) as Commit.Ok).draft
        assertEquals(1, committed.items.size)
        assertEquals("살구", committed.items.single().value)
        assertTrue(committed.items.single().id !in savedIds)
    }

    // endregion

    // region Editor date change

    private val target = LocalDate.of(2026, 11, 20).toString()

    @Test fun dateChangeCarriesNewFragmentsAfterTheTargetsOwn() {
        val d = Draft(date = day.toString(), items = saved + e("n", EntryKind.EMOJI, "🍊"), changed = true)
        val base = Draft(date = target, items = listOf(e("t", EntryKind.WORD, "그날")))
        val (next, left) = DraftRules.changeDate(d, saved, base)
        assertEquals(listOf("t", "n"), next.items.map { it.id })
        assertTrue(next.changed)
        assertNull(left) // the old day's saved fragments were untouched
    }

    @Test fun dateChangeKeepsChangesToTheOldDayThere() {
        val d = Draft(date = day.toString(), items = listOf(saved[1], saved[0]), changed = true)
        val (next, left) = DraftRules.changeDate(d, saved, Draft(date = target))
        assertTrue(next.items.isEmpty())
        assertEquals(listOf("b", "a"), left!!.items.map { it.id })
        assertTrue(left.changed)
    }

    @Test fun dateChangeWithNothingTypedKeepsTheTargetsPendingValue() {
        val base = Draft(date = target, items = listOf(e("t", EntryKind.WORD, "그날")), kind = EntryKind.PLACE, raw = "한강", changed = true)
        val d = Draft(date = day.toString(), items = emptyList(), kind = EntryKind.EMOJI)
        val (next, _) = DraftRules.changeDate(d, emptyList(), base)
        assertEquals("한강", next.raw)
        assertEquals(EntryKind.PLACE, next.kind)
        assertEquals(listOf("t"), next.items.map { it.id })
    }

    @Test fun dateChangeWithTwoPendingValuesAddsTheMovingOneAsAFragment() {
        val base = Draft(date = target, kind = EntryKind.PLACE, raw = "한강", changed = true)
        val d = Draft(date = day.toString(), kind = EntryKind.WORD, raw = "산책")
        val (next, _) = DraftRules.changeDate(d, emptyList(), base)
        assertEquals(listOf("산책"), next.items.map { it.value })
        assertEquals("한강", next.raw)
        assertEquals(EntryKind.PLACE, next.kind)
        assertTrue(next.changed)
    }

    @Test fun dateChangeWithAnInvalidMovingValueReplacesSoItCanBeFixed() {
        val base = Draft(date = target, kind = EntryKind.PLACE, raw = "한강", changed = true)
        val d = Draft(date = day.toString(), kind = EntryKind.TIME, raw = "25:99")
        val (next, _) = DraftRules.changeDate(d, emptyList(), base)
        assertEquals("25:99", next.raw)
        assertEquals(EntryKind.TIME, next.kind)
        assertTrue(next.items.isEmpty())
    }

    @Test fun dateChangeToADayWithoutPendingValueMovesTheTypedValue() {
        val d = Draft(date = day.toString(), kind = EntryKind.EMOJI, raw = "🍊")
        val (next, _) = DraftRules.changeDate(d, emptyList(), Draft(date = target, items = listOf(e("t", EntryKind.WORD, "그날"))))
        assertEquals("🍊", next.raw)
        assertEquals(EntryKind.EMOJI, next.kind)
        assertFalse(next.changed)
    }

    @Test fun dateChangeTwiceNeverDuplicates() {
        val d = Draft(date = day.toString(), items = listOf(e("n", EntryKind.WORD, "새")), changed = true)
        val (there, _) = DraftRules.changeDate(d, emptyList(), Draft(date = target))
        val (back, _) = DraftRules.changeDate(there, emptyList(), Draft(date = day.toString(), items = listOf(e("n", EntryKind.WORD, "새"))))
        assertEquals(listOf("n"), back.items.map { it.id })
    }

    // endregion

    // region A fragment opened and left as it was

    @Test fun lookingAtASavedFragmentIsNotADraft() {
        val opened = Draft(date = day.toString(), items = saved)
        assertTrue(DraftRules.holdsNothingNew(opened, saved))
        // Tapped: its value sits in the field, untouched.
        val tapped = opened.copy(editId = "b", raw = "연남동", kind = EntryKind.PLACE)
        assertTrue(DraftRules.holdsNothingNew(tapped, saved))
        // Tapping another fragment confirms the first as it was: still nothing changed.
        val confirmed = (DraftRules.commit(tapped) as Commit.Ok).draft
        assertFalse(confirmed.changed)
        assertEquals(saved, confirmed.items)
        assertTrue(DraftRules.holdsNothingNew(confirmed.copy(editId = "c", raw = "16:20", kind = EntryKind.TIME), saved))
    }

    @Test fun anythingTypedOrMovedIsADraft() {
        val opened = Draft(date = day.toString(), items = saved)
        assertFalse(DraftRules.holdsNothingNew(opened.copy(raw = "새 단어"), saved))
        assertFalse(DraftRules.holdsNothingNew(opened.copy(editId = "b", raw = "연남동 골목", kind = EntryKind.PLACE), saved))
        // The same text under another tool is a change of kind.
        assertFalse(DraftRules.holdsNothingNew(opened.copy(editId = "b", raw = "연남동", kind = EntryKind.WORD), saved))
        assertFalse(DraftRules.holdsNothingNew(DraftRules.move(opened, 0, 2), saved))
        val edited = (DraftRules.commit(opened.copy(editId = "a", raw = "귤잼", kind = EntryKind.WORD)) as Commit.Ok).draft
        assertTrue(edited.changed)
        assertFalse(DraftRules.holdsNothingNew(edited, saved))
    }

    @Test fun changedAndPutBackHoldsNothingNew() {
        val opened = Draft(date = day.toString(), items = saved)
        val back = DraftRules.move(DraftRules.move(opened, 0, 2), 2, 0)
        assertTrue(back.changed)
        assertTrue(DraftRules.holdsNothingNew(back, saved))
        // An empty day: a fragment added and removed again leaves nothing to keep.
        val empty = Draft(date = day.toString())
        val added = (DraftRules.commit(empty.copy(raw = "잠깐")) as Commit.Ok).draft
        val (removed, _) = DraftRules.remove(added, added.items.mapTo(HashSet()) { it.id })
        assertTrue(DraftRules.holdsNothingNew(removed, emptyList()))
        assertFalse(DraftRules.holdsNothingNew(added, emptyList()))
    }

    // endregion
}
