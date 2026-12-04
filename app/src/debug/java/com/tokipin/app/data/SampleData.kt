package com.tokipin.app.data

import java.time.LocalDate

/** Debug-only seed replacement commands: the homepage generator in the app's language ([pack]). */
object SampleData {
    const val AVAILABLE = true

    fun itemsOn(date: LocalDate, pack: SamplePack) = SampleGenerator.itemsOn(date, pack)
    fun storyOn(date: LocalDate, pack: SamplePack) = SampleGenerator.storyOn(date, pack)
    fun start(today: LocalDate, years: Long = 3) = SampleGenerator.start(today, years)
    fun journal(pack: SamplePack, today: LocalDate = com.tokipin.app.rules.AppClock.today(), years: Long = 3) =
        SampleGenerator.journal(today, pack, years)

    /**
     * The shared large-data seed for speed checks (same as iOS "대용량 예시 넣기 (10년)"): the
     * homepage generator over the ten years ending on the review date, 2016-11-27 … 2026-11-26.
     */
    val LARGE_REFERENCE: LocalDate = LocalDate.of(2026, 11, 26)
    fun large(pack: SamplePack): Journal = journal(pack, LARGE_REFERENCE, years = 10)
}
