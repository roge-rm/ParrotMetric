package com.rm.parrotmetric.ui.sketch

import com.rm.parrotmetric.sketch.placedOutline

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.foundation.layout.offset
import com.rm.parrotmetric.ui.MenuRow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.changedToDown
import com.rm.parrotmetric.ui.DragAction
import com.rm.parrotmetric.ui.MouseSettings
import com.rm.parrotmetric.ui.mouseDragAction
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.rm.parrotmetric.sketch.Arc
import com.rm.parrotmetric.sketch.Circle
import com.rm.parrotmetric.sketch.Constraint
import com.rm.parrotmetric.sketch.Curve
import com.rm.parrotmetric.sketch.Line
import com.rm.parrotmetric.sketch.Point
import com.rm.parrotmetric.sketch.Spline
import com.rm.parrotmetric.ui.Palette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin

private val free = Color(0xFF8CC8F0)
private val pinned = Color(0xFFF2E4CF)
private val chosen = Color(0xFFFF7A3D)
// Under the mouse: lighter than the selection.
private val lit = Color(0xFFFFD0A8)
private val constructionColour = Color(0xFFD9B84A)

/** A dimension's pill or a constraint's glyph, placed on screen. */
private class Annotation(val item: SketchItem, val centre: Offset, val text: String?, val kind: Constraint)

/**
 * Draws the sketch over the 3D view, lined up with it through [projection],
 * and turns touches into sketch edits. Two fingers pan and zoom the view;
 * so does one finger on empty space when nothing's being drawn.
 *
 * With a mouse: what's under the pointer is lit, a plain click takes the
 * selection's place and Shift or Ctrl adds, the middle button pans, and a
 * right-click opens a menu for the selection (a right drag pans too).
 */
@Composable
fun SketchOverlay(
    editor: SketchEditor,
    projection: PlaneProjection,
    onPan: (dx: Float, dy: Float) -> Unit,
    onZoom: (factor: Float) -> Unit,
    onZoomAt: (factor: Float, x: Float, y: Float) -> Unit = { f, _, _ -> onZoom(f) },
    /** Dimensions are typed in a small field at the dimension, not in the bottom card. */
    dimensionPopup: Boolean = false,
    /** The part of the screen not covered by panels, in this overlay's pixels; the dimension field stays inside it. */
    freeArea: androidx.compose.ui.geometry.Rect? = null,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current.density
    val proj by rememberUpdatedState(projection)
    val slop = 8 * density
    // How near, on screen, a touch has to be to snap or hit.
    val reach = 16 * density
    // A finger is down, hiding what's under it, so the magnifier shows; not for a mouse.
    var touching by remember { mutableStateOf(false) }
    // A box being dragged with the mouse to select, corner to corner on screen.
    var box by remember { mutableStateOf<Pair<Offset, Offset>?>(null) }
    // Where the right-click menu is open, on screen.
    var menuAt by remember { mutableStateOf<Offset?>(null) }

    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
    Canvas(
        Modifier.fillMaxSize().pointerInput(editor) {
            // With a mouse, the shape being drawn follows the pointer between clicks.
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent()
                    val c = e.changes.firstOrNull() ?: continue
                    // The wheel zooms towards the pointer; a notch is at most three steps, as browsers give big ones.
                    if (e.type == PointerEventType.Scroll && c.scrollDelta.y != 0f) {
                        onZoomAt(1.15f.pow(-c.scrollDelta.y.coerceIn(-3f, 3f)), c.position.x, c.position.y)
                        continue
                    }
                    if (c.type != PointerType.Mouse || c.pressed) continue
                    when (e.type) {
                        PointerEventType.Move -> proj.toPlane(c.position)?.let {
                            editor.mouse = true
                            editor.gridStep = gridStepFor(14 * density * proj.mmPerPixel())
                            // A dimension's number under the mouse lights it and what it measures, unless a point or curve is right there.
                            val note = if (editor.tool in noteTools && editor.hitTest(it.first, it.second, 6 * density * proj.mmPerPixel()) == null) {
                                noteAt(annotations(editor, proj, density), c.position, density, numbersOnly = true)?.item
                            } else null
                            editor.hover(it.first, it.second, reach * proj.mmPerPixel(), note)
                        }
                        PointerEventType.Exit -> editor.hover(null, 0.0, 0.0)
                    }
                }
            }
        }.pointerInput(editor) {
            awaitEachGesture {
                // awaitFirstDown skips the middle and right mouse buttons on desktop and in the browser, so any press starts a gesture here.
                var first = awaitPointerEvent()
                while (first.type != PointerEventType.Press || !first.changes.all { it.changedToDown() }) first = awaitPointerEvent()
                val down = first.changes.first()
                touching = down.type != PointerType.Mouse
                editor.mouse = !touching
                fun plane(o: Offset) = proj.toPlane(o)
                fun tol() = reach * proj.mmPerPixel()
                var multi = false
                var moved = false
                var last = down.position
                var lastSpan = 0f
                val start = plane(down.position)
                // Only the left button draws and picks. A middle or right drag pans where the mouse style turns or pans the view with it,
                // as a flat sketch has nothing to turn. A right click without moving opens the menu.
                val mouse = down.type == PointerType.Mouse
                val rightButton = mouse && first.buttons.isSecondaryPressed && !first.buttons.isTertiaryPressed
                val panButton = mouse && (first.buttons.isTertiaryPressed || rightButton)
                val dragPans = panButton && mouseDragAction(
                    MouseSettings.style, if (rightButton) 2 else 3,
                    first.keyboardModifiers.isShiftPressed, first.keyboardModifiers.isCtrlPressed,
                ) != DragAction.None
                editor.gridStep = if (touching) 0.0 else gridStepFor(14 * density * proj.mmPerPixel())
                // A dimension's number pressed, away from points and curves, drags to a clearer spot.
                val label = if (!panButton && start != null && editor.tool in noteTools &&
                    editor.hitTest(start.first, start.second, 6 * density * proj.mmPerPixel()) == null
                ) noteAt(annotations(editor, proj, density), down.position, density, numbersOnly = true) else null
                val labelGrab = label?.let { it.centre - down.position }
                if (label != null) editor.startLabelDrag()
                val grabbed = label == null && !panButton && start != null && editor.press(start.first, start.second, tol())
                // With a mouse, dragging from empty space while selecting draws a box; a finger pans instead.
                val boxing = label == null && !grabbed && !panButton && down.type == PointerType.Mouse && editor.tool == SketchTool.Select
                down.consume()
                while (true) {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.size >= 2) {
                        val c = Offset(pressed.map { it.position.x }.average().toFloat(), pressed.map { it.position.y }.average().toFloat())
                        val span = hypot(pressed[0].position.x - pressed[1].position.x, pressed[0].position.y - pressed[1].position.y)
                        if (!multi) {
                            multi = true
                            if (label != null) editor.endLabelDrag()
                            editor.cancelPress()
                        } else {
                            onPan(c.x - last.x, c.y - last.y)
                            if (lastSpan > 0 && span > 0) onZoom(span / lastSpan)
                        }
                        last = c
                        lastSpan = span
                    } else if (pressed.size == 1 && !multi) {
                        val p = pressed[0].position
                        if (!moved && (p - down.position).getDistance() > slop) moved = true
                        if (label != null && labelGrab != null) {
                            val d = label.kind as Constraint.Dimension
                            if (moved) plane(p + labelGrab)?.let { at ->
                                dimensionAnchor(d, editor.sketch)?.let { o -> editor.dragLabel(d, at.first - o.first to at.second - o.second) }
                            }
                        }
                        else if (grabbed) plane(p)?.let { editor.move(it.first, it.second, tol()) }
                        else if (boxing) { if (moved) box = down.position to p }
                        else if (moved && (dragPans || !panButton)) onPan(p.x - last.x, p.y - last.y)
                        last = p
                    }
                    event.changes.forEach { it.consume() }
                    if (pressed.isEmpty()) {
                        touching = false
                        if (label != null) editor.endLabelDrag()
                        if (label != null && moved && !multi) break
                        val dragged = box
                        box = null
                        val adding = event.keyboardModifiers.isShiftPressed || event.keyboardModifiers.isCtrlPressed
                        // A plain mouse click takes the selection's place; a finger's tap adds or takes out.
                        val replace = down.type == PointerType.Mouse && !adding
                        if (dragged != null && !multi) {
                            val a = plane(dragged.first)
                            val b = plane(dragged.second)
                            if (a != null && b != null) editor.boxSelect(a.first, a.second, b.first, b.second, dragged.second.x < dragged.first.x, adding)
                        } else if (rightButton && !moved) {
                            plane(down.position)?.let { editor.pickForMenu(it.first, it.second, tol()) }
                            menuAt = down.position
                        } else if (!multi && !panButton) {
                            val up = event.changes.firstOrNull()?.position ?: last
                            // A label or glyph takes the tap, unless a point or curve is right under it.
                            val onGeometry = plane(up)?.let { editor.hitTest(it.first, it.second, 6 * density * proj.mmPerPixel()) } != null
                            val tappedNote = if (!moved && !onGeometry && editor.tool in noteTools) {
                                noteAt(annotations(editor, proj, density), up, density)
                            } else null
                            if (tappedNote != null) {
                                editor.cancelPress()
                                editor.tap(tappedNote.item, replace = replace)
                            } else {
                                plane(up)?.let { editor.release(it.first, it.second, tol(), moved, replace) }
                            }
                        }
                        break
                    }
                }
            }
        },
    ) {
        editor.version // Redraw on every change.
        drawSketch(editor, proj, density, measurer)
        box?.let { (a, b) ->
            // Left to right takes what's wholly inside, drawn solid; right to left anything it crosses, dashed.
            val tl = Offset(minOf(a.x, b.x), minOf(a.y, b.y))
            val size = androidx.compose.ui.geometry.Size(kotlin.math.abs(b.x - a.x), kotlin.math.abs(b.y - a.y))
            val dashed = b.x < a.x
            drawRect(Palette.mint.copy(alpha = 0.08f), tl, size)
            drawRect(Palette.mint, tl, size, style = Stroke(1.2f * density, pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(6 * density, 4 * density)) else null))
        }
        if (touching) editor.preview?.let { snap ->
            val finger = proj.toScreen(snap.u, snap.v)
            val r = 52 * density
            val lens = Offset(finger.x, (finger.y - 120 * density).coerceAtLeast(r + 8 * density))
            val circle = Path().apply { addOval(androidx.compose.ui.geometry.Rect(lens, r)) }
            drawCircle(Palette.ground, r, lens)
            clipPath(circle) {
                translate(lens.x - finger.x, lens.y - finger.y) {
                    scale(2.5f, pivot = finger) { drawSketch(editor, proj, density, measurer, magnified = true) }
                }
            }
            drawCircle(pinned, r, lens, style = Stroke(1.5f * density))
            val snapped = snap.kind != SnapKind.None
            drawCircle(if (snapped) Palette.mint else free, 6 * density, lens, style = Stroke(2 * density))
        }
    }
    menuAt?.let { at -> SketchMenu(editor, at) { menuAt = null } }
    if (dimensionPopup) {
        editor.version
        editor.editing?.let { edit -> DimensionPopup(editor, edit, popupAt(editor, proj, density, edit), freeArea) }
    }
    }
}

