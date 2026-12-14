package com.rm.parrotmetric.ui.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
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

private fun unit(v: Vec3): Vec3? = sqrt(v.dot(v)).takeIf { it > 1e-12 }?.let { v * (1 / it) }

private fun lineOf(place: DoubleArray?, scale: Double): HandleLine? {
    if (place == null || place.size < 6) return null
    val dir = unit(Vec3(place[3], place[4], place[5])) ?: return null
    return HandleLine(Vec3(place[0], place[1], place[2]), dir, scale)
}

/**
 * The handle for the open panel, when it's Extrude, Press pull or a Fillet by radius with what it needs picked
 * and nothing wrong. [place] and [box] are [DesignEditor.handlePlace] and [DesignEditor.boxOf], or a cache of them.
 */
fun DesignEditor.dragHandle(
    place: (String, Boolean) -> DoubleArray? = ::handlePlace,
    box: (String) -> DoubleArray? = ::boxOf,
): DragHandle? {
    val d = panel ?: return null
    if (d.feature() == null || panelProblem() != null) return null
    return when (d) {
        is DesignEditor.ExtrudeDraft -> extrudeHandle(d, place, box)
        is DesignEditor.FaceDraft -> if (d.tool != DesignEditor.FaceTool.PressPull) null else {
            lineOf(d.faces.firstNotNullOfOrNull { place(it, false) }, 1.0)?.let { DragHandle(d, it, { d.size }, "size", false) { v -> d.size = v } }
        }
        is DesignEditor.EdgeDraft -> if (d.chamfer || d.filletKind != com.rm.parrotmetric.design.FilletKind.Constant) null else {
            lineOf(d.edges.firstNotNullOfOrNull { place(it, true) }, 1.0)?.let { DragHandle(d, it, { d.size }, "size", true) { v -> d.size = v } }
        }
        else -> null
    }
}

private fun DesignEditor.extrudeHandle(
    d: DesignEditor.ExtrudeDraft, place: (String, Boolean) -> DoubleArray?, box: (String) -> DoubleArray?,
): DragHandle? {
    if (d.throughAll || d.upToOn || d.surfaceOn) return null
    val symmetric = d.direction == DesignEditor.Direction.Symmetric
    val scale = if (symmetric) 2.0 else 1.0
    val face = d.face
    val start = if (face != null) lineOf(place(face, false), scale) ?: return null else {
        val r = d.regions.firstOrNull() ?: return null
        val plane = built?.sketchPlanes?.get(d.sketchId ?: return null) ?: return null
        HandleLine(plane.toWorld(r.u, r.v), unit(plane.normal) ?: return null, scale)
    }
    var line = start.copy(base = start.base + start.dir * d.offset)
    // A one-sided cut or intersect that would miss every body goes the other way (see Rebuild), so its handle does too.
    if (d.direction == DesignEditor.Direction.OneSide && d.distance > 0 && (d.operation == Operation.Cut || d.operation == Operation.Intersect)) {
        val labels = if (d.only.isEmpty()) allBodies().map { it.label } else d.only
        if (labels.none { l -> box(l)?.let { reaches(it, line, d.distance) } == true }) line = line.copy(dir = line.dir * -1.0)
    }
    val key = if (symmetric) "both" else "forward"
    return DragHandle(d, line, { d.distance }, key, false) { v -> d.distance = v }
}

/** Whether a box (x, y, z low then high) reaches into the slab from the line's base to [distance] along it. */
private fun reaches(box: DoubleArray, line: HandleLine, distance: Double): Boolean {
    var lo = Double.MAX_VALUE
    var hi = -Double.MAX_VALUE
    for (i in 0 until 8) {
        val p = Vec3(box[if (i and 1 == 0) 0 else 3], box[if (i and 2 == 0) 1 else 4], box[if (i and 4 == 0) 2 else 5])
        val t = (p - line.base).dot(line.dir)
        lo = minOf(lo, t)
        hi = maxOf(hi, t)
    }
    val eps = 1e-6
    return hi > eps && lo < distance - eps
}

/**
 * Draws the open panel's drag handle over the 3D view and drags it. A drag moves the value along
 * the handle's line, snapped to a step that suits the zoom, and is one undo step in the panel.
 * [touch] makes the grab area big enough for a finger; [onPress] runs as a drag starts.
 */
