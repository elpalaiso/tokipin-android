package com.tokipin.app.ui

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * The four colour themes (tokipin `native-spec/proposals/themes.md`, values from
 * `themes/themes.draft.json`, Figma 13 · 색 테마·캐릭터 확정안 712:377). All are dark; a theme changes
 * colours only, never layout, text size or the glass shapes. Order is the order of the picker.
 */
enum class ThemeKey(val key: String) {
    MOON("moon"), COCOA("cocoa"), SAGE("sage"), INK("ink");

    val palette: TkPalette get() = TkPalettes.of(this)

    companion object {
        /** 달밤 since UX v0.13 (was 코코아). A saved key, cocoa included, stays. */
        val DEFAULT = MOON

        /** A missing, unknown or retired key reads as the default, moon (UX v0.13 `themeStored`). */
        fun parse(key: String?): ThemeKey = entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}

/**
 * The 22 colour roles. Screens use only these names (through [Tk]); a value with a percentage in the
 * proposal is kept here with that alpha.
 */
@Immutable
data class TkPalette(
    val backgroundTop: Color,
    val backgroundMiddle: Color,
    val backgroundBottom: Color,
    val surfaceCard: Color,
    val surfaceSheet: Color,
    val surfaceSheetRow: Color,
    val surfaceEmpty: Color,
    val glassFill: Color,
    val glassBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accentFill: Color,
    val accentOn: Color,
    val lineDivider: Color,
    val lineCardBorder: Color,
    val dangerFill: Color,
    val dangerSoft: Color,
    val dangerText: Color,
    val rabbitLight: Color,
    val rabbitDark: Color,
    val rabbitEye: Color,
) {
    /** Role key (as in the proposal) → colour, in the proposal's order. */
    val roles: Map<String, Color>
        get() = linkedMapOf(
            "background.top" to backgroundTop, "background.middle" to backgroundMiddle, "background.bottom" to backgroundBottom,
            "surface.card" to surfaceCard, "surface.sheet" to surfaceSheet, "surface.sheetRow" to surfaceSheetRow,
            "surface.empty" to surfaceEmpty, "glass.fill" to glassFill, "glass.border" to glassBorder,
            "text.primary" to textPrimary, "text.secondary" to textSecondary, "text.muted" to textMuted,
            "accent.fill" to accentFill, "accent.on" to accentOn, "line.divider" to lineDivider,
            "line.cardBorder" to lineCardBorder, "danger.fill" to dangerFill, "danger.soft" to dangerSoft,
            "danger.text" to dangerText, "rabbit.light" to rabbitLight, "rabbit.dark" to rabbitDark, "rabbit.eye" to rabbitEye,
        )

    /** Every role blended towards [to]; used for the 0.2 s cross-fade when the theme changes. */
    fun lerp(to: TkPalette, fraction: Float): TkPalette {
        if (fraction <= 0f) return this
        if (fraction >= 1f) return to
        fun m(a: Color, b: Color) = lerp(a, b, fraction)
        return TkPalette(
            m(backgroundTop, to.backgroundTop), m(backgroundMiddle, to.backgroundMiddle), m(backgroundBottom, to.backgroundBottom),
            m(surfaceCard, to.surfaceCard), m(surfaceSheet, to.surfaceSheet), m(surfaceSheetRow, to.surfaceSheetRow),
            m(surfaceEmpty, to.surfaceEmpty), m(glassFill, to.glassFill), m(glassBorder, to.glassBorder),
            m(textPrimary, to.textPrimary), m(textSecondary, to.textSecondary), m(textMuted, to.textMuted),
            m(accentFill, to.accentFill), m(accentOn, to.accentOn), m(lineDivider, to.lineDivider),
            m(lineCardBorder, to.lineCardBorder), m(dangerFill, to.dangerFill), m(dangerSoft, to.dangerSoft),
            m(dangerText, to.dangerText), m(rabbitLight, to.rabbitLight), m(rabbitDark, to.rabbitDark), m(rabbitEye, to.rabbitEye),
        )
    }
}

private fun rgb(hex: Long) = Color(0xFF000000 or hex)
private fun rgba(hex: Long, alpha: Float) = Color(0xFF000000 or hex).copy(alpha = alpha)

object TkPalettes {
    val cocoa = TkPalette(
        backgroundTop = rgb(0x3A2E2C), backgroundMiddle = rgb(0x2B2221), backgroundBottom = rgb(0x33262B),
        surfaceCard = rgb(0x1C1615), surfaceSheet = rgb(0x3A2D2B), surfaceSheetRow = rgb(0x4A3A37),
        surfaceEmpty = rgba(0xFFFFFF, 0.08f), glassFill = rgba(0x8A6E66, 0.18f), glassBorder = rgba(0xF0D8C8, 0.6f),
        textPrimary = rgb(0xF7EFE6), textSecondary = rgb(0xD9C8BC), textMuted = rgb(0xA8968B),
        accentFill = rgb(0xF4B89C), accentOn = rgb(0x46251A),
        lineDivider = rgba(0xF0D8C8, 0.16f), lineCardBorder = rgba(0xF0D8C8, 0.18f),
        dangerFill = rgb(0x8C4840), dangerSoft = rgb(0x4A2C28), dangerText = rgb(0xF6BBAA),
        rabbitLight = rgb(0xEFE1D4), rabbitDark = rgb(0xC2A896), rabbitEye = rgb(0x1C1311),
    )
    val moon = TkPalette(
        backgroundTop = rgb(0x232C44), backgroundMiddle = rgb(0x181E30), backgroundBottom = rgb(0x251F33),
        surfaceCard = rgb(0x101522), surfaceSheet = rgb(0x1E2538), surfaceSheetRow = rgb(0x2A3350),
        surfaceEmpty = rgba(0xFFFFFF, 0.08f), glassFill = rgba(0x6A78A0, 0.18f), glassBorder = rgba(0xC8D2F0, 0.63f),
        textPrimary = rgb(0xF5F2E8), textSecondary = rgb(0xBFC8DC), textMuted = rgb(0x8F99B2),
        accentFill = rgb(0xF3D58C), accentOn = rgb(0x3B2F0E),
        lineDivider = rgba(0xC8D2F0, 0.16f), lineCardBorder = rgba(0xC8D2F0, 0.18f),
        dangerFill = rgb(0x8A4650), dangerSoft = rgb(0x43293A), dangerText = rgb(0xF4B8B8),
        rabbitLight = rgb(0xDDE2F0), rabbitDark = rgb(0x8E9BC0), rabbitEye = rgb(0x111728),
    )
    val sage = TkPalette(
        backgroundTop = rgb(0x3D4A50), backgroundMiddle = rgb(0x333D37), backgroundBottom = rgb(0x473F3B),
        surfaceCard = rgb(0x252C29), surfaceSheet = rgb(0x2E3833), surfaceSheetRow = rgb(0x3A4640),
        surfaceEmpty = rgba(0xFFFFFF, 0.10f), glassFill = rgba(0x64716A, 0.18f), glassBorder = rgba(0xD2DAD1, 0.63f),
        textPrimary = rgb(0xF3F3EC), textSecondary = rgb(0xC3CDC5), textMuted = rgb(0x9AA59D),
        accentFill = rgb(0xBBD2F2), accentOn = rgb(0x263746),
        lineDivider = rgba(0xD2DAD1, 0.18f), lineCardBorder = rgba(0xD2DAD1, 0.20f),
        dangerFill = rgb(0x7E4A45), dangerSoft = rgb(0x4A3632), dangerText = rgb(0xF0B8AE),
        rabbitLight = rgb(0xDCE3D6), rabbitDark = rgb(0x9FAE9A), rabbitEye = rgb(0x1B231E),
    )
    val ink = TkPalette(
        backgroundTop = rgb(0x242527), backgroundMiddle = rgb(0x1A1B1C), backgroundBottom = rgb(0x201E1D),
        surfaceCard = rgb(0x101112), surfaceSheet = rgb(0x262729), surfaceSheetRow = rgb(0x333437),
        surfaceEmpty = rgba(0xFFFFFF, 0.07f), glassFill = rgba(0x808080, 0.18f), glassBorder = rgba(0xFFFFFF, 0.5f),
        textPrimary = rgb(0xF3F3EC), textSecondary = rgb(0xC4C6C4), textMuted = rgb(0x949694),
        accentFill = rgb(0xEDEDE6), accentOn = rgb(0x1C1D1E),
        lineDivider = rgba(0xFFFFFF, 0.14f), lineCardBorder = rgba(0xFFFFFF, 0.16f),
        dangerFill = rgb(0x7E4744), dangerSoft = rgb(0x3A2A29), dangerText = rgb(0xF0B8AE),
        rabbitLight = rgb(0xE6E6E0), rabbitDark = rgb(0xA4A5A1), rabbitEye = rgb(0x101011),
    )

