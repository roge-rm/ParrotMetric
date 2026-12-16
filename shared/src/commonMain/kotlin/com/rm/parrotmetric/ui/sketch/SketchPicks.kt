package com.rm.parrotmetric.ui.sketch

import com.rm.parrotmetric.sketch.Arc
import com.rm.parrotmetric.sketch.Circle
import com.rm.parrotmetric.sketch.Constraint
import com.rm.parrotmetric.sketch.Curve
import com.rm.parrotmetric.sketch.Line
import com.rm.parrotmetric.sketch.Point
import com.rm.parrotmetric.sketch.Sketch
import com.rm.parrotmetric.sketch.SketchOps
import kotlin.math.hypot

// What things picked before a tool mean for it. Picked first, then the tool,
// then the rest of the picks if it needs more.

/** What Dimension does with what's picked when it's chosen. */
enum class DimensionPicks {
    /** Picks that don't make a dimension: they're dropped and the tool starts as usual. */
    None,
    /** A size or a pair to measure: straight to typing. */
    Ready,
    /** A point that needs a partner: kept as the first pick. */
    Waiting,
}

fun dimensionPicks(picks: List<SketchItem>): DimensionPicks {
    fun isLine(i: SketchItem) = i is SketchItem.C && i.curve is Line
    return when (picks.size) {
        1 -> when (val i = picks[0]) {
            is SketchItem.C -> if (i.curve is Line || i.curve is Circle || i.curve is Arc) DimensionPicks.Ready else DimensionPicks.None
            is SketchItem.P -> DimensionPicks.Waiting
            is SketchItem.K -> if (i.constraint is Constraint.Dimension) DimensionPicks.Ready else DimensionPicks.None
            is SketchItem.T -> DimensionPicks.None
        }
        2 -> {
            val points = picks.count { it is SketchItem.P }
            val lines = picks.count(::isLine)
            if (points == 2 || (points == 1 && lines == 1) || lines == 2) DimensionPicks.Ready else DimensionPicks.None
        }
        else -> DimensionPicks.None
    }
}

/** What Round corner and Cut corner do with what's picked. */
sealed class CornerPicks {
    /** The corners to round or cut now. */
    class Ready(val corners: List<Point>) : CornerPicks()
    /** One line of a corner: waits for the line it meets. */
    class Waiting(val line: Line) : CornerPicks()
}

/**
 * The corners picked (points where two lines meet), or where picked lines
 * meet; one line on its own that meets another at a corner waits for it.
 * Null when the picks don't suit.
 */
fun cornerPicks(s: Sketch, picks: List<SketchItem>): CornerPicks? {
    fun corner(p: Point) = SketchOps.cornerLines(s, p) != null
    val points = picks.filterIsInstance<SketchItem.P>().map { it.point }
    if (points.isNotEmpty()) {
        if (points.size != picks.size) return null
        return points.filter(::corner).takeIf { it.isNotEmpty() }?.let { CornerPicks.Ready(it) }
    }
    val curves = picks.filterIsInstance<SketchItem.C>().map { it.curve }
    if (curves.size != picks.size) return null
    val lines = curves.filterIsInstance<Line>()
    val met = lines.flatMap { it.points() }.groupingBy { it }.eachCount().filter { it.value == 2 }.keys.filter(::corner)
    if (met.isNotEmpty()) return CornerPicks.Ready(met)
    val one = curves.singleOrNull() as? Line ?: return null
    return if (one.points().any { p -> SketchOps.cornerLines(s, p)?.any { it === one } == true }) CornerPicks.Waiting(one) else null
}

/** The corner where [first] meets what was picked second: the other line of the corner, or the corner's point itself. */
fun cornerWith(s: Sketch, first: Line, second: SketchItem): Point? = when (second) {
    is SketchItem.C -> first.points().firstOrNull { p ->
        val pair = SketchOps.cornerLines(s, p)
        pair != null && pair.any { it === first } && pair.any { it === second.curve } && second.curve !== first
    }
    is SketchItem.P -> second.point.takeIf { p -> p in first.points() && SketchOps.cornerLines(s, p)?.any { it === first } == true }
    else -> null
}