@Composable
fun DragHandleLayer(editor: DesignEditor, camera: CameraState, touch: Boolean, onPress: () -> Unit) {
    editor.version
    val built = editor.built
    // Kernel answers for this build, so a drag doesn't ask again on every move.
    val places = remember(built) { mutableMapOf<Pair<String, Boolean>, DoubleArray?>() }
    val boxes = remember(built) { mutableMapOf<String, DoubleArray?>() }
    val handle = editor.dragHandle(
        place = { name, edge -> places.getOrPut(name to edge) { editor.handlePlace(name, edge) } },
        box = { l -> boxes.getOrPut(l) { editor.boxOf(l) } },
    ) ?: return
    val rays = ViewRays(camera)
    val shown = rays.toScreen(handle.line.at(handle.value)) ?: return
    val base = rays.toScreen(handle.line.base)
    val density = LocalDensity.current
    val grab = with(density) { (if (touch) 48.dp else 22.dp).toPx() }
    var hovered by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    // The grab area stays where the drag started, so pointer positions in it stay in one frame.
    var heldAt by remember { mutableStateOf<Offset?>(null) }
    val now = rememberUpdatedState(handle)
    val view = rememberUpdatedState(rays)
    val press = rememberUpdatedState(onPress)
    val at = heldAt ?: shown
    val atNow = rememberUpdatedState(at)

    Canvas(Modifier.fillMaxSize()) {
        val colour = if (hovered || dragging) Palette.orange else Palette.yellow
        if (base != null) drawLine(colour.copy(alpha = 0.8f), base, shown, strokeWidth = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
        val r = (if (hovered || dragging) 7.dp else 6.dp).toPx()
        drawCircle(Palette.ink, r + 1.5.dp.toPx(), shown)
        drawCircle(colour, r, shown)
        drawCircle(Palette.ink, r, shown, style = Stroke(1.dp.toPx()))
    }
    Box(
        Modifier
            .offset { IntOffset((at.x - grab / 2).toInt(), (at.y - grab / 2).toInt()) }
            .size(with(density) { grab.toDp() })
            .pointerInput(handle.draft) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        when (e.type) {
                            PointerEventType.Enter -> hovered = true
                            PointerEventType.Exit -> if (!dragging) hovered = false
                            PointerEventType.Press -> {
                                val c = e.changes.first()
                                if (c.type == PointerType.Mouse && !e.buttons.isPrimaryPressed) continue
                                val h = now.value
                                val d = h.draft
                                if (editor.panel !== d) continue
                                val rays0 = view.value
                                val held = atNow.value
                                val origin = Offset((held.x - grab / 2).toInt().toFloat(), (held.y - grab / 2).toInt().toFloat())
                                val startAlong = rays0.along(h.line, origin + c.position) ?: continue
                                c.consume()
                                press.value()
                                editor.applyTypedFields()
                                val was = h.value
                                val wasExpr = d.exprs[h.key]
                                heldAt = held
                                dragging = true
                                // A step that's a few pixels' worth at the handle.
                                val a = rays0.toScreen(h.line.at(was))
                                val b = rays0.toScreen(h.line.at(was + h.line.scale))
                                val perMm = if (a != null && b != null) (b - a).getDistance() else 0f
                                val step = HandleMaths.step(if (perMm > 0.01f) 4.0 / perMm * h.line.scale else 0.1)
                                var last = was
                                while (true) {
                                    val m = awaitPointerEvent()
                                    val ch = m.changes.firstOrNull { it.id == c.id } ?: break
                                    if (!ch.pressed) { ch.consume(); break }
                                    if (ch.position != ch.previousPosition) {
                                        ch.consume()
                                        val along = rays0.along(h.line, origin + ch.position) ?: continue
                                        val v = HandleMaths.snap(HandleMaths.dragged(h.line, was, startAlong, along), step, h.positive)
                                        if (v != last && editor.panel === d) {
                                            last = v
                                            d.exprs.remove(h.key)
                                            h.set(v)
                                            editor.draftChanged()
                                        }
                                    }
                                }
                                dragging = false
                                hovered = false
                                heldAt = null
                                if (last != was && editor.panel === d) {
                                    val end = last
                                    editor.panelHistory.record(d, h.key, {
                                        if (wasExpr != null) d.exprs[h.key] = wasExpr
                                        h.set(was)
                                        editor.draftChanged()
                                    }, {
                                        d.exprs.remove(h.key)
                                        h.set(end)
                                        editor.draftChanged()
                                    })
                                }
                            }
                            else -> {}
                        }
                    }
                }
            },
    )
}