/** The sketch's right-click menu at [at]: the constraints that fit the selection, Construction and Delete. */
@Composable
private fun SketchMenu(editor: SketchEditor, at: Offset, close: () -> Unit) {
    val px = with(LocalDensity.current) { androidx.compose.ui.unit.DpOffset(at.x.toDp(), at.y.toDp()) }
    val choices = remember(editor.version) { editor.constraintChoices() }
    val waitable = remember(editor.version) { editor.waitableConstraints() }
    androidx.compose.foundation.layout.Box(Modifier.offset(px.x, px.y)) {
        androidx.compose.material3.DropdownMenu(true, onDismissRequest = close, containerColor = Palette.raised) {
            for (c in choices) MenuRow({ androidx.compose.material3.Text(c.label) }, onClick = { close(); editor.apply(c) })
            for (l in waitable) MenuRow({ androidx.compose.material3.Text(l) }, onClick = { close(); editor.waitForConstraint(listOf(l)) })
            if (choices.isNotEmpty() || waitable.isNotEmpty()) androidx.compose.material3.HorizontalDivider(color = Palette.line)
            MenuRow({ androidx.compose.material3.Text("Construction") }, onClick = { close(); editor.toggleConstruction() })
            MenuRow({ androidx.compose.material3.Text("Delete") }, onClick = { close(); editor.deleteSelection() }, enabled = editor.selection.isNotEmpty())
        }
    }
}

