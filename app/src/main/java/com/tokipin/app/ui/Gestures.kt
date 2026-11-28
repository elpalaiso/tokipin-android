package com.tokipin.app.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import com.tokipin.app.rules.Level
import com.tokipin.app.rules.PinchAnchor
import com.tokipin.app.rules.PinchRules
import kotlin.coroutines.cancellation.CancellationException

/**
 * Where each date (or month, in the year view) is on screen, so a pinch can zoom around the date
 * under the fingers (UX v0.1 §2 · 핀치 시작·추적). A midpoint in a gap picks the nearest visible
 * cell; on a tie the current selection wins.
 */
class PinchTargets {
    // Layout coordinates, not rectangles: cells only hand over a reference as they move (every
    // scroll frame, for every visible date), and positions are worked out only when a pinch asks.
    private val nodes = LinkedHashMap<Any, LayoutCoordinates>()

    fun put(key: Any, coordinates: LayoutCoordinates) { nodes[key] = coordinates }
    fun remove(key: Any, coordinates: LayoutCoordinates? = null) {
        if (coordinates == null || nodes[key] === coordinates) nodes.remove(key)
    }

    /** The visible part of the view these targets live in (the content box), for following. */
    var viewport: LayoutCoordinates? = null

    /** Whether the date or month [key] is laid out wholly inside the viewport right now. */
    fun isVisible(key: Any): Boolean {
        val node = nodes[key]?.takeIf { it.isAttached } ?: return false
        val area = viewport?.takeIf { it.isAttached }?.boundsInRoot() ?: return false
        val r = node.boundsInRoot()
        return r.top >= area.top && r.bottom <= area.bottom && r.left >= area.left - 1 && r.right <= area.right + 1
    }

    fun at(point: Offset, preferred: Any? = null): Any? {
        val bounds = LinkedHashMap<Any, Rect>()
        nodes.forEach { (key, c) -> if (c.isAttached) bounds[key] = c.boundsInRoot() }
        bounds.entries.firstOrNull { it.value.contains(point) }?.let { return it.key }
        val nearest = bounds.entries.minByOrNull { distanceTo(it.value, point) } ?: return null
        val best = distanceTo(nearest.value, point)
        val preferredRect = preferred?.let { bounds[it] }
        return if (preferredRect != null && distanceTo(preferredRect, point) <= best) preferred else nearest.key
    }

    private fun distanceTo(r: Rect, p: Offset): Float {
        val dx = maxOf(r.left - p.x, 0f, p.x - r.right)
        val dy = maxOf(r.top - p.y, 0f, p.y - r.bottom)
        return dx * dx + dy * dy
    }
}

val LocalPinchTargets = staticCompositionLocalOf { PinchTargets() }

/** Registers this element as the date (LocalDate) or month (YearMonth) a pinch over it refers to. */
fun Modifier.pinchTarget(key: Any): Modifier = this then PinchTargetElement(key)

private data class PinchTargetElement(val key: Any) : androidx.compose.ui.node.ModifierNodeElement<PinchTargetNode>() {
    override fun create() = PinchTargetNode(key)
    override fun update(node: PinchTargetNode) = node.update(key)
}

/** A Modifier.Node (no recomposition, no per-frame allocation) that keeps the registry current. */
private class PinchTargetNode(private var key: Any) : Modifier.Node(),
    androidx.compose.ui.node.GlobalPositionAwareModifierNode,
    androidx.compose.ui.node.CompositionLocalConsumerModifierNode {
    private var targets: PinchTargets? = null
    private var last: LayoutCoordinates? = null

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val t = targets ?: currentValueOf(LocalPinchTargets).also { targets = it }
        last = coordinates
        t.put(key, coordinates)
    }

    fun update(next: Any) {
        if (next == key) return
        targets?.remove(key, last)
        key = next
        last?.let { targets?.put(key, it) }
    }

    override fun onDetach() {
        targets?.remove(key, last)
        targets = null
        last = null
    }
}

/** Callbacks for one pinch, in the coordinates of the pinched area. */
interface PinchListener {
    /** First valid two-finger midpoint: the target is fixed from here on. */
    fun onStart(origin: Offset)
    fun onScale(scale: Float)
    /** Released with two fingers lifting normally; [next] already applies the one-level rule. */
    fun onEnd(next: Level, target: Any?, origin: Offset)
    /** OS cancel, a third finger, or any abnormal end: nothing changes. */
    fun onCancel()
}

