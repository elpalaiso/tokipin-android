package com.tokipin.app

import com.tokipin.app.rules.LargeText
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import java.time.LocalDate

/** The v0.9 `calendarText` groups (calendar-text.cjs) against [LargeText]; called from [UxSpecCasesTest]. */
object CalendarTextSpec {
    val GROUPS = setOf("miniMonthDays", "monthCell", "monthWeekdays", "weekRail", "monthRail")

    private fun JsonObject.f(key: String) = this[key]!!.jsonPrimitive.float
    private fun JsonObject.s(key: String) = this[key]!!.jsonPrimitive.content

    /** The top-level constants match the ones the app draws with. */
    fun constants(spec: JsonObject) {
        val c = spec["calendarText"]!!.jsonObject
        val dots = c["yearDots"]!!.jsonObject
        assertEquals(LargeText.RECORDED_DOT, dots.f("recordedDot"))
        assertEquals(LargeText.OTHER_DOT, dots.f("otherDot"))
        assertEquals(LargeText.OTHER_DOT_OPACITY, dots.f("otherDotOpacity"))
        val cell = c["monthCell"]!!.jsonObject
        assertEquals(LargeText.MONTH_CELL_SIDE, cell.f("sidePadding"))
        assertEquals(LargeText.PREVIEW_SAMPLE, cell.s("previewSample"))
        val rail = c["weekRail"]!!.jsonObject
        assertEquals(LargeText.WEEK_RAIL_GAP, rail.f("circleGap"))
        assertEquals(LargeText.WEEK_CIRCLE_MIN, rail.f("circleMin"))
        assertEquals(LargeText.WEEK_CIRCLE_PADDING, rail.f("circlePadding"))
        val month = c["monthRail"]!!.jsonObject
        assertEquals(LargeText.CAPSULE_MIN_WIDTH, month.f("capsuleMinWidth"))
        assertEquals(LargeText.CAPSULE_MIN_HEIGHT, month.f("capsuleMinHeight"))
        assertEquals(LargeText.CAPSULE_PADDING_X, month.f("capsulePaddingX"))
        assertEquals(LargeText.CAPSULE_PADDING_Y, month.f("capsulePaddingY"))
        assertEquals(LargeText.RAIL_SLOT_GAP, month.f("slotGap"))
        assertEquals(LargeText.RAIL_MAX_SHARE, month["maxShare"]!!.jsonPrimitive.int)
    }

    fun run(group: String, id: String, g: JsonObject, e: JsonObject) {
        when (group) {
            "miniMonthDays" -> assertEquals(id, e.s("days"),
                if (LargeText.miniMonthDigits(g.f("cellWidth"), g.f("numberWidth"))) "numbers" else "dots")
            "monthCell" -> {
                val r = LargeText.monthCell(
                    g.f("columnWidth"), g.f("numberWidth"), g.f("previewWidth"), g["itemCount"]!!.jsonPrimitive.int,
                    g["countWidth"]?.jsonPrimitive?.floatOrNull ?: 0f,
                )
                assertEquals(id, e.s("content"), r.content.name.lowercase())
                assertEquals(id, e.f("numberScale"), r.numberScale, 1e-4f)
                val count = e["countScale"]?.jsonPrimitive?.floatOrNull
                if (count == null) assertNull(id, r.countScale) else assertEquals(id, count, r.countScale!!, 1e-4f)
            }
            "monthWeekdays" -> {
                val (veryShort, scale) = LargeText.monthWeekdays(g.f("columnWidth"), g.f("shortWidth"), g.f("veryShortWidth"))
                assertEquals(id, e.s("names"), if (veryShort) "veryShort" else "short")
                assertEquals(id, e.f("scale"), scale, 1e-4f)
            }
            "weekRail" -> {
                val circle = LargeText.weekRailCircle(g.f("numberHeight"))
                val days = LargeText.weekRailDays(g.f("railWidth"), LargeText.weekRailColumn(circle, g.f("weekdayWidth")))
                val selected = LocalDate.parse(g.s("selected"))
                val first = LargeText.weekRailStart(selected, days, LocalDate.parse(g.s("weekStart")))
                assertEquals(id, e["visible"]!!.jsonPrimitive.int, days)
                assertEquals(id, e.f("circle"), circle)
                assertEquals(id, e.s("first"), first.toString())
                assertEquals(id, e.s("last"), first.plusDays(days - 1L).toString())
                assertEquals(id, e["step"]!!.jsonPrimitive.int, days)
                // The step pages by that many days (a week at 7).
                assertEquals(id, selected.plusDays(days.toLong()), LargeText.weekRailStep(selected, days, 1))
            }
            "monthRail" -> {
                val capsule = LargeText.railCapsule(g.f("numberWidth"), g.f("numberHeight"))
                val ec = e["capsule"]!!.jsonObject
                assertEquals(id, ec.f("width"), capsule.width)
                assertEquals(id, ec.f("height"), capsule.height)
                assertEquals(id, e.f("slot"), LargeText.railSlot(g.f("railWidth"), capsule.width))
            }
            else -> error("unknown group $group")
        }
    }
}
