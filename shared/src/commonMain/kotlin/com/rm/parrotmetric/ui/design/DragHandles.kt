package com.rm.parrotmetric.ui.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.rm.parrotmetric.design.Operation
import com.rm.parrotmetric.sketch.Vec3
import com.rm.parrotmetric.ui.Palette
import com.rm.parrotmetric.ui.sketch.CameraState
import com.rm.parrotmetric.ui.sketch.PlaneProjection
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sqrt

/** The line a drag handle moves along: the value is 0 at [base] and [scale] times the distance (mm) along [dir], a unit vector. */
data class HandleLine(val base: Vec3, val dir: Vec3, val scale: Double) {
    fun at(value: Double): Vec3 = base + dir * (value / scale)
}

/** The maths of dragging a handle, kept apart from Compose for testing. */
object HandleMaths {
    /**
     * How far along [line] (mm from its base) the point nearest the ray from [from] towards [to] is,
     * or null when the line points nearly straight along the ray.
     */
    fun along(line: HandleLine, from: Vec3, to: Vec3): Double? {
        val ray = to - from
        val len = sqrt(ray.dot(ray))
        if (len < 1e-12) return null
        val d2 = ray * (1 / len)
        val b = line.dir.dot(d2)
        val denom = 1 - b * b
        if (denom < 1e-4) return null
        val w = line.base - from
        return (b * d2.dot(w) - line.dir.dot(w)) / denom
    }

    /** A round step (1, 2 or 5 times a power of ten) of at least [atLeast], for snapping a dragged value. */
    fun step(atLeast: Double): Double {
        if (atLeast <= 0.001) return 0.001
        val p = 10.0.pow(floor(log10(atLeast)))
        return listOf(1.0, 2.0, 5.0, 10.0).map { it * p }.first { it >= atLeast * 0.999 }
    }

    /** [value] snapped to [step], then rounded to 0.001 as number fields show it; at least [step] when [positive]. */
    fun snap(value: Double, step: Double, positive: Boolean): Double {
        var v = round(value / step) * step
        if (positive && v < step) v = step
        return round(v * 1000) / 1000
    }

    /** How nearly the line points along the ray from [from] towards [to]: 0 across it, 1 straight along it. */
    fun facing(line: HandleLine, from: Vec3, to: Vec3): Double {
        val ray = to - from
        val len = sqrt(ray.dot(ray))
        if (len < 1e-12) return 1.0
        return abs(line.dir.dot(ray)) / len
    }

    /**
     * Whether none of these boxes (x, y, z low then high) reaches into the slab from the line's base
     * to [distance] along it, as a one-sided cut tests the bodies it may change.
     */
    fun missesForward(boxes: List<DoubleArray>, line: HandleLine, distance: Double): Boolean = boxes.none { box ->
        var lo = Double.MAX_VALUE
        var hi = -Double.MAX_VALUE
        for (i in 0 until 8) {
            val p = Vec3(box[if (i and 1 == 0) 0 else 3], box[if (i and 2 == 0) 1 else 4], box[if (i and 4 == 0) 2 else 5])
            val t = (p - line.base).dot(line.dir)
            lo = minOf(lo, t)
            hi = maxOf(hi, t)
        }
        val eps = 1e-6
        hi > eps && lo < maxOf(distance, eps) - eps
    }

    /** The value for a pointer [now] distance along the line, dragged from [startAlong] where the value was [startValue]. */
    fun dragged(line: HandleLine, startValue: Double, startAlong: Double, now: Double) = startValue + (now - startAlong) * line.scale
}

/** The view's camera: points to screen pixels and back to rays. */
class ViewRays(private val camera: CameraState) {
    private val m = camera.viewProjection
    private val inverse = PlaneProjection.invert(m.map { it.toDouble() }.toDoubleArray())

    fun toScreen(p: Vec3): Offset? {
        val x = m[0] * p.x + m[4] * p.y + m[8] * p.z + m[12]
        val y = m[1] * p.x + m[5] * p.y + m[9] * p.z + m[13]
        val w = m[3] * p.x + m[7] * p.y + m[11] * p.z + m[15]
        if (w <= 1e-9) return null
        return Offset(((x / w + 1) / 2 * camera.width).toFloat(), ((1 - y / w) / 2 * camera.height).toFloat())
    }

