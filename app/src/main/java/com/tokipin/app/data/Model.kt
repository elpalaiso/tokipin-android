package com.tokipin.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/** "yyyy-MM-dd" without a formatter: the keys are always canonical, and this is ~10× faster. */
internal fun isoDate(key: String): LocalDate =
    if (key.length == 10 && key[4] == '-' && key[7] == '-') {
        LocalDate.of(key.substring(0, 4).toInt(), key.substring(5, 7).toInt(), key.substring(8, 10).toInt())
    } else LocalDate.parse(key)

@Serializable
enum class EntryKind {
    @SerialName("word") WORD,
    @SerialName("emoji") EMOJI,
    @SerialName("place") PLACE,
    @SerialName("time") TIME,
}

/** One fragment of a day's record. Items keep the order they were entered in. */
@Serializable
data class Entry(
    val id: String = UUID.randomUUID().toString(),
    val kind: EntryKind,
    val value: String,
)

/** All saved records, keyed by ISO date (yyyy-MM-dd). A date with no items is never stored. */
data class Journal(
    val days: Map<String, List<Entry>> = emptyMap(),
    /** Per-day ISO-8601 instant of the last change (shared file format with iOS). */
    val updatedAt: Map<String, String> = emptyMap(),
    /**
     * 이야기 (day story): one long text per day, only on days with at least one fragment. Stored
     * trimmed with "\n" line breaks; never blank. Kept as found even past [DayStory.LIMIT] (an
     * import), so it is shortened only when the person edits it.
     */
    val stories: Map<String, String> = emptyMap(),
) {
    fun itemsOn(date: LocalDate): List<Entry> = days[date.toString()].orEmpty()
    fun storyOn(date: LocalDate): String? = stories[date.toString()]

    // Indexes over the saved dates. A Journal never changes once made (each edit makes a new one),
    // so they are built once, on first use; AppViewModel builds them off the main thread
    // ([warmed]) before a large journal reaches the screen. None of them is part of equals.

    /** Every saved date, newest first. */
    val dates: List<LocalDate> by lazy { days.keys.map(::isoDate).sortedDescending() }
    val dateSet: Set<LocalDate> by lazy { dates.toHashSet() }
    /** Saved dates of each month, newest first. */
    val byMonth: Map<YearMonth, List<LocalDate>> by lazy { dates.groupBy { YearMonth.of(it.year, it.monthValue) } }
    val months: Set<YearMonth> get() = byMonth.keys
    val years: Set<Int> by lazy { byMonth.keys.mapTo(HashSet()) { it.year } }

    fun recordedDates(): List<LocalDate> = dates
    fun datesIn(month: YearMonth): List<LocalDate> = byMonth[month].orEmpty()

    /** Builds every index now (call off the main thread); returns this journal. */
    fun warmed(): Journal = apply { years; dateSet }

    /** A day without fragments is not stored, so it loses its story too. */
    fun withDay(date: LocalDate, items: List<Entry>, now: java.time.Instant = java.time.Instant.now()): Journal {
        val next = days.toMutableMap()
        val stamps = updatedAt.toMutableMap()
        if (items.isEmpty()) {
            next.remove(date.toString()); stamps.remove(date.toString())
            return copy(days = next, updatedAt = stamps, stories = stories - date.toString())
        }
        next[date.toString()] = items; stamps[date.toString()] = stamp(now)
        return copy(days = next, updatedAt = stamps)
    }

    /**
     * Saves (or, when [story] is blank, removes) the day's story and stamps the day. Ignored on a
     * day without fragments: a story never stands alone.
     */
    fun withStory(date: LocalDate, story: String?, now: java.time.Instant = java.time.Instant.now()): Journal {
        val key = date.toString()
        if (days[key].isNullOrEmpty()) return this
        val value = story?.let(DayStory::normalized)
        if (value == stories[key]) return this
        return copy(
            stories = if (value == null) stories - key else stories + (key to value),
            updatedAt = updatedAt + (key to stamp(now)),
        )
    }

    /** Puts back a deleted day exactly as it was (undo), story and stamp included. */
    fun withRestoredDay(date: LocalDate, items: List<Entry>, story: String?, now: java.time.Instant = java.time.Instant.now()): Journal {
        val restored = withDay(date, items, now)
        val key = date.toString()
        // A story saved on that day in the meantime stays (v0.8 §5).
        if (story == null || items.isEmpty() || restored.stories[key] != null) return restored
        return restored.copy(stories = restored.stories + (key to story))
    }

    private fun stamp(now: java.time.Instant) = now.truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString()

    val isEmpty: Boolean get() = days.isEmpty()
}

