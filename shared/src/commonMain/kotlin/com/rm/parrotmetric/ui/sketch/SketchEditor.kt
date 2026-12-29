package com.rm.parrotmetric.ui.sketch

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rm.parrotmetric.sketch.Arc
import com.rm.parrotmetric.sketch.Circle
import com.rm.parrotmetric.sketch.Constraint
import com.rm.parrotmetric.sketch.Curve
import com.rm.parrotmetric.sketch.Expression
import com.rm.parrotmetric.sketch.Line
import com.rm.parrotmetric.sketch.Point
import com.rm.parrotmetric.sketch.ProfileCurve
import com.rm.parrotmetric.sketch.RegionFinder
import com.rm.parrotmetric.sketch.Sketch
import com.rm.parrotmetric.sketch.SketchPlane
import com.rm.parrotmetric.sketch.SketchOps
import com.rm.parrotmetric.sketch.SketchRegion
import com.rm.parrotmetric.sketch.Spline
import com.rm.parrotmetric.sketch.profileCurves
import com.rm.parrotmetric.sketch.placedOutline
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

enum class SketchTool { Select, Line, Rectangle, Circle, Arc, Point, Spline, Polygon, Slot, Ellipse, Conic, Dimension, Trim, Extend, Break, Text }

/**
 * Moving, scaling or patterning the selected curves, with what's typed so
 * far. Turning and scaling are about the selected point, or the sketch's
 * origin if no point is selected.
 */
class SketchTransform(val kind: Kind) {
    enum class Kind(val title: String) { Move("Move"), Scale("Scale"), Row("Pattern"), Round("Pattern round") }

    var dx by mutableStateOf(10.0)
    var dy by mutableStateOf(0.0)
    var degrees by mutableStateOf(if (kind == Kind.Round) 360.0 else 0.0)
    var factor by mutableStateOf(2.0)
    var count by mutableStateOf(3.0)
    var rows by mutableStateOf(1.0)
    var rowGap by mutableStateOf(10.0)
    var grow by mutableStateOf(0.0)
    /** Every other row half a step along, as in a honeycomb. */
    var stagger by mutableStateOf(false)
    var copy by mutableStateOf(false)
}

/** Something in a sketch that can be tapped and selected. */
sealed class SketchItem {
    data class P(val point: Point) : SketchItem()
    data class C(val curve: Curve) : SketchItem()
    data class K(val constraint: Constraint) : SketchItem()
    data class T(val text: com.rm.parrotmetric.sketch.SketchText) : SketchItem()
}

/** Text being typed: new at (u, v), or a change to [existing]. */
class TextEdit(val existing: com.rm.parrotmetric.sketch.SketchText?, val u: Double, val v: Double)

/**
 * Where a touch lands once snapped: on an existing point, at a line's
 * midpoint, along a curve (or tangent or square to it), level or upright with
 * a point, or on the grid.
 */
class Snap(
    val u: Double, val v: Double,
    val point: Point? = null,
    val curve: Curve? = null,
    val midpointOf: Line? = null,
    /** A point this one is horizontal with. */
    val levelWith: Point? = null,
    /** A point this one is vertical with. */
    val uprightWith: Point? = null,
    /** [point] is the centre of a circle or arc. */
    val centre: Boolean = false,
    /** On [curve], a circle or arc, where a line from the last point touches it. */
    val tangent: Boolean = false,
    /** On [curve], a line, where a line from the last point meets it square. */
    val perpendicular: Boolean = false,
    val grid: Boolean = false,
    /** A body's edge it caught, brought into the sketch only when clicked; [edgeAt] says where on it. */
    val edge: BodyEdge? = null,
    val edgeAt: SnapKind = SnapKind.None,
) {
    val kind: SnapKind
        get() = when {
            edge != null -> edgeAt
            point != null -> if (centre) SnapKind.Centre else SnapKind.End
            midpointOf != null -> SnapKind.Middle
            tangent -> SnapKind.Tangent
            perpendicular -> SnapKind.Perpendicular
            curve != null -> SnapKind.OnCurve
            levelWith != null && uprightWith != null -> SnapKind.LevelUpright
            levelWith != null -> SnapKind.Level
            uprightWith != null -> SnapKind.Upright
            grid -> SnapKind.Grid
            else -> SnapKind.None
        }
}

/** A dimension being typed: a new one ([make]) or a change to [existing]. Angles are typed in degrees. */
class DimensionEdit(
    val existing: Constraint.Dimension?,
    val make: ((Double) -> Constraint.Dimension)?,
    val initial: Double,
    val isAngle: Boolean,
    val label: String,
    /** For a number that isn't a dimension, such as an offset: does the job, returning null or why it couldn't. */
    val action: ((Double) -> String?)? = null,
    /** Less than 0 means something, as an offset's side does. */
    val signed: Boolean = false,
)

/** A size of a shape just placed, offered as a dimension: its label, its size as drawn, and the dimension for a size. */
class PlacedSize(val label: String, val initial: Double, val make: (Double) -> Constraint.Dimension)

/** A constraint that fits the selection, offered in the Constrain sheet. */
class ConstraintChoice(val label: String, val make: () -> Constraint)

/**
 * Everything about editing one sketch: the tool in hand, what's selected,
 * drawing in progress, and undo. Positions are in the sketch plane's mm; the
 * overlay converts touches and passes a snapping distance in mm.
 */
