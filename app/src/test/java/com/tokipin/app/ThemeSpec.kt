package com.tokipin.app

import com.tokipin.app.rules.ThemeRules
import com.tokipin.app.ui.ThemeKey
import com.tokipin.app.ui.TkPalettes
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import kotlin.math.roundToInt

/** The v0.10 `theme` groups and the v0.11 start-sheet groups (theme.cjs) and values (themes.json); called from [UxSpecCasesTest]. */
object ThemeSpec {
    val GROUPS = setOf("themeStored", "themePick", "themeContrast", "themePicker", "rabbitStyle",
        "startThemeDots", "startThemePick", "startThemeStart")

    private fun JsonObject.f(key: String) = this[key]!!.jsonPrimitive.float
    private fun JsonObject.s(key: String) = this[key]!!.jsonPrimitive.content

    /** Constants and every role value of every theme match what the app draws with. */
    fun constants(spec: JsonObject) {
        val t = spec["theme"]!!.jsonObject
        assertEquals(ThemeRules.DEFAULT, t.s("default"))
        assertEquals(ThemeRules.ORDER, t["order"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals(ThemeRules.ORDER, ThemeKey.entries.map { it.key })
        assertEquals(ThemeRules.DEFAULT, ThemeKey.DEFAULT.key)
        assertEquals(ThemeRules.CROSSFADE_MS, t["crossfadeMs"]!!.jsonPrimitive.int)
        assertEquals(ThemeRules.CROSSFADE_MS, com.tokipin.app.ui.THEME_FADE_MS)
        val p = t["picker"]!!.jsonObject
        assertEquals(ThemeRules.SIDE_PADDING, p.f("sidePadding"))
        assertEquals(ThemeRules.COLUMN_GAP, p.f("columnGap"))
        assertEquals(ThemeRules.ROW_GAP, p.f("rowGap"))
        assertEquals(ThemeRules.TILE_HEIGHT, p.f("tileHeight"))
        assertEquals(ThemeRules.TILE_RADIUS, p.f("tileRadius"))
        assertEquals(ThemeRules.BORDER, p.f("border"))
        assertEquals(ThemeRules.SELECTED_BORDER, p.f("selectedBorder"))
        assertEquals(ThemeRules.NAME_GAP, p.f("nameGap"))
        assertEquals(ThemeRules.NAME_INSET, p.f("nameInset"))
        assertEquals(ThemeRules.CHECK_SIZE, p.f("checkSize"))
        assertEquals(ThemeRules.CHECK_GAP, p.f("checkGap"))
        val s = t["startSheet"]!!.jsonObject
        assertEquals(ThemeRules.START_DOT, s.f("dotSize"))
        assertEquals(ThemeRules.START_DOT_GAP, s.f("dotGap"))
        assertEquals(ThemeRules.START_ACCENT_DOT, s.f("accentDot"))
        assertEquals(ThemeRules.START_DOT_BORDER, s.f("dotBorder"))
        assertEquals(ThemeRules.START_RING, s.f("ringSize"))
        assertEquals(ThemeRules.START_RING_WIDTH, s.f("ringWidth"))
        assertEquals(ThemeRules.START_TITLE_TO_DOTS, s.f("titleToDots"))
        assertEquals(ThemeRules.START_DOTS_TO_HINT, s.f("dotsToHint"))
        assertEquals(ThemeRules.START_HINT_TO_START, s.f("hintToStart"))
        assertEquals("text.secondary", s.s("hintRole"))
        val rabbit = t["rabbit"]!!.jsonObject
        assertEquals(ThemeRules.RABBIT_SILHOUETTE_MAX, rabbit.f("silhouetteMax"))
        assertEquals(ThemeRules.RABBIT_BODY_OPACITY, rabbit.f("bodyOpacity"))
        assertEquals("cocoa", t["launch"]!!.jsonObject.s("theme"))
        assertEquals("cocoa", t["appIcon"]!!.jsonObject.s("theme"))

        // themes.json sits next to the spec JSON and holds the same values as the `theme` section.
        val values = Json.parseToJsonElement(
            ThemeSpec::class.java.classLoader!!.getResource("themes.json")!!.readText(),
        ).jsonObject
        assertEquals(t["themes"], values["themes"])
        val roles = t["roles"]!!.jsonArray.map { it.jsonPrimitive.content }
        for (key in ThemeKey.entries) {
            val palette = TkPalettes.of(key).roles
            assertEquals(roles, palette.keys.toList())
            val theme = values["themes"]!!.jsonObject[key.key]!!.jsonObject
            for (role in roles) {
                val v = theme[role]!!
                val (hex, alpha) = if (v is JsonPrimitive) v.content to 1f
                    else v.jsonObject.s("color") to v.jsonObject.f("alpha")
                val c = palette.getValue(role)
                val actual = "#%02X%02X%02X".format((c.red * 255).roundToInt(), (c.green * 255).roundToInt(), (c.blue * 255).roundToInt())
                assertEquals("${key.key} $role", hex.uppercase(), actual)
                assertEquals("${key.key} $role alpha", alpha, c.alpha, 0.003f)
            }
        }
    }

    fun run(group: String, id: String, g: JsonObject, e: JsonObject) {
        when (group) {
            "themeStored" -> {
                val stored = g["stored"]
                val value: Any? = when {
                    stored == null || stored is JsonNull -> null
                    stored is JsonPrimitive && stored.isString -> stored.content
                    else -> stored
                }
                assertEquals(id, e.s("theme"), ThemeRules.stored(value))
                assertEquals(id, e.s("theme"), ThemeKey.parse(value as? String).key)
            }
            "themePick" -> {
                val r = ThemeRules.pick(g.s("current"), g.s("tapped"), g["haptics"]!!.jsonPrimitive.boolean, g["reduceMotion"]!!.jsonPrimitive.boolean)
                assertEquals(id, e.s("theme"), r.theme)
                assertEquals(id, e["changed"]!!.jsonPrimitive.boolean, r.changed)
                assertEquals(id, (e["haptic"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content, r.haptic)
                assertEquals(id, e["crossfadeMs"]!!.jsonPrimitive.int, r.crossfadeMs)
            }
            "themeContrast" -> {
                val palette = TkPalettes.of(ThemeKey.parse(g.s("theme"))).roles
                fun hex(role: String) = palette.getValue(role).let {
                    "#%02X%02X%02X".format((it.red * 255).roundToInt(), (it.green * 255).roundToInt(), (it.blue * 255).roundToInt())
                }
                val ratio = ThemeRules.contrast(hex(g.s("foreground")), hex(g.s("background")))
                assertEquals(id, e.f("ratio"), ratio, 1e-4f)
                assertEquals(id, e["passes"]!!.jsonPrimitive.boolean, ratio >= g.f("minimum"))
            }
            "themePicker" -> {
                val r = ThemeRules.picker(g.f("sheetWidth"), g.f("widestName"))
                assertEquals(id, e["columns"]!!.jsonPrimitive.int, r.columns)
                assertEquals(id, e.f("tileWidth"), r.tileWidth, 1e-3f)
            }
            "startThemeDots" -> {
                val stored = g["stored"]
                val r = ThemeRules.startThemeDots(if (stored is JsonPrimitive && stored.isString) stored.content else null)
                assertEquals(id, e["dots"]!!.jsonArray.map { it.jsonPrimitive.content }, r.dots)
                assertEquals(id, ThemeKey.entries.map { it.key }, r.dots)
                assertEquals(id, e.s("ringed"), r.ringed)
            }
            "startThemePick" -> {
                val r = ThemeRules.startThemePick(g.s("current"), g.s("tapped"), g["haptics"]!!.jsonPrimitive.boolean, g["reduceMotion"]!!.jsonPrimitive.boolean)
                assertEquals(id, e.s("theme"), r.pick.theme)
                assertEquals(id, e["changed"]!!.jsonPrimitive.boolean, r.pick.changed)
                assertEquals(id, (e["haptic"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content, r.pick.haptic)
                assertEquals(id, e["crossfadeMs"]!!.jsonPrimitive.int, r.pick.crossfadeMs)
                assertEquals(id, (e["saved"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content, r.saved)
                assertEquals(id, e["sheetOpen"]!!.jsonPrimitive.boolean, r.sheetOpen)
            }
            "startThemeStart" -> {
                val (theme, open) = ThemeRules.startThemeStart(g.s("current"))
                assertEquals(id, e.s("theme"), theme)
                assertEquals(id, e["sheetOpen"]!!.jsonPrimitive.boolean, open)
            }
            "rabbitStyle" -> assertEquals(id, e.s("style"), if (ThemeRules.rabbitIsSilhouette(g.f("height"))) "silhouette" else "glass")
        }
    }
}