/**
 * The editor's working copy. It is written to disk on every change so that leaving the editor,
 * or the process being killed, never loses typed input (Figma 04 · 저장 실패와 중단).
 */
@Serializable
data class Draft(
    val date: String,
    val items: List<Entry> = emptyList(),
    val kind: EntryKind = EntryKind.WORD,
    val raw: String = "",
    val editId: String? = null,
    val changed: Boolean = false,
) {
    val localDate: LocalDate get() = LocalDate.parse(date)
    val hasContent: Boolean get() = changed || raw.isNotBlank()
}

object EntryRules {
    /**
     * Blank → "", invalid → null, otherwise the value to store. Times must be canonical "HH:mm";
     * the emoji field keeps only its valid emoji sequences (UX v0.1 · 이모지 입력 계약), so an old
     * mixed draft such as "비☕" is saved as "☕" when the user confirms it.
     */
    fun normalized(kind: EntryKind, raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty()) return ""
        return when (kind) {
            EntryKind.TIME -> if (com.tokipin.app.rules.TimeRules.isCanonical(value)) value else null
            EntryKind.EMOJI -> com.tokipin.app.rules.EmojiRules.filter(value).ifEmpty { null }
            else -> value
        }
    }
}

/** The outcome of confirming the pending value (Enter, +, switching tools, or ✓). */
sealed interface Commit {
    data class Ok(val draft: Draft) : Commit
    data class Invalid(val kind: EntryKind) : Commit
    data object EmptyEdit : Commit
}

object DraftRules {
    fun commit(d: Draft): Commit {
        val value = EntryRules.normalized(d.kind, d.raw) ?: return Commit.Invalid(d.kind)
        if (value.isEmpty()) return if (d.editId != null) Commit.EmptyEdit else Commit.Ok(d)
        val items = d.items.toMutableList()
        val index = items.indexOfFirst { it.id == d.editId }
        if (index >= 0) items[index] = items[index].copy(kind = d.kind, value = value)
        else items += Entry(kind = d.kind, value = value)
        // Confirming a fragment exactly as it was (tapped to look at, then left) changes nothing.
        return Commit.Ok(d.copy(items = items, raw = "", editId = null, changed = d.changed || items != d.items))
    }

    /**
     * Nothing in [d] differs from the day's [saved] fragments: the same fragments in the same
     * order, and no typed value other than a saved fragment opened and left as it was. Such a
     * draft is not worth keeping, reopening at launch, or saving again.
     */
    fun holdsNothingNew(d: Draft, saved: List<Entry>): Boolean {
        if (d.items != saved) return false
        if (d.raw.isBlank()) return true
        val editing = d.items.firstOrNull { it.id == d.editId } ?: return false
        return editing.kind == d.kind && editing.value == EntryRules.normalized(d.kind, d.raw)
    }

    /** Leaving a pending value or an edit without confirming it keeps the items as they were. */
    fun cancelPending(d: Draft): Draft = d.copy(raw = "", editId = null)

    /**
     * Moves one fragment to [to] (indexes in the saved order). Any kinds can trade places; ids,
     * values and kinds stay as they are, and a reorder alone is a change worth saving.
     */
    fun move(d: Draft, from: Int, to: Int): Draft {
        if (from !in d.items.indices) return d
        val target = to.coerceIn(0, d.items.lastIndex)
        if (target == from) return d
        val items = d.items.toMutableList()
        val moved = items.removeAt(from)
        items.add(target, moved)
        return d.copy(items = items, changed = true)
    }