private fun DrawScope.drawSketch(editor: SketchEditor, proj: PlaneProjection, density: Float, measurer: TextMeasurer, magnified: Boolean = false) {
    val sketch = editor.sketch
    val dp = density
    val line = (if (magnified) 0.8f else 2f) * dp

    drawGrid(proj, dp)

    // Axes through the origin.
    val o = proj.toScreen(0.0, 0.0)
    val far = 1e5
    drawLine(Color(0xFF8A4A30).copy(alpha = 0.8f), proj.toScreen(-far, 0.0), proj.toScreen(far, 0.0), 1.2f * dp)
    drawLine(Color(0xFF3E8A62).copy(alpha = 0.8f), proj.toScreen(0.0, -far), proj.toScreen(0.0, far), 1.2f * dp)

    // Closed regions, faintly filled.
    for (r in editor.regions) {
        val path = Path()
        for (loop in r.loops) {
            for (i in 0 until loop.size / 2) {
                val s = proj.toScreen(loop[2 * i].toDouble(), loop[2 * i + 1].toDouble())
                if (i == 0) path.moveTo(s.x, s.y) else path.lineTo(s.x, s.y)
            }
            path.close()
        }
        path.fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
        drawPath(path, Palette.mint.copy(alpha = 0.09f))
    }

    val freedom = editor.freedom
    val selected = editor.selection.toSet()
    val hovered = editor.hovered
    // What a picked or hovered dimension measures is lit with it.
    fun measured(items: Collection<SketchItem?>) = items.mapNotNull { ((it as? SketchItem.K)?.constraint as? Constraint.Dimension) }
    val missing = sketch.links.filter { it.missing }
    val pickedDims = measured(selected)
    val litDims = if (magnified) emptyList() else measured(listOf(hovered))
    val pickedCurves = pickedDims.flatMap { it.curves() }.toSet()
    val litCurves = litDims.flatMap { it.curves() }.toSet()
    val pickedPoints = pickedDims.flatMap { measuredPoints(it) }.toSet()
    val litPoints = litDims.flatMap { measuredPoints(it) }.toSet()
    for (c in sketch.curves) {
        val colour = when {
            SketchItem.C(c) in selected || c in pickedCurves -> chosen
            SketchItem.C(c) == hovered || c in litCurves -> lit
            missing.any { it.includes(c) } -> Color(0xFFFF5967)
            c.construction -> constructionColour
            c in freedom.freeCurves -> free
            else -> pinned
        }
        val effect = if (c.construction) PathEffect.dashPathEffect(floatArrayOf(6 * dp, 5 * dp)) else null
        val bold = SketchItem.C(c) in selected || SketchItem.C(c) == hovered || c in pickedCurves || c in litCurves
        drawCurve(c, editor, proj, colour, line * (if (bold) 1.4f else 1f), effect)
    }
    // Text, coloured by whether its anchor can still move.
    for (t in sketch.texts) {
        val picked = SketchItem.T(t) in selected
        val colour = if (picked) chosen else if (SketchItem.T(t) == hovered) lit else if (t.anchor in freedom.freePoints) free else pinned
        for (p in sketch.placedOutline(t)) {
            if (p.kind == com.rm.parrotmetric.sketch.ProfileCurve.Kind.Line) drawLine(colour, proj.toScreen(p.x1, p.y1), proj.toScreen(p.x2, p.y2), line, StrokeCap.Round)
            else drawPolyline((0..10).map { i ->
                val u = i / 10.0; val w = 1 - u
                proj.toScreen(
                    w * w * w * p.x1 + 3 * w * w * u * p.cx1 + 3 * w * u * u * p.cx2 + u * u * u * p.x2,
                    w * w * w * p.y1 + 3 * w * w * u * p.cy1 + 3 * w * u * u * p.cy2 + u * u * u * p.y2,
                )
            }, colour, line)
        }
    }

    // A spline being drawn, through the points placed so far.
    if (editor.tool == SketchTool.Spline && editor.pending.size >= 2 && editor.preview == null && editor.splineStyle == SplineStyle.Through) {
        drawPolyline(editor.pending.map { screen(it, editor, proj) }, free.copy(alpha = 0.9f), line, PathEffect.dashPathEffect(floatArrayOf(7 * dp, 6 * dp)))
    }

    // Drawing in progress.
    editor.preview?.let { snap ->
        val end = proj.toScreen(snap.u, snap.v)
        val rubber = free.copy(alpha = 0.9f)
        val dash = PathEffect.dashPathEffect(floatArrayOf(7 * dp, 6 * dp))
        // The shape it would make, from the editor.
        for (g in editor.ghosts(snap.u, snap.v)) when (g) {
            is Ghost.Seg -> drawLine(rubber, proj.toScreen(g.x1, g.y1), proj.toScreen(g.x2, g.y2), line, pathEffect = dash)
            is Ghost.Ring -> drawPolyline(
                arcPoints(g.cx, g.cy, g.r, 0.0, 2 * PI).map { proj.toScreen(it.first, it.second) },
                if (g.faint) rubber.copy(alpha = 0.4f) else rubber, line, dash,
            )
            is Ghost.Bow -> drawPolyline(arcPoints(g.cx, g.cy, g.r, g.a0, g.a1).map { proj.toScreen(it.first, it.second) }, rubber, line, dash)
            is Ghost.Path -> drawPolyline(g.points.map { proj.toScreen(it.first, it.second) }, rubber, line, dash)
        }
        drawCircle(free, 4.5f * dp * (if (magnified) 0.4f else 1f), end)
        // Guides to the points it lines up with, then the marker for what it caught.
        val guide = Palette.mint.copy(alpha = 0.7f)
        // A body's edge it caught, which a click brings into the sketch.
        snap.edge?.curve?.let { c ->
            val pts = when (c.kind) {
                com.rm.parrotmetric.sketch.ProfileCurve.Kind.Line -> listOf(c.x1 to c.y1, c.x2 to c.y2)
                com.rm.parrotmetric.sketch.ProfileCurve.Kind.Circle -> arcPoints(c.x1, c.y1, c.r, 0.0, 2 * PI)
                com.rm.parrotmetric.sketch.ProfileCurve.Kind.Arc -> arcPoints(c.x1, c.y1, c.r, c.a0, if (c.a1 > c.a0) c.a1 else c.a1 + 2 * PI)
                com.rm.parrotmetric.sketch.ProfileCurve.Kind.Bezier -> emptyList()
            }
            drawPolyline(pts.map { proj.toScreen(it.first, it.second) }, guide, 2f * dp)
        }
        snap.levelWith?.let { drawLine(guide, screen(it, editor, proj), end, 1.2f * dp, pathEffect = dash) }
        snap.uprightWith?.let { drawLine(guide, screen(it, editor, proj), end, 1.2f * dp, pathEffect = dash) }
        val kind = snap.kind
        if (kind != SnapKind.None) {
            val k = if (magnified) 0.5f else 1f
            drawSnapMarker(kind, end, 7f * dp * k, Palette.mint, 1.8f * dp * k)
            if (!magnified) {
                val name = measurer.measure(kind.label, TextStyle(color = Palette.mint, fontSize = 11.sp))
                drawText(name, topLeft = end + Offset(11 * dp, 8 * dp))
            }
        }
        // Its size as it's drawn, beside the pointer.
        if (!magnified) liveSize(editor, snap.u, snap.v)?.let { label ->
            val text = measurer.measure(label, TextStyle(color = Palette.text, fontSize = 13.sp, fontFamily = FontFamily.Monospace))
            val w = text.size.width + 16 * dp
            val h = 24 * dp
            val at = end + Offset(22 * dp, -30 * dp)
            drawRoundRect(Color(0xFF2C3433), Offset(at.x, at.y - h / 2), Size(w, h), CornerRadius(h / 2))
            drawText(text, topLeft = Offset(at.x + 8 * dp, at.y - text.size.height / 2))
        }
    }

    // Points: the origin, line ends and centres.
    for (p in sketch.points) {
        val s = screen(p, editor, proj)
        val near = (SketchItem.P(p) == hovered || p in litPoints) && !magnified
        val colour = when {
            SketchItem.P(p) in selected || p in pickedPoints -> chosen
            near -> lit
            p === sketch.origin -> Palette.mint
            p in freedom.freePoints -> free
            else -> pinned
        }
        drawCircle(colour, (if (p === sketch.origin) 4f else if (near) 4.5f else 3.2f) * dp * (if (magnified) 0.5f else 1f), s)
    }
    if (o.x.isFinite()) drawCircle(Palette.ground, 1.6f * dp, o)

    if (magnified) return
    val notes = annotations(editor, proj, dp)
    // Dimension lines and arrows first, so the numbers sit on top of them.
    for (a in notes) {
        val d = a.kind as? Constraint.Dimension ?: continue
        val colour = when {
            a.item in selected -> chosen
            a.item == hovered -> lit
            else -> pinned.copy(alpha = 0.7f)
        }
        drawDimension(d, a.centre, editor, proj, dp, colour)
    }
    for (a in notes) {
        val isChosen = a.item in selected
        if (a.text != null) {
            val colour = if (isChosen) chosen else if (a.item == hovered) lit else pinned
            val text = measurer.measure(a.text, TextStyle(color = colour, fontSize = 13.sp, fontFamily = FontFamily.Monospace))
            val w = text.size.width + 16 * dp
            val h = 24 * dp
            drawRoundRect(Color(0xFF2C3433), Offset(a.centre.x - w / 2, a.centre.y - h / 2), Size(w, h), CornerRadius(h / 2))
            drawText(text, topLeft = Offset(a.centre.x - text.size.width / 2, a.centre.y - text.size.height / 2))
        } else {
            drawGlyph(a.kind, a.centre, dp, if (isChosen) chosen else Palette.yellow)
        }
    }
}

/** Sizes in mm as labels show them: up to two decimals, no trailing zeros. */
private fun mm(v: Double): String {
    val r = kotlin.math.round(v * 100) / 100
    return if (r == floor(r)) r.toLong().toString() else r.toString()
}

private fun degrees(a: Double) = mm(a * 180 / PI) + "°"

