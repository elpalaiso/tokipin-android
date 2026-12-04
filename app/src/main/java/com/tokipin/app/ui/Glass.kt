package com.tokipin.app.ui

import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Figma 08 · Tokipin / Android / 글래스 표면 (561:7224): every button of the browse and editor
 * screens sits on one of these. 일반 is the translucent glass, 강조 the sage fill of a confirming
 * choice, 불투명 the solid surface used when the system asks for high-contrast text, and 누름 the
 * pressed state of any of them.
 */
enum class GlassSurface { Normal, Accent, Opaque, Pressed }

object GlassTokens {
    /** The CSS 152° direction of both gradients in the design. */
    private const val ANGLE = 152.0

    private val p get() = TkTheme.palette

    /** The glass gradient, shaded from the theme's glass.fill (sage gives the design's values). */
    val fill: List<Pair<Float, Color>>
        get() {
            val base = p.glassFill.copy(alpha = 1f)
            return GlassShades.fill.map { (at, shade, alpha) -> at to GlassShades.shade(base, shade).copy(alpha = alpha) }
        }
    /** The directional edge light: glass.border fading towards the glass colour. */
    val edge: List<Pair<Float, Color>>
        get() {
            val border = p.glassBorder.copy(alpha = 1f)
            val base = p.glassFill.copy(alpha = 1f)
            return GlassShades.edge.map { (at, mix, alpha) -> at to androidx.compose.ui.graphics.lerp(border, base, mix).copy(alpha = alpha) }
        }
    val accent get() = p.accentFill
    val opaque get() = p.surfaceSheetRow
    val pressed get() = androidx.compose.ui.graphics.lerp(p.surfaceSheetRow, p.textPrimary, 0.13f)

    /** Text on the 강조 surface, and the accent used for a confirming word on glass. */
    val onAccent get() = p.accentOn
    val sageText get() = p.accentFill

    /** A destructive word on glass (이날 기록 삭제), and 취소 on a dark sheet. */
    val dangerText get() = p.dangerText
    val cancelText get() = p.textPrimary

    /** A confirming word on glass (함께하기). */
    val confirmText get() = p.accentFill

    /** Labels of the onboarding controls (다음 · 시작). */
    val onboardingText get() = p.textPrimary

    /** Start and end of a CSS-angle gradient across a box of [size]. */
    fun line(size: Size): Pair<Offset, Offset> {
        val rad = Math.toRadians(ANGLE)
        val dx = sin(rad).toFloat()
        val dy = -cos(rad).toFloat()
        val half = (abs(size.width * dx) + abs(size.height * dy)) / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        return Offset(c.x - dx * half, c.y - dy * half) to Offset(c.x + dx * half, c.y + dy * half)
    }
}

/** Android's "high contrast text" accessibility setting turns glass into the opaque surface. */
val LocalHighContrast = staticCompositionLocalOf { false }

@Composable
fun rememberHighContrast(key: Any? = Unit): Boolean {
    val context = LocalContext.current
    return remember(context, key) {
        runCatching { Settings.Secure.getInt(context.contentResolver, "high_text_contrast_enabled", 0) == 1 }.getOrDefault(false)
    }
}

/** Draws [surface] (and the shared directional edge) inside [shape]. */
fun Modifier.glassSurface(surface: GlassSurface, shape: Shape = CircleShape): Modifier = this
    .clip(shape)
    .drawBehind {
        val outline: Outline = shape.createOutline(size, layoutDirection, this)
        val (start, end) = GlassTokens.line(size)
        when (surface) {
            GlassSurface.Normal -> drawOutline(outline, Brush.linearGradient(*GlassTokens.fill.toTypedArray(), start = start, end = end))
            GlassSurface.Accent -> drawOutline(outline, GlassTokens.accent)
            GlassSurface.Opaque -> drawOutline(outline, GlassTokens.opaque)
            GlassSurface.Pressed -> drawOutline(outline, GlassTokens.pressed)
        }
        // Solid surfaces carry the same edge at 48 % (Figma), the glass at full strength.
        val edgeAlpha = if (surface == GlassSurface.Normal) 1f else 0.48f
        val stroke = 1.dp.toPx()
        drawOutline(
            outline, Brush.linearGradient(*GlassTokens.edge.toTypedArray(), start = start, end = end),
            alpha = edgeAlpha, style = Stroke(width = stroke * 2), // half of it is clipped away
        )
    }

/**
 * A clickable glass shape: ripple and keyboard focus from [clickable], the pressed fill while
 * touched, the opaque fill under high-contrast text. 48dp is the minimum target either way.
 */
@Composable
fun Modifier.glassButton(
    onClick: () -> Unit,
    shape: Shape = CircleShape,
    accent: Boolean = false,
    enabled: Boolean = true,
    onClickLabel: String? = null,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val high = LocalHighContrast.current
    val surface = when {
        pressed -> GlassSurface.Pressed
        accent -> GlassSurface.Accent
        high -> GlassSurface.Opaque
        else -> GlassSurface.Normal
    }
    return this
        .defaultMinSize(48.dp, 48.dp)
        .glassSurface(surface, shape)
        .clickable(
            interactionSource = interaction, indication = ripple(), enabled = enabled,
            onClickLabel = onClickLabel, role = Role.Button, onClick = onClick,
        )
}