    /** Removes fragments, remembering where each one was so undo can put back only those. */
    fun remove(d: Draft, ids: Set<String>): Pair<Draft, List<IndexedValue<Entry>>> {
        val removed = d.items.withIndex().filter { it.value.id in ids }
        val clearEdit = d.editId in ids
        return d.copy(
            items = d.items.filterNot { it.id in ids }, changed = true,
            raw = if (clearEdit) "" else d.raw, editId = if (clearEdit) null else d.editId,
        ) to removed
    }

    /**
     * The day's saved fragments [savedIds] were deleted from the calendar (이날 기록 삭제). A kept
     * draft of that day is not part of the deletion (Figma 04 · 삭제 범위), but it must not bring
     * the deleted fragments back: they leave the draft, new fragments and the value being typed stay.
     * An edit of a deleted fragment becomes a new value. Null when nothing is left to keep.
     */
    fun withoutSaved(d: Draft, savedIds: Set<String>): Draft? {
        val items = d.items.filterNot { it.id in savedIds }
        val editId = d.editId?.takeIf { it !in savedIds }
        // Whatever is left was never saved, so keeping any of it is a change worth saving.
        val next = d.copy(items = items, editId = editId, changed = items.isNotEmpty())
        return next.takeIf { it.hasContent }
    }

    /**
     * The editor's date picker moved [d] (no edit in progress) to the day whose working copy is
     * [base] (its kept draft, or its saved fragments). [saved] are the fragments saved on [d]'s day.
     * Returns the target's draft and what stays on the old day (null when nothing is left there).
     * - New fragments of [d] go after the target's fragments, once.
     * - A value being typed moves along, except when the target already has its own pending value
     *   or edit: then the moving value is added as a new fragment (if valid) and the target keeps
     *   its own. An invalid moving value still replaces it, so the person can correct it there.
     * - With nothing typed, the target keeps its own pending value, tool and edit.
     */
    fun changeDate(d: Draft, saved: List<Entry>, base: Draft): Pair<Draft, Draft?> {
        val savedIds = saved.mapTo(HashSet()) { it.id }
        val carried = d.items.filter { it.id !in savedIds && base.items.none { b -> b.id == it.id } }
        val baseHasPending = base.raw.isNotBlank() || base.editId != null
        var items = base.items + carried
        var added = false
        val (raw, kind, editId) = when {
            d.raw.isBlank() -> if (baseHasPending) Triple(base.raw, base.kind, base.editId) else Triple("", d.kind, null)
            !baseHasPending -> Triple(d.raw, d.kind, null)
            else -> when (val value = EntryRules.normalized(d.kind, d.raw)) {
                null -> Triple(d.raw, d.kind, null)
                else -> {
                    if (value.isNotEmpty()) { items = items + Entry(kind = d.kind, value = value); added = true }
                    Triple(base.raw, base.kind, base.editId)
                }
            }
        }
        val target = base.copy(items = items, raw = raw, kind = kind, editId = editId, changed = base.changed || carried.isNotEmpty() || added)
        val left = d.copy(items = d.items.filter { it.id in savedIds }, raw = "", editId = null)
        return target to (if (left.items != saved) left.copy(changed = true) else null)
    }

    /**
     * Undo of [remove]: the removed fragments go back at their old positions, and everything done
     * since (edits, reorders, new fragments) is kept as it is now.
     */
    fun restore(d: Draft, removed: List<IndexedValue<Entry>>): Draft {
        val items = d.items.toMutableList()
        removed.sortedBy { it.index }.forEach { (index, entry) ->
            if (items.none { it.id == entry.id }) items.add(index.coerceIn(0, items.size), entry)
        }
        return d.copy(items = items, changed = true)
    }
}

/**
 * 이야기 (proposal day-story): one optional long text per day, written apart from the fragments.
 * Length is counted in user-perceived characters (grapheme clusters); a line break is one.
 */