/** What the shape being drawn measures with its next point at (u, v), or null before it has a first point. */
private fun liveSize(editor: SketchEditor, u: Double, v: Double): String? {
    val s = editor.sketch
    val p = editor.pending
    if (p.isEmpty()) return null
    // Sizes being typed: each with what's typed so far, the one taking keys marked.
    editor.typed?.let { t ->
        return t.labels.indices.joinToString("   ") { i ->
            t.labels[i] + " " + t.texts[i].ifEmpty { if (i == t.active) "" else "–" } + (if (i == t.active) "▏" else "") +
                (if (t.angle[i] && t.texts[i].isNotEmpty()) "°" else "")
        }
    }
    val x0 = s.x(p[0]); val y0 = s.y(p[0])
    return when (editor.tool) {
        SketchTool.Line -> {
            val a = p.last()
            val dx = u - s.x(a); val dy = v - s.y(a)
            mm(hypot(dx, dy)) + "  " + degrees(atan2(dy, dx))
        }
        SketchTool.Rectangle -> when {
            editor.rectangleStyle == RectangleStyle.ThreePoints && p.size == 1 -> mm(hypot(u - x0, v - y0)) + "  " + degrees(atan2(v - y0, u - x0))
            editor.rectangleStyle == RectangleStyle.ThreePoints -> {
                val dx = s.x(p[1]) - x0; val dy = s.y(p[1]) - y0
                mm(kotlin.math.abs(dx * (v - y0) - dy * (u - x0)) / hypot(dx, dy).coerceAtLeast(1e-9))
            }
            else -> {
                val k = if (editor.rectangleStyle == RectangleStyle.Centre) 2 else 1
                mm(kotlin.math.abs(u - x0) * k) + " × " + mm(kotlin.math.abs(v - y0) * k)
            }
        }
        SketchTool.Circle -> when (editor.circleStyle) {
            CircleStyle.Centre -> "⌀ " + mm(2 * hypot(u - x0, v - y0))
            CircleStyle.TwoPoints -> "⌀ " + mm(hypot(u - x0, v - y0))
            CircleStyle.ThreePoints -> if (p.size == 1) mm(hypot(u - x0, v - y0))
            else circleThrough(x0, y0, s.x(p[1]), s.y(p[1]), u, v)?.let { c -> "⌀ " + mm(2 * hypot(x0 - c.first, y0 - c.second)) }
        }
        SketchTool.Polygon -> "R " + mm(hypot(u - x0, v - y0))
        SketchTool.Arc -> when {
            editor.arcStyle == ArcStyle.Tangent -> editor.tangentAt(p[0])?.let { (d, _) -> tangentArc(x0, y0, d.first, d.second, u, v) }?.let { "R " + mm(it.second) }
            editor.arcStyle == ArcStyle.ThreePoints && p.size == 1 -> mm(hypot(u - x0, v - y0))
            editor.arcStyle == ArcStyle.ThreePoints -> circleThrough(x0, y0, s.x(p[1]), s.y(p[1]), u, v)?.let { c -> "R " + mm(hypot(x0 - c.first, y0 - c.second)) }
            p.size == 1 -> "R " + mm(hypot(u - x0, v - y0))
            else -> {
                var sweep = atan2(v - y0, u - x0) - atan2(s.y(p[1]) - y0, s.x(p[1]) - x0)
                while (sweep <= 0) sweep += 2 * PI
                degrees(sweep)
            }
        }
        SketchTool.Slot -> if (p.size == 1) mm(hypot(u - x0, v - y0)) else {
            val bx = s.x(p[1]); val by = s.y(p[1])
            val len = hypot(bx - x0, by - y0).coerceAtLeast(1e-9)
            "↕ " + mm(2 * kotlin.math.abs((bx - x0) * (v - y0) - (by - y0) * (u - x0)) / len)
        }
        else -> null
    }
}

/** A light grid on the plane, its spacing stepped 1-2-5 so lines stay a comfortable distance apart on screen. */
private fun DrawScope.drawGrid(proj: PlaneProjection, dp: Float) {
    val corners = listOf(Offset.Zero, Offset(size.width, 0f), Offset(0f, size.height), Offset(size.width, size.height)).mapNotNull { proj.toPlane(it) }
    if (corners.size < 4) return
    val minU = corners.minOf { it.first }; val maxU = corners.maxOf { it.first }
    val minV = corners.minOf { it.second }; val maxV = corners.maxOf { it.second }
    val want = 14 * dp * proj.mmPerPixel()
    val decade = 10.0.pow(floor(ln(want) / ln(10.0)))
    val step = gridStepFor(want)
    val majorEvery = if (step / decade == 2.0) 5 else if (step / decade == 5.0) 2 else 10
    if ((maxU - minU) / step > 400 || (maxV - minV) / step > 400) return
    var i = ceil(minU / step).toLong()
    while (i * step <= maxU) {
        val major = i % majorEvery == 0L
        drawLine(Color.White.copy(alpha = if (major) 0.10f else 0.045f), proj.toScreen(i * step, minV), proj.toScreen(i * step, maxV), 1f)
        i++
    }
    i = ceil(minV / step).toLong()
    while (i * step <= maxV) {
        val major = i % majorEvery == 0L
        drawLine(Color.White.copy(alpha = if (major) 0.10f else 0.045f), proj.toScreen(minU, i * step), proj.toScreen(maxU, i * step), 1f)
        i++
    }
}

private fun centreOf(c: Curve): Point = when (c) {
    is Circle -> c.centre
    is Arc -> c.centre
    is Line -> c.a
    is Spline -> c.through.first()
}

private fun screen(p: Point, editor: SketchEditor, proj: PlaneProjection) = proj.toScreen(editor.sketch.x(p), editor.sketch.y(p))

private fun arcPoints(cx: Double, cy: Double, r: Double, a0: Double, a1: Double): List<Pair<Double, Double>> {
    val n = maxOf(8, ((a1 - a0) / (PI / 48)).toInt())
    return (0..n).map { i -> val a = a0 + (a1 - a0) * i / n; cx + r * cos(a) to cy + r * sin(a) }
}

private fun DrawScope.drawPolyline(points: List<Offset>, colour: Color, width: Float, effect: PathEffect? = null) {
    if (points.size < 2) return
    val path = Path().apply {
        moveTo(points[0].x, points[0].y)
        for (p in points.drop(1)) lineTo(p.x, p.y)
    }
    drawPath(path, colour, style = Stroke(width, cap = StrokeCap.Round, pathEffect = effect))
}

private fun DrawScope.drawCurve(c: Curve, editor: SketchEditor, proj: PlaneProjection, colour: Color, width: Float, effect: PathEffect?) {
    val s = editor.sketch
    when (c) {
        is Line -> drawLine(colour, screen(c.a, editor, proj), screen(c.b, editor, proj), width, StrokeCap.Round, effect)
        is Circle -> drawPolyline(arcPoints(s.x(c.centre), s.y(c.centre), s.radius(c), 0.0, 2 * PI).map { proj.toScreen(it.first, it.second) }, colour, width, effect)
        is Arc -> {
            val cx = s.x(c.centre); val cy = s.y(c.centre)
            val a0 = atan2(s.y(c.start) - cy, s.x(c.start) - cx)
            var a1 = atan2(s.y(c.end) - cy, s.x(c.end) - cx)
            while (a1 <= a0) a1 += 2 * PI
            drawPolyline(arcPoints(cx, cy, s.radius(c), a0, a1).map { proj.toScreen(it.first, it.second) }, colour, width, effect)
        }
        is Spline -> {
            drawPolyline(s.sampleSpline(c).map { proj.toScreen(it.first, it.second) }, colour, width, effect)
            // What pulls a control spline or conic, faintly.
            if (c.shape == Spline.Shape.Control || c.shape == Spline.Shape.Conic) {
                drawPolyline(c.through.map { screen(it, editor, proj) }, colour.copy(alpha = colour.alpha * 0.35f), width * 0.6f, PathEffect.dashPathEffect(floatArrayOf(width * 3, width * 3)))
            }
        }
    }
}

/** Where a dimension's field goes: at the dimension, or at what's picked for a new one. */
private fun popupAt(editor: SketchEditor, proj: PlaneProjection, dp: Float, edit: DimensionEdit): Offset {
    edit.existing?.let { d -> annotations(editor, proj, dp).firstOrNull { it.kind === d }?.let { return it.centre } }
    val points = editor.selection.flatMap { item ->
        when (item) {
            is SketchItem.P -> listOf(item.point)
            is SketchItem.C -> item.curve.points()
            else -> emptyList()
        }
    }
    if (points.isEmpty()) return Offset(200 * dp, 200 * dp)
    val at = points.map { screen(it, editor, proj) }
    return Offset(at.map { it.x }.average().toFloat(), at.map { it.y }.average().toFloat())
}

