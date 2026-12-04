package com.tokipin.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult

/**
 * Looks for the two layout faults large text and narrow widths cause (tokipin
 * `native-spec/proposals/responsive-layout.md`, stage 2 "자동 화면 검증"), on the unmerged semantics
 * tree of every window the app shows:
 *
 * - **Cut text**: a text whose own layout overflows its box (clipped, or ellipsised past its
 *   lines), or any labelled node cut by a parent's clip along an axis nothing scrolls.
 * - **Overlap**: two labelled leaves (text or a content description, with no labelled node below
 *   them) whose boxes cross by more than 1dp both ways. Only leaves in the same scroll container,
 *   or both outside any, are compared: a glass bar floating over scrolled content is by design.
 *
 * Off-screen nodes (pager neighbours, scrolled-away rows) and unplaced ones are skipped.
 */
object LayoutAudit {
    /** Tags whose overlap with their siblings is intended. */
    private val overlapAllowed = setOf<String>()

    private class Leaf(val node: SemanticsNode, val bounds: Rect, val group: Int, val name: String)

    fun check(roots: List<SemanticsNode>, density: Float): List<String> {
        val tol = density // 1dp
        val problems = mutableListOf<String>()
        roots.forEach { root ->
            val leaves = mutableListOf<Leaf>()
            fun visit(node: SemanticsNode, group: Int, scrollX: Boolean, scrollY: Boolean, inMonthCell: Boolean) {
                val config = node.config
                val sx = scrollX || config.contains(SemanticsProperties.HorizontalScrollAxisRange)
                val sy = scrollY || config.contains(SemanticsProperties.VerticalScrollAxisRange)
                val g = if (sx != scrollX || sy != scrollY) node.id else group
                // Month cells show the first fragments on one ellipsised line by design (spec M-A).
                val cell = inMonthCell || tag(node)?.startsWith("day_") == true
                val info = node.layoutInfo
                val coords = info.coordinates
                val placed = info.isPlaced && coords.isAttached
                val clipped = if (placed) coords.boundsInRoot() else Rect.Zero
                val visible = placed && clipped.width > 0f && clipped.height > 0f
                val name = describe(node)
                if (visible && name != null) {
                    // Through every transform: a scaled-down picker (graphicsLayer) is smaller, not cut.
                    val a = coords.localToRoot(Offset.Zero)
                    val b = coords.localToRoot(Offset(coords.size.width.toFloat(), coords.size.height.toFloat()))
                    val full = Rect(minOf(a.x, b.x), minOf(a.y, b.y), maxOf(a.x, b.x), maxOf(a.y, b.y))
                    if (!sx && clipped.width < full.width - tol) problems += "cut sideways: $name (${dp(clipped.width, density)} of ${dp(full.width, density)}dp shown)"
                    if (!sy && clipped.height < full.height - tol) problems += "cut vertically: $name (${dp(clipped.height, density)} of ${dp(full.height, density)}dp shown)"
                }
                if (visible) config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.let { get ->
                    val results = mutableListOf<TextLayoutResult>()
                    get(results)
                    results.forEach { r ->
                        // Beyond 1dp: a line box taller than its glyphs can be squeezed into a
                        // tighter box without any glyph being cut.
                        // multiParagraph.width is the width it was given (often the parent's
                        // max width), not what the glyphs use: compare the widest line instead.
                        val used = (0 until r.lineCount).maxOfOrNull { r.getLineRight(it) - r.getLineLeft(it) } ?: 0f
                        val wide = used - r.size.width > tol
                        val tall = r.multiParagraph.height - r.size.height > 2 * tol // DM Sans line boxes run ~2dp past the glyphs
                        // didExceedMaxLines is also set when the line box is a pixel taller than
                        // the space left, and a lone line reports a short visible end then too;
                        // a cut single line already shows as [wide], so only count lines cut off.
                        val last = r.lineCount - 1
                        val ellipsised = last >= 0 && r.isLineEllipsized(last)
                        val hidden = last >= 0 && r.getLineEnd(last, visibleEnd = true) < r.layoutInput.text.length
                        if (wide || tall || (hidden && !ellipsised && r.lineCount > 1)) problems += "text overflows its box: ${name ?: "(text)"} " +
                            "(box ${r.size}, text ${used.toInt()}x${r.multiParagraph.height.toInt()}px, lines ${r.lineCount})"
                        else if (ellipsised && !cell) problems += "text ellipsised: ${name ?: "(text)"}"
                    }
                }
                val children = node.children
                val labelledBelow = children.any { hasLabelBelow(it) }
                if (visible && name != null && label(node) != null && !labelledBelow) leaves += Leaf(node, clipped, g, name)
                children.forEach { visit(it, g, sx, sy, cell) }
            }
            visit(root, root.id, false, false, false)
            for (i in leaves.indices) for (j in i + 1 until leaves.size) {
                val a = leaves[i]; val b = leaves[j]
                if (a.group != b.group) continue
                if (tag(a.node) in overlapAllowed || tag(b.node) in overlapAllowed) continue
                val x = a.bounds.intersect(b.bounds)
                if (x.width > tol && x.height > tol) problems += "overlap: ${a.name} × ${b.name} (${dp(x.width, density)}×${dp(x.height, density)}dp)"
            }
        }
        return problems.distinct()
    }

    private fun dp(px: Float, density: Float) = "%.0f".format(px / density)

    private fun tag(node: SemanticsNode) = node.config.getOrNull(SemanticsProperties.TestTag)

    private fun label(node: SemanticsNode): String? {
        val c = node.config
        val text = c.getOrNull(SemanticsProperties.Text)?.joinToString(" ")?.takeIf { it.isNotBlank() }
        val cd = c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")?.takeIf { it.isNotBlank() }
        val edit = c.getOrNull(SemanticsProperties.EditableText)?.text?.takeIf { it.isNotBlank() }
        return text ?: edit ?: cd
    }

    /** A readable name for a labelled or tagged node, or null when it has neither. */
    private fun describe(node: SemanticsNode): String? {
        val l = label(node)?.let { "\"${it.take(40)}\"" }
        val t = tag(node)?.let { "[$it]" }
        return listOfNotNull(t, l).joinToString(" ").ifEmpty { null }
    }

    private fun hasLabelBelow(node: SemanticsNode): Boolean =
        label(node) != null || node.children.any { hasLabelBelow(it) }
}
