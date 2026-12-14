package com.rm.parrotmetric.ui.sketch

import com.rm.parrotmetric.sketch.Constraint
import com.rm.parrotmetric.sketch.Line
import com.rm.parrotmetric.sketch.RegionFinder
import com.rm.parrotmetric.sketch.Sketch
import com.rm.parrotmetric.sketch.SketchPlane
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SketchSnapTest {
    private val tol = 1.0

    private fun editor() = SketchEditor(SketchPlane.Top, "Sketch", Sketch(), RegionFinder { emptyList() })

    private fun SketchEditor.tap(u: Double, v: Double) {
        press(u, v, tol)
        release(u, v, tol, moved = false)
    }

    @Test
    fun gridSteps() {
        assertEquals(1.0, gridStepFor(0.7), 1e-12)
        assertEquals(2.0, gridStepFor(1.5), 1e-12)
        assertEquals(5.0, gridStepFor(3.0), 1e-12)
        assertEquals(10.0, gridStepFor(7.0), 1e-12)
        assertEquals(0.0, gridStepFor(0.0), 0.0)
        assertEquals(30.0, onGrid(29.2, 5.0), 1e-12)
    }

    @Test
    fun tangentPointsTouchTheCircle() {
        val out = DoubleArray(4)
        assertTrue(tangentPoints(10.0, 0.0, 0.0, 0.0, 5.0, out))
        for (i in 0..2 step 2) {
            assertEquals(5.0, hypot(out[i], out[i + 1]), 1e-9)
            // The radius to the touching point is square to the line from the outside point.
            assertEquals(0.0, out[i] * (out[i] - 10.0) + out[i + 1] * out[i + 1], 1e-9)
        }
        assertTrue(!tangentPoints(3.0, 0.0, 0.0, 0.0, 5.0, out))
    }

    @Test
    fun footFallsAlongTheLine() {
        assertEquals(0.5, footOnLine(5.0, 7.0, 0.0, 0.0, 10.0, 0.0), 1e-12)
        assertEquals(-0.5, footOnLine(-5.0, 7.0, 0.0, 0.0, 10.0, 0.0), 1e-12)
    }

    @Test
    fun endsAndCentres() {
        val e = editor()
        e.selectTool(SketchTool.Circle)
        e.tap(20.0, 20.0); e.tap(30.0, 20.0)
        val centre = e.snap(20.2, 19.9, tol)
        assertEquals(SnapKind.Centre, centre.kind)
        e.selectTool(SketchTool.Line)
        e.tap(0.0, 10.0); e.tap(10.0, 10.0)
        assertEquals(SnapKind.End, e.snap(10.1, 10.1, tol).kind)
        assertEquals(SnapKind.Middle, e.snap(5.0, 10.3, tol).kind)
    }

    @Test
    fun levelAndUprightWithAnotherPoint() {
        val e = editor()
        e.selectTool(SketchTool.Point)
        e.tap(30.0, 40.0)
        val s = e.snap(55.0, 40.3, tol)
        assertEquals(SnapKind.Level, s.kind)
        assertEquals(40.0, s.v, 1e-9)
        assertEquals(55.0, s.u, 1e-9)
        val both = e.snap(30.3, 55.0, tol)
        assertEquals(SnapKind.Upright, both.kind)
        assertEquals(30.0, both.u, 1e-9)
        // Placing it holds it level.
        e.tap(55.0, 40.3)
        val q = e.sketch.points.single { it.let { p -> e.sketch.x(p) == 55.0 } }
        assertEquals(40.0, e.sketch.y(q), 1e-6)
        assertTrue(e.sketch.constraints.any { it is Constraint.HorizontalPoints })
    }

    @Test
    fun lineLevelWithItsStartGetsHorizontal() {
        val e = editor()
        e.selectTool(SketchTool.Line)
        e.tap(10.0, 10.0); e.tap(40.0, 10.4)
        assertTrue(e.sketch.constraints.any { it is Constraint.Horizontal })
    }

    @Test
    fun tangentToACircleFromALineStart() {
        val e = editor()
        e.selectTool(SketchTool.Circle)
        e.tap(0.0, 50.0); e.tap(10.0, 50.0)
        e.selectTool(SketchTool.Line)
        e.tap(40.0, 20.0)
        val out = DoubleArray(4)
        tangentPoints(40.0, 20.0, 0.0, 50.0, 10.0, out)
        val s = e.snap(out[0] + 0.2, out[1] - 0.2, tol)
        assertEquals(SnapKind.Tangent, s.kind)
        assertEquals(out[0], s.u, 1e-9)
        e.tap(out[0] + 0.2, out[1] - 0.2)
        assertTrue(e.sketch.constraints.any { it is Constraint.TangentJoin })
        assertTrue(e.sketch.constraints.any { it is Constraint.OnCircle })
    }

    @Test
    fun squareToALine() {
        val e = editor()
        e.selectTool(SketchTool.Line)
        e.tap(0.0, 50.0); e.tap(100.0, 50.0)
        e.selectTool(SketchTool.Line)
        e.tap(30.0, 10.0)
        val s = e.snap(30.5, 49.6, tol)
        assertEquals(SnapKind.Perpendicular, s.kind)
        assertEquals(30.0, s.u, 1e-9)
        assertEquals(50.0, s.v, 1e-9)
        e.tap(30.5, 49.6)
        assertTrue(e.sketch.constraints.any { it is Constraint.Perpendicular })
        assertNotNull(e.sketch.curves.filterIsInstance<Line>().firstOrNull())
    }

    @Test
    fun gridComesLast() {
        val e = editor()
        e.gridStep = 10.0
        assertEquals(SnapKind.Grid, e.snap(20.4, 30.3, tol).kind)
        assertEquals(SnapKind.None, e.snap(23.0, 37.0, tol).kind)
        e.selectTool(SketchTool.Point)
        e.tap(25.0, 5.0)
        assertEquals(SnapKind.Level, e.snap(30.0, 5.3, tol).kind)
        e.gridStep = 0.0
        assertEquals(SnapKind.None, e.snap(20.4, 30.3, tol).kind)
    }

    @Test
    fun levelAndUprightTogether() {
        val e = editor()
        e.selectTool(SketchTool.Point)
        e.tap(30.0, 5.0); e.tap(5.0, 40.0)
        assertEquals(SnapKind.LevelUpright, e.snap(30.2, 40.2, tol).kind)
    }

    @Test
    fun touchOnlySnapsToOriginAxes() {
        val e = editor()
        e.mouse = false
        e.gridStep = 10.0
        e.selectTool(SketchTool.Point)
        e.tap(30.0, 40.0)
        assertEquals(SnapKind.None, e.snap(55.0, 40.3, tol).kind)
        assertEquals(SnapKind.None, e.snap(20.4, 30.3, tol).kind)
        assertEquals(SnapKind.Level, e.snap(55.0, 0.3, tol).kind)
    }

    @Test
    fun curveUnderPointerBeatsTangentToAnother() {
        val out = DoubleArray(4)
        tangentPoints(40.0, 20.0, 0.0, 50.0, 10.0, out)
        val e = editor()
        // A line passing 0.8 mm from the tangent point, with the pointer on it.
        e.selectTool(SketchTool.Line)
        e.tap(out[0] + 0.8, out[1] - 30.0); e.tap(out[0] + 0.8, out[1] + 50.0)
        e.selectTool(SketchTool.Circle)
        e.tap(0.0, 50.0); e.tap(10.0, 50.0)
        e.selectTool(SketchTool.Line)
        e.tap(40.0, 20.0)
        assertEquals(SnapKind.OnCurve, e.snap(out[0] + 0.8, out[1], tol).kind)
        assertEquals(SnapKind.Tangent, e.snap(out[0] + 0.1, out[1], tol).kind)
    }
}