object DayStory {
    const val LIMIT = 1_000
    /** The counter ("962 / 1,000") shows from here on. */
    const val COUNTER_FROM = 900

    /** Graphemes kept before the first match in a search result line (v0.8 `storySnippet`). */
    const val SNIPPET_LEAD = 10

    /** Unicode White_Space (the set Swift's .whitespacesAndNewlines and day-story.cjs trim). */
    fun isWhiteSpace(c: Char): Boolean = c in '\u0009'..'\u000D' || c == ' ' || c == '\u0085' || c == '\u00A0' ||
        c == '\u1680' || c in '\u2000'..'\u200A' || c == '\u2028' || c == '\u2029' || c == '\u202F' || c == '\u205F' || c == '\u3000'

    /** Line breaks unified to "\n", White_Space removed at both ends; null when nothing is left (v0.8 `clean`). */
    fun normalized(text: String): String? = unifyBreaks(text).trim(::isWhiteSpace).ifEmpty { null }

    /** v0.8 `storyCommit`: what ✓ on the writing screen does with [text] when [saved] is the day's story. */
    enum class CommitAction { SAVE, DELETE, UNCHANGED, BLOCKED }
    data class Commit(val action: CommitAction, val story: String?) {
        val clearsDraft: Boolean get() = action != CommitAction.BLOCKED
        val touchesUpdatedAt: Boolean get() = action == CommitAction.SAVE || action == CommitAction.DELETE
    }

    fun commit(text: String, saved: String?): Commit {
        val next = normalized(text)
        if (next.orEmpty() == saved.orEmpty()) return Commit(CommitAction.UNCHANGED, saved)
        if (next != null && longerThan(next, LIMIT)) return Commit(CommitAction.BLOCKED, saved)
        return if (next == null) Commit(CommitAction.DELETE, null) else Commit(CommitAction.SAVE, next)
    }

    /** v0.8 `storyBack`: ‹ keeps the text as the day's draft unless it is the saved story. */
    fun backDraft(text: String, saved: String?): String? = unifyBreaks(text).takeIf { it != saved.orEmpty() }

    /**
     * v0.8 `storySnippet`: white-space runs (line breaks too) become one space; when the first match
     * of [query] starts more than [SNIPPET_LEAD] characters in, the line starts that many characters
     * before it after "…". [lower] folds case in the app language.
     */
    fun snippet(story: String, query: String, lower: (String) -> String = { it.lowercase() }): String {
        val flat = story.split(Regex("[\\t\\n\\u000B\\u000C\\r \\u0085\\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000]+"))
            .joinToString(" ").trim(::isWhiteSpace)
        val q = lower(query.trim(::isWhiteSpace))
        if (q.isEmpty()) return flat
        val folded = lower(flat)
        // A case fold that changes lengths (rare) cannot map back to positions: start at the beginning.
        val at = if (folded.length == flat.length) folded.indexOf(q) else -1
        if (at < 0) return flat
        val before = length(flat.substring(0, at))
        if (before <= SNIPPET_LEAD) return flat
        val start = prefix(flat, before - SNIPPET_LEAD).length
        return "…" + flat.substring(start).removePrefix(" ")
    }

    fun unifyBreaks(text: String): String = text.replace("\r\n", "\n").replace('\r', '\n')

    /** Whether [text] has more than [count] characters; counts graphemes only when it can. */
    fun longerThan(text: String, count: Int): Boolean = text.length > count && length(text) > count

    fun length(text: String): Int {
        if (text.isEmpty()) return 0
        val it = java.text.BreakIterator.getCharacterInstance()
        it.setText(text)
        var count = 0
        while (it.next() != java.text.BreakIterator.DONE) count++
        return count
    }

    /** The first [count] characters of [text] (whole grapheme clusters). */
    fun prefix(text: String, count: Int): String {
        if (count <= 0) return ""
        val breaks = java.text.BreakIterator.getCharacterInstance()
        breaks.setText(text)
        var end = 0
        repeat(count) { val next = breaks.next(); if (next == java.text.BreakIterator.DONE) return text; end = next }
        return text.substring(0, end)
    }