    /** The near and far points under a screen pixel. */
    fun ray(s: Offset): Pair<Vec3, Vec3>? {
        val inv = inverse ?: return null
        val nx = s.x / camera.width * 2.0 - 1
        val ny = 1 - s.y / camera.height * 2.0
        fun unproject(z: Double): Vec3 {
            val x = inv[0] * nx + inv[4] * ny + inv[8] * z + inv[12]
            val y = inv[1] * nx + inv[5] * ny + inv[9] * z + inv[13]
            val zz = inv[2] * nx + inv[6] * ny + inv[10] * z + inv[14]
            val w = inv[3] * nx + inv[7] * ny + inv[11] * z + inv[15]
            return Vec3(x / w, y / w, zz / w)
        }
        return unproject(-1.0) to unproject(1.0)
    }

    fun along(line: HandleLine, s: Offset): Double? = ray(s)?.let { (a, b) -> HandleMaths.along(line, a, b) }
}

/** The open panel's handle: where it moves, its value, the field it sets and how. */
class DragHandle(
    val draft: DesignEditor.FeatureDraft, val line: HandleLine, val get: () -> Double, val key: String, val positive: Boolean,
    val set: (Double) -> Unit,
) {
    val value get() = get()
}

/** What the open panel's handle needs from the kernel: where these faces and edges are, and with [boxes] the bodies' boxes. */
class HandleQuery(val draft: DesignEditor.FeatureDraft, val id: Int, val names: List<Pair<String, Boolean>>, val boxes: Boolean)

/** The kernel's answers to a [HandleQuery], from the bodies before the panel's step: places by name and edge, boxes by body label. */
class HandleBase(val draft: DesignEditor.FeatureDraft, val places: Map<Pair<String, Boolean>, DoubleArray>, val boxes: Map<String, DoubleArray>)

private fun cutting(o: Operation) = o == Operation.Cut || o == Operation.Intersect

/** What the open panel's handle will need from the kernel, or null if it has no handle. Main thread. */
fun handleQuery(d: DesignEditor.FeatureDraft?): HandleQuery? = when (d) {
    is DesignEditor.ExtrudeDraft -> HandleQuery(d, d.id, listOfNotNull(d.face?.let { it to false }), cutting(d.operation))
    is DesignEditor.FaceDraft -> if (d.tool == DesignEditor.FaceTool.PressPull) HandleQuery(d, d.id, d.faces.take(3).map { it to false }, false) else null
    is DesignEditor.EdgeDraft -> if (!d.chamfer) HandleQuery(d, d.id, d.edges.take(3).map { it to true }, false) else null
    else -> null
}

private fun unit(v: Vec3): Vec3? = sqrt(v.dot(v)).takeIf { it > 1e-12 }?.let { v * (1 / it) }

private fun lineOf(place: DoubleArray?, scale: Double): HandleLine? {
    if (place == null || place.size < 6) return null
    val dir = unit(Vec3(place[3], place[4], place[5])) ?: return null
    return HandleLine(Vec3(place[0], place[1], place[2]), dir, scale)
}

/**
 * The handle for the open panel, when it's Extrude, Press pull or a Fillet by radius with what it needs picked
 * and nothing wrong, placed from [base].
 */
fun DesignEditor.dragHandle(base: HandleBase): DragHandle? {
    val d = panel ?: return null
    if (d !== base.draft || d.feature() == null || panelProblem() != null) return null
    return when (d) {
        is DesignEditor.ExtrudeDraft -> extrudeHandle(d, base)
        is DesignEditor.FaceDraft -> if (d.tool != DesignEditor.FaceTool.PressPull) null else {
            lineOf(d.faces.firstNotNullOfOrNull { base.places[it to false] }, 1.0)?.let { DragHandle(d, it, { d.size }, "size", false) { v -> d.size = v } }
        }
        is DesignEditor.EdgeDraft -> if (d.chamfer || d.filletKind != com.rm.parrotmetric.design.FilletKind.Constant) null else {
            lineOf(d.edges.firstNotNullOfOrNull { base.places[it to true] }, 1.0)?.let { DragHandle(d, it, { d.size }, "size", true) { v -> d.size = v } }
        }
        else -> null
    }
}