/** Where each dimension's pill and each constraint's glyph goes on screen. */
private fun annotations(editor: SketchEditor, proj: PlaneProjection, dp: Float): List<Annotation> {
    val s = editor.sketch
    val out = mutableListOf<Annotation>()
    val stacked = mutableMapOf<Curve, Int>()
    fun mid(l: Line) = (screen(l.a, editor, proj) + screen(l.b, editor, proj)) / 2f
    // Dimensions go on the side of a line away from the middle of the sketch.
    val middle = s.points.filter { it !== s.origin }.map { screen(it, editor, proj) }
        .let { pts -> if (pts.isEmpty()) Offset.Zero else Offset(pts.map { it.x }.average().toFloat(), pts.map { it.y }.average().toFloat()) }
    fun outward(a: Offset, b: Offset): Offset {
        val d = b - a
        val len = d.getDistance().coerceAtLeast(1e-3f)
        val n = Offset(-d.y / len, d.x / len)
        val m = (a + b) / 2f - middle
        return if (n.x * m.x + n.y * m.y < 0) -n else n
    }
    fun along(a: Offset, b: Offset): Offset {
        val d = b - a
        val len = d.getDistance().coerceAtLeast(1e-3f)
        return Offset(d.x / len, d.y / len)
    }
    fun format(v: Double): String {
        val r = kotlin.math.round(v * 100) / 100
        return if (r == floor(r)) r.toLong().toString() else r.toString()
    }
    // A polygon's ties show once: its sides equal to the first with one mark, and its corners on its circle with none.
    val joinedEquals = s.constraints.filterIsInstance<Constraint.Equal>().groupBy { it.c1 }.values.filter { group ->
        val lines = (group.map { it.c2 } + group[0].c1).filterIsInstance<Line>()
        group.size >= 2 && lines.size == group.size + 1 && lines.all { l -> lines.any { o -> o !== l && (o.a === l.a || o.a === l.b || o.b === l.a || o.b === l.b) } }
    }
    val quietEquals = joinedEquals.flatMap { it.drop(1) }.toSet()
    val roundCircles = s.constraints.filterIsInstance<Constraint.OnCircle>().groupBy { it.curve }
        .filter { (curve, on) -> on.size >= 3 && curve.construction }.keys
    for (c in s.constraints) {
        val item = SketchItem.K(c)
        if (c in quietEquals || (c is Constraint.OnCircle && c.curve in roundCircles)) continue
        when (c) {
            is Constraint.ArcRadius, is Constraint.EllipseAxes -> {}
            // What a rounded corner holds by itself: its smooth joins, and the sharp corner kept on both lines.
            is Constraint.TangentJoin -> {}
            // A pattern's copies show by their places; its steps are dimensioned once.
            is Constraint.SameStep -> {}
            is Constraint.OnLine -> if (s.curves.any { c.p in it.points() }) {
                val a = screen(c.line.a, editor, proj); val b = screen(c.line.b, editor, proj)
                val n = stacked.getOrElse(c.line) { 0 }
                stacked[c.line] = n + 1
                out += Annotation(item, (a + b) / 2f - outward(a, b) * (16 * dp) + along(a, b) * (n * 24 * dp), null, c)
            }
            is Constraint.Length, is Constraint.Distance, is Constraint.AxisDistance, is Constraint.PointLineDistance -> {
                val lin = linearParts(c, editor, proj, dp) ?: continue
                val mid = (lin.a + lin.b) / 2f
                // Out past both points, on the side away from the middle of the sketch.
                val n = outward(mid, mid + lin.u)
                val past = maxOf(dot(lin.a - mid, n), dot(lin.b - mid, n))
                val usual = if (c is Constraint.PointLineDistance) pointLineLabel(c, lin, s, proj, dp) else mid + n * (past + 22 * dp)
                out += Annotation(item, placed(c, s, proj) ?: usual, c.expression ?: format(c.value), c)
            }
            is Constraint.Radius -> {
                val curve = c.curve
                val cx = s.x(centreOf(curve)); val cy = s.y(centreOf(curve))
                val angle = radiusAngle(c, s)
                val r = sizeOf(curve, s)
                val centre = proj.toScreen(cx, cy)
                val rim = proj.toScreen(cx + r * cos(angle), cy + r * sin(angle))
                val usual = rim + along(centre, rim) * (20 * dp)
                out += Annotation(item, placed(c, s, proj) ?: usual, (if (c.diameter) "Ø" else "R") + (c.expression ?: format(c.value)), c)
            }
            is Constraint.Angle -> {
                val at = angleLayout(c, s, proj.mmPerPixel(), dp)?.let { proj.toScreen(it.labelU, it.labelV) }
                    ?: placed(c, s, proj) ?: (mid(c.l1) + mid(c.l2)) / 2f
                out += Annotation(item, at, (c.expression ?: format(abs(c.value) * 180 / PI)) + "°", c)
            }
            else -> {
                // Glyphs sit beside the first line they're about, or beside the point.
                // Equal goes on the second line, so marks for two lines don't pile on the first.
                val l = (if (c is Constraint.Equal) c.curves().lastOrNull { it is Line } else c.curves().firstOrNull { it is Line }) as Line?
                if (l != null) {
                    val n = stacked.getOrElse(l) { 0 }
                    stacked[l] = n + 1
                    val a = screen(l.a, editor, proj); val b = screen(l.b, editor, proj)
                    out += Annotation(item, (a + b) / 2f - outward(a, b) * (16 * dp) + along(a, b) * (n * 24 * dp), null, c)
                } else {
                    val p = c.points().firstOrNull { it !== s.origin } ?: continue
                    out += Annotation(item, screen(p, editor, proj) + Offset(15 * dp, -15 * dp), null, c)
                }
            }
        }
    }
    // Keep the constraint marks clear of dimension numbers, including dragged ones.
    val labels = out.filter { it.text != null }
    if (labels.isEmpty()) return out
    return out.map { mark ->
        if (mark.text != null) return@map mark
        val at = clearOfLabels(mark.centre, dp, labels)
        if (at == mark.centre) mark else Annotation(mark.item, at, null, mark.kind)
    }
}

private fun clearOfLabels(origin: Offset, dp: Float, labels: List<Annotation>): Offset {
    fun clear(p: Offset) = labels.none {
        abs(it.centre.x - p.x) < (20f + 3.9f * it.text!!.length) * dp && abs(it.centre.y - p.y) < 25f * dp
    }
    if (clear(origin)) return origin
    for (step in 1..4) {
        val d = step * 12f * dp
        for (shift in listOf(Offset(0f, d), Offset(0f, -d), Offset(d, 0f), Offset(-d, 0f))) {
            if (clear(origin + shift)) return origin + shift
        }
    }
    return origin
}