    /** Result of one change in the story field: the text kept and where the cursor goes. */
    data class Edit(val text: String, val cursor: Int)

    /**
     * Typing or pasting stops at [LIMIT]: of the inserted text only what fits is kept. A text that
     * is already longer (an import) can still be shortened but never grows. Line breaks are
     * unified. Null when the change can be taken as it is.
     */
    fun limit(before: String, after: String): Edit? {
        val next = unifyBreaks(after)
        // Every typed character in a story of normal length: no grapheme count needed (a text has
        // at most as many characters as UTF-16 units).
        if (next.length <= LIMIT) return if (next == after) null else Edit(next, -1)
        val afterLength = length(next)
        if (afterLength <= LIMIT || afterLength <= length(before)) return if (next == after) null else Edit(next, -1)
        // The part that changed: what is between the common prefix and the common suffix.
        var start = 0
        val max = minOf(before.length, next.length)
        while (start < max && before[start] == next[start]) start++
        var end = 0
        while (end < max - start && before[before.length - 1 - end] == next[next.length - 1 - end]) end++
        val head = next.substring(0, start)
        val tail = next.substring(next.length - end)
        val inserted = next.substring(start, next.length - end)
        val room = (LIMIT - length(head + tail)).coerceAtLeast(0)
        val kept = prefix(inserted, room)
        val text = head + kept + tail
        // Nothing fitted and nothing was removed: the change is refused as a whole.
        if (length(text) > maxOf(LIMIT, length(before))) return Edit(before, -1)
        return Edit(text, head.length + kept.length)
    }

    fun counterShown(text: String): Boolean = text.length >= COUNTER_FROM && length(text) >= COUNTER_FROM

    /** v0.8 `storyCounter`. */
    data class Counter(val count: Int, val visible: Boolean, val atLimit: Boolean, val over: Boolean)

    fun counter(text: String): Counter {
        val count = length(unifyBreaks(text))
        return Counter(count, count >= COUNTER_FROM, count >= LIMIT, count > LIMIT)
    }

    /** v0.8 `storyEntry`: what 일간 shows under the last fragment, and what a tap opens. */
    enum class Row { NONE, PROMPT, STORY }
    enum class Opens { EMPTY, DRAFT, STORY }
    data class Entry(val row: Row, val opens: Opens?)

    fun entry(itemCount: Int, story: String?, storyDraft: String?): Entry {
        if (itemCount == 0) return Entry(Row.NONE, null)
        val opens = when { storyDraft != null -> Opens.DRAFT; story != null -> Opens.STORY; else -> Opens.EMPTY }
        return Entry(if (story != null) Row.STORY else Row.PROMPT, opens)
    }

    /**
     * v0.8 `storyDeleteSheet`. [LAST_MOMENT]: the editor's ✓ would leave the day without fragments;
     * it asks only with a story or a story draft. [DELETE_DAY]: 이날 기록 삭제, whose label names the
     * story only when one is saved (a story draft goes with the day either way).
     */
    enum class DeleteReason { LAST_MOMENT, DELETE_DAY }
    enum class DeleteLabel { MOMENTS_AND_STORY, DAY_AND_STORY, DAY }
    data class DeleteSheet(val label: DeleteLabel, val count: Int, val removesStory: Boolean, val removesStoryDraft: Boolean)

    fun deleteSheet(reason: DeleteReason, count: Int, story: String?, storyDraft: String?): DeleteSheet? {
        if (reason == DeleteReason.LAST_MOMENT && story == null && storyDraft == null) return null
        val label = when {
            reason == DeleteReason.LAST_MOMENT -> DeleteLabel.MOMENTS_AND_STORY
            story != null -> DeleteLabel.DAY_AND_STORY
            else -> DeleteLabel.DAY
        }
        return DeleteSheet(label, count, story != null, storyDraft != null)
    }
}