class SketchEditor(
    val plane: SketchPlane,
    val name: String,
    val sketch: Sketch,
    private val finder: RegionFinder,
    /** The edges of the face it's on, for Project; null for a sketch that isn't on a face. */
    val outline: (() -> com.rm.parrotmetric.sketch.ProjectedOutline?)? = null,
    /** The design's parameters, for dimensions typed with names. */
    private val names: () -> Map<String, Double> = { emptyMap() },
    /** The design's construction points, which Project brings in as fixed points. */
    private val points: () -> List<com.rm.parrotmetric.sketch.Vec3> = { emptyList() },
    /** Asks for a file and calls back with its name and contents, for drawings to add; null where there's no picker. */
    private val pickFile: ((then: (String, ByteArray?) -> Unit) -> Unit)? = null,
    /** Text as outline curves at (0, 0): text, capital height (mm), bold and font. Null where there are no fonts. */
    private val outliner: ((String, Double, Boolean, String) -> List<ProfileCurve>)? = null,
    /** The bodies shown, by label and name, for projecting one by its outline. */
    val bodies: () -> List<Pair<String, String>> = { emptyList() },
    /** A body's outline, by label, flattened onto the sketch. */
    private val bodyOutline: ((String) -> com.rm.parrotmetric.sketch.ProjectedOutline?)? = null,
    /** The fonts text can be in: the built-in ones, then font files the design keeps. */
    val fonts: () -> List<String> = { com.rm.parrotmetric.sketch.builtInFonts },
    /** Keeps a font file with the design, by name. */
    private val keepFont: ((String, ByteArray) -> Unit)? = null,
    /**
     * Body edges to snap to, as Project would find them: the face's edges, and bodies lying on the sketch's plane.
     * Null while they aren't ready yet; asked again on the next snap.
     */
    private val snapEdges: () -> List<com.rm.parrotmetric.sketch.ProjectedOutline>? = { emptyList() },
) {
    /** Goes up whenever anything changes, so the overlay redraws. */
    var version by mutableIntStateOf(0)
        private set
    var tool by mutableStateOf(SketchTool.Line)
        private set
    /** New curves are drawn as construction curves. */
    var construction by mutableStateOf(false)
    val selection = mutableStateListOf<SketchItem>()
    var message by mutableStateOf<String?>(null)
    var editing by mutableStateOf<DimensionEdit?>(null)
        private set

    var regions: List<SketchRegion> = emptyList()
        private set
    var freedom: Sketch.Freedom = sketch.freedom()
        private set

    /** The finger's snapped position while a drawing tool is pressed. */
    var preview by mutableStateOf<Snap?>(null)
        private set
    /** Points placed so far by the drawing tool. */
    val pending = mutableStateListOf<Point>()
    private val placedForPending = mutableListOf<Point>()
    /** The sketch before a snap brought a body's edge in for the shape being drawn, to go back to if the shape is left. */
    private var abandonTo: Sketch.Snapshot? = null

    private val dimensionPicks = mutableListOf<SketchItem>()
    private var dragging: List<Point> = emptyList()
    private var dragFrom: Sketch.Snapshot? = null
    private var dragStart = 0.0 to 0.0
    private var dragged = false

    private val undoStack = mutableStateListOf<Sketch.Snapshot>()
    private val redoStack = mutableStateListOf<Sketch.Snapshot>()
    val canUndo get() = undoStack.isNotEmpty()
    val canRedo get() = redoStack.isNotEmpty()

    /** Where each thing in the selection was clicked, for tools that act where a curve was picked. */
    private val pickedAt = mutableMapOf<SketchItem, Pair<Double, Double>>()

    var waiting by mutableStateOf<SketchEditor.Waiting?>(null)
        private set

    init {
        changed()
    }

    /**
     * Takes up a tool. Things picked first are used where they suit it:
     * Dimension measures them or keeps a point as its first pick, and Trim,
     * Extend and Break act on one curve at once. Otherwise the picks go.
     */
    fun selectTool(t: SketchTool) {
        val picks = selection.toList()
        val at = picks.singleOrNull()?.let { pickedAt[it] }
        pickedAt.clear()
        endDrawing()
        placed = null
        dimensionPicks.clear()
        editing = null
        waiting = null
        if (t != SketchTool.Select) selection.clear()
        tool = t
        version++
        if (picks.isEmpty()) return
        when (t) {
            SketchTool.Dimension -> if (dimensionPicks(picks) != DimensionPicks.None) {
                val k = (picks.singleOrNull() as? SketchItem.K)?.constraint as? Constraint.Dimension
                if (k != null) editing = DimensionEdit(k, null, shownValue(k), k is Constraint.Angle, labelOf(k))
                else {
                    dimensionPicks += picks
                    selection += picks
                    editing = dimensionFor(dimensionPicks)
                }
            }
            SketchTool.Trim, SketchTool.Extend, SketchTool.Break -> editPick(t, sketch, picks, at)?.let { (c, uv) -> tap(SketchItem.C(c), uv.first, uv.second) }
            else -> {}
        }
    }

    /** An action waiting for its last pick: the other line of a corner, the line to mirror across, or a constraint's second item. */
    sealed class Waiting {
        class Repair(val link: com.rm.parrotmetric.sketch.ProjectionLink) : Waiting()
        class Corner(val line: Line, val cut: Boolean) : Waiting()
        class Mirror(val shapes: List<Curve>) : Waiting()
        class Constrain(val labels: List<String>) : Waiting()
    }

    /** What to pick next while an action waits. */
    val waitingPrompt: String?
        get() = when (val w = waiting) {
            null -> null
            is Waiting.Repair -> "Pick the replacement body edge"
            is Waiting.Corner -> "Pick the line it meets at the corner"
            is Waiting.Mirror -> "Pick the line to mirror across"
            is Waiting.Constrain -> "Pick the next item for ${w.labels.joinToString(" or ")}"
        }

    fun cancelWaiting() {
        waiting = null
        version++
    }

    /** A tap while an action waits for its last pick. */
    private fun tapWhileWaiting(w: Waiting, item: SketchItem?) {
        if (item == null) {
            waiting = null
            selection.clear()
            version++
            return
        }
        when (w) {
            is Waiting.Repair -> return
            is Waiting.Corner -> {
                val p = cornerWith(sketch, w.line, item)
                if (p == null) {
                    message = "Pick a line that meets it at a corner"
                    return
                }
                waiting = null
                selection.clear()
                selection += SketchItem.C(w.line)
                if (item is SketchItem.C) selection += item
                startCorners(listOf(p), w.cut)
            }
            is Waiting.Mirror -> {
                val axis = (item as? SketchItem.C)?.curve as? Line
                if (axis == null) {
                    message = "Pick a line to mirror across"
                    return
                }
                waiting = null
                val shapes = w.shapes.filter { it in sketch.curves }
                if (shapes.isEmpty() || axis !in sketch.curves) return
                mirror(shapes, axis)
            }
            is Waiting.Constrain -> {
                val added = item !in selection
                if (added) selection += item
                val fits = constraintChoices().firstOrNull { it.label in w.labels }
                when {
                    fits != null -> {
                        waiting = null
                        apply(fits)
                    }
                    constraintCanWait(w.labels, selection) -> version++
                    else -> {
                        if (added) selection.remove(item)
                        waiting = null
                        message = "That doesn't fit ${w.labels.joinToString(" or ")}"
                        version++
                    }
                }
            }
        }
    }

    /** Whether one of the constraints [labels] could be made by picking more after what's picked. */
    fun canWaitFor(labels: List<String>) = constraintCanWait(labels, selection)

    /** The constraints that aren't made by the selection yet but could be by picking more, each by its name. */
    fun waitableConstraints(): List<String> {
        val fitting = constraintChoices().map { it.label }.toSet()
        return com.rm.parrotmetric.ui.constraintKeys.keys.filter { it !in fitting && canWaitFor(listOf(it)) }
    }

    /** A constraint's key pressed with only part of what it takes picked: the next taps pick the rest. */
    fun waitForConstraint(labels: List<String>) {
        if (!canWaitFor(labels)) return
        waiting = Waiting.Constrain(labels)
        version++
    }

    /** Ends a chain of lines or a half-drawn shape; points it left on their own go. A spline in progress is made. */
    fun endDrawing() {
        typed = null
        if (tool == SketchTool.Spline && pending.size >= 2) {
            sketch.addSpline(pending.toList(), construction, splineShape())
            placedForPending.clear()
        }
        // A shape left half drawn takes back the edges its snaps brought in.
        abandonTo?.let { if (placedForPending.isNotEmpty()) sketch.restore(it) }
        abandonTo = null
        for (p in placedForPending) if (sketch.curves.none { p in it.points() } && sketch.constraints.none { p in it.points() }) sketch.removePoint(p)
        placedForPending.clear()
        pending.clear()
        preview = null
        changed()
    }

    // Touches.

    /** This press placed a shape's first point, so lifting without moving leaves the shape waiting for its next. */
    private var startedShape = false
    /** Where this press snapped, for a line dragged out away from the chain it was continuing. */
    private var pressedAt: Snap? = null

    /**
     * A finger went down. True if the sketch takes the drag (drawing, or
     * moving a point or curve); false leaves the drag free to pan the view.
     *
     * Shapes are dragged out: the press places the first point and lifting
     * places the next, so one drag makes a line, rectangle or circle. Taps
     * work too, one point each.
     */
    fun press(u: Double, v: Double, tol: Double): Boolean {
        dragged = false
        if (waiting is Waiting.Repair) return true
        if (isDrawing()) {
            val s = snap(u, v, tol)
            preview = s
            pressedAt = s
            startedShape = false
            if (pending.isEmpty() && tool != SketchTool.Point && tool != SketchTool.Spline) {
                commit(s)
                startedShape = true
            }
            return true
        }
        if (tool == SketchTool.Text) {
            textEdit = TextEdit(null, u, v)
            return true
        }
        if (tool == SketchTool.Select) {
            dragging = when (val hit = hitTest(u, v, tol)) {
                is SketchItem.P -> if (hit.point === sketch.origin) emptyList() else listOf(hit.point)
                is SketchItem.C -> hit.curve.points()
                // Text moves by its anchor.
                is SketchItem.T -> if (hit.text.anchor === sketch.origin) emptyList() else listOf(hit.text.anchor)
                else -> emptyList()
            }
            dragFrom = sketch.snapshot()
            dragStart = u to v
            return dragging.isNotEmpty()
        }
        return false
    }

    /** What a click at the mouse would take, lit while the mouse is over it; null for nothing. */
    var hovered: SketchItem? = null
        private set

    /**
     * The mouse moved with no button down: the shape being drawn follows it and what's under it is lit. Null when it leaves the sketch.
     * [note] is a dimension's number the overlay found under the mouse, lit in place of what's near it.
     */
    fun hover(u: Double?, v: Double, tol: Double, note: SketchItem? = null) {
        if (u != null) aim = u to v
        val under = if (u == null) null else note ?: hitTest(u, v, tol)
        if (under != hovered) {
            hovered = under
            version++
        }
        preview = when {
            u == null || !isDrawing() -> null
            typed != null -> typedTarget(u, v).let { Snap(it.first, it.second) }
            else -> snap(u, v, tol)
        }
    }

    private var labelFrom: Sketch.Snapshot? = null
    private var labelMoved = false

    /** A dimension's number is pressed, to be dragged to a clearer spot. */
    fun startLabelDrag() {
        labelFrom = sketch.snapshot()
        labelMoved = false
    }

    /** Moves a dimension's number to [offset] (mm from what it measures); the whole drag is one undo step. */
    fun dragLabel(d: Constraint.Dimension, offset: Pair<Double, Double>) {
        val from = labelFrom ?: return
        if (!labelMoved) {
            labelMoved = true
            checkpoint(from)
        }
        d.labelOffset = offset
        version++
    }

    fun endLabelDrag() {
        labelFrom = null
        labelMoved = false
    }

    /** A second finger came down: whatever the first was doing stops. */
    fun cancelPress() {
        if (startedShape) endDrawing()
        startedShape = false
        preview = null
        if (dragged) changed()
        dragging = emptyList()
        dragged = false
    }

    fun move(u: Double, v: Double, tol: Double) {
        if (isDrawing()) {
            aim = u to v
            preview = if (typed != null) typedTarget(u, v).let { Snap(it.first, it.second) } else snap(u, v, tol)
            return
        }
        if (dragging.isEmpty()) return
        val from = dragFrom ?: return
        if (!dragged) {
            dragged = true
            checkpoint(from)
        }
        if (dragging.size == 1) sketch.drag(dragging[0], u, v)
        else sketch.dragAll(dragging, from, u - dragStart.first, v - dragStart.second)
        version++
    }

    /** The finger lifted. [moved] if it went further than a tap. [replace]: a plain mouse click, which takes the selection's place. */
    fun release(u: Double, v: Double, tol: Double, moved: Boolean, replace: Boolean = false) {
        (waiting as? Waiting.Repair)?.let { w ->
            if (moved) return
            val edge = bodyCurveSnap(u, v, tol)?.edge ?: bodyPointSnap(u, v, tol)?.edge
            val before = sketch.snapshot()
            if (edge == null || !SketchOps.repairEdge(sketch, w.link, edge.from, edge.index)) {
                message = "Pick an edge that fits the sketch"
                return
            }
            checkpoint(before)
            selection.clear()
            changed()
            return
        }
        if (isDrawing() && typed != null && pending.isNotEmpty()) {
            // Sizes were typed: the click places the shape at them, towards the pointer.
            aim = u to v
            applyTyped()
            startedShape = false
            pressedAt = null
            return
        }
        if (isDrawing()) {
            val start = pressedAt
            // A line dragged out away from the chain's end starts a new chain where the drag began.
            if (tool == SketchTool.Line && moved && !startedShape && start != null) {
                val end = pending.lastOrNull()
                if (end != null && start.point !== end && hypot(start.u - sketch.x(end), start.v - sketch.y(end)) > tol) {
                    endDrawing()
                    commit(start)
                }
            }
            if (!(startedShape && !moved)) commit(snap(u, v, tol))
            startedShape = false
            pressedAt = null
            preview = null
            return
        }
        if (dragged) {
            dragging = emptyList()
            changed()
            return
        }
        dragging = emptyList()
        if (!moved) tap(hitTest(u, v, tol), u, v, replace)
    }

    /**
     * Something was tapped: from [release], or a dimension or glyph the overlay found on screen.
     * A tap adds to the selection or takes out; with [replace] (a plain mouse click) it takes the selection's place.
     */
    fun tap(item: SketchItem?, u: Double = 0.0, v: Double = 0.0, replace: Boolean = false) {
        waiting?.let { return tapWhileWaiting(it, item) }
        if (tool == SketchTool.Trim || tool == SketchTool.Extend || tool == SketchTool.Break) {
            val c = (item as? SketchItem.C)?.curve ?: return
            checkpoint()
            val why = when {
                tool == SketchTool.Trim -> SketchOps.trim(sketch, c, u, v)
                tool == SketchTool.Break -> SketchOps.breakAt(sketch, c, u, v)
                c is Line -> SketchOps.extend(sketch, c, u, v)
                else -> "Only lines can be extended"
            }
            if (why != null) {
                undoStack.removeLastOrNull()
                message = why
            }
            selection.clear()
            changed()
            return
        }
        if (tool == SketchTool.Dimension) {
            pickForDimension(item)
            return
        }
        if (item is SketchItem.K && item.constraint is Constraint.Dimension && selection.isEmpty()) {
            val d = item.constraint
            editing = DimensionEdit(d, null, shownValue(d), d is Constraint.Angle, labelOf(d))
            return
        }
        // A second click on a curve straight after the first takes the whole outline it's part of.
        val now = kotlin.time.TimeSource.Monotonic.markNow()
        val twice = lastTap?.let { (was, at) -> was == item && at.elapsedNow().inWholeMilliseconds < 450 } == true
        val again = item is SketchItem.C && twice
        lastTap = item?.let { it to now }
        // A second click on text opens it to change.
        if (item is SketchItem.T && twice) {
            lastTap = null
            editText(item.text)
            return
        }
        if (again) {
            for (c in SketchOps.connected(sketch, (item as SketchItem.C).curve)) SketchItem.C(c).let { if (it !in selection) selection += it }
            lastTap = null
            version++
            return
        }
        when {
            item == null -> selection.clear()
            replace -> {
                selection.clear()
                selection += item
            }
            item in selection -> selection.remove(item)
            else -> selection += item
        }
        if (item != null && item in selection) pickedAt[item] = u to v
        pickedAt.keys.retainAll(selection.toSet())
        version++
    }

    /** A right-click at (u, v) with the Select tool: what's under it becomes the selection, unless it's already in it. */
    fun pickForMenu(u: Double, v: Double, tol: Double) {
        if (tool != SketchTool.Select) return
        val item = hitTest(u, v, tol) ?: return
        if (item in selection) return
        selection.clear()
        pickedAt.clear()
        selection += item
        version++
    }

    private var lastTap: Pair<SketchItem, kotlin.time.TimeSource.Monotonic.ValueTimeMark>? = null

    /**
     * Selects what a box dragged with the mouse takes, from corner (u0, v0)
     * to (u1, v1): what's wholly inside, or with [crossing] (dragged from
     * right to left) anything it touches. [add] keeps what was selected.
     */
    fun boxSelect(u0: Double, v0: Double, u1: Double, v1: Double, crossing: Boolean, add: Boolean) {
        val xa = minOf(u0, u1); val xb = maxOf(u0, u1)
        val ya = minOf(v0, v1); val yb = maxOf(v0, v1)
        fun inside(p: Pair<Double, Double>) = p.first in xa..xb && p.second in ya..yb
        fun crosses(a: Pair<Double, Double>, b: Pair<Double, Double>): Boolean {
            // Clipped against the box: some part of the segment is left.
            var t0 = 0.0; var t1 = 1.0
            val dx = b.first - a.first; val dy = b.second - a.second
            for ((pp, q) in listOf(-dx to a.first - xa, dx to xb - a.first, -dy to a.second - ya, dy to yb - a.second)) {
                if (pp == 0.0) { if (q < 0) return false; continue }
                val t = q / pp
                if (pp < 0) t0 = maxOf(t0, t) else t1 = minOf(t1, t)
                if (t0 > t1) return false
            }
            return true
        }
        val curves = sketch.curves.filter { c ->
            val along = SketchOps.samples(sketch, c)
            if (crossing) along.any(::inside) || along.zipWithNext().any { (a, b) -> crosses(a, b) } else along.all(::inside)
        }
        val lone = sketch.points.filter { p -> p !== sketch.origin && sketch.curves.none { p in it.points() } && inside(sketch.x(p) to sketch.y(p)) }
        if (!add) selection.clear()
        for (item in curves.map { SketchItem.C(it) } + lone.map { SketchItem.P(it) }) if (item !in selection) {
            selection += item
            pickedAt.remove(item)
        }
        version++
    }

    private fun isDrawing() = tool in setOf(
        SketchTool.Line, SketchTool.Rectangle, SketchTool.Circle, SketchTool.Arc, SketchTool.Point,
        SketchTool.Spline, SketchTool.Polygon, SketchTool.Slot, SketchTool.Ellipse, SketchTool.Conic,
    )

    /** How many sides the Polygon tool draws. */
    var polygonSides by mutableIntStateOf(6)

    // How each tool draws; changing one drops a half-drawn shape.
    var rectangleStyle by mutableStateOf(RectangleStyle.Corners)
    var circleStyle by mutableStateOf(CircleStyle.Centre)
    var arcStyle by mutableStateOf(ArcStyle.CentreEnds)
    var polygonStyle by mutableStateOf(PolygonStyle.Inside)
    var slotStyle by mutableStateOf(SlotStyle.Centres)
    var splineStyle by mutableStateOf(SplineStyle.Through)
    /** How full new conics are; see Spline.rho. */
    var conicRho by mutableStateOf(0.5)

    private fun splineShape() = if (splineStyle == SplineStyle.Control) Spline.Shape.Control else Spline.Shape.Through


    // Sizes typed while drawing.

    /** Sizes typed for the shape being drawn, one per field; Tab moves between them and Enter places the shape. */
    class TypedSizes(val labels: List<String>, val angle: List<Boolean>) {
        val texts = mutableStateListOf<String>().apply { repeat(labels.size) { add("") } }
        var active by mutableIntStateOf(0)
    }

    var typed by mutableStateOf<TypedSizes?>(null)
        private set
    /** Where the pointer last was on the plane, which way typed sizes go. */
    private var aim: Pair<Double, Double>? = null

    /** The sizes the shape being drawn can take next, as (label, is an angle), or null if none. */
    private fun sizeFields(): List<Pair<String, Boolean>>? {
        if (pending.isEmpty()) return null
        return when (tool) {
            SketchTool.Line -> listOf("Length" to false, "Angle" to true)
            SketchTool.Rectangle -> when {
                rectangleStyle != RectangleStyle.ThreePoints -> listOf("Width" to false, "Height" to false)
                pending.size == 1 -> listOf("Length" to false, "Angle" to true)
                else -> listOf("Width" to false)
            }
            SketchTool.Circle -> if (circleStyle == CircleStyle.ThreePoints) null else listOf("Diameter" to false)
            SketchTool.Polygon -> listOf("Diameter" to false, "Turn" to true)
            SketchTool.Arc -> when (arcStyle) {
                ArcStyle.ThreePoints -> if (pending.size == 1) listOf("Length" to false) else null
                ArcStyle.CentreEnds -> if (pending.size == 1) listOf("Radius" to false) else listOf("Angle" to true)
                ArcStyle.Tangent -> null
            }
            SketchTool.Slot -> when {
                pending.size >= 2 -> listOf("Width" to false)
                slotStyle == SlotStyle.Middle -> null
                else -> listOf("Length" to false)
            }
            else -> null
        }
    }

    /** A key typed while drawing. True if it went into a size: a digit starts one, then anything printable carries on. */
    fun typeKey(c: Char): Boolean {
        val t = typed ?: run {
            if (!com.rm.parrotmetric.ui.startsNumber(c)) return false
            val fields = sizeFields() ?: return false
            TypedSizes(fields.map { it.first }, fields.map { it.second }).also { typed = it }
        }
        t.texts[t.active] = t.texts[t.active] + c
        followAim()
        return true
    }

    /** Backspace while typing a size. False when there's nothing typed. */
    fun typedBackspace(): Boolean {
        val t = typed ?: return false
        val text = t.texts[t.active]
        if (text.isNotEmpty()) t.texts[t.active] = text.dropLast(1)
        if (t.texts.all { it.isEmpty() }) typed = null
        followAim()
        return true
    }

    /** Tab while typing a size: the next one, or with [back] the one before. */
    fun typedNext(back: Boolean): Boolean {
        val t = typed ?: run {
            val fields = sizeFields() ?: return false
            TypedSizes(fields.map { it.first }, fields.map { it.second }).also { typed = it }
            return true
        }
        val n = t.labels.size
        t.active = (t.active + (if (back) n - 1 else 1)) % n
        return true
    }

    /** Drops what's been typed. False if nothing was. */
    fun dropTyped(): Boolean {
        if (typed == null) return false
        typed = null
        followAim()
        return true
    }

    private fun typedValue(i: Int): Double? {
        val text = typed?.texts?.getOrNull(i)?.takeIf { it.isNotBlank() } ?: return null
        return Expression.evaluate(text, names())
    }

    /** Where the next point goes for the pointer at (u, v) with the sizes typed so far. */
    private fun typedTarget(u: Double, v: Double): Pair<Double, Double> {
        if (typed == null || pending.isEmpty()) return u to v
        val p0 = pending.first()
        val x0 = sketch.x(p0); val y0 = sketch.y(p0)
        fun along(cx: Double, cy: Double, r: Double?): Pair<Double, Double> {
            if (r == null) return u to v
            val d = hypot(u - cx, v - cy)
            return if (d < 1e-9) (cx + r) to cy else (cx + (u - cx) / d * r) to (cy + (v - cy) / d * r)
        }
        fun sign(d: Double) = if (d < 0) -1.0 else 1.0
        return when (tool) {
            SketchTool.Line -> {
                val a = pending.last()
                val ax = sketch.x(a); val ay = sketch.y(a)
                val len = typedValue(0) ?: hypot(u - ax, v - ay)
                val angle = typedValue(1)?.let { it * PI / 180 } ?: atan2(v - ay, u - ax)
                (ax + len * cos(angle)) to (ay + len * sin(angle))
            }
            SketchTool.Rectangle -> when {
                rectangleStyle == RectangleStyle.ThreePoints && pending.size == 1 -> {
                    val len = typedValue(0) ?: hypot(u - x0, v - y0)
                    val angle = typedValue(1)?.let { it * PI / 180 } ?: atan2(v - y0, u - x0)
                    (x0 + len * cos(angle)) to (y0 + len * sin(angle))
                }
                rectangleStyle == RectangleStyle.ThreePoints -> {
                    // The far side, the typed width from the first side, on the pointer's side of it.
                    val width = typedValue(0) ?: return u to v
                    val b = pending[1]
                    val dx = sketch.x(b) - x0; val dy = sketch.y(b) - y0
                    val len = hypot(dx, dy).coerceAtLeast(1e-9)
                    val side = sign(dx * (v - y0) - dy * (u - x0))
                    (sketch.x(b) - dy / len * width * side) to (sketch.y(b) + dx / len * width * side)
                }
                else -> {
                    val k = if (rectangleStyle == RectangleStyle.Centre) 0.5 else 1.0
                    val w = typedValue(0)?.let { sign(u - x0) * it * k } ?: (u - x0)
                    val h = typedValue(1)?.let { sign(v - y0) * it * k } ?: (v - y0)
                    (x0 + w) to (y0 + h)
                }
            }
            SketchTool.Circle -> if (circleStyle == CircleStyle.TwoPoints) along(x0, y0, typedValue(0)) else along(x0, y0, typedValue(0)?.let { it / 2 })
            SketchTool.Polygon -> {
                // The turn is where the first corner points, or for a polygon round its circle the first side's middle.
                val r = typedValue(0)?.let { it / 2 } ?: hypot(u - x0, v - y0)
                val a = typedValue(1)?.let { it * PI / 180 } ?: atan2(v - y0, u - x0)
                (x0 + r * cos(a)) to (y0 + r * sin(a))
            }
            SketchTool.Arc -> if (arcStyle == ArcStyle.ThreePoints || pending.size == 1) along(x0, y0, typedValue(0)) else {
                val sweep = typedValue(0) ?: return u to v
                val p1 = pending[1]
                val r = sketch.distance(p0, p1)
                val a = atan2(sketch.y(p1) - y0, sketch.x(p1) - x0) + sweep * PI / 180
                (x0 + r * cos(a)) to (y0 + r * sin(a))
            }
            SketchTool.Slot -> if (pending.size == 1) along(x0, y0, typedValue(0)) else {
                val half = typedValue(0)?.let { it / 2 } ?: return u to v
                val b = pending[1]
                val dx = sketch.x(b) - x0; val dy = sketch.y(b) - y0
                val len = hypot(dx, dy).coerceAtLeast(1e-9)
                val side = sign(dx * (v - y0) - dy * (u - x0))
                (x0 - dy / len * half * side) to (y0 + dx / len * half * side)
            }
            else -> u to v
        }
    }

    /** The pointer's position when there's been none, as with a finger: straight to the right of the last point. */
    private fun aimOrDefault(): Pair<Double, Double> = aim ?: pending.lastOrNull()?.let { (sketch.x(it) + 1.0) to sketch.y(it) } ?: (1.0 to 0.0)

    private fun followAim() {
        if (isDrawing() && pending.isNotEmpty()) aimOrDefault().let { (u, v) -> preview = typedTarget(u, v).let { Snap(it.first, it.second) } }
        version++
    }

    /**
     * Places the next point at the typed sizes, towards the pointer, and holds
     * those sizes with dimensions. False if nothing was typed.
     */
    fun applyTyped(): Boolean {
        val t = typed ?: return false
        val values = t.texts.indices.map { typedValue(it) }
        for (i in t.texts.indices) {
            val v = values[i]
            if (t.texts[i].isNotBlank() && (v == null || (v <= 0 && !t.angle[i]))) {
                message = if (v == null) "That isn't a number" else "It has to be more than 0"
                return true
            }
        }
        val (u, v) = aimOrDefault()
        val target = typedTarget(u, v)
        val before = sketch.curves.size
        val started = pending.toList()
        val drawing = tool
        typed = null
        commit(Snap(target.first, target.second))
        // The typed sizes become its dimensions below, so it isn't offered them again.
        placed = null
        val made = sketch.curves.drop(before)
        fun hold(d: Constraint.Dimension, i: Int) {
            val text = t.texts[i].trim()
            if (Expression.usesNames(text)) d.expression = text
            addQuietly(d)
        }
        when (drawing) {
            SketchTool.Line -> made.filterIsInstance<Line>().firstOrNull()?.let { l ->
                values[0]?.let { hold(Constraint.Length(l, it), 0) }
                values[1]?.let { a ->
                    val m = ((a % 180) + 180) % 180
                    if (m == 0.0) addQuietly(Constraint.Horizontal(l)) else if (m == 90.0) addQuietly(Constraint.Vertical(l))
                    else sketch.curves.filterIsInstance<Line>().lastOrNull { it !== l && (it.b === l.a || it.a === l.a) }?.let { prev ->
                        // Any other angle is held against the line it carries on from.
                        val turn = atan2(
                            (sketch.x(prev.b) - sketch.x(prev.a)) * (sketch.y(l.b) - sketch.y(l.a)) - (sketch.y(prev.b) - sketch.y(prev.a)) * (sketch.x(l.b) - sketch.x(l.a)),
                            (sketch.x(prev.b) - sketch.x(prev.a)) * (sketch.x(l.b) - sketch.x(l.a)) + (sketch.y(prev.b) - sketch.y(prev.a)) * (sketch.y(l.b) - sketch.y(l.a)),
                        )
                        addQuietly(Constraint.Angle(prev, l, turn))
                    }
                }
            }
            SketchTool.Rectangle -> when {
                rectangleStyle != RectangleStyle.ThreePoints -> made.filterIsInstance<Line>().take(4).takeIf { it.size == 4 }?.let { sides ->
                    values[0]?.let { hold(Constraint.Length(sides[0], it), 0) }
                    values[1]?.let { hold(Constraint.Length(sides[1], it), 1) }
                }
                // The first side, as two points so far.
                started.size == 1 -> pending.getOrNull(1)?.let { p -> values[0]?.let { hold(Constraint.Distance(started[0], p, it), 0) } }
                else -> made.filterIsInstance<Line>().getOrNull(1)?.let { side -> values[0]?.let { hold(Constraint.Length(side, it), 0) } }
            }
            SketchTool.Circle -> made.filterIsInstance<Circle>().firstOrNull()?.let { c -> values[0]?.let { hold(Constraint.Radius(c, true, it), 0) } }
            SketchTool.Polygon -> made.filterIsInstance<Circle>().firstOrNull()?.let { c ->
                values[0]?.let { hold(Constraint.Radius(c, true, it), 0) }
                if (values[1] != null) holdTurn(c.centre, made.filterIsInstance<Line>().map { it.a })
            }
            // An overall slot's first two points are only guides, taken away once it's drawn.
            SketchTool.Arc, SketchTool.Slot -> if (started.size == 1 && !(drawing == SketchTool.Slot && slotStyle == SlotStyle.Overall)) {
                // The second point: its distance from the first (a radius, or a length).
                val p = pending.getOrNull(1)
                if (p != null) values[0]?.let { hold(Constraint.Distance(started[0], p, it), 0) }
            } else if (drawing == SketchTool.Slot) {
                made.filterIsInstance<Arc>().firstOrNull()?.let { a -> values[0]?.let { hold(Constraint.Radius(a, false, it / 2), 0) } }
            }
            else -> {}
        }
        // What was just drawn stays in view, so typing a run of lines doesn't walk off the screen.
        resizedPoints = made.flatMap { it.points() }.distinct()
        resized++
        changed()
        followAim()
        return true
    }

    // Sizes of the shape just placed.

    /** Goes up when a shape drawn with typed sizes may have gone out of view; a size or dimension set later leaves the view alone. */
    var resized by mutableIntStateOf(0)
        private set

    /** The points of the shape just drawn with typed sizes, to keep in view. */
    var resizedPoints: List<Point> = emptyList()
        private set

    /** The sizes of the shape just placed, offered until the next touch or tool. */
    var placed by mutableStateOf<List<PlacedSize>?>(null)
        private set

    /** False once a size just drawn has been typed into, so its field keeps the letters. */
    var placedUntouched = true

    /** A placed size field has focus. */
    var placedFocused = false

    /** True when a parameter name starts with [c], so the untouched size field takes it as typing. */
    fun startsName(c: Char): Boolean = names().keys.any { it.startsWith(c, ignoreCase = true) }

    private fun offer(vararg sizes: PlacedSize) {
        placedUntouched = true
        placed = sizes.toList()
    }

    fun dropPlaced() {
        placed = null
    }

    /** Sets the placed shape's sizes from [texts], one per size, as dimensions. False, with a message, if one can't be. */
    fun setPlaced(texts: List<String>): Boolean {
        val sizes = placed ?: return false
        val values = texts.map { Expression.evaluate(it, names()) }
        if (values.any { it == null || it <= 0 }) {
            message = if (values.any { it == null }) "That isn't a number" else "It has to be more than 0"
            return false
        }
        checkpoint()
        for ((i, size) in sizes.withIndex()) {
            val d = size.make(values[i]!!).also { if (Expression.usesNames(texts[i])) it.expression = texts[i].trim() }
            val why = when (sketch.add(d)) {
                Sketch.Added.Yes -> null
                Sketch.Added.AlreadySet -> "That's already set by other constraints"
                Sketch.Added.Conflicts -> "That doesn't fit the other constraints"
            }
            if (why != null) {
                // Back to how it was drawn, still offering its sizes.
                undo()
                placed = sizes
                message = why
                return false
            }
        }
        placed = null
        changed()
        return true
    }

    // Drawing.

    private fun commit(s: Snap) {
        placed = null
        when (tool) {
            SketchTool.Point -> {
                if (s.point != null) return
                checkpoint()
                place(s)
                placedForPending.clear()
                abandonTo = null
            }
            SketchTool.Line -> {
                val start = pending.lastOrNull()
                if (start == null) {
                    checkpoint()
                    pending += placeForPending(s)
                    chainStart = pending.first()
                } else {
                    if (s.point === start || hypot(s.u - sketch.x(start), s.v - sketch.y(start)) < 1e-6) return
                    checkpoint()
                    val p = place(s)
                    val line = sketch.addLine(start, p, construction)
                    offer(PlacedSize("Length", sketch.length(line)) { Constraint.Length(line, it) })
                    if (s.levelWith === start) addQuietly(Constraint.Horizontal(line))
                    else if (s.uprightWith === start) addQuietly(Constraint.Vertical(line))
                    // Ended on a point already there, such as closing a run of typed lines: square stays square.
                    else if (s.point != null) squareUp(line)
                    val on = s.curve ?: s.edge?.let { alreadyProjected(it) }
                    if (s.tangent && on != null) addQuietly(Constraint.TangentJoin(line, on, p))
                    if (s.perpendicular && on is Line) addQuietly(Constraint.Perpendicular(line, on))
                    placedForPending.clear()
                    abandonTo = null
                    // Closing the chain on its first point ends it.
                    if (p === chainStart) { pending.clear(); chainStart = null } else {
                        pending.clear()
                        pending += p
                    }
                }
            }
            SketchTool.Rectangle -> when (rectangleStyle) {
                RectangleStyle.Centre -> {
                    val centre = pending.firstOrNull()
                    if (centre == null) {
                        checkpoint()
                        pending += placeForPending(s)
                    } else {
                        val cx = sketch.x(centre); val cy = sketch.y(centre)
                        if (abs(s.u - cx) < 1e-6 || abs(s.v - cy) < 1e-6) return
                        checkpoint()
                        val p3 = place(s)
                        val p1 = sketch.addPoint(2 * cx - sketch.x(p3), 2 * cy - sketch.y(p3))
                        val p2 = sketch.addPoint(sketch.x(p3), sketch.y(p1))
                        val p4 = sketch.addPoint(sketch.x(p1), sketch.y(p3))
                        val sides = listOf(
                            sketch.addLine(p1, p2, construction), sketch.addLine(p2, p3, construction),
                            sketch.addLine(p3, p4, construction), sketch.addLine(p4, p1, construction),
                        )
                        sides.forEachIndexed { i, l -> addQuietly(if (i % 2 == 0) Constraint.Horizontal(l) else Constraint.Vertical(l)) }
                        offer(
                            PlacedSize("Width", sketch.length(sides[0])) { Constraint.Length(sides[0], it) },
                            PlacedSize("Height", sketch.length(sides[1])) { Constraint.Length(sides[1], it) },
                        )
                        // A construction diagonal keeps the centre in the middle.
                        addQuietly(Constraint.Midpoint(centre, sketch.addLine(p1, p3, construction = true)))
                        finishShape()
                    }
                }
                RectangleStyle.Corners -> {
                    val first = pending.firstOrNull()
                    if (first == null) {
                        checkpoint()
                        pending += placeForPending(s)
                    } else {
                        if (abs(s.u - sketch.x(first)) < 1e-6 || abs(s.v - sketch.y(first)) < 1e-6) return
                        checkpoint()
                        val p3 = place(s)
                        val p2 = sketch.addPoint(sketch.x(p3), sketch.y(first))
                        val p4 = sketch.addPoint(sketch.x(first), sketch.y(p3))
                        val sides = listOf(
                            sketch.addLine(first, p2, construction), sketch.addLine(p2, p3, construction),
                            sketch.addLine(p3, p4, construction), sketch.addLine(p4, first, construction),
                        )
                        sides.forEachIndexed { i, l -> addQuietly(if (i % 2 == 0) Constraint.Horizontal(l) else Constraint.Vertical(l)) }
                        offer(
                            PlacedSize("Width", sketch.length(sides[0])) { Constraint.Length(sides[0], it) },
                            PlacedSize("Height", sketch.length(sides[1])) { Constraint.Length(sides[1], it) },
                        )
                        finishShape()
                    }
                }
                RectangleStyle.ThreePoints -> when (pending.size) {
                    0 -> { checkpoint(); pending += placeForPending(s) }
                    1 -> { if (s.point !== pending[0]) pending += placeForPending(s) }
                    else -> {
                        val a = pending[0]; val b = pending[1]
                        val corners = rectangleFromSide(sketch.x(a), sketch.y(a), sketch.x(b), sketch.y(b), s.u, s.v) ?: return
                        val c = sketch.addPoint(corners[2].first, corners[2].second)
                        val d = sketch.addPoint(corners[3].first, corners[3].second)
                        val sides = listOf(
                            sketch.addLine(a, b, construction), sketch.addLine(b, c, construction),
                            sketch.addLine(c, d, construction), sketch.addLine(d, a, construction),
                        )
                        addQuietly(Constraint.Perpendicular(sides[0], sides[1]))
                        addQuietly(Constraint.Parallel(sides[0], sides[2]))
                        addQuietly(Constraint.Parallel(sides[1], sides[3]))
                        offer(
                            PlacedSize("Length", sketch.length(sides[0])) { Constraint.Length(sides[0], it) },
                            PlacedSize("Width", sketch.length(sides[1])) { Constraint.Length(sides[1], it) },
                        )
                        finishShape()
                    }
                }
            }
            SketchTool.Circle -> when (circleStyle) {
                CircleStyle.Centre -> {
                    val centre = pending.firstOrNull()
                    if (centre == null) {
                        checkpoint()
                        pending += placeForPending(s)
                    } else {
                        val r = hypot(s.u - sketch.x(centre), s.v - sketch.y(centre))
                        if (r < 1e-6) return
                        checkpoint()
                        val c = sketch.addCircle(centre, r, construction)
                        s.point?.let { addQuietly(Constraint.OnCircle(it, c)) }
                        offer(diameterOf(c))
                        finishShape()
                    }
                }
                CircleStyle.TwoPoints -> {
                    val first = pending.firstOrNull()
                    if (first == null) {
                        checkpoint()
                        pending += placeForPending(s)
                    } else {
                        val across = hypot(s.u - sketch.x(first), s.v - sketch.y(first))
                        if (s.point === first || across < 1e-6) return
                        val p = place(s)
                        val centre = sketch.addPoint((sketch.x(first) + sketch.x(p)) / 2, (sketch.y(first) + sketch.y(p)) / 2)
                        val c = sketch.addCircle(centre, across / 2, construction)
                        // The two points are ends of a diameter.
                        addQuietly(Constraint.Midpoint(centre, sketch.addLine(first, p, construction = true)))
                        addQuietly(Constraint.OnCircle(first, c))
                        addQuietly(Constraint.OnCircle(p, c))
                        offer(diameterOf(c))
                        finishShape()
                    }
                }
                CircleStyle.ThreePoints -> when (pending.size) {
                    0 -> { checkpoint(); pending += placeForPending(s) }
                    1 -> { if (s.point !== pending[0]) pending += placeForPending(s) }
                    else -> {
                        val a = pending[0]; val b = pending[1]
                        val c = circleThrough(sketch.x(a), sketch.y(a), sketch.x(b), sketch.y(b), s.u, s.v) ?: return
                        val p = place(s)
                        val centre = sketch.addPoint(c.first, c.second)
                        val circle = sketch.addCircle(centre, hypot(sketch.x(a) - c.first, sketch.y(a) - c.second), construction)
                        for (q in listOf(a, b, p)) addQuietly(Constraint.OnCircle(q, circle))
                        offer(diameterOf(circle))
                        finishShape()
                    }
                }
            }
            SketchTool.Arc -> when (arcStyle) {
                ArcStyle.ThreePoints -> when (pending.size) {
                    0 -> { checkpoint(); pending += placeForPending(s) }
                    1 -> {
                        if (s.point === pending[0]) return
                        checkpoint()
                        pending += placeForPending(s)
                    }
                    else -> {
                        val a = pending[0]
                        val b = pending[1]
                        val c = circleThrough(sketch.x(a), sketch.y(a), sketch.x(b), sketch.y(b), s.u, s.v) ?: return
                        checkpoint()
                        val centre = sketch.addPoint(c.first, c.second)
                        // Arcs run anticlockwise from start to end, so pick the way that passes the third point.
                        val passes = anticlockwiseBetween(c, sketch.x(a), sketch.y(a), s.u, s.v, sketch.x(b), sketch.y(b))
                        offer(radiusOf(if (passes) sketch.addArc(centre, a, b, construction) else sketch.addArc(centre, b, a, construction)))
                        finishShape()
                    }
                }
                ArcStyle.CentreEnds -> when (pending.size) {
                    0 -> { checkpoint(); pending += placeForPending(s) }
                    1 -> {
                        if (s.point === pending[0]) return
                        checkpoint()
                        pending += placeForPending(s)
                    }
                    else -> {
                        val centre = pending[0]
                        val start = pending[1]
                        val r = sketch.distance(centre, start)
                        val a = atan2(s.v - sketch.y(centre), s.u - sketch.x(centre))
                        checkpoint()
                        val end = s.point ?: sketch.addPoint(sketch.x(centre) + r * cos(a), sketch.y(centre) + r * sin(a))
                        if (end === start) return
                        offer(radiusOf(sketch.addArc(centre, start, end, construction)))
                        finishShape()
                    }
                }
                ArcStyle.Tangent -> if (pending.isEmpty()) {
                    val start = s.point
                    if (start == null || tangentAt(start) == null) {
                        message = "Start a tangent arc at the end of a line or arc"
                        return
                    }
                    checkpoint()
                    pending += start
                } else {
                    val start = pending[0]
                    if (s.point === start) return
                    val (dir, from) = tangentAt(start) ?: return
                    val (c, r, left) = tangentArc(sketch.x(start), sketch.y(start), dir.first, dir.second, s.u, s.v) ?: return
                    val end = place(s)
                    val centre = sketch.addPoint(c.first, c.second)
                    val arc = if (left) sketch.addArc(centre, start, end, construction) else sketch.addArc(centre, end, start, construction)
                    addQuietly(Constraint.TangentJoin(from, arc, start))
                    offer(radiusOf(arc))
                    finishShape()
                }
            }
            SketchTool.Spline -> {
                val first = pending.firstOrNull()
                if (first == null) checkpoint()
                if (s.point != null && s.point === pending.lastOrNull()) return
                val p = placeForPending(s)
                // Tapping the first point again closes the loop and finishes it.
                if (p === first && pending.size >= 3) {
                    sketch.addSpline(pending.toList() + p, construction, splineShape())
                    finishShape()
                } else pending += p
            }
            SketchTool.Polygon -> {
                val centre = pending.firstOrNull()
                if (centre == null) {
                    checkpoint()
                    pending += placeForPending(s)
                } else {
                    val r = hypot(s.u - sketch.x(centre), s.v - sketch.y(centre))
                    if (r < 1e-6) return
                    checkpoint()
                    val circle = polygon(centre, r, atan2(s.v - sketch.y(centre), s.u - sketch.x(centre)))
                    offer(diameterOf(circle))
                    finishShape()
                }
            }
            SketchTool.Ellipse -> when (pending.size) {
                0 -> { checkpoint(); pending += placeForPending(s) }
                1 -> { if (s.point !== pending[0]) pending += placeForPending(s) }
                else -> {
                    val c = pending[0]; val a = pending[1]
                    val (mx, my) = ellipseMinor(sketch.x(c), sketch.y(c), sketch.x(a), sketch.y(a), s.u, s.v) ?: return
                    sketch.addSpline(listOf(c, a, sketch.addPoint(mx, my)), construction, Spline.Shape.Ellipse)
                    finishShape()
                }
            }
            SketchTool.Conic -> when (pending.size) {
                0 -> { checkpoint(); pending += placeForPending(s) }
                1 -> { if (s.point !== pending[0]) pending += placeForPending(s) }
                else -> {
                    val shoulder = place(s)
                    sketch.addSpline(listOf(pending[0], shoulder, pending[1]), construction, Spline.Shape.Conic, conicRho)
                    finishShape()
                }
            }
            SketchTool.Slot -> when (pending.size) {
                0 -> { checkpoint(); pending += placeForPending(s) }
                1 -> { if (s.point !== pending[0]) pending += placeForPending(s) }
                else -> {
                    val p1 = pending[0]; val p2 = pending[1]
                    val (a, b, half) = slotCentres(slotStyle, sketch.x(p1), sketch.y(p1), sketch.x(p2), sketch.y(p2), s.u, s.v) ?: return
                    val made = when (slotStyle) {
                        SlotStyle.Centres -> slot(p1, p2, half)
                        SlotStyle.Overall -> {
                            // The ends placed were only to measure from.
                            for (p in placedForPending) if (sketch.constraints.none { p in it.points() }) sketch.removePoint(p)
                            slot(sketch.addPoint(a.first, a.second), sketch.addPoint(b.first, b.second), half)
                        }
                        SlotStyle.Middle -> slot(sketch.addPoint(a.first, a.second), p2, half).also { addQuietly(Constraint.Midpoint(p1, it.first)) }
                    }
                    val (middle, end) = made
                    offer(
                        PlacedSize("Length", sketch.length(middle)) { Constraint.Length(middle, it) },
                        PlacedSize("Width", 2 * sketch.radius(end)) { Constraint.Radius(end, true, it) },
                    )
                    finishShape()
                }
            }
            else -> {}
        }
        changed()
    }

    private fun diameterOf(c: Circle) = PlacedSize("Diameter", 2 * sketch.radius(c)) { Constraint.Radius(c, true, it) }
    private fun radiusOf(c: Circle) = PlacedSize("Radius", sketch.radius(c)) { Constraint.Radius(c, false, it) }
    private fun radiusOf(a: Arc) = PlacedSize("Radius", sketch.radius(a)) { Constraint.Radius(a, false, it) }

    /** A shape is done: the points placed for it stay, and the next starts afresh. */
    private fun finishShape() {
        placedForPending.clear()
        abandonTo = null
        pending.clear()
    }

    /**
     * A regular polygon: its corners on a construction circle, or with
     * [PolygonStyle.Outside] its sides touching it, and its sides equal.
     */
    private fun polygon(centre: Point, r: Double, toward: Double): Circle {
        val n = polygonSides.coerceIn(3, 64)
        val outside = polygonStyle == PolygonStyle.Outside
        val circle = sketch.addCircle(centre, r, construction = true)
        val cornerPoints = polygonCorners(sketch.x(centre), sketch.y(centre), r, toward, n, outside)
        // Outside, the corners are on a bigger circle too, which with equal sides keeps it regular.
        val around = if (outside) sketch.addCircle(centre, r / cos(PI / n), construction = true) else circle
        val corners = cornerPoints.map { (x, y) -> sketch.addPoint(x, y).also { addQuietly(Constraint.OnCircle(it, around)) } }
        val sides = (0 until n).map { i -> sketch.addLine(corners[i], corners[(i + 1) % n], construction) }
        for (i in 1 until n) addQuietly(Constraint.Equal(sides[0], sides[i]))
        if (outside) for (side in sides) addQuietly(Constraint.TangentLine(side, circle))
        return circle
    }

    /**
     * Holds a line that came out straight across or up that way. Closing an
     * outline whose sides all have lengths, the longest side across from it
     * (other than the first) lets its length go, so changing one side's length
     * moves the sides joined to it rather than skewing the last one.
     */
    private fun squareUp(line: Line) {
        val dx = abs(sketch.x(line.b) - sketch.x(line.a)); val dy = abs(sketch.y(line.b) - sketch.y(line.a))
        val across = dy < 1e-6
        if (!across && dx >= 1e-6) return
        val hold = if (across) Constraint.Horizontal(line) else Constraint.Vertical(line)
        if (sketch.add(hold) != Sketch.Added.AlreadySet) return
        val sides = SketchOps.connected(sketch, line).filterIsInstance<Line>().filter { it !== line }
        val first = sides.firstOrNull { it.a === line.b || it.b === line.b }
        // The other way to the closing line: lines held up and down for a line across.
        val crossing = sides.filter { l -> l !== first && sketch.constraints.any { if (across) it is Constraint.Vertical && it.line === l else it is Constraint.Horizontal && it.line === l } }
        val freed = crossing.mapNotNull { l -> sketch.constraints.firstOrNull { it is Constraint.Length && it.line === l } }
            .maxByOrNull { (it as Constraint.Length).value } ?: return
        sketch.remove(freed)
        if (sketch.add(hold) != Sketch.Added.Yes) sketch.add(freed)
    }

    /**
     * Holds a polygon's turn: a corner straight across or up from the centre
     * keeps there, else the first corner keeps its angle to a construction line
     * across from the centre.
     */
    private fun holdTurn(centre: Point, corners: List<Point>) {
        val cx = sketch.x(centre); val cy = sketch.y(centre)
        for (p in corners) {
            val q = atan2(sketch.y(p) - cy, sketch.x(p) - cx) / (PI / 2)
            if (abs(q - kotlin.math.round(q)) < 1e-9) {
                addQuietly(if (kotlin.math.round(q).toInt() % 2 == 0) Constraint.HorizontalPoints(centre, p) else Constraint.VerticalPoints(centre, p))
                return
            }
        }
        val p = corners.firstOrNull() ?: return
        val r = sketch.distance(centre, p)
        val across = sketch.addLine(centre, sketch.addPoint(cx + r, cy), construction = true)
        addQuietly(Constraint.Horizontal(across))
        val spoke = sketch.addLine(centre, p, construction = true)
        addQuietly(Constraint.Angle(across, spoke, atan2(sketch.y(p) - cy, sketch.x(p) - cx)))
    }

    /** A slot round two centres: an arc at each end joined by two straight sides. Returns the construction line between the centres, and an end. */
    private fun slot(a: Point, b: Point, half: Double): Pair<Line, Arc> {
        val ax = sketch.x(a); val ay = sketch.y(a); val bx = sketch.x(b); val by = sketch.y(b)
        val len = hypot(bx - ax, by - ay)
        val nx = -(by - ay) / len * half; val ny = (bx - ax) / len * half
        val a1 = sketch.addPoint(ax + nx, ay + ny); val a2 = sketch.addPoint(ax - nx, ay - ny)
        val b1 = sketch.addPoint(bx + nx, by + ny); val b2 = sketch.addPoint(bx - nx, by - ny)
        val endA = sketch.addArc(a, a1, a2, construction)
        val endB = sketch.addArc(b, b2, b1, construction)
        val side1 = sketch.addLine(a1, b1, construction)
        val side2 = sketch.addLine(a2, b2, construction)
        val middle = sketch.addLine(a, b, construction = true)
        addQuietly(Constraint.TangentJoin(side1, endA, a1))
        addQuietly(Constraint.TangentJoin(side2, endA, a2))
        addQuietly(Constraint.TangentJoin(side1, endB, b1))
        addQuietly(Constraint.TangentJoin(side2, endB, b2))
        addQuietly(Constraint.Equal(endA, endB))
        return middle to endA
    }

    /** Which way a line or arc ending at [p] heads as it leaves p, and which curve it is; for a tangent arc. The newest wins. */
    internal fun tangentAt(p: Point): Pair<Pair<Double, Double>, Curve>? {
        for (c in sketch.curves.toList().asReversed()) {
            if (c is Line && (c.a === p || c.b === p)) {
                val other = if (c.a === p) c.b else c.a
                val dx = sketch.x(p) - sketch.x(other); val dy = sketch.y(p) - sketch.y(other)
                val len = hypot(dx, dy)
                if (len > 1e-9) return (dx / len to dy / len) to c
            }
            if (c is Arc && (c.start === p || c.end === p)) {
                val rx = sketch.x(p) - sketch.x(c.centre); val ry = sketch.y(p) - sketch.y(c.centre)
                val len = hypot(rx, ry)
                if (len < 1e-9) continue
                // Anticlockwise along the arc at p; leaving from its start goes the other way.
                val tx = -ry / len; val ty = rx / len
                return (if (c.end === p) tx to ty else -tx to -ty) to c
            }
        }
        return null
    }

    /** What the tool in hand would draw with its next point at (u, v), to show before it's placed. */
    fun ghosts(u: Double, v: Double): List<Ghost> {
        val p = pending
        if (p.isEmpty()) return emptyList()
        fun x(i: Int) = sketch.x(p[i])
        fun y(i: Int) = sketch.y(p[i])
        val last = p.size - 1
        val toPointer = listOf(Ghost.Seg(x(last), y(last), u, v))
        fun between() = listOf(Ghost.Seg(x(0), y(0), x(1), y(1)))
        fun bow(cx: Double, cy: Double, r: Double, ax: Double, ay: Double, bx: Double, by: Double): Ghost {
            val (a0, a1) = arcAngles(cx, cy, ax, ay, bx, by)
            return Ghost.Bow(cx, cy, r, a0, a1)
        }
        return when (tool) {
            SketchTool.Line -> toPointer
            SketchTool.Rectangle -> when (rectangleStyle) {
                RectangleStyle.Corners -> outline(listOf(x(0) to y(0), u to y(0), u to v, x(0) to v))
                RectangleStyle.Centre -> {
                    val ou = 2 * x(0) - u; val ov = 2 * y(0) - v
                    outline(listOf(u to v, ou to v, ou to ov, u to ov))
                }
                RectangleStyle.ThreePoints -> if (p.size == 1) toPointer
                else rectangleFromSide(x(0), y(0), x(1), y(1), u, v)?.let(::outline) ?: between()
            }
            SketchTool.Circle -> when (circleStyle) {
                CircleStyle.Centre -> listOf(Ghost.Ring(x(0), y(0), hypot(u - x(0), v - y(0))))
                CircleStyle.TwoPoints -> listOf(Ghost.Ring((x(0) + u) / 2, (y(0) + v) / 2, hypot(u - x(0), v - y(0)) / 2))
                CircleStyle.ThreePoints -> if (p.size == 1) toPointer
                else circleThrough(x(0), y(0), x(1), y(1), u, v)?.let { c -> listOf(Ghost.Ring(c.first, c.second, hypot(x(0) - c.first, y(0) - c.second))) } ?: between()
            }
            SketchTool.Arc -> when (arcStyle) {
                ArcStyle.CentreEnds -> if (p.size == 1) listOf(Ghost.Ring(x(0), y(0), hypot(u - x(0), v - y(0)), faint = true)) else {
                    val r = hypot(x(1) - x(0), y(1) - y(0))
                    val a = atan2(v - y(0), u - x(0))
                    listOf(bow(x(0), y(0), r, x(1), y(1), x(0) + r * cos(a), y(0) + r * sin(a)))
                }
                ArcStyle.ThreePoints -> if (p.size == 1) toPointer else circleThrough(x(0), y(0), x(1), y(1), u, v)?.let { c ->
                    val r = hypot(x(0) - c.first, y(0) - c.second)
                    if (anticlockwiseBetween(c, x(0), y(0), u, v, x(1), y(1))) listOf(bow(c.first, c.second, r, x(0), y(0), x(1), y(1)))
                    else listOf(bow(c.first, c.second, r, x(1), y(1), x(0), y(0)))
                } ?: between()
                ArcStyle.Tangent -> {
                    val arc = tangentAt(p[0])?.let { (d, _) -> tangentArc(x(0), y(0), d.first, d.second, u, v) }
                    if (arc == null) toPointer else {
                        val (c, r, left) = arc
                        listOf(if (left) bow(c.first, c.second, r, x(0), y(0), u, v) else bow(c.first, c.second, r, u, v, x(0), y(0)))
                    }
                }
            }
            SketchTool.Polygon -> {
                val r = hypot(u - x(0), v - y(0))
                outline(polygonCorners(x(0), y(0), r, atan2(v - y(0), u - x(0)), polygonSides.coerceIn(3, 64), polygonStyle == PolygonStyle.Outside)) +
                    Ghost.Ring(x(0), y(0), r, faint = true)
            }
            SketchTool.Ellipse -> if (p.size == 1) toPointer
            else ellipseMinor(x(0), y(0), x(1), y(1), u, v)?.let { (mx, my) ->
                listOf(Ghost.Path(ellipsePoints(x(0), y(0), x(1) - x(0), y(1) - y(0), mx - x(0), my - y(0))))
            } ?: between()
            SketchTool.Conic -> if (p.size == 1) toPointer
            else listOf(Ghost.Path(conicPoints(x(0) to y(0), u to v, x(1) to y(1), conicRho)), Ghost.Seg(x(0), y(0), u, v), Ghost.Seg(u, v, x(1), y(1)))
            SketchTool.Slot -> if (p.size == 1) toPointer
            else slotCentres(slotStyle, x(0), y(0), x(1), y(1), u, v)?.let { (a, b, half) -> slotGhost(a, b, half) } ?: (between() + Ghost.Seg(x(1), y(1), u, v))
            else -> emptyList()
        }
    }

    /** Where the chain of lines being drawn began. */
    private var chainStart: Point? = null

    private fun placeForPending(s: Snap): Point {
        if (s.edge != null && abandonTo == null) abandonTo = sketch.snapshot()
        val p = place(s)
        if (s.point == null) placedForPending += p
        return p
    }

    /** A point where the snap says, held there by what it snapped to. */
    private fun place(s: Snap): Point {
        s.point?.let { return it }
        s.edge?.let { return placeOnEdge(s, it) }
        val p = sketch.addPoint(s.u, s.v)
        // No constraint holds a point on a spline; OnCircle would pin it to the spline's first point.
        s.curve?.let { if (it !is Spline) addQuietly(if (it is Line) Constraint.OnLine(p, it) else Constraint.OnCircle(p, it)) }
        s.midpointOf?.let { addQuietly(Constraint.Midpoint(p, it)) }
        // A line drawn level or upright with its own start gets Horizontal or Vertical on the line instead.
        val start = if (tool == SketchTool.Line) pending.lastOrNull() else null
        s.levelWith?.let { if (it !== start) addQuietly(Constraint.HorizontalPoints(p, it)) }
        s.uprightWith?.let { if (it !== start) addQuietly(Constraint.VerticalPoints(p, it)) }
        return p
    }

    /** Brings [e] into the sketch, unless it's there already, and gives the point on it where [s] is. */
    private fun placeOnEdge(s: Snap, e: BodyEdge): Point {
        val curve = alreadyProjected(e) ?: run {
            val before = sketch.curves.toSet()
            sketch.links += SketchOps.project(sketch, e.from.curves, e.from.section, e.from.bodies, e.from.middle, pick = e.index)
            sketch.curves.firstOrNull { it !in before }
        } ?: return sketch.addPoint(s.u, s.v)
        return when (s.edgeAt) {
            SnapKind.End, SnapKind.Centre ->
                curve.points().minBy { hypot(sketch.x(it) - s.u, sketch.y(it) - s.v) }
            SnapKind.Middle -> sketch.addPoint(s.u, s.v).also { addQuietly(Constraint.Midpoint(it, curve as Line)) }
            // No constraint holds a point on a spline, so one snapped along it is left free.
            else -> sketch.addPoint(s.u, s.v).also { if (curve !is Spline) addQuietly(if (curve is Line) Constraint.OnLine(it, curve) else Constraint.OnCircle(it, curve)) }
        }
    }

    /** A fixed curve already in the sketch where [e] is, as Project or an earlier snap left it. */
    private fun alreadyProjected(e: BodyEdge): Curve? {
        val c = e.curve
        fun at(p: Point, u: Double, v: Double) = hypot(sketch.x(p) - u, sketch.y(p) - v) < 1e-6
        val fixed = sketch.constraints.filterIsInstance<Constraint.Fixed>().map { it.p }.toSet()
        return sketch.curves.firstOrNull { k ->
            k.points().all { it in fixed } && when (k) {
                is Line -> c.kind == ProfileCurve.Kind.Line &&
                    (at(k.a, c.x1, c.y1) && at(k.b, c.x2, c.y2) || at(k.a, c.x2, c.y2) && at(k.b, c.x1, c.y1))
                is Circle -> c.kind == ProfileCurve.Kind.Circle && at(k.centre, c.x1, c.y1) && abs(sketch.radius(k) - c.r) < 1e-6
                is Arc -> c.kind == ProfileCurve.Kind.Arc && at(k.centre, c.x1, c.y1) &&
                    at(k.start, c.x1 + c.r * cos(c.a0), c.y1 + c.r * sin(c.a0)) && at(k.end, c.x1 + c.r * cos(c.a1), c.y1 + c.r * sin(c.a1))
                is Spline -> isProjectedSpline(k, c)
            }
        }
    }

    /** A Bezier piece's point at t. */
    private fun bezierAt(c: ProfileCurve, t: Double): Pair<Double, Double> {
        val w = 1 - t
        return (w * w * w * c.x1 + 3 * w * w * t * c.cx1 + 3 * w * t * t * c.cx2 + t * t * t * c.x2) to
            (w * w * w * c.y1 + 3 * w * w * t * c.cy1 + 3 * w * t * t * c.cy2 + t * t * t * c.y2)
    }

    /** The four points along a Bezier piece that Project makes a spline through. */
    /** Is [k] the spline a projection of the Bezier piece [c] makes: 4 through-points at its samples, either order. */
    private fun isProjectedSpline(k: Spline, c: ProfileCurve): Boolean =
        c.kind == ProfileCurve.Kind.Bezier && isThroughPlaces(k, bezierThrough(c))

    /** Does [k] go through exactly the 4 places [w], in either order. */
    private fun isThroughPlaces(k: Spline, w: List<Pair<Double, Double>>): Boolean {
        if (k.through.size != 4 || w.size != 4) return false
        fun at(p: Point, q: Pair<Double, Double>) = hypot(sketch.x(p) - q.first, sketch.y(p) - q.second) < 1e-6
        return (0..3).all { at(k.through[it], w[it]) } || (0..3).all { at(k.through[it], w[3 - it]) }
    }

    private fun bezierThrough(c: ProfileCurve) = (0..3).map { bezierAt(c, it / 3.0) }

    /** The point on a Bezier piece nearest (u, v): the best of a fine sampling, then narrowed in on. */
    private fun nearestOnBezier(c: ProfileCurve, u: Double, v: Double): Pair<Double, Double> {
        fun d(t: Double) = bezierAt(c, t).let { hypot(it.first - u, it.second - v) }
        val n = 64
        var best = (0..n).minBy { d(it / n.toDouble()) } / n.toDouble()
        var step = 1.0 / n
        repeat(30) {
            for (t in listOf(best - step, best + step)) if (t in 0.0..1.0 && d(t) < d(best)) best = t
            step /= 2
        }
        return bezierAt(c, best)
    }

    private var gotBodyEdges: List<BodyEdge>? = null

    /**
     * The body edges to snap to, kept once got; bodies don't change while a sketch is open.
     * Empty while [snapEdges] has none ready.
     */
    private val bodyEdges: List<BodyEdge>
        get() = gotBodyEdges ?: try {
            snapEdges()?.flatMap { o -> o.curves.withIndex().map { BodyEdge(it.value, o, it.index) } }
        } catch (e: RuntimeException) {
            emptyList()
        }?.also { gotBodyEdges = it } ?: emptyList()

    /** A body edge's end, middle or centre within tol of (u, v), or null. */
    private fun bodyPointSnap(u: Double, v: Double, tol: Double): Snap? {
        var best: Snap? = null
        var bestD = tol
        fun consider(x: Double, y: Double, e: BodyEdge, kind: SnapKind) {
            val d = hypot(x - u, y - v)
            if (d < bestD) { bestD = d; best = Snap(x, y, edge = e, edgeAt = kind) }
        }
        for (e in bodyEdges) {
            val c = e.curve
            when (c.kind) {
                ProfileCurve.Kind.Line -> {
                    consider(c.x1, c.y1, e, SnapKind.End)
                    consider(c.x2, c.y2, e, SnapKind.End)
                    consider((c.x1 + c.x2) / 2, (c.y1 + c.y2) / 2, e, SnapKind.Middle)
                }
                ProfileCurve.Kind.Circle -> consider(c.x1, c.y1, e, SnapKind.Centre)
                ProfileCurve.Kind.Arc -> {
                    consider(c.x1 + c.r * cos(c.a0), c.y1 + c.r * sin(c.a0), e, SnapKind.End)
                    consider(c.x1 + c.r * cos(c.a1), c.y1 + c.r * sin(c.a1), e, SnapKind.End)
                    consider(c.x1, c.y1, e, SnapKind.Centre)
                }
                ProfileCurve.Kind.Bezier -> {
                    consider(c.x1, c.y1, e, SnapKind.End)
                    consider(c.x2, c.y2, e, SnapKind.End)
                }
            }
        }
        return best
    }

    /** The nearest point on a body edge within tol of (u, v), or null. */
    private fun bodyCurveSnap(u: Double, v: Double, tol: Double): Snap? {
        var best: Snap? = null
        var bestD = tol
        for (e in bodyEdges) {
            val c = e.curve
            val q = when (c.kind) {
                ProfileCurve.Kind.Line -> {
                    val t = footOnLine(u, v, c.x1, c.y1, c.x2, c.y2)
                    if (t < 0 || t > 1) null else c.x1 + t * (c.x2 - c.x1) to c.y1 + t * (c.y2 - c.y1)
                }
                ProfileCurve.Kind.Circle -> onCircle(c.x1, c.y1, c.r, u, v)
                ProfileCurve.Kind.Arc -> {
                    var t = atan2(v - c.y1, u - c.x1) - c.a0
                    var span = c.a1 - c.a0
                    while (t < 0) t += 2 * PI
                    while (span <= 0) span += 2 * PI
                    if (t > span) null else onCircle(c.x1, c.y1, c.r, u, v)
                }
                ProfileCurve.Kind.Bezier -> nearestOnBezier(c, u, v)
            } ?: continue
            val d = hypot(q.first - u, q.second - v)
            if (d < bestD) { bestD = d; best = Snap(q.first, q.second, edge = e, edgeAt = SnapKind.OnCurve) }
        }
        return best
    }

    private fun addQuietly(c: Constraint) {
        sketch.add(c)
    }

    /** Grid spacing in mm for snapping, set from the view's zoom; 0 turns the grid snap off. */
    var gridStep = 0.0

    /** False for a touch, which snaps to the origin's axes and the last point's angle but not the grid or other points' lines. */
    var mouse = true

    private val tangentTmp = DoubleArray(4)

    /**
     * Snaps a touch to what's near it, within tol mm. In order: points, line
     * middles, body edges' ends, middles and centres, tangent and square to a
     * curve from the last point, on a curve, on a body edge, level or upright
     * with a point, then the grid. One pass over the sketch for each.
     */
    fun snap(u: Double, v: Double, tol: Double): Snap {
        val lineTool = tool == SketchTool.Line
        val last = pending.lastOrNull()

        var near: Point? = null
        var nearD = tol
        for (p in sketch.points) {
            if (!lineTool && pending.contains(p)) continue
            val d = hypot(sketch.x(p) - u, sketch.y(p) - v)
            if (d < nearD) { nearD = d; near = p }
        }
        if (near != null) {
            var centre = false
            for (c in sketch.curves) if ((c is Circle && c.centre === near) || (c is Arc && c.centre === near)) { centre = true; break }
            return Snap(sketch.x(near), sketch.y(near), point = near, centre = centre)
        }

        for (c in sketch.curves) {
            if (c !is Line) continue
            val mx = (sketch.x(c.a) + sketch.x(c.b)) / 2
            val my = (sketch.y(c.a) + sketch.y(c.b)) / 2
            if (hypot(mx - u, my - v) < tol) return Snap(mx, my, midpointOf = c)
        }
        bodyPointSnap(u, v, tol)?.let { return it }

        var onCurve: Curve? = null
        var cu = 0.0; var cv = 0.0
        var curveD = tol
        for (c in sketch.curves) {
            val q = nearestOn(c, u, v) ?: continue
            val d = hypot(q.first - u, q.second - v)
            if (d < curveD) { curveD = d; onCurve = c; cu = q.first; cv = q.second }
        }
        if (lineTool && last != null) {
            val lx = sketch.x(last); val ly = sketch.y(last)
            var best: Curve? = null
            var bu = 0.0; var bv = 0.0
            var bestD = tol
            for (c in sketch.curves) {
                when (c) {
                    is Circle, is Arc -> {
                        val centre = if (c is Circle) c.centre else (c as Arc).centre
                        val r = if (c is Circle) sketch.radius(c) else sketch.radius(c as Arc)
                        val cx = sketch.x(centre); val cy = sketch.y(centre)
                        if (!tangentPoints(lx, ly, cx, cy, r, tangentTmp)) continue
                        for (i in 0..2 step 2) {
                            val tx = tangentTmp[i]; val ty = tangentTmp[i + 1]
                            val d = hypot(tx - u, ty - v)
                            if (d < bestD && (c !is Arc || onArc(c, atan2(ty - cy, tx - cx)))) { bestD = d; best = c; bu = tx; bv = ty }
                        }
                    }
                    is Line -> {
                        if (c.a === last || c.b === last) continue
                        val ax = sketch.x(c.a); val ay = sketch.y(c.a); val bx = sketch.x(c.b); val by = sketch.y(c.b)
                        val t = footOnLine(lx, ly, ax, ay, bx, by)
                        if (t <= 0.0 || t >= 1.0) continue
                        val fx = ax + t * (bx - ax); val fy = ay + t * (by - ay)
                        if (hypot(fx - lx, fy - ly) < 1e-6) continue
                        val d = hypot(fx - u, fy - v)
                        if (d < bestD) { bestD = d; best = c; bu = fx; bv = fy }
                    }
                    else -> {}
                }
            }
            // Body edges too: a circle or arc's tangent point, a line's square foot. Brought in when clicked.
            var bestEdge: BodyEdge? = null
            for (e in bodyEdges) {
                val c = e.curve
                when (c.kind) {
                    ProfileCurve.Kind.Circle, ProfileCurve.Kind.Arc -> {
                        if (!tangentPoints(lx, ly, c.x1, c.y1, c.r, tangentTmp)) continue
                        var span = c.a1 - c.a0
                        while (span <= 0) span += 2 * PI
                        for (i in 0..2 step 2) {
                            val tx = tangentTmp[i]; val ty = tangentTmp[i + 1]
                            val d = hypot(tx - u, ty - v)
                            if (d >= bestD) continue
                            var t = atan2(ty - c.y1, tx - c.x1) - c.a0
                            while (t < 0) t += 2 * PI
                            if (c.kind == ProfileCurve.Kind.Arc && t > span) continue
                            bestD = d; best = null; bestEdge = e; bu = tx; bv = ty
                        }
                    }
                    ProfileCurve.Kind.Line -> {
                        val t = footOnLine(lx, ly, c.x1, c.y1, c.x2, c.y2)
                        if (t <= 0.0 || t >= 1.0) continue
                        val fx = c.x1 + t * (c.x2 - c.x1); val fy = c.y1 + t * (c.y2 - c.y1)
                        if (hypot(fx - lx, fy - ly) < 1e-6) continue
                        val d = hypot(fx - u, fy - v)
                        if (d < bestD) { bestD = d; best = null; bestEdge = e; bu = fx; bv = fy }
                    }
                    ProfileCurve.Kind.Bezier -> {}
                }
            }
            // A different curve under the pointer, nearer than the tangent or square point, wins.
            if (bestEdge != null && (onCurve == null || curveD >= bestD)) {
                val square = bestEdge.curve.kind == ProfileCurve.Kind.Line
                return Snap(bu, bv, edge = bestEdge, edgeAt = if (square) SnapKind.Perpendicular else SnapKind.Tangent, tangent = !square, perpendicular = square)
            }
            if (best != null && (onCurve == null || onCurve === best || curveD >= bestD)) return Snap(bu, bv, curve = best, tangent = best !is Line, perpendicular = best is Line)
        }

        if (onCurve != null) return Snap(cu, cv, curve = onCurve)
        bodyCurveSnap(u, v, tol)?.let { return it }

        var level: Point? = null
        var upright: Point? = null
        if (mouse) {
            // Level or upright with a point. The origin and the last point reach as far as a touch does, others half that.
            var levelD = Double.MAX_VALUE
            var uprightD = Double.MAX_VALUE
            for (p in sketch.points) {
                if (!lineTool && pending.contains(p)) continue
                val reach = if (p === last || p === sketch.origin) tol else tol / 2
                val dv = abs(v - sketch.y(p))
                if (dv < reach && dv < levelD) { levelD = dv; level = p }
                val du = abs(u - sketch.x(p))
                if (du < reach && du < uprightD) { uprightD = du; upright = p }
            }
        } else {
            // A touch lines up with the origin only.
            val o = sketch.origin
            if (abs(v - sketch.y(o)) < tol) level = o else if (abs(u - sketch.x(o)) < tol) upright = o
        }
        if (level == null && upright == null && last != null && lineTool) {
            val angle = abs(atan2(v - sketch.y(last), u - sketch.x(last)))
            val off = 4 * PI / 180
            if (angle < off || angle > PI - off) level = last
            else if (abs(angle - PI / 2) < off) upright = last
        }
        if (level != null || upright != null) {
            return Snap(
                upright?.let { sketch.x(it) } ?: u, level?.let { sketch.y(it) } ?: v,
                levelWith = level, uprightWith = upright,
            )
        }

        if (mouse && gridStep > 0.0) {
            val gu = onGrid(u, gridStep); val gv = onGrid(v, gridStep)
            val reach = minOf(tol, gridStep * 0.3)
            if (abs(gu - u) < reach && abs(gv - v) < reach) return Snap(gu, gv, grid = true)
        }
        return Snap(u, v)
    }

    /** The point on a curve nearest (u, v), or null if it's off the end of a line or arc. */
    private fun nearestOn(c: Curve, u: Double, v: Double): Pair<Double, Double>? = when (c) {
        is Line -> {
            val ax = sketch.x(c.a); val ay = sketch.y(c.a)
            val dx = sketch.x(c.b) - ax; val dy = sketch.y(c.b) - ay
            val len2 = dx * dx + dy * dy
            val t = if (len2 == 0.0) 0.0 else ((u - ax) * dx + (v - ay) * dy) / len2
            if (t < 0 || t > 1) null else ax + t * dx to ay + t * dy
        }
        is Circle -> onCircle(sketch.x(c.centre), sketch.y(c.centre), sketch.radius(c), u, v)
        is Spline -> sketch.sampleSpline(c).minByOrNull { hypot(it.first - u, it.second - v) }
        is Arc -> {
            val cx = sketch.x(c.centre); val cy = sketch.y(c.centre)
            if (onArc(c, atan2(v - cy, u - cx))) onCircle(cx, cy, sketch.radius(c), u, v) else null
        }
    }

    private fun onCircle(cx: Double, cy: Double, r: Double, u: Double, v: Double): Pair<Double, Double> {
        val a = atan2(v - cy, u - cx)
        return cx + r * cos(a) to cy + r * sin(a)
    }

    private fun onArc(arc: Arc, angle: Double): Boolean {
        val cx = sketch.x(arc.centre); val cy = sketch.y(arc.centre)
        val a0 = atan2(sketch.y(arc.start) - cy, sketch.x(arc.start) - cx)
        var span = atan2(sketch.y(arc.end) - cy, sketch.x(arc.end) - cx) - a0
        while (span <= 0) span += 2 * PI
        var t = angle - a0
        while (t < 0) t += 2 * PI
        return t <= span
    }

    /** What's under (u, v) within tol: points before curves. */
    fun hitTest(u: Double, v: Double, tol: Double): SketchItem? {
        val point = sketch.points.map { it to hypot(sketch.x(it) - u, sketch.y(it) - v) }.minByOrNull { it.second }?.takeIf { it.second < tol }
        val curve = sketch.curves.mapNotNull { c -> nearestOn(c, u, v)?.let { c to hypot(it.first - u, it.second - v) } }
            .minByOrNull { it.second }
            ?.takeIf { it.second < tol }
        // A point wins when it's about as near as the curve, so ends are easy to take; on a small
        // circle's rim, well away from its centre, the circle wins.
        if (point != null && (curve == null || point.second <= curve.second + tol * 0.4)) return SketchItem.P(point.first)
        curve?.let { return SketchItem.C(it.first) }
        // Text anywhere in the box round it.
        return sketch.texts.lastOrNull { t ->
            val o = sketch.placedOutline(t)
            o.isNotEmpty() && u >= o.minOf { minOf(it.x1, it.x2) } - tol && u <= o.maxOf { maxOf(it.x1, it.x2) } + tol &&
                v >= o.minOf { minOf(it.y1, it.y2) } - tol && v <= o.maxOf { maxOf(it.y1, it.y2) } + tol
        }?.let { SketchItem.T(it) }
    }

    // Text.

    /** Whether text can be set here. */
    val canWriteText get() = outliner != null

    /** Types a key into the open sheet's field, after a click away from it took the keys. */
    var fieldKey: ((Char) -> Unit)? = null

    /** Text being typed, with its sheet open. */
    var textEdit by mutableStateOf<TextEdit?>(null)
        private set

    /** Opens the text sheet for a text in the sketch. */
    fun editText(t: com.rm.parrotmetric.sketch.SketchText) {
        textEdit = TextEdit(t, sketch.x(t.anchor), sketch.y(t.anchor))
    }

    fun cancelText() {
        textEdit = null
        version++
    }

    /** Sets the text being typed. False, with a message, if it can't be. */
    /** Asks for a font file and keeps it with the design, calling back with its name; null where there's no picker. */
    val pickFont: ((then: (String) -> Unit) -> Unit)? = if (pickFile == null || keepFont == null) null else { then ->
        pickFile.invoke { file, bytes ->
            val name = file.substringBeforeLast('.')
            when {
                bytes == null -> message = "Couldn't read the file"
                !file.lowercase().let { it.endsWith(".ttf") || it.endsWith(".otf") } -> message = "Pick a .ttf or .otf font file"
                else -> {
                    keepFont.invoke(name, bytes)
                    then(name)
                }
            }
        }
    }

    /**
     * Turns text into the lines and curves of its letters, as if they'd been
     * drawn, so they can be changed one by one. The text goes.
     */
    fun explodeText(t: com.rm.parrotmetric.sketch.SketchText) {
        val outline = sketch.placedOutline(t)
        if (outline.isEmpty()) return
        checkpoint()
        // Ends that meet are one point, so each letter's outlines close.
        val points = HashMap<Pair<Long, Long>, Point>()
        fun at(x: Double, y: Double): Point = points.getOrPut(kotlin.math.round(x * 1e5).toLong() to kotlin.math.round(y * 1e5).toLong()) { sketch.addPoint(x, y) }
        for (c in outline) when (c.kind) {
            ProfileCurve.Kind.Line -> sketch.addLine(at(c.x1, c.y1), at(c.x2, c.y2))
            ProfileCurve.Kind.Bezier -> sketch.addSpline(
                listOf(at(c.x1, c.y1), sketch.addPoint(c.cx1, c.cy1), sketch.addPoint(c.cx2, c.cy2), at(c.x2, c.y2)),
                shape = com.rm.parrotmetric.sketch.Spline.Shape.Bezier,
            )
            else -> {}
        }
        sketch.removeText(t)
        // Its anchor goes too unless something else uses it.
        if (t.anchor !== sketch.origin && sketch.curves.none { t.anchor in it.points() } && sketch.texts.none { it.anchor === t.anchor }) sketch.removePoint(t.anchor)
        selection.clear()
        changed()
    }

    fun commitText(text: String, height: Double, bold: Boolean, degrees: Double, align: com.rm.parrotmetric.sketch.TextAlign, font: String = com.rm.parrotmetric.sketch.builtInFonts.first()): Boolean {
        val edit = textEdit ?: return false
        val make = outliner ?: return false
        if (text.isBlank()) { message = "Type some text"; return false }
        if (height <= 0) { message = "The text has to be taller than 0"; return false }
        val outline = try { com.rm.parrotmetric.sketch.alignOutline(make(text, height, bold, font), align) } catch (e: RuntimeException) { message = e.message; return false }
        checkpoint()
        val angle = degrees * PI / 180
        val old = edit.existing
        if (old != null) sketch.replaceText(com.rm.parrotmetric.sketch.SketchText(old.id, old.anchor, text, height, bold, angle, outline, align, font))
        else {
            val anchor = sketch.addPoint(edit.u, edit.v)
            sketch.addText(anchor, text, height, bold, angle, outline, align, font)
        }
        textEdit = null
        selection.clear()
        changed()
        return true
    }

    // Dimensions.

    private fun pickForDimension(item: SketchItem?) {
        if (item is SketchItem.K) {
            val d = item.constraint as? Constraint.Dimension ?: return
            editing = DimensionEdit(d, null, shownValue(d), d is Constraint.Angle, labelOf(d))
            return
        }
        if (item == null) {
            dimensionPicks.clear()
            selection.clear()
            editing = null
            version++
            return
        }
        if (dimensionPicks.size >= 2) dimensionPicks.clear()
        dimensionPicks += item
        selection.clear()
        selection += dimensionPicks
        editing = dimensionFor(dimensionPicks)
        version++
    }

    private fun dimensionFor(picks: List<SketchItem>): DimensionEdit? {
        val points = picks.filterIsInstance<SketchItem.P>().map { it.point }
        val curves = picks.filterIsInstance<SketchItem.C>().map { it.curve }
        if (picks.size == 1 && curves.size == 1) {
            return when (val c = curves[0]) {
                is Line -> DimensionEdit(null, { Constraint.Length(c, it) }, sketch.length(c), false, "Length")
                is Circle -> DimensionEdit(null, { Constraint.Radius(c, true, it) }, 2 * sketch.radius(c), false, "Diameter")
                is Arc -> DimensionEdit(null, { Constraint.Radius(c, false, it) }, sketch.radius(c), false, "Radius")
                is Spline -> null
            }
        }
        if (points.size == 2) return DimensionEdit(null, { Constraint.Distance(points[0], points[1], it) }, sketch.distance(points[0], points[1]), false, "Distance")
        if (points.size == 1 && curves.size == 1 && curves[0] is Line) {
            val l = curves[0] as Line
            val d = abs(signedDistance(points[0], l))
            return DimensionEdit(null, { Constraint.PointLineDistance(points[0], l, it) }, d, false, "Distance")
        }
        if (curves.size == 2 && curves.all { it is Line }) {
            val (l1, l2) = curves.map { it as Line }
            var a = sketch.angle(l2) - sketch.angle(l1)
            while (a <= -PI) a += 2 * PI
            while (a > PI) a -= 2 * PI
            if (abs(sin(a)) < 1e-6) {
                // Parallel: the gap between them.
                val d = abs(signedDistance(l2.a, l1))
                return DimensionEdit(null, { Constraint.PointLineDistance(l2.a, l1, it) }, d, false, "Distance")
            }
            // The smaller angle between them, measured the way they turn.
            val sign = if (a >= 0) 1 else -1
            return DimensionEdit(null, { Constraint.Angle(l1, l2, sign * it) }, abs(a) * 180 / PI, true, "Angle")
        }
        return null
    }

    private fun signedDistance(p: Point, l: Line): Double {
        val dx = sketch.x(l.b) - sketch.x(l.a); val dy = sketch.y(l.b) - sketch.y(l.a)
        return (dx * (sketch.y(p) - sketch.y(l.a)) - dy * (sketch.x(p) - sketch.x(l.a))) / hypot(dx, dy).coerceAtLeast(1e-12)
    }

    private fun labelOf(d: Constraint.Dimension) = when (d) {
        is Constraint.Radius -> if (d.diameter) "Diameter" else "Radius"
        is Constraint.Angle -> "Angle"
        is Constraint.Length -> "Length"
        else -> "Distance"
    }

    /** A dimension's value as typed: degrees for angles. */
    fun shownValue(d: Constraint.Dimension) = if (d is Constraint.Angle) abs(d.value) * 180 / PI else d.value

    /** Applies the typed text. False, with a message, if it can't be read or met. */
    fun commitDimension(text: String): Boolean {
        val edit = editing ?: return false
        val typed = Expression.evaluate(text, names())
        val expression = if (Expression.usesNames(text)) text.trim() else null
        if (typed == null) {
            message = "That isn't a number"
            return false
        }
        if (typed <= 0 && !edit.isAngle && !edit.signed) {
            message = "It has to be more than 0"
            return false
        }
        val value = if (edit.isAngle) typed * PI / 180 else typed
        checkpoint()
        val ok = if (edit.action != null) {
            typedExpression = expression
            val why = edit.action.invoke(value)
            if (why != null) message = why
            why == null
        } else if (edit.existing != null) {
            val d = edit.existing
            sketch.setDimension(d, if (d is Constraint.Angle && d.value < 0) -value else value).also { if (it) d.expression = expression }
        } else {
            val made = edit.make!!(value).also { it.expression = expression }
            when (sketch.add(made)) {
                Sketch.Added.Yes -> true
                Sketch.Added.AlreadySet -> { message = "That's already set by other constraints"; false }
                Sketch.Added.Conflicts -> { message = "That doesn't fit the other constraints"; false }
            }
        }
        if (!ok) {
            undoStack.removeLastOrNull()
            if (message == null) message = "That doesn't fit the other constraints"
            return false
        }
        cancelDimension()
        changed()
        return true
    }

    fun cancelDimension() {
        editing = null
        dimensionPicks.clear()
        if (tool == SketchTool.Dimension) selection.clear()
        version++
    }

    fun selectedProjection(): com.rm.parrotmetric.sketch.ProjectionLink? {
        val curve = selectedCurves.singleOrNull() ?: return null
        return sketch.links.singleOrNull { it.includes(curve) }
    }

    fun repairProjection() {
        val link = selectedProjection() ?: return
        if (sketch.links.any { other -> other !== link && other.points.any { it in link.points } }) {
            message = "Detach the other projection sharing this point first"
            return
        }
        selectTool(SketchTool.Select)
        waiting = Waiting.Repair(link)
    }

    fun detachProjection() {
        val link = selectedProjection() ?: return
        checkpoint()
        sketch.links.remove(link)
        changed()
    }

    /**
     * Brings the face's edges, or where bodies cross the sketch's plane, into
     * the sketch as fixed curves to draw against. They stay tied to what they
     * came from, and follow it when the design is built again.
     */
    fun projectOutline() {
        // Construction points, flattened onto the sketch's plane.
        val lone = points().map { p -> val d = p - plane.origin; d.dot(plane.x) to d.dot(plane.y) }
        val found = outline?.invoke()
        if (found == null && lone.isEmpty()) {
            message = "The face's edges couldn't be found"
            return
        }
        if (found?.curves.isNullOrEmpty() && lone.isEmpty()) {
            message = "There are no edges to bring in here"
            return
        }
        checkpoint()
        if (found != null && found.curves.isNotEmpty()) projectOver(found)
        for ((u, v) in lone) {
            if (sketch.points.none { it !== sketch.origin && hypot(sketch.x(it) - u, sketch.y(it) - v) < 1e-6 }) {
                sketch.addPoint(u, v).also { addQuietly(Constraint.Fixed(it, u, v)) }
            }
        }
        changed()
    }

    /**
     * Projects [found], without doubling an edge already there on the same
     * points, as a snap to a body edge leaves it. The new link takes over
     * such an edge, and a one-edge link it covers is dropped.
     */
    private fun projectOver(found: com.rm.parrotmetric.sketch.ProjectedOutline) {
        val before = sketch.curves.toSet()
        val link = SketchOps.project(sketch, found.curves, found.section, found.bodies)
        val kept = HashMap<Circle, Circle>()
        for (c in sketch.curves.filter { it !in before }) {
            val old = before.firstOrNull { o ->
                when {
                    o is Line && c is Line -> setOf(o.a, o.b) == setOf(c.a, c.b)
                    o is Circle && c is Circle -> o.centre === c.centre && abs(sketch.radius(o) - sketch.radius(c)) < 1e-6
                    o is Arc && c is Arc -> o.centre === c.centre && o.start === c.start && o.end === c.end
                    o is Spline && c is Spline -> isThroughPlaces(o, c.through.map { sketch.x(it) to sketch.y(it) })
                    else -> false
                }
            } ?: continue
            if (old is Circle && c is Circle) kept[c] = old
            sketch.removeCurveOnly(c)
        }
        val whole = com.rm.parrotmetric.sketch.ProjectionLink(link.section, link.bodies, link.points, link.circles.map { kept[it] ?: it }, link.middle)
        sketch.links.removeAll { it.pick >= 0 && whole.points.containsAll(it.points) && whole.circles.containsAll(it.circles) }
        sketch.links += whole
    }

    /** Brings a body's outline, by label, into the sketch as fixed curves that follow it. */
    fun projectBody(label: String) {
        val found = bodyOutline?.invoke(label)
        if (found == null || found.curves.isEmpty()) {
            message = "That body's outline couldn't be found"
            return
        }
        checkpoint()
        sketch.links += SketchOps.project(sketch, found.curves, true, listOf(label), middle = true)
        changed()
    }

    // Offset and corner fillet, which ask for a number first.

    /** Curves selected, for offset. */
    val selectedCurves get() = selection.filterIsInstance<SketchItem.C>().map { it.curve }
    /** Whether Round corner and Cut corner can use what's picked: corners, or one line of a corner. */
    val canDoCorners get() = cornerPicks(sketch, selection) != null

    /** Rounds or cuts every corner in [corners] with [op]; all or none, with the first reason one fails. */
    private fun eachCorner(corners: List<Point>, op: (Point) -> String?): String? {
        val before = sketch.snapshot()
        for (p in corners) op(p)?.let { why ->
            sketch.restore(before)
            return why
        }
        selection.clear()
        return null
    }

    /** What was typed for the number an action is doing, when it used a parameter's name. */
    private var typedExpression: String? = null

    fun startOffset() {
        val curves = selectedCurves
        if (curves.isEmpty()) return
        editing = DimensionEdit(null, null, 2.0, false, "Offset", action = { d -> SketchOps.offset(sketch, curves, d, typedExpression).also { if (it == null) selection.clear() } }, signed = true)
    }

    fun startCornerChamfer() = startCorners(true)

    /** Rounds or cuts the picked corners, asking for the size; with one line of a corner picked, waits for the other. */
    private fun startCorners(cut: Boolean) {
        when (val c = cornerPicks(sketch, selection)) {
            null -> {}
            is CornerPicks.Ready -> startCorners(c.corners, cut)
            is CornerPicks.Waiting -> {
                waiting = Waiting.Corner(c.line, cut)
                version++
            }
        }
    }

    private fun startCorners(corners: List<Point>, cut: Boolean) {
        editing = if (cut) DimensionEdit(null, null, 1.0, false, "Distance", action = { d -> eachCorner(corners) { SketchOps.chamferCorner(sketch, it, d) } })
        else DimensionEdit(null, null, 2.0, false, "Radius", action = { r -> eachCorner(corners) { SketchOps.filletCorner(sketch, it, r) } })
        version++
    }

    /** Mirrors the selected curves across a construction line picked with them, or waits for the line to mirror across. */
    fun mirrorSelection() {
        when (val m = mirrorPicks(selection)) {
            null -> message = "Select what to mirror, then the line to mirror it across"
            is MirrorPicks.Ready -> mirror(m.shapes, m.axis)
            is MirrorPicks.Waiting -> {
                waiting = Waiting.Mirror(m.shapes)
                version++
            }
        }
    }

    private fun mirror(shapes: List<Curve>, axis: Line) {
        checkpoint()
        val why = SketchOps.mirror(sketch, shapes.filter { it !== axis }, axis)
        if (why != null) {
            undoStack.removeLastOrNull()
            message = why
        } else selection.clear()
        changed()
    }

    var transform by mutableStateOf<SketchTransform?>(null)
        private set

    fun startTransform(kind: SketchTransform.Kind) {
        if (selectedCurves.isEmpty()) {
            message = "Select the curves first"
            return
        }
        transform = SketchTransform(kind)
    }

    fun cancelTransform() {
        transform = null
    }

    fun commitTransform() {
        val t = transform ?: return
        val curves = selectedCurves
        val pivot = selection.filterIsInstance<SketchItem.P>().firstOrNull()?.point
        val px = pivot?.let { sketch.x(it) } ?: 0.0
        val py = pivot?.let { sketch.y(it) } ?: 0.0
        fun turned(angle: Double, dx: Double, dy: Double): (Double, Double) -> Pair<Double, Double> {
            val c = cos(angle); val s = sin(angle)
            return { x, y -> (px + (x - px) * c - (y - py) * s + dx) to (py + (x - px) * s + (y - py) * c + dy) }
        }
        val n = t.count.toInt()
        val tooMany = if (t.kind == SketchTransform.Kind.Row) n !in 1..200 || t.rows !in 1.0..200.0 else n !in 2..200
        if ((t.kind == SketchTransform.Kind.Row || t.kind == SketchTransform.Kind.Round) && tooMany) {
            message = "Use between 2 and 200"
            return
        }
        if (t.kind == SketchTransform.Kind.Scale && t.factor <= 0) {
            message = "Scale by more than 0"
            return
        }
        checkpoint()
        val why: String? = when (t.kind) {
            SketchTransform.Kind.Move -> {
                val f = turned(t.degrees * PI / 180, t.dx, t.dy)
                if (t.copy) { SketchOps.copy(sketch, curves, 1.0, false, f); null } else SketchOps.move(sketch, curves, 1.0, f)
            }
            SketchTransform.Kind.Scale -> {
                val k = t.factor
                val f: (Double, Double) -> Pair<Double, Double> = { x, y -> (px + (x - px) * k) to (py + (y - py) * k) }
                if (t.copy) { SketchOps.copy(sketch, curves, k, false, f); null } else SketchOps.move(sketch, curves, k, f)
            }
            SketchTransform.Kind.Row -> SketchOps.pattern(sketch, curves, n, t.dx, t.dy, kotlin.math.round(t.rows).toInt().coerceAtLeast(1), t.rowGap, t.grow, t.stagger && t.rows >= 1.5)
            SketchTransform.Kind.Round -> {
                // A full turn spaces them evenly; less spreads them from the first to the last.
                val total = t.degrees * PI / 180
                val step = if (abs(abs(t.degrees) - 360) < 1e-9) total / n else total / (n - 1)
                for (i in 1 until n) SketchOps.copy(sketch, curves, 1.0, false, turned(step * i, 0.0, 0.0))
                null
            }
        }
        if (why != null) {
            undoStack.removeLastOrNull()
            message = why
        } else {
            transform = null
            selection.clear()
        }
        changed()
    }

    /** The one conic selected, to change how full it is. */
    val selectedConic get() = ((selection.singleOrNull() as? SketchItem.C)?.curve as? Spline)?.takeIf { it.shape == Spline.Shape.Conic }

    fun startConicFullness() {
        val c = selectedConic ?: return
        editing = DimensionEdit(null, null, c.rho, false, "Fullness", action = { r ->
            if (r <= 0 || r >= 1) "Use a number between 0 and 1" else {
                c.rho = r
                conicRho = r
                null
            }
        })
    }

    fun startCornerFillet() = startCorners(false)

    // Constraints and the selection.

    fun constraintChoices(): List<ConstraintChoice> {
        val points = selection.filterIsInstance<SketchItem.P>().map { it.point }
        val lines = selection.filterIsInstance<SketchItem.C>().map { it.curve }.filterIsInstance<Line>()
        val rounds = selection.filterIsInstance<SketchItem.C>().map { it.curve }.filter { it is Circle || it is Arc }
        val n = selection.size
        val out = mutableListOf<ConstraintChoice>()
        if (n == 1 && lines.size == 1) {
            out += ConstraintChoice("Horizontal") { Constraint.Horizontal(lines[0]) }
            out += ConstraintChoice("Vertical") { Constraint.Vertical(lines[0]) }
        }
        if (n == 2 && lines.size == 2) {
            out += ConstraintChoice("Parallel") { Constraint.Parallel(lines[0], lines[1]) }
            out += ConstraintChoice("Perpendicular") { Constraint.Perpendicular(lines[0], lines[1]) }
            out += ConstraintChoice("Collinear") { Constraint.Collinear(lines[0], lines[1]) }
            out += ConstraintChoice("Equal") { Constraint.Equal(lines[0], lines[1]) }
        }
        // Curves that already meet at an end join smoothly there; others touch wherever they can.
        fun shared(a: Curve, b: Curve) = a.points().firstOrNull { it in b.points() && (b !is Arc || it === b.start || it === b.end) }
        if (n == 2 && lines.size == 1 && rounds.size == 1) {
            val at = shared(lines[0], rounds[0])
            out += ConstraintChoice("Tangent") { if (at != null) Constraint.TangentJoin(lines[0], rounds[0], at) else Constraint.TangentLine(lines[0], rounds[0]) }
        }
        if (n == 2 && rounds.size == 2) {
            out += ConstraintChoice("Equal") { Constraint.Equal(rounds[0], rounds[1]) }
            out += ConstraintChoice("Concentric") { Constraint.Coincident(centreOf(rounds[0]), centreOf(rounds[1])) }
            val inside = sketch.distance(centreOf(rounds[0]), centreOf(rounds[1])) < maxOf(sizeOf(rounds[0]), sizeOf(rounds[1]))
            val at = shared(rounds[0], rounds[1])
            out += ConstraintChoice("Tangent") { if (at != null) Constraint.TangentJoin(rounds[0], rounds[1], at) else Constraint.TangentCircles(rounds[0], rounds[1], inside) }
        }
        if (n == 2 && points.size == 2) {
            out += ConstraintChoice("Coincident") { Constraint.Coincident(points[0], points[1]) }
            out += ConstraintChoice("Horizontal") { Constraint.HorizontalPoints(points[0], points[1]) }
            out += ConstraintChoice("Vertical") { Constraint.VerticalPoints(points[0], points[1]) }
        }
        if (n == 2 && points.size == 1 && lines.size == 1) {
            out += ConstraintChoice("On line") { Constraint.OnLine(points[0], lines[0]) }
            out += ConstraintChoice("Midpoint") { Constraint.Midpoint(points[0], lines[0]) }
        }
        if (n == 2 && points.size == 1 && rounds.size == 1) out += ConstraintChoice("On circle") { Constraint.OnCircle(points[0], rounds[0]) }
        if (n == 3 && points.size == 2 && lines.size == 1) out += ConstraintChoice("Symmetric") { Constraint.Symmetric(points[0], points[1], lines[0]) }
        if (n == 1 && points.size == 1 && points[0] !== sketch.origin) {
            val p = points[0]
            out += ConstraintChoice("Fix") { Constraint.Fixed(p, sketch.x(p), sketch.y(p)) }
        }
        return out
    }

    private fun centreOf(c: Curve) = when (c) {
        is Circle -> c.centre
        is Arc -> c.centre
        is Line -> c.a
        is Spline -> c.through.first()
    }

    private fun sizeOf(c: Curve) = when (c) {
        is Circle -> sketch.radius(c)
        is Arc -> sketch.radius(c)
        is Line -> sketch.length(c)
        is Spline -> 0.0
    }

    fun apply(choice: ConstraintChoice) {
        checkpoint()
        when (sketch.add(choice.make())) {
            Sketch.Added.Yes -> selection.clear()
            Sketch.Added.AlreadySet -> { undoStack.removeLastOrNull(); message = "That's already set by other constraints" }
            Sketch.Added.Conflicts -> { undoStack.removeLastOrNull(); message = "That doesn't fit the other constraints" }
        }
        changed()
    }

    fun clearSelection() {
        selection.clear()
        pickedAt.clear()
        waiting = null
        dimensionPicks.clear()
        version++
    }

    /** Whether drawings can be added from files here. */
    val canAddDrawing get() = pickFile != null

    /** Asks for an SVG or DXF file and adds its curves. */
    fun addDrawing() {
        pickFile?.invoke { name, bytes ->
            if (bytes == null) { message = "Couldn't read the file"; return@invoke }
            addDrawing(name, bytes.decodeToString())
        }
    }

    /** Adds an SVG or DXF drawing's curves, as they are in the file, in mm. */
    fun addDrawing(name: String, text: String) {
        val curves = try {
            com.rm.parrotmetric.io.DrawingImport.read(name, text)
        } catch (e: IllegalArgumentException) {
            message = e.message
            return
        }
        if (curves.isEmpty()) { message = "Nothing in it could be read"; return }
        endDrawing()
        checkpoint()
        val n = com.rm.parrotmetric.io.DrawingImport.addTo(sketch, curves)
        message = if (n == 1) "Added 1 curve" else "Added $n curves"
        changed()
    }

    /** Selects every shape (not the constraints), with the Select tool. */
    fun selectAll() {
        if (tool != SketchTool.Select) selectTool(SketchTool.Select)
        selection.clear()
        pickedAt.clear()
        for (c in sketch.curves) selection += SketchItem.C(c)
        for (p in sketch.points) if (p !== sketch.origin && sketch.curves.none { p in it.points() }) selection += SketchItem.P(p)
        version++
    }

    /** The picked shapes: curves, and points that belong to none of them. */
    private fun pickedShapes(): Pair<List<Curve>, List<Point>> {
        val curves = selectedCurves
        val lone = selection.filterIsInstance<SketchItem.P>().map { it.point }.filter { p -> curves.none { p in it.points() } }
        return curves to lone
    }

    val canCopy get() = selection.any { it is SketchItem.C || it is SketchItem.P }
    val canPaste get() = SketchClipboard.shapes != null

    /** Keeps the picked shapes, and the constraints among them, to paste here or into another sketch. */
    fun copySelection() {
        val (curves, lone) = pickedShapes()
        if (curves.isEmpty() && lone.isEmpty()) return
        val kept = Sketch()
        SketchOps.paste(sketch, curves, lone, kept, 0.0, 0.0)
        SketchClipboard.shapes = kept
        SketchClipboard.pastes = 0
        message = "Copied"
    }

    /** How far a paste or duplicate sits from what it copies: two grid steps. */
    private fun pasteOffset() = if (gridStep > 0.0) gridStep * 2 else 5.0

    private fun add(from: Sketch, curves: List<Curve>, lone: List<Point>, offset: Double) {
        checkpoint()
        val (made, points) = SketchOps.paste(from, curves, lone, sketch, offset, offset)
        if (tool != SketchTool.Select) selectTool(SketchTool.Select)
        selection.clear()
        for (c in made) selection += SketchItem.C(c)
        for (p in points) selection += SketchItem.P(p)
        changed()
    }

    /** Puts the copied shapes in, a little further over each time so they show. */
    fun pasteSelection() {
        val from = SketchClipboard.shapes ?: return
        val curves = from.curves.toList()
        val lone = from.points.filter { p -> p !== from.origin && curves.none { p in it.points() } }
        if (curves.isEmpty() && lone.isEmpty()) return
        SketchClipboard.pastes++
        add(from, curves, lone, pasteOffset() * SketchClipboard.pastes)
    }

    /** Copies the picked shapes in place, offset, and picks the copies. */
    fun duplicateSelection() {
        val (curves, lone) = pickedShapes()
        if (curves.isEmpty() && lone.isEmpty()) return
        add(sketch, curves, lone, pasteOffset())
    }

    fun deleteSelection() {
        if (selection.isEmpty()) return
        checkpoint()
        for (item in selection.toList()) when (item) {
            is SketchItem.K -> sketch.remove(item.constraint)
            is SketchItem.C -> sketch.remove(item.curve)
            is SketchItem.P -> sketch.removePoint(item.point)
            is SketchItem.T -> sketch.removeText(item.text)
        }
        selection.clear()
        changed()
    }

    /** Makes the selected curves construction curves or back; with none selected, switches what new curves are. */
    fun toggleConstruction() {
        val curves = selection.filterIsInstance<SketchItem.C>().map { it.curve }
        if (curves.isEmpty()) {
            construction = !construction
            return
        }
        checkpoint()
        val to = !curves.all { it.construction }
        for (c in curves) sketch.setConstruction(c, to)
        changed()
    }

    // Undo.

    private fun checkpoint(snapshot: Sketch.Snapshot = sketch.snapshot()) {
        undoStack.add(snapshot)
        if (undoStack.size > 200) undoStack.removeAt(0)
        redoStack.clear()
    }

    fun undo() {
        val s = undoStack.removeLastOrNull() ?: return
        redoStack.add(sketch.snapshot())
        restore(s)
    }

    fun redo() {
        val s = redoStack.removeLastOrNull() ?: return
        undoStack.add(sketch.snapshot())
        restore(s)
    }

    private fun restore(s: Sketch.Snapshot) {
        sketch.restore(s)
        typed = null
        placed = null
        pending.clear()
        placedForPending.clear()
        abandonTo = null
        selection.clear()
        editing = null
        waiting = null
        dimensionPicks.clear()
        changed()
    }

    private fun changed() {
        // Anything waiting for a pick, and where curves were clicked, may no longer match the sketch.
        waiting = null
        pickedAt.clear()
        freedom = sketch.freedom()
        regions = finder.find(sketch.profileCurves())
        version++
    }
}

