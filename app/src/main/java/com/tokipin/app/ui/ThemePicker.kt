package com.tokipin.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tokipin.app.R
import com.tokipin.app.rules.NavEvent
import com.tokipin.app.rules.ThemeRules

@get:StringRes
val ThemeKey.nameRes: Int
    get() = when (this) {
        ThemeKey.COCOA -> R.string.theme_cocoa
        ThemeKey.MOON -> R.string.theme_moon
        ThemeKey.SAGE -> R.string.theme_sage
        ThemeKey.INK -> R.string.theme_ink
    }

private val NameStyle get() = TkType.body.copy(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Normal)

/**
 * 테마 inside the settings sheet (Figma 727:696; Native UX v0.10 `theme.picker`): ‹ and the title,
 * then the four previews in the order of [ThemeKey], two per row while the widest name fits under
 * one, else one per row. A tap applies the theme at once; the sheet stays open.
 */
@Composable
internal fun ThemePage(onBack: () -> Unit) {
    val haptics = LocalHaptics.current
    val current = TkTheme.key
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 28.dp).testTag("themePage")) {
        Row(Modifier.padding(start = 14.dp, top = 6.dp, end = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassBackCapsule(null, stringResource(R.string.cd_back_to_settings), onBack, Modifier.testTag("themeBack"))
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.settings_theme), style = boldTitle(25.sp, 36.sp), modifier = Modifier.semantics { heading() })
        }
        val names = ThemeKey.entries.map { stringResource(it.nameRes) }
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val style = NameStyle
        val widest = remember(names, density, measurer) {
            with(density) { names.maxOf { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width }.toDp().value }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 22.dp)) {
            val layout = ThemeRules.picker(maxWidth.value, widest)
            Column(
                Modifier.padding(horizontal = ThemeRules.SIDE_PADDING.dp).selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(ThemeRules.ROW_GAP.dp),
            ) {
                ThemeKey.entries.chunked(layout.columns).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(ThemeRules.COLUMN_GAP.dp)) {
                        row.forEach { key ->
                            ThemeTile(key, names[key.ordinal], key == current, layout.tileWidth) {
                                if (TkTheme.choose(key)) haptics.report(NavEvent.THEME_PICK)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One preview and its name; the whole of it is the touch target, read as the theme's name. */
@Composable
private fun ThemeTile(key: ThemeKey, name: String, selected: Boolean, width: Float, onClick: () -> Unit) {
    val p = key.palette
    val shape = RoundedCornerShape(ThemeRules.TILE_RADIUS.dp)
    Column(
        Modifier.width(width.dp)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = name }
            .testTag("theme_${key.key}"),
    ) {
        Box(
            Modifier.fillMaxWidth().height(ThemeRules.TILE_HEIGHT.dp)
                .clip(shape)
                .background(backgroundBrush(p))
                .border(
                    if (selected) ThemeRules.SELECTED_BORDER.dp else ThemeRules.BORDER.dp,
                    if (selected) p.accentFill else p.lineCardBorder, shape,
                )
                .clearAndSetSemantics { },
        ) {
            // Accent dot, one card with a line of text, and the rabbit in the corner (Figma 727:696).
            Box(Modifier.offset(14.dp, 14.dp).size(20.dp).background(p.accentFill, CircleShape))
            Box(
                Modifier.offset(14.dp, 48.dp).size(82.dp, 28.dp)
                    .background(p.surfaceCard, RoundedCornerShape(8.dp))
                    .border(1.dp, p.lineCardBorder, RoundedCornerShape(8.dp)),
            ) {
                Box(Modifier.align(Alignment.CenterStart).padding(start = 10.dp).size(46.dp, 3.dp).background(p.textPrimary, CircleShape))
            }
            GlassRabbit(
                Modifier.align(Alignment.BottomEnd).size(66.dp, (66 * RabbitArt.HEIGHT / RabbitArt.WIDTH).dp),
                palette = p,
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(top = ThemeRules.NAME_GAP.dp, start = ThemeRules.NAME_INSET.dp, end = ThemeRules.NAME_INSET.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(name, style = NameStyle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(ThemeRules.CHECK_GAP.dp))
            Box(Modifier.size(ThemeRules.CHECK_SIZE.dp), contentAlignment = Alignment.Center) {
                if (selected) {
                    Box(Modifier.size(ThemeRules.CHECK_SIZE.dp).background(p.accentFill, CircleShape), contentAlignment = Alignment.Center) {
                        TkIcon(R.drawable.ic_check, size = 14.dp, tint = p.accentOn)
                    }
                }
            }
        }
    }
}
