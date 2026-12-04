package com.tokipin.app.data

import com.tokipin.app.rules.TimeRules
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromStream
import java.io.InputStream
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

/** A validated version-1 export. Import fields are required even where the local storage reader has defaults. */
internal class RecordImport private constructor(private val days: List<ImportDay>) {
    /** [stories]: stories that will be added (proposal day-story · 가져오기). */
    data class Counts(
        val added: Int, val existing: Int, val drafted: Int,
        val stories: Int = 0, val storiesKept: Int = 0, val storiesDrafted: Int = 0,
    ) {
        /** Something new comes in: fragments, or only a story on a day that has fragments. */
        val hasAdditions: Boolean get() = added > 0 || stories > 0
    }
    data class Merge(val journal: Journal, val counts: Counts)

    /**
     * [drafts]: days with a fragment draft (their new fragments are skipped). [storyDrafts]: days
     * with a story draft (their imported story is skipped). A story on the device always wins, and
     * a story only comes in on a day that has fragments once the import is done.
     */
    fun merge(local: Journal, drafts: Set<String>, storyDrafts: Set<String> = emptySet()): Merge {
        val known = HashSet<String>()
        local.days.values.forEach { entries -> entries.mapTo(known) { it.id.lowercase() } }
        val merged = local.days.toMutableMap()
        val stamps = local.updatedAt.toMutableMap()
        val stories = local.stories.toMutableMap()
        var added = 0
        var existing = 0
        var drafted = 0
        var storiesAdded = 0
        var storiesKept = 0
        var storiesDrafted = 0
        for (day in days) {
            val additions = mutableListOf<Entry>()
            for (item in day.items) {
                when {
                    item.id.lowercase() in known -> existing++
                    day.date in drafts -> drafted++
                    else -> additions += Entry(item.id, item.kind, item.value)
                }
            }
            val items = local.days[day.date].orEmpty() + additions
            val story = day.storyText?.let(DayStory::normalized)?.let {
                when {
                    local.stories[day.date] != null -> { storiesKept++; null }
                    day.date in storyDrafts -> { storiesDrafted++; null }
                    items.isEmpty() -> null
                    else -> it
                }
            }
            if (additions.isEmpty() && story == null) continue
            added += additions.size
            if (additions.isNotEmpty()) merged[day.date] = items
            if (story != null) { stories[day.date] = story; storiesAdded++ }
            val localStamp = local.updatedAt[day.date]
            val localInstant = localStamp?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() }
            if (localInstant == null || OffsetDateTime.parse(day.updatedAt).toInstant() > localInstant) {
                stamps[day.date] = day.updatedAt
            }
        }
        val counts = Counts(added, existing, drafted, storiesAdded, storiesKept, storiesDrafted)
        return Merge(if (!counts.hasAdditions) local else Journal(merged, stamps, stories), counts)
    }

    companion object {
        private val format = Json { ignoreUnknownKeys = true }
        private val datePattern = Regex("""[0-9]{4}-[0-9]{2}-[0-9]{2}""")
        private val instantPattern = Regex("""[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(?:\.[0-9]{1,9})?(?:Z|[+-][0-9]{2}:[0-9]{2})""")

        @OptIn(ExperimentalSerializationApi::class)
        fun read(input: InputStream): RecordImport {
            val file = format.decodeFromStream<ImportFile>(input)
            require(file.version == JsonPrimitive(1))
            val dates = HashSet<String>()
            val ids = HashSet<UUID>()
            file.days.forEach { day ->
                require(datePattern.matches(day.date) && LocalDate.parse(day.date).year in 1..9999 && dates.add(day.date))
                require(instantPattern.matches(day.updatedAt) && OffsetDateTime.parse(day.updatedAt).year in 1..9999)
                day.items.forEach { item ->
                    val id = UUID.fromString(item.id)
                    require(id.toString().equals(item.id, ignoreCase = true) && ids.add(id))
                    require(item.value.isNotBlank())
                    if (item.kind == EntryKind.TIME) require(TimeRules.isCanonical(item.value))
                }
                // `story` is optional; when present it must be a string (a longer one is kept as is).
                day.story?.let { require(it is JsonNull || (it is JsonPrimitive && it.isString)) }
            }
            return RecordImport(file.days)
        }
    }
}

@Serializable private data class ImportFile(val version: JsonElement, val days: List<ImportDay>)
@Serializable private data class ImportDay(val date: String, val updatedAt: String, val items: List<ImportItem>, val story: JsonElement? = null) {
    val storyText: String? get() = (story as? JsonPrimitive)?.takeIf { it.isString }?.content
}
@Serializable private data class ImportItem(val id: String, val kind: EntryKind, val value: String)