private fun PointerEvent.twoPointerSpan(): Pair<Offset, Float>? {
    val down = changes.filter { it.pressed }
    if (down.size != 2) return null
    val a = down[0].position
    val b = down[1].position
    return Offset((a.x + b.x) / 2, (a.y + b.y) / 2) to (a - b).getDistance()
}

/**
 * Two-finger pinch over the calendar content (UX v0.1 §2). The scale is relative to the first valid
 * two-finger spacing, the decision uses the last valid two-finger scale, and only a normal release
 * commits. Once a pinch starts every pointer change is consumed until all fingers lift, so the
 * remaining finger never becomes a date tap or a swipe. One-finger drags pass through untouched.
 */
fun Modifier.pinchLevels(
    level: () -> Level,
    targets: PinchTargets,
    preferred: () -> Any?,
    listener: PinchListener,
): Modifier = composed {
    val holder = remember { arrayOfNulls<LayoutCoordinates>(1) }
    onGloballyPositioned { holder[0] = it }.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var started = false
            var startSpan = 0f
            var lastScale = 1f
            var origin = Offset.Zero
            var abnormal = false
            val anchor = PinchAnchor()
            try {
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val pressed = event.changes.count { it.pressed }
                    if (pressed > 2) abnormal = true
                    val span = event.twoPointerSpan()
                    if (!started && span != null && span.second > 0f) {
                        started = true
                        startSpan = span.second
                        origin = span.first
                        val root = holder[0]?.takeIf { it.isAttached }?.localToRoot(origin) ?: origin
                        anchor.hit(targets.at(root, preferred()))
                        listener.onStart(origin)
                    } else if (started && span != null && !abnormal) {
                        lastScale = span.second / startSpan
                        listener.onScale(lastScale)
                    }
                    if (started) event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            } catch (e: CancellationException) {
                if (started) listener.onCancel()
                throw e
            }
            if (!started) return@awaitEachGesture
            if (abnormal) { listener.onCancel(); return@awaitEachGesture }
            listener.onEnd(PinchRules.decide(level(), lastScale), anchor.target, origin)
        }
    }
}

/**
 * UX v0.4 §6.3: a right click (secondary mouse or trackpad button) at [position] in this element.
 * The press is consumed so it neither taps nor scrolls what is under it.
 */
fun Modifier.onSecondaryClick(onClick: (position: Offset) -> Unit): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.type == androidx.compose.ui.input.pointer.PointerEventType.Press && event.buttons.isSecondaryPressed) {
                event.changes.forEach { it.consume() }
                onClick(event.changes.first().position)
            }
        }
    }
}

/**
 * UX v0.4 §6.3: Ctrl + mouse wheel changes the level like a pinch, one level per wheel gesture
 * (notches closer than [CTRL_WHEEL_GAP_MS] apart count as one). Wheel up (away) = more detail.
 * [onLevel] gets the next level and the date or month under the pointer.
 */
fun Modifier.ctrlWheelLevels(
    level: () -> Level,
    targets: PinchTargets,
    preferred: () -> Any?,
    onLevel: (next: Level, target: Any?) -> Unit,
): Modifier = composed {
    val holder = remember { arrayOfNulls<LayoutCoordinates>(1) }
    onGloballyPositioned { holder[0] = it }.pointerInput(Unit) {
        var lastNotch = 0L
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type != androidx.compose.ui.input.pointer.PointerEventType.Scroll || !event.keyboardModifiers.isCtrlPressed) continue
                val dy = event.changes.sumOf { it.scrollDelta.y.toDouble() }
                event.changes.forEach { it.consume() }
                val time = event.changes.first().uptimeMillis
                val sameGesture = time - lastNotch < CTRL_WHEEL_GAP_MS
                lastNotch = time
                if (sameGesture || dy == 0.0) continue
                val from = level()
                val next = Level.entries.getOrNull(from.ordinal + if (dy < 0) 1 else -1) ?: continue
                val local = event.changes.first().position
                val root = holder[0]?.takeIf { it.isAttached }?.localToRoot(local) ?: local
                onLevel(next, targets.at(root, preferred()))
            }
        }
    }
}

/** Wheel notches closer than this belong to one Ctrl+wheel gesture (one level). */
const val CTRL_WHEEL_GAP_MS = 350L
