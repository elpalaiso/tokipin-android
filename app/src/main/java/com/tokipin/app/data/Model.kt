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
) {
    fun itemsOn(date: LocalDate): List<Entry> = days[date.toString()].orEmpty()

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

    fun withDay(date: LocalDate, items: List<Entry>, now: java.time.Instant = java.time.Instant.now()): Journal {
        val next = days.toMutableMap()
        val stamps = updatedAt.toMutableMap()
        if (items.isEmpty()) {
            next.remove(date.toString()); stamps.remove(date.toString())
        } else {
            next[date.toString()] = items; stamps[date.toString()] = now.truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString()
        }
        return copy(days = next, updatedAt = stamps)
    }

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
        return Commit.Ok(d.copy(items = items, raw = "", editId = null, changed = true))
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