private fun DesignEditor.extrudeHandle(d: DesignEditor.ExtrudeDraft, base: HandleBase): DragHandle? {
    if (d.throughAll || d.upToOn || d.surfaceOn) return null
    val symmetric = d.direction == DesignEditor.Direction.Symmetric
    val scale = if (symmetric) 2.0 else 1.0
    val face = d.face
    val start = if (face != null) lineOf(base.places[face to false], scale) ?: return null else {
        val r = d.regions.firstOrNull() ?: return null
        val plane = built?.sketchPlanes?.get(d.sketchId ?: return null) ?: return null
        HandleLine(plane.toWorld(r.u, r.v), unit(plane.normal) ?: return null, scale)
    }
    val line = start.copy(base = start.base + start.dir * d.offset)
    val key = if (symmetric) "both" else "forward"
    // A one-sided cut or intersect that would miss every body goes into them (see Rebuild): above 0 it turns round,
    // below 0 it goes that way already. Either way its handle is on the far side, at the value's size.
    if (d.direction == DesignEditor.Direction.OneSide && cutting(d.operation)) {
        val labels = if (d.only.isEmpty()) base.boxes.keys else d.only
        if (HandleMaths.missesForward(labels.mapNotNull { base.boxes[it] }, line, abs(d.distance))) {
            val sign = if (d.distance < 0) -1.0 else 1.0
            return DragHandle(d, line.copy(dir = line.dir * -1.0), { abs(d.distance) }, key, true) { v -> d.distance = sign * v }
        }
    }
    return DragHandle(d, line, { d.distance }, key, false) { v -> d.distance = v }
}

/** A press on the handle and, once it has moved past [slop] pixels, a drag. [origin] is the grab area's top left in the view. */
private class HandlePress(
    val id: PointerId, val origin: Offset, val start: Offset, val slop: Float,
    val handle: DragHandle, val rays: ViewRays, val startAlong: Double,
) {
    var dragging by mutableStateOf(false)
    var was = 0.0
    var step = 0.1
    var last = 0.0
    /** The drag as one undo step; an undo during it ends it, and the next move starts another. */
    var drag: PanelDrag? = null
}

/**
 * The handle's pointer handling. It shares events with the view under it: only a drag that starts on
 * the handle is taken (its moves consumed, which the view leaves be), so clicks, other buttons and the
 * wheel still reach the view.
 */
private class HandleDragger(val editor: DesignEditor) {
    var handle: DragHandle? = null
    var rays: ViewRays? = null
    var origin = Offset.Zero
    var touchSlop = 18f
    var onPress: () -> Unit = {}
    var press by mutableStateOf<HandlePress?>(null)
    var hovered by mutableStateOf(false)

    fun event(e: PointerEvent, pass: PointerEventPass) {
        // Taken on the first pass, so the view sees the moves already consumed.
        if (pass != PointerEventPass.Initial) return
        val c = e.changes.firstOrNull() ?: return
        when (e.type) {
            PointerEventType.Enter -> if (c.type == PointerType.Mouse) hovered = true
            PointerEventType.Exit -> if (press?.dragging != true) hovered = false
            PointerEventType.Press -> {
                if (press?.dragging == true) return
                if (c.type == PointerType.Mouse && (!e.buttons.isPrimaryPressed || e.buttons.isSecondaryPressed || e.buttons.isTertiaryPressed)) return
                val h = handle ?: return
                val r = rays ?: return
                if (editor.panel !== h.draft) return
                val along = r.along(h.line, origin + c.position) ?: return
                press = HandlePress(c.id, origin, c.position, if (c.type == PointerType.Mouse) 4f else touchSlop / 2, h, r, along)
            }
            PointerEventType.Move -> {
                val p = press ?: return
                val ch = e.changes.firstOrNull { it.id == p.id } ?: return
                if (!ch.pressed) return
                if (!p.dragging) {
                    if ((ch.position - p.start).getDistance() <= p.slop) return
                    begin(p)
                }
                ch.consume()
                move(p, ch.position)
            }
            PointerEventType.Release -> {
                val p = press ?: return
                val ch = e.changes.firstOrNull { it.id == p.id } ?: return
                if (ch.pressed) return
                if (p.dragging) ch.consume()
                finish()
            }
            else -> {}
        }
    }

    private fun begin(p: HandlePress) {
        onPress()
        editor.applyTypedFields()
        val h = p.handle
        p.was = h.value
        p.last = p.was
        val d = h.draft
        p.drag = PanelDrag(editor.panelHistory, d, h.key, { h.value to d.exprs[h.key] }, { s ->
            val (v, e) = s as Pair<*, *>
            if (e != null) d.exprs[h.key] = e as String else d.exprs.remove(h.key)
            h.set(v as Double)
        }) { editor.draftChanged() }
        // A step that's a few pixels' worth at the handle.
        val a = p.rays.toScreen(h.line.at(p.was))
        val b = p.rays.toScreen(h.line.at(p.was + h.line.scale))
        val perMm = if (a != null && b != null) (b - a).getDistance() else 0f
        p.step = HandleMaths.step(if (perMm > 0.01f) 4.0 / perMm * h.line.scale else 0.1)
        p.dragging = true
    }