/** A small tile with a drawing of the constraint. */
private fun DrawScope.drawGlyph(c: Constraint, at: Offset, dp: Float, colour: Color) {
    val h = 10 * dp
    drawRoundRect(Color(0xFF2C3433), Offset(at.x - h, at.y - h), Size(2 * h, 2 * h), CornerRadius(6 * dp))
    val w = 1.8f * dp
    fun l(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(colour, at + Offset(x1 * dp, y1 * dp), at + Offset(x2 * dp, y2 * dp), w, StrokeCap.Round)
    fun dot(x: Float, y: Float) = drawCircle(colour, 2 * dp, at + Offset(x * dp, y * dp))
    when (c) {
        is Constraint.Horizontal -> l(-5f, 0f, 5f, 0f)
        is Constraint.Vertical -> l(0f, -5f, 0f, 5f)
        is Constraint.HorizontalPoints -> { dot(-5f, 0f); dot(5f, 0f); l(-2f, 0f, 2f, 0f) }
        is Constraint.VerticalPoints -> { dot(0f, -5f); dot(0f, 5f); l(0f, -2f, 0f, 2f) }
        is Constraint.Parallel -> { l(-5f, 4f, -1f, -4f); l(1f, 4f, 5f, -4f) }
        is Constraint.Perpendicular -> { l(-5f, 5f, 5f, 5f); l(0f, 5f, 0f, -5f) }
        is Constraint.Equal -> { l(-5f, -2.5f, 5f, -2.5f); l(-5f, 2.5f, 5f, 2.5f) }
        is Constraint.TangentLine, is Constraint.TangentCircles, is Constraint.TangentJoin -> {
            drawArc(colour, 180f, 180f, false, at + Offset(-5 * dp, -2 * dp), Size(10 * dp, 10 * dp), style = Stroke(w))
            l(-6f, -2f, 6f, -2f)
        }
        is Constraint.Coincident -> dot(0f, 0f)
        is Constraint.Fixed -> {
            drawArc(colour, 180f, 180f, false, at + Offset(-3.5f * dp, -6 * dp), Size(7 * dp, 7 * dp), style = Stroke(w))
            drawRoundRect(colour, at + Offset(-5 * dp, -1 * dp), Size(10 * dp, 7 * dp), CornerRadius(1.5f * dp))
        }
        is Constraint.Midpoint -> { l(-6f, 0f, 6f, 0f); dot(0f, 0f) }
        is Constraint.Collinear -> { l(-7f, 0f, -2f, 0f); l(2f, 0f, 7f, 0f) }
        is Constraint.OnLine -> { l(-6f, 3f, 6f, -3f); dot(0f, 0f) }
        is Constraint.OnCircle -> {
            drawCircle(colour, 5 * dp, at, style = Stroke(w))
            dot(3.5f, -3.5f)
        }
        is Constraint.Symmetric -> { l(0f, -6f, 0f, 6f); dot(-5f, 0f); dot(5f, 0f) }
        else -> dot(0f, 0f)
    }
}

/** A small shape at [c] for what a point snapped to, [r] across from the middle. */
private fun DrawScope.drawSnapMarker(kind: SnapKind, c: Offset, r: Float, colour: Color, w: Float) {
    val s = Stroke(w)
    when (kind) {
        // Square: an end.
        SnapKind.End -> drawRect(colour, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r), style = s)
        // Triangle: a middle.
        SnapKind.Middle -> drawPath(Path().apply {
            moveTo(c.x, c.y - r); lineTo(c.x + r, c.y + r * 0.8f); lineTo(c.x - r, c.y + r * 0.8f); close()
        }, colour, style = s)
        // Circle with a dot: a centre.
        SnapKind.Centre -> { drawCircle(colour, r, c, style = s); drawCircle(colour, w, c) }
        // Cross: on a curve.
        SnapKind.OnCurve -> {
            drawLine(colour, Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r), w)
            drawLine(colour, Offset(c.x - r, c.y + r), Offset(c.x + r, c.y - r), w)
        }
        // Circle over a line: tangent.
        SnapKind.Tangent -> {
            drawCircle(colour, r * 0.7f, Offset(c.x, c.y - r * 0.3f), style = s)
            drawLine(colour, Offset(c.x - r * 1.2f, c.y + r * 0.4f), Offset(c.x + r * 1.2f, c.y + r * 0.4f), w)
        }
        // Right angle: square.
        SnapKind.Perpendicular -> {
            drawLine(colour, Offset(c.x - r, c.y - r), Offset(c.x - r, c.y + r), w)
            drawLine(colour, Offset(c.x - r, c.y + r), Offset(c.x + r, c.y + r), w)
            drawLine(colour, Offset(c.x - r, c.y), Offset(c.x, c.y), w)
            drawLine(colour, Offset(c.x, c.y), Offset(c.x, c.y + r), w)
        }
        // Two bars lying down: level.
        SnapKind.Level -> {
            drawLine(colour, Offset(c.x - r, c.y - r * 0.45f), Offset(c.x + r, c.y - r * 0.45f), w)
            drawLine(colour, Offset(c.x - r, c.y + r * 0.45f), Offset(c.x + r, c.y + r * 0.45f), w)
        }
        // Two bars standing: upright.
        SnapKind.Upright -> {
            drawLine(colour, Offset(c.x - r * 0.45f, c.y - r), Offset(c.x - r * 0.45f, c.y + r), w)
            drawLine(colour, Offset(c.x + r * 0.45f, c.y - r), Offset(c.x + r * 0.45f, c.y + r), w)
        }
        // Plus: a grid crossing.
        SnapKind.LevelUpright -> {
            drawSnapMarker(SnapKind.Level, c, r, colour, w)
            drawSnapMarker(SnapKind.Upright, c, r, colour, w)
        }
        SnapKind.Grid -> {
            drawLine(colour, Offset(c.x - r, c.y), Offset(c.x + r, c.y), w)
            drawLine(colour, Offset(c.x, c.y - r), Offset(c.x, c.y + r), w)
        }
        SnapKind.None -> {}
    }
}

// Dimensions drawn as dimensions. Line weights and arrow sizes are in screen pixels, so they stay the same at any zoom.

/** The tools where a tap on a dimension's number or a constraint's glyph takes it. */
private val noteTools = setOf(SketchTool.Select, SketchTool.Dimension)

private fun dot(a: Offset, b: Offset) = a.x * b.x + a.y * b.y

private fun unit(d: Offset): Offset {
    val len = d.getDistance()
    return if (len < 1e-4f) Offset.Zero else d / len
}

/**
 * The dimension number or glyph at [at] on screen: inside a number's pill (a
 * little wider for a finger), or near a glyph. With [numbersOnly], dimensions only.
 */
private fun noteAt(notes: List<Annotation>, at: Offset, dp: Float, numbersOnly: Boolean = false): Annotation? = notes
    .filter { !numbersOnly || it.text != null }
    .filter { a ->
        val d = at - a.centre
        if (a.text == null) d.getDistance() < 18 * dp
        // The pill's width from the monospace font: about 7.8 dp a character at 13 sp, plus its padding.
        else abs(d.x) <= (a.text.length * 7.8f + 16) * dp / 2 + 4 * dp && abs(d.y) <= 16 * dp
    }
    .minByOrNull { (it.centre - at).getDistance() }

/** The points a dimension measures, lit with it; its lines and circles are lit through its curves. */
private fun measuredPoints(d: Constraint.Dimension): List<Point> = when (d) {
    is Constraint.Angle -> emptyList()
    is Constraint.Radius -> listOf(centreOf(d.curve))
    is Constraint.PointLineDistance -> listOf(d.p)
    else -> d.points()
}

private fun sizeOf(c: Curve, s: com.rm.parrotmetric.sketch.Sketch) = when (c) {
    is Circle -> s.radius(c)
    is Arc -> s.radius(c)
    is Line -> s.length(c)
    is Spline -> 0.0
}

/** The foot of the square from a point to the line through [l], on the sketch plane. */
private fun footOn(px: Double, py: Double, l: Line, s: com.rm.parrotmetric.sketch.Sketch): Pair<Double, Double> {
    val ax = s.x(l.a); val ay = s.y(l.a)
    val dx = s.x(l.b) - ax; val dy = s.y(l.b) - ay
    val len2 = (dx * dx + dy * dy).coerceAtLeast(1e-18)
    val t = ((px - ax) * dx + (py - ay) * dy) / len2
    return ax + dx * t to ay + dy * t
}

/**
 * Where a dimension's number is measured from, on the sketch plane: the
 * middle of what it measures, a circle's centre or an angle's corner.
 * A dragged number is kept as an offset from here.
 */