    fun of(key: ThemeKey): TkPalette = when (key) {
        ThemeKey.COCOA -> cocoa
        ThemeKey.MOON -> moon
        ThemeKey.SAGE -> sage
        ThemeKey.INK -> ink
    }
}

/**
 * The chosen theme, app-wide (the sample tour and the personal journal share it). [palette] is what
 * screens draw with: it follows [key], blended over 0.2 s by [ThemeCrossfade] unless motion is
 * reduced. Kept in a device-only preferences file that backup and device transfer leave out, so a
 * new device starts from the default theme (moon); never in the records export.
 */
object TkTheme {
    var key by mutableStateOf(ThemeKey.DEFAULT)
        private set
    var palette by mutableStateOf(ThemeKey.DEFAULT.palette)
        internal set

    private var prefs: android.content.SharedPreferences? = null

    /** Reads the stored key once, before the first frame; the palette starts there without a fade. */
    fun load(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        key = ThemeKey.parse(p.getString(KEY, null))
        palette = key.palette
    }

    /** Applies [new] at once and stores it. Returns false (nothing happens) when it is already chosen. */
    fun choose(new: ThemeKey): Boolean {
        if (new == key) return false
        key = new
        prefs?.edit()?.putString(KEY, new.key)?.apply()
        return true
    }

    /** Tests: back to the default without touching storage. */
    internal fun resetForTest(to: ThemeKey = ThemeKey.DEFAULT) {
        key = to
        palette = to.palette
    }

    const val PREFS = "tokipin.device"
    const val KEY = "theme"
}

/** Glass fill stops of the Android "dark" glass (Figma 561:7224), as offsets of [TkPalette.glassFill]. */
internal object GlassShades {
    /** (position, towards white (+) or black (−), alpha) fitted to the sage values the design drew. */
    val fill = listOf(
        Triple(0.0968f, 0.30f, 0x90 / 255f), Triple(0.29f, 0.03f, 0xA2 / 255f),
        Triple(0.726f, -0.40f, 0xA5 / 255f), Triple(0.903f, 0.08f, 0x88 / 255f),
    )
    /** (position, share of the glass base mixed into the border colour, alpha). */
    val edge = listOf(
        Triple(0f, 0f, 0xA0 / 255f), Triple(0.38f, 0.72f, 0x95 / 255f),
        Triple(0.75f, 0.94f, 0x88 / 255f), Triple(1f, 0.25f, 0xA0 / 255f),
    )

    fun shade(base: Color, amount: Float): Color =
        if (amount >= 0f) lerp(base, Color.White, amount) else lerp(base, Color.Black, -amount)
}