/** Button labels (Figma: Noto Sans KR Bold 16, line height 1.45). */
val GlassLabel = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 23.sp)

/**
 * Bold Korean titles (Figma: Noto Sans KR Bold). The system family, not DM Sans: Hangul falls
 * back from DM Sans at the regular weight, so a bold DM Sans title would show regular Hangul.
 */
fun boldTitle(size: androidx.compose.ui.unit.TextUnit, lineHeight: androidx.compose.ui.unit.TextUnit, color: Color = Tk.Primary) =
    GlassLabel.copy(fontSize = size, lineHeight = lineHeight, color = color)

/** A 48dp glass circle with one icon (editor back/✓/⋯, sheet close). */
@Composable
fun GlassIconButton(
    @DrawableRes icon: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    enabled: Boolean = true,
    tint: Color = Tk.Primary,
    accent: Boolean = false,
) {
    val color = if (accent) GlassTokens.onAccent else tint
    Box(
        modifier.size(size).glassButton(onClick, CircleShape, accent = accent, enabled = enabled).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { TkIcon(icon, tint = if (enabled) color else color.copy(alpha = 0.4f)) }
}

/**
 * A 48dp glass capsule with a label and an optional leading icon: 오늘, 다음, 시작, 메일로 보내기,
 * the sheet choices. [content] replaces the label when the button needs a custom row.
 */
@Composable
fun GlassCapsule(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes leading: Int? = null,
    color: Color = Tk.Primary,
    accent: Boolean = false,
    enabled: Boolean = true,
    horizontalPadding: Dp = 18.dp,
    style: TextStyle = GlassLabel,
    onClickLabel: String? = null,
    iconSize: Dp = 18.dp,
    iconGap: Dp = 8.dp,
) {
    Row(
        modifier
            .heightIn(min = 48.dp)
            .glassButton(onClick, CapsuleShape, accent = accent, enabled = enabled, onClickLabel = onClickLabel)
            .padding(horizontal = horizontalPadding, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val tint = if (accent) GlassTokens.onAccent else color
        if (leading != null) {
            TkIcon(leading, tint = tint, size = iconSize)
            Spacer(Modifier.width(iconGap))
        }
        Text(text, style = style.copy(color = if (enabled) tint else tint.copy(alpha = 0.45f)), textAlign = TextAlign.Center)
    }
}

/** Radius 28 on a 48dp height: a capsule. */
val CapsuleShape = RoundedCornerShape(28.dp)

/**
 * The browse toolbar (Figma 561:7255): one glass capsule holding 48dp icon buttons side by side
 * (보기 · 검색 · 설정, and 이날 더보기 last on a day with records).
 */
@Composable
fun GlassToolbar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.heightIn(min = 48.dp).glassSurface(if (LocalHighContrast.current) GlassSurface.Opaque else GlassSurface.Normal, CapsuleShape),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** The width of one [ToolbarButton]: 48dp, less (down to [TOOL_SLOT_MIN]) where the row is short. */
val LocalToolSlot = androidx.compose.runtime.compositionLocalOf { 48.dp }
val TOOL_SLOT_MIN = 36.dp

/** One 48 × 48dp button of [GlassToolbar]; it shows the pressed fill only under the finger. */
@Composable
fun ToolbarButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier
            .size(LocalToolSlot.current, 48.dp)
            .clip(CircleShape)
            .then(if (pressed) Modifier.glassSurface(GlassSurface.Pressed, CircleShape) else Modifier)
            .clickable(interactionSource = interaction, indication = ripple(), role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { TkIcon(icon, size = 23.dp) }
}

/** 52 × 48dp glass capsule with one icon: "+" and the pencil of the browse screens. */
@Composable
fun GlassIconCapsule(@DrawableRes icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.size(52.dp, 48.dp).glassButton(onClick, CapsuleShape).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { TkIcon(icon) }
}

/**
 * The ‹ back capsule (Figma 561:7352 · 561:7656): 14dp from the arrow to the edge, 8dp to the
 * label. Without a label it is the arrow alone (the editor and search).
 */
@Composable
fun GlassBackCapsule(
    label: String?,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    labelModifier: Modifier = Modifier,
) {
    Row(
        modifier
            .heightIn(min = 48.dp)
            .glassButton(onClick, CapsuleShape)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(start = 8.dp, end = if (label != null) 20.dp else 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TkIcon(com.tokipin.app.R.drawable.ic_back, size = 22.dp)
        if (label != null) {
            Text(label, style = GlassLabel.copy(color = Tk.Primary), maxLines = 1, modifier = labelModifier)
        }
    }
}