internal fun dimensionAnchor(d: Constraint.Dimension, s: com.rm.parrotmetric.sketch.Sketch): Pair<Double, Double>? = when (d) {
    is Constraint.Length -> (s.x(d.line.a) + s.x(d.line.b)) / 2 to (s.y(d.line.a) + s.y(d.line.b)) / 2
    is Constraint.Distance -> (s.x(d.p) + s.x(d.q)) / 2 to (s.y(d.p) + s.y(d.q)) / 2
    is Constraint.AxisDistance -> (s.x(d.p) + s.x(d.q)) / 2 to (s.y(d.p) + s.y(d.q)) / 2
    is Constraint.PointLineDistance -> {
        val f = footOn(s.x(d.p), s.y(d.p), d.line, s)
        (s.x(d.p) + f.first) / 2 to (s.y(d.p) + f.second) / 2
    }
    is Constraint.Radius -> centreOf(d.curve).let { s.x(it) to s.y(it) }
    // Parallel lines don't cross: the first line's middle.
    is Constraint.Angle -> corner(d, s) ?: ((s.x(d.l1.a) + s.x(d.l1.b)) / 2 to (s.y(d.l1.a) + s.y(d.l1.b)) / 2)
}

/** A dragged number's place on screen; null when it hasn't been dragged. */
internal fun placed(d: Constraint.Dimension, s: com.rm.parrotmetric.sketch.Sketch, proj: PlaneProjection): Offset? {
    val o = d.labelOffset ?: return null
    val a = dimensionAnchor(d, s) ?: return null
    return proj.toScreen(a.first + o.first, a.second + o.second)
}

/** A straight dimension on screen: the two points it measures, the direction it measures along and where each extension line starts. */
private class LinearParts(val a: Offset, val b: Offset, val u: Offset, val baseA: Offset, val baseB: Offset)

private fun linearParts(d: Constraint.Dimension, editor: SketchEditor, proj: PlaneProjection, dp: Float): LinearParts? {
    val s = editor.sketch
    return when (d) {
        // Both ends on one spot still get a number, measured across the screen.
        is Constraint.Length -> {
            val a = screen(d.line.a, editor, proj); val b = screen(d.line.b, editor, proj)
            LinearParts(a, b, unit(b - a).takeIf { it != Offset.Zero } ?: Offset(1f, 0f), a, b)
        }
        is Constraint.Distance -> {
            val a = screen(d.p, editor, proj); val b = screen(d.q, editor, proj)
            LinearParts(a, b, unit(b - a).takeIf { it != Offset.Zero } ?: Offset(1f, 0f), a, b)
        }
        is Constraint.AxisDistance -> {
            val a = screen(d.p, editor, proj); val b = screen(d.q, editor, proj)
            val mx = (s.x(d.p) + s.x(d.q)) / 2; val my = (s.y(d.p) + s.y(d.q)) / 2
            val u = unit(if (d.vertical) proj.toScreen(mx, my + 1) - proj.toScreen(mx, my) else proj.toScreen(mx + 1, my) - proj.toScreen(mx, my))
            LinearParts(a, b, u, a, b)
        }
        is Constraint.PointLineDistance -> {
            val px = s.x(d.p); val py = s.y(d.p)
            val f = footOn(px, py, d.line, s)
            val a = proj.toScreen(px, py); val b = proj.toScreen(f.first, f.second)
            // The extension at the line starts from the line itself, when the foot is out past its end.
            val ax = s.x(d.line.a); val ay = s.y(d.line.a); val lx = s.x(d.line.b) - ax; val ly = s.y(d.line.b) - ay
            val t = (((f.first - ax) * lx + (f.second - ay) * ly) / (lx * lx + ly * ly).coerceAtLeast(1e-18)).coerceIn(0.0, 1.0)
            val base = proj.toScreen(ax + lx * t, ay + ly * t)
            val u = if ((b - a).getDistance() > 1f) unit(b - a) else unit(screen(d.line.b, editor, proj) - screen(d.line.a, editor, proj)).let { Offset(-it.y, it.x) }
            if (u == Offset.Zero) null else LinearParts(a, b, u, a, base)
        }
        else -> null
    }?.takeIf { it.u != Offset.Zero }
}

/** A point-to-line distance's usual place: halfway when short; when long, near the point, out past a circle there. */
private fun pointLineLabel(c: Constraint.PointLineDistance, lin: LinearParts, s: com.rm.parrotmetric.sketch.Sketch, proj: PlaneProjection, dp: Float): Offset {
    val p = lin.a; val foot = lin.b
    val gap = foot - p
    val len = gap.getDistance()
    val clear = s.curves.filterIsInstance<Circle>().filter { it.centre === c.p }.maxOfOrNull { s.radius(it) / proj.mmPerPixel() }?.toFloat() ?: 0f
    return if (len < 90 * dp + clear) (p + foot) / 2f else p + gap * ((34 * dp + clear) / len)
}

/**
 * Which way from the centre a radius or diameter points: towards its dragged number, the middle of an arc,
 * or up and right. On an arc it stays within the arc, at the nearer end when the number is dragged past it.
 */
private fun radiusAngle(d: Constraint.Radius, s: com.rm.parrotmetric.sketch.Sketch): Double {
    val dragged = d.labelOffset?.let { (x, y) -> if (hypot(x, y) > 1e-9) atan2(y, x) else null }
    val curve = d.curve
    if (curve !is Arc) return dragged ?: (PI / 4)
    val cx = s.x(curve.centre); val cy = s.y(curve.centre)
    val a0 = atan2(s.y(curve.start) - cy, s.x(curve.start) - cx)
    var a1 = atan2(s.y(curve.end) - cy, s.x(curve.end) - cx)
    while (a1 <= a0) a1 += 2 * PI
    if (dragged == null) return (a0 + a1) / 2
    var t = dragged
    while (t < a0) t += 2 * PI
    while (t >= a0 + 2 * PI) t -= 2 * PI
    if (t <= a1) return t
    // Past the arc's end: the nearer end, going round either way.
    return if (t - a1 < a0 + 2 * PI - t) a1 else a0
}

/** Where the lines through an angle's two lines cross; null if they're parallel. */
private fun corner(d: Constraint.Angle, s: com.rm.parrotmetric.sketch.Sketch): Pair<Double, Double>? {
    val ax = s.x(d.l1.a); val ay = s.y(d.l1.a); val dx1 = s.x(d.l1.b) - ax; val dy1 = s.y(d.l1.b) - ay
    val bx = s.x(d.l2.a); val by = s.y(d.l2.a); val dx2 = s.x(d.l2.b) - bx; val dy2 = s.y(d.l2.b) - by
    val den = dx1 * dy2 - dy1 * dx2
    if (abs(den) < 1e-6 * hypot(dx1, dy1) * hypot(dx2, dy2) || den == 0.0) return null
    val t = ((bx - ax) * dy2 - (by - ay) * dx2) / den
    return ax + dx1 * t to ay + dy1 * t
}

/**
 * An angle's arc on the sketch plane: round its corner at radius [r], from
 * direction [from] turning by [sweep] (radians), with its number at
 * (labelU, labelV). [rays] are the two lines with the direction the arc meets each along.
 * When the number sits outside the arc, a thin arc runs from [leadFrom] by [leadSweep] round to it.
 */
internal class AngleLayout(
    val cx: Double, val cy: Double, val r: Double, val from: Double, val sweep: Double,
    val labelU: Double, val labelV: Double, val rays: List<Pair<Line, Pair<Double, Double>>>,
    val leadFrom: Double = 0.0, val leadSweep: Double = 0.0,
)

/**
 * The arc always spans the angle the value measures, from l1's direction to
 * l2's or between the two opposite directions. A number dragged into one of
 * the other two angles keeps the arc in the measured angle beside it, with a
 * lead round to the number.
 */
