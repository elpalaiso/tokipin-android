package com.tokipin.app

import com.tokipin.app.rules.RecordedMonths
import org.junit.Assert.assertEquals
import org.junit.Test

/** Month rail slots follow the measured capsule (large-text R-A), never under 64 or over a third. */
class RailSlotsTest {
    @Test fun theDefaultCapsuleKeepsTwoMonthsEachSideOnPhones() {
        assertEquals(2, RecordedMonths.sideSlots(390f, 48f))
        assertEquals(2, RecordedMonths.sideSlots(320f, 48f))
        assertEquals(5, RecordedMonths.sideSlots(1200f, 48f))
    }

    @Test fun aWiderCapsuleWidensTheSlot() {
        // 70 + 12 = 82 per slot: 390 holds 4.7 slots, one month each side.
        assertEquals(1, RecordedMonths.sideSlots(390f, 70f))
        assertEquals(3, RecordedMonths.sideSlots(600f, 70f))
    }

    @Test fun oneMonthStaysOnEachSideHoweverLargeTheText() {
        assertEquals(1, RecordedMonths.sideSlots(300f, 400f))
    }
}