/** The centre of the circle through three points, or null if they're in a line. */
internal fun circleThrough(ax: Double, ay: Double, bx: Double, by: Double, cx: Double, cy: Double): Pair<Double, Double>? {
    val d = 2 * (ax * (by - cy) + bx * (cy - ay) + cx * (ay - by))
    if (abs(d) < 1e-9) return null
    val a2 = ax * ax + ay * ay; val b2 = bx * bx + by * by; val c2 = cx * cx + cy * cy
    return (a2 * (by - cy) + b2 * (cy - ay) + c2 * (ay - by)) / d to (a2 * (cx - bx) + b2 * (ax - cx) + c2 * (bx - ax)) / d
}

/** True if going anticlockwise round centre from (ax, ay) passes (mx, my) before reaching (bx, by). */
internal fun anticlockwiseBetween(centre: Pair<Double, Double>, ax: Double, ay: Double, mx: Double, my: Double, bx: Double, by: Double): Boolean {
    fun angle(x: Double, y: Double) = atan2(y - centre.second, x - centre.first)
    fun from(a: Double): Double { var d = a - angle(ax, ay); while (d < 0) d += 2 * PI; return d }
    return from(angle(mx, my)) < from(angle(bx, by))
}

/** Shapes copied in a sketch, kept as a sketch of their own so they paste into any sketch. */
internal object SketchClipboard {
    var shapes: Sketch? = null
    var pastes = 0
}