internal fun angleLayout(d: Constraint.Angle, s: com.rm.parrotmetric.sketch.Sketch, mmPerPixel: Double, dp: Float): AngleLayout? {
    val (vx, vy) = corner(d, s) ?: return null
    fun dir(l: Line): Pair<Double, Double> {
        val x = s.x(l.b) - s.x(l.a); val y = s.y(l.b) - s.y(l.a)
        val len = hypot(x, y).coerceAtLeast(1e-12)
        return x / len to y / len
    }
    fun reach(l: Line, e: Pair<Double, Double>) = maxOf((s.x(l.a) - vx) * e.first + (s.y(l.a) - vy) * e.second, (s.x(l.b) - vx) * e.first + (s.y(l.b) - vy) * e.second)
    fun cross(a: Pair<Double, Double>, b: Pair<Double, Double>) = a.first * b.second - a.second * b.first
    fun neg(a: Pair<Double, Double>) = -a.first to -a.second
    fun angle(a: Pair<Double, Double>) = atan2(a.second, a.first)
    fun turn(a: Double): Double { var x = a; while (x > PI) x -= 2 * PI; while (x <= -PI) x += 2 * PI; return x }
    val d1 = dir(d.l1); val d2 = dir(d.l2)
    // The two pairs of directions the value measures between.
    val pairs = listOf(d1 to d2, neg(d1) to neg(d2))
    val e1: Pair<Double, Double>; val e2: Pair<Double, Double>
    val r: Double
    val label: Pair<Double, Double>
    var leadFrom = 0.0; var leadSweep = 0.0
    val off = d.labelOffset?.takeIf { hypot(it.first, it.second) > 1e-9 }
    if (off == null) {
        // The pair with more of the lines along it, inside, half as far out as the shorter reaches, kept to a readable size on screen.
        val (a, b) = pairs.maxBy { (a, b) -> maxOf(0.0, reach(d.l1, a)) + maxOf(0.0, reach(d.l2, b)) }
        e1 = a; e2 = b
        val lo = 30 * dp * mmPerPixel; val hi = 70 * dp * mmPerPixel
        val reaches = listOf(reach(d.l1, a), reach(d.l2, b)).filter { it > 1e-9 }
        r = (0.5 * (reaches.minOrNull() ?: hi)).coerceIn(lo, hi)
        val mid = angle(a) + turn(angle(b) - angle(a)) / 2
        label = vx + cos(mid) * r to vy + sin(mid) * r
    } else {
        // Dragged: the arc goes through the number, in whichever of the four angles it's in.
        r = hypot(off.first, off.second)
        val w = off.first / r to off.second / r
        val all = listOf(d1 to d2, neg(d1) to neg(d2), d1 to neg(d2), neg(d1) to d2)
        val inside = all.firstOrNull { (a, b) -> val c = cross(a, b); cross(a, w) * c >= 0 && cross(w, b) * c >= 0 } ?: all[0]
        if (inside in pairs) {
            e1 = inside.first; e2 = inside.second
        } else {
            // One of the other two: the measured angle across the line direction nearer the number.
            val (a, b) = inside
            val shared = if (a.first * w.first + a.second * w.second >= b.first * w.first + b.second * w.second) a else b
            val p = pairs.first { it.first == shared || it.second == shared }
            e1 = p.first; e2 = p.second
            leadFrom = angle(shared)
            leadSweep = turn(angle(w) - leadFrom)
        }
        label = vx + off.first to vy + off.second
    }
    val from = angle(e1)
    val sweep = turn(angle(e2) - from)
    return AngleLayout(vx, vy, r, from, sweep, label.first, label.second, listOf(d.l1 to e1, d.l2 to e2), leadFrom, leadSweep)
}

/** A filled arrowhead with its tip at [tip], pointing along [dir]. */
private fun DrawScope.drawArrow(tip: Offset, dir: Offset, colour: Color, dp: Float) {
    val d = unit(dir)
    if (d == Offset.Zero) return
    val n = Offset(-d.y, d.x)
    val back = tip - d * (9 * dp)
    val path = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(back.x + n.x * 3.2f * dp, back.y + n.y * 3.2f * dp)
        lineTo(back.x - n.x * 3.2f * dp, back.y - n.y * 3.2f * dp)
        close()
    }
    drawPath(path, colour)
}

/** A thin line from [from] out to [to] and a little past it, with a small gap at the start. */
private fun DrawScope.drawExtension(from: Offset, to: Offset, colour: Color, dp: Float) {
    val d = to - from
    val len = d.getDistance()
    if (len < 2 * dp) return
    val u = d / len
    drawLine(colour, from + u * minOf(3 * dp, len / 2), to + u * (5 * dp), 1f * dp)
}

/** A dimension's lines and arrows, with its number at [label] on screen. The number's pill is drawn over them afterwards. */
private fun DrawScope.drawDimension(d: Constraint.Dimension, label: Offset, editor: SketchEditor, proj: PlaneProjection, dp: Float, colour: Color) {
    val s = editor.sketch
    val w = 1.2f * dp
    val arrow = 9 * dp
    when (d) {
        is Constraint.Length, is Constraint.Distance, is Constraint.AxisDistance, is Constraint.PointLineDistance -> {
            val lin = linearParts(d, editor, proj, dp) ?: return
            val u = lin.u
            // The dimension line runs through the number, along what's measured.
            val a = label + u * dot(lin.a - label, u)
            val b = label + u * dot(lin.b - label, u)
            drawExtension(lin.baseA, a, colour, dp)
            drawExtension(lin.baseB, b, colour, dp)
            val ta = dot(a - label, u); val tb = dot(b - label, u)
            val span = abs(tb - ta)
            if (span < 1f) return
            // Too short for arrows between the extension lines: they go outside, pointing in.
            val inside = span > 2 * arrow + 6 * dp
            val lo = minOf(0f, ta, tb) - (if (inside) 0f else 2 * arrow)
            val hi = maxOf(0f, ta, tb) + (if (inside) 0f else 2 * arrow)
            drawLine(colour, label + u * lo, label + u * hi, w)
            drawArrow(a, if (inside) a - b else b - a, colour, dp)
            drawArrow(b, if (inside) b - a else a - b, colour, dp)
        }
        is Constraint.Radius -> {
            val c = centreOf(d.curve)
            val cx = s.x(c); val cy = s.y(c)
            val r = sizeOf(d.curve, s)
            val angle = radiusAngle(d, s)
            val centre = proj.toScreen(cx, cy)
            val rim = proj.toScreen(cx + r * cos(angle), cy + r * sin(angle))
            val outside = (label - centre).getDistance() > (rim - centre).getDistance()
            if (d.diameter) {
                // Across the circle with an arrow at each side, and a leader out to the number.
                val rim2 = proj.toScreen(cx - r * cos(angle), cy - r * sin(angle))
                drawLine(colour, rim2, rim, w)
                drawArrow(rim, rim - centre, colour, dp)
                drawArrow(rim2, rim2 - centre, colour, dp)
                if (outside) drawLine(colour, rim, label, w)
            } else {
                // From the centre to the edge with the arrow at the edge, and on out to the number.
                drawLine(colour, centre, rim, w)
                drawArrow(rim, rim - centre, colour, dp)
                if (outside) drawLine(colour, rim, label, w)
            }
        }
        is Constraint.Angle -> {
            val g = angleLayout(d, s, proj.mmPerPixel(), dp) ?: return
            val pts = arcPoints(g.cx, g.cy, g.r, g.from, g.from + g.sweep).map { proj.toScreen(it.first, it.second) }
            drawPolyline(pts, colour, w)
            if (pts.size >= 2) {
                drawArrow(pts.first(), pts[0] - pts[1], colour, dp)
                drawArrow(pts.last(), pts[pts.size - 1] - pts[pts.size - 2], colour, dp)
            }
            if (g.leadSweep != 0.0) drawPolyline(arcPoints(g.cx, g.cy, g.r, g.leadFrom, g.leadFrom + g.leadSweep).map { proj.toScreen(it.first, it.second) }, colour, 1f * dp)
            // Out from a line's end to the arc, when the arc is past the line or short of it.
            for ((l, e) in g.rays) {
                val ts = listOf(l.a, l.b).map { (s.x(it) - g.cx) * e.first + (s.y(it) - g.cy) * e.second }
                val near = ts.min(); val far = ts.max()
                fun at(t: Double) = proj.toScreen(g.cx + e.first * t, g.cy + e.second * t)
                if (g.r > far) drawExtension(at(far), at(g.r), colour, dp)
                else if (g.r < near) drawExtension(at(near), at(g.r), colour, dp)
            }
        }
    }
}
