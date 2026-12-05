package com.tokipin.app.rules

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Native UX v0.10 `theme` (theme.cjs; proposal tokipin `native-spec/proposals/themes.md`): what is
 * stored, what a tap in the picker does, the picker's columns and the rabbit's style. Colours
 * themselves live in `ui/ThemeColors.kt`.
 */
object ThemeRules {
    /** Keys in the picker's order: the default, 달밤, first (UX v0.13). */
    val ORDER = listOf("moon", "cocoa", "sage", "ink")
    /** UX v0.13: 달밤 is the default (was 코코아 up to v0.12). */
    const val DEFAULT = "moon"
    const val CROSSFADE_MS = 200

    // Picker metrics (Figma 727:696).
    const val SIDE_PADDING = 24f
    const val COLUMN_GAP = 16f
    const val ROW_GAP = 24f
    const val TILE_HEIGHT = 124f
    const val TILE_RADIUS = 16f
    const val BORDER = 1f
    const val SELECTED_BORDER = 2.5f
    const val NAME_GAP = 10f
    const val NAME_INSET = 2f
    const val CHECK_SIZE = 22f
    const val CHECK_GAP = 8f

    // v0.11 `theme.startSheet`: the colour dots on the tour's '내 기록 시작' sheet (Figma 740:685).
    // Same keys, order and storage as the picker; text grows with large text, the dots do not.
    /** Dot diameter, also its touch target. */
    const val START_DOT = 48f
    const val START_DOT_GAP = 16f
    const val START_ACCENT_DOT = 16f
    /** Hairline in the dot's own theme line.cardBorder. */
    const val START_DOT_BORDER = 1f
    /** Ring around the current theme's dot, in the current accent.fill; drawn outside the dot. */
    const val START_RING = 58f
    const val START_RING_WIDTH = 2f
    const val START_TITLE_TO_DOTS = 31f
    const val START_DOTS_TO_HINT = 20f
    const val START_HINT_TO_START = 24f

    /** At this height and below the rabbit is the flat folded-ear silhouette. */
    const val RABBIT_SILHOUETTE_MAX = 24f
    const val RABBIT_BODY_OPACITY = 0.62f

    /** The theme for a stored value; anything that is not one of the keys reads as moon. */
    fun stored(value: Any?): String = if (value is String && value in ORDER) value else DEFAULT

    data class Pick(val theme: String, val changed: Boolean, val haptic: String?, val crossfadeMs: Int)

    fun pick(current: String, tapped: String, haptics: Boolean, reduceMotion: Boolean): Pick =
        if (tapped == current) Pick(current, false, null, 0)
        else Pick(tapped, true, if (haptics) "selection" else null, if (reduceMotion) 0 else CROSSFADE_MS)

    data class StartDots(val dots: List<String>, val ringed: String)
    data class StartPick(val pick: Pick, val saved: String?, val sheetOpen: Boolean)

    /** v0.11 `startThemeDots`: the dots in picker order, the ring on what [stored] reads as. */
    fun startThemeDots(stored: Any?) = StartDots(ORDER, stored(stored))

    /** v0.11 `startThemePick`: like [pick], saved at once when it changed; the sheet stays. */
    fun startThemePick(current: String, tapped: String, haptics: Boolean, reduceMotion: Boolean): StartPick {
        val p = pick(current, tapped, haptics, reduceMotion)
        return StartPick(p, if (p.changed) p.theme else null, sheetOpen = true)
    }

    /** v0.11 `startThemeStart`: 시작 keeps [current] and closes the sheet. Returns (theme, sheetOpen). */
    fun startThemeStart(current: String) = current to false

    data class Picker(val columns: Int, val tileWidth: Float)

    /** Two previews per row while the widest name, its check and insets fit under one tile. */
    fun picker(sheetWidth: Float, widestName: Float): Picker {
        val content = sheetWidth - 2 * SIDE_PADDING
        val half = (content - COLUMN_GAP) / 2
        val needed = widestName + 2 * NAME_INSET + CHECK_GAP + CHECK_SIZE
        return if (needed <= half) Picker(2, round3(half)) else Picker(1, round3(content))
    }

    fun rabbitIsSilhouette(height: Float): Boolean = height <= RABBIT_SILHOUETTE_MAX

    /** WCAG contrast of two opaque "#RRGGBB" colours, to two decimals. */
    fun contrast(foreground: String, background: String): Float {
        val a = luminance(foreground)
        val b = luminance(background)
        return ((max(a, b) + 0.05) / (min(a, b) + 0.05) * 100).roundToInt() / 100f
    }

    private fun channel(v: Int): Double {
        val c = v / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(hex: String): Double {
        val n = hex.removePrefix("#").toInt(16)
        return 0.2126 * channel((n shr 16) and 255) + 0.7152 * channel((n shr 8) and 255) + 0.0722 * channel(n and 255)
    }

    private fun round3(v: Float) = (v * 1000).roundToInt() / 1000f
}
