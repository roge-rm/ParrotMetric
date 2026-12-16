package com.rm.parrotmetric.ui.sketch

import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin

/** What a snap caught, for the marker drawn at it. */
enum class SnapKind(val label: String) {
    None(""), End("End"), Middle("Middle"), Centre("Centre"), OnCurve("On curve"),
    Tangent("Tangent"), Perpendicular("Square"), Level("Level"), Upright("Upright"), LevelUpright("Level and upright"), Grid("Grid"),
}

/** The grid's spacing in mm for a view where [want] mm is the nearest comfortable gap, stepped 1-2-5. */
fun gridStepFor(want: Double): Double {
    if (want <= 0.0 || want.isNaN() || want.isInfinite()) return 0.0
    val decade = 10.0.pow(floor(ln(want) / ln(10.0)))
    return when {
        want <= decade -> decade
        want <= 2 * decade -> 2 * decade
        want <= 5 * decade -> 5 * decade
        else -> 10 * decade
    }
}

/** [x] moved to the nearest multiple of [step]. */
fun onGrid(x: Double, step: Double): Double = round(x / step) * step

/**
 * The two points where a line from (px, py) touches the circle at (cx, cy) of radius r.
 * Writes x1, y1, x2, y2 into [out] and returns true; false when the point is on or inside the circle.
 */
fun tangentPoints(px: Double, py: Double, cx: Double, cy: Double, r: Double, out: DoubleArray): Boolean {
    val d = hypot(px - cx, py - cy)
    if (d <= r + 1e-6) return false
    val base = atan2(py - cy, px - cx)
    val a = acos(r / d)
    out[0] = cx + r * cos(base + a); out[1] = cy + r * sin(base + a)
    out[2] = cx + r * cos(base - a); out[3] = cy + r * sin(base - a)
    return true
}

/** Where along the line a to b (0 at a, 1 at b) the foot of the perpendicular from (px, py) falls. */
fun footOnLine(px: Double, py: Double, ax: Double, ay: Double, bx: Double, by: Double): Double {
    val dx = bx - ax; val dy = by - ay
    val len2 = dx * dx + dy * dy
    return if (len2 == 0.0) 0.0 else ((px - ax) * dx + (py - ay) * dy) / len2
}

/** A body's edge to snap to: [curve] is the one at [index] of what [from] found, so Project can bring in just that one. */
class BodyEdge(val curve: com.rm.parrotmetric.sketch.ProfileCurve, val from: com.rm.parrotmetric.sketch.ProjectedOutline, val index: Int)
