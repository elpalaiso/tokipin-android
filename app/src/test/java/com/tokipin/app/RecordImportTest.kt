package com.tokipin.app

import com.tokipin.app.data.Entry
import com.tokipin.app.data.EntryKind
import com.tokipin.app.data.Journal
import com.tokipin.app.data.JournalStore
import com.tokipin.app.data.RecordImport
import org.junit.Assert.*
import org.junit.Test

class RecordImportTest {
    private val first = "abcdef90-0000-4000-8000-000000000001"
    private val second = "abcdef90-0000-4000-8000-000000000002"
    private val third = "abcdef90-0000-4000-8000-000000000003"
    private val date = "2026-11-25"
    private val stamp = "2026-11-25T10:20:10.123456789+09:00"

    private fun item(id: String = first, kind: String = "word", value: String = " 산책 ") =
        """{"id":"$id","kind":"$kind","value":"$value"}"""
    private fun day(key: String = date, time: String = stamp, vararg items: String) =
        """{"date":"$key","updatedAt":"$time","items":[${items.joinToString(",")}]}"""
    private fun archive(vararg days: String) = """{"version":1,"days":[${days.joinToString(",")}]}"""
    private fun read(text: String) = RecordImport.read(text.byteInputStream())

    @Test fun sharedNativeAndWebBackupMergesFiveThenZero() {
        val backup = requireNotNull(javaClass.getResourceAsStream("/interop-v1.json")).use(RecordImport::read)
        val restored = backup.merge(Journal(), emptySet())
        assertEquals(RecordImport.Counts(5, 0, 0), restored.counts)
        assertEquals(RecordImport.Counts(0, 5, 0), backup.merge(restored.journal, emptySet()).counts)
        val edited = Entry("a143d1ec-7695-432f-815f-1317a751dd01", EntryKind.WORD, "my edit")
        val local = Journal(mapOf("2016-02-29" to listOf(edited)))
        val partial = backup.merge(local, setOf("2016-03-01"))
        assertEquals(RecordImport.Counts(3, 1, 1), partial.counts)
        assertEquals(edited, partial.journal.days["2016-02-29"]!!.first())
    }

    @Test fun preservesLocalDataAndImportedOrderAndIsIdempotent() {
        val saved = Entry(first, EntryKind.WORD, "edited on this device")
        val local = Journal(mapOf(date to listOf(saved)), mapOf(date to "2026-11-25T09:00:00Z"))
        val source = archive(day(date, stamp, item(first.uppercase()), item(third, "time", "09:05"), item(second)))
        val result = read(source).merge(local, emptySet())
        assertEquals(RecordImport.Counts(2, 1, 0), result.counts)
        assertEquals(listOf(saved, Entry(third, EntryKind.TIME, "09:05"), Entry(second, EntryKind.WORD, " 산책 ")), result.journal.days[date])
        assertEquals(local.updatedAt, result.journal.updatedAt) // earlier source instant with a +09:00 offset
        val retry = read(source).merge(result.journal, emptySet())
        assertEquals(RecordImport.Counts(0, 3, 0), retry.counts)
        assertSame(result.journal, retry.journal)
        assertEquals(result.journal, read(JournalStore.exportJson(result.journal)).merge(Journal(), emptySet()).journal)
    }

    @Test fun handlesGlobalIdsDraftsDifferentOffsetsAndFutureDates() {
        val local = Journal(mapOf(date to listOf(Entry(first, EntryKind.WORD, "original"))), mapOf(date to "2026-11-24T12:00:00Z"))
        val text = archive(day("2026-11-24", stamp, item(first.uppercase()), item(second)), day(date, stamp, item(third)),
            day("2030-01-01", stamp, item("00000000-0000-0000-0000-000000000009", "emoji", "🪿")))
        val result = read(text).merge(local, setOf("2026-11-24"))
        assertEquals(RecordImport.Counts(2, 1, 1), result.counts)
        assertNull(result.journal.days["2026-11-24"])
        assertEquals(stamp, result.journal.updatedAt[date])
        assertEquals(stamp, result.journal.updatedAt["2030-01-01"])
        assertEquals("🪿", result.journal.days["2030-01-01"]!!.single().value)
    }

    @Test fun emptyDaysAndOptionalExtraFieldsAreNoOps() {
        val local = Journal()
        assertSame(local, read(archive()).merge(local, emptySet()).journal)
        assertSame(local, read(archive(day()).replace("\"version\":", "\"extra\":true,\"version\":")).merge(local, emptySet()).journal)
    }

    @Test fun invalidBackupIsRejectedInFull() {
        val valid = archive(day(date, stamp, item()))
        val invalid = listOf(
            "{}", "[]", valid + "{}", valid.replace("\"version\":1", "\"version\":\"1\""),
            valid.replace("\"version\":1", "\"version\":2"), valid.replace("\"version\":1,", ""),
            valid.replace("\"days\"", "\"daysMissing\""), valid.replace(date, "2026-02-29"),
            valid.replace(date, "0000-01-01"), valid.replace(stamp, "2026-11-25"),
            valid.replace(stamp, "2026-11-25T00:00:00+18:01"), valid.replace("\"updatedAt\"", "\"missing\""),
            valid.replace("\"id\"", "\"missing\""), valid.replace(first, "1-1-1-1-1"), valid.replace("word", "future"),
            valid.replace("\" 산책 \"", "123"), valid.replace(" 산책 ", "   "),
            archive(day(date, stamp, item(kind = "time", value = "24:02"))),
            archive(day(date, stamp, item()), day(date, stamp, item(second))),
            archive(day(date, stamp, item()), day("2026-11-24", stamp, item(first.uppercase()))),
        )
        for (text in invalid) {
            assertTrue("Accepted invalid input: $text", runCatching { read(text) }.isFailure)
        }
    }
}