    private fun move(p: HandlePress, at: Offset) {
        val h = p.handle
        if (editor.panel !== h.draft) return
        val along = p.rays.along(h.line, p.origin + at) ?: return
        val v = HandleMaths.snap(HandleMaths.dragged(h.line, p.was, p.startAlong, along), p.step, h.positive)
        if (v == p.last) return
        p.last = v
        p.drag?.start()
        h.draft.exprs.remove(h.key)
        h.set(v)
        editor.draftChanged()
    }

    /** Ends a press: a drag that changed the value becomes one undo step in the panel, however it ended. */
    fun finish() {
        val p = press ?: return
        press = null
        if (!p.dragging) return
        hovered = false
        val drag = p.drag ?: return
        if (editor.panel !== p.handle.draft) drag.cancel() else drag.end()
    }
}

private class HandleInputNode(var dragger: HandleDragger) : Modifier.Node(), PointerInputModifierNode {
    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) = dragger.event(pointerEvent, pass)
    override fun onCancelPointerInput() = dragger.finish()
    override fun sharePointerInputWithSiblings() = true
}

private class HandleInput(val dragger: HandleDragger) : ModifierNodeElement<HandleInputNode>() {
    override fun create() = HandleInputNode(dragger)
    override fun update(node: HandleInputNode) { node.dragger = dragger }
    override fun equals(other: Any?) = other is HandleInput && other.dragger === dragger
    override fun hashCode() = dragger.hashCode()
}

/**
 * Draws the open panel's drag handle over the 3D view and drags it. A drag moves the value along
 * the handle's line, snapped to a step that suits the zoom, and is one undo step in the panel.
 * [touch] makes the grab area big enough for a finger; [onPress] runs as a drag starts.
 */
@Composable
fun DragHandleLayer(editor: DesignEditor, camera: CameraState, touch: Boolean, onPress: () -> Unit) {
    editor.version
    val dragger = remember(editor) { HandleDragger(editor) }
    DisposableEffect(dragger) { onDispose { dragger.finish() } }
    val held = dragger.press?.takeIf { it.dragging && editor.panel === it.handle.draft }
    // While a drag is on, its handle stays, even through a value that doesn't build.
    val handle = held?.handle ?: editor.handleBase?.let { editor.dragHandle(it) } ?: return
    val rays = ViewRays(camera)
    val shown = rays.toScreen(handle.line.at(handle.value)) ?: return
    // A line pointing nearly straight at the viewer can't be dragged along, so the handle isn't shown.
    if (held == null) {
        val ray = rays.ray(shown) ?: return
        if (HandleMaths.facing(handle.line, ray.first, ray.second) > 0.98) return
    }
    val base = rays.toScreen(handle.line.base)
    val density = LocalDensity.current
    val grab = with(density) { (if (touch) 48.dp else 22.dp).toPx() }
    // The grab area stays where a press started, so pointer positions in it stay in one frame.
    val origin = dragger.press?.origin ?: Offset((shown.x - grab / 2).toInt().toFloat(), (shown.y - grab / 2).toInt().toFloat())
    val slop = LocalViewConfiguration.current.touchSlop
    SideEffect {
        dragger.handle = handle
        dragger.rays = rays
        dragger.origin = origin
        dragger.touchSlop = slop
        dragger.onPress = onPress
    }
    val lit = dragger.hovered || held != null

    Canvas(Modifier.fillMaxSize()) {
        val colour = if (lit) Palette.orange else Palette.yellow
        if (base != null) drawLine(colour.copy(alpha = 0.8f), base, shown, strokeWidth = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
        val r = (if (lit) 7.dp else 6.dp).toPx()
        drawCircle(Palette.ink, r + 1.5.dp.toPx(), shown)
        drawCircle(colour, r, shown)
        drawCircle(Palette.ink, r, shown, style = Stroke(1.dp.toPx()))
    }
    Box(
        Modifier
            .offset { IntOffset(origin.x.toInt(), origin.y.toInt()) }
            .size(with(density) { grab.toDp() })
            .then(HandleInput(dragger)),
    )
}