/** What Mirror does with what's picked. */
sealed class MirrorPicks {
    /** The shapes and the construction line picked with them: mirrored now. */
    class Ready(val shapes: List<Curve>, val axis: Line) : MirrorPicks()
    /** The shapes: waits for the line to mirror them across. */
    class Waiting(val shapes: List<Curve>) : MirrorPicks()
}

/** Null when no curves are picked. One construction line among other curves is taken as the line to mirror across. */
fun mirrorPicks(picks: List<SketchItem>): MirrorPicks? {
    val curves = picks.filterIsInstance<SketchItem.C>().map { it.curve }
    if (curves.isEmpty()) return null
    val guides = curves.filter { it is Line && it.construction }
    val rest = curves - guides.toSet()
    val axis = guides.singleOrNull() as? Line
    return if (axis != null && rest.isNotEmpty()) MirrorPicks.Ready(rest, axis) else MirrorPicks.Waiting(curves)
}

/**
 * For Trim, Extend and Break chosen with one curve picked: the curve and
 * where to act on it, or null to leave the tool waiting. Trim and Break go
 * where the curve was clicked ([at]); Extend takes the end nearest the click,
 * or with no click known, the only end that's free.
 */
fun editPick(tool: SketchTool, s: Sketch, picks: List<SketchItem>, at: Pair<Double, Double>?): Pair<Curve, Pair<Double, Double>>? {
    val c = (picks.singleOrNull() as? SketchItem.C)?.curve ?: return null
    return when (tool) {
        SketchTool.Trim, SketchTool.Break -> at?.let { c to it }
        SketchTool.Extend -> {
            if (c !is Line) return null
            if (at != null) return c to at
            val free = c.points().filter { p -> s.curves.none { it !== c && p in it.points() } }
            val end = free.singleOrNull() ?: return null
            // Just inside the free end, so it's the end nearest.
            val other = if (end === c.a) c.b else c.a
            val len = hypot(s.x(other) - s.x(end), s.y(other) - s.y(end)).coerceAtLeast(1e-9)
            val k = minOf(0.01, 0.1 * len) / len
            c to ((s.x(end) + (s.x(other) - s.x(end)) * k) to (s.y(end) + (s.y(other) - s.y(end)) * k))
        }
        else -> null
    }
}

/** How many things each constraint takes, by the name the sketch gives it. */
private val constraintSize = mapOf("Symmetric" to 3, "Fix" to 1, "Horizontal" to 2, "Vertical" to 2)

/**
 * Whether one of the constraints [labels] could still be made by picking
 * more after [picks]: a constraint's key pressed with only some of what it
 * takes picked.
 */
fun constraintCanWait(labels: Collection<String>, picks: List<SketchItem>): Boolean {
    if (picks.isEmpty()) return false
    val points = picks.count { it is SketchItem.P }
    val lines = picks.count { it is SketchItem.C && it.curve is Line }
    val rounds = picks.count { it is SketchItem.C && (it.curve is Circle || it.curve is Arc) }
    if (points + lines + rounds != picks.size) return false
    return labels.any { label ->
        if (picks.size >= (constraintSize[label] ?: 2)) return@any false
        when (label) {
            // A single line is already set level or upright; points need a second.
            "Horizontal", "Vertical", "Coincident" -> points == 1
            "Concentric" -> rounds == 1
            "Parallel", "Perpendicular", "Collinear" -> lines == 1
            "Equal", "Tangent" -> lines + rounds == 1
            "On line", "Midpoint" -> points + lines == 1
            "On circle" -> points + rounds == 1
            "Symmetric" -> rounds == 0 && points <= 2 && lines <= 1
            else -> false
        }
    }
}
