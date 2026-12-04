package com.tokipin.app.data

import java.time.LocalDate

/** Release builds omit debug commands that replace the personal journal. */
object SampleData {
    const val AVAILABLE = false

    @Suppress("UNUSED_PARAMETER")
    fun journal(pack: SamplePack, today: LocalDate = LocalDate.now(), years: Long = 3): Journal = Journal()

    @Suppress("UNUSED_PARAMETER")
    fun large(pack: SamplePack): Journal = Journal()
}
