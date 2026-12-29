package com.rm.parrotmetric.ui.sketch

import com.rm.parrotmetric.sketch.Constraint
import com.rm.parrotmetric.sketch.RegionFinder
import com.rm.parrotmetric.sketch.Sketch
import com.rm.parrotmetric.sketch.SketchPlane
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DimensionLabelTest {
    @Test
    fun aDraggedNumberIsOneUndoStep() {
        val s = Sketch()
        val k = Constraint.Length(s.addLine(s.addPoint(0.0, 0.0), s.addPoint(30.0, 0.0)), 30.0)
        s.add(k)
        val e = SketchEditor(SketchPlane.Top, "Sketch", s, RegionFinder { emptyList() }).also { it.selectTool(SketchTool.Select) }
        assertTrue(!e.canUndo)
        e.startLabelDrag()
        e.dragLabel(k, 1.0 to 5.0)
        assertTrue(e.canUndo)
        e.dragLabel(k, 2.0 to 8.0)
        e.endLabelDrag()
        assertEquals(2.0 to 8.0, k.labelOffset)
        val projection = PlaneProjection(CameraState(0f, 0f, 300f, 300f, FloatArray(16) { if (it % 5 == 0) 1f else 0f }), SketchPlane.Top)
        assertEquals(projection.toScreen(17.0, 8.0), placed(k, s, projection))
        e.undo()
        assertTrue(!e.canUndo && e.canRedo)
        assertNull(k.labelOffset)
        e.redo()
        assertEquals(2.0 to 8.0, k.labelOffset)
    }

    @Test
    fun numbersAreKeptFromWhatTheyMeasure() {
        val s = Sketch()
        val a = s.addLine(s.addPoint(0.0, 0.0), s.addPoint(20.0, 0.0))
        val b = s.addLine(s.addPoint(10.0, 10.0), s.addPoint(10.0, 30.0))
        assertEquals(10.0 to 0.0, dimensionAnchor(Constraint.Length(a, 20.0), s))
        // An angle's number is kept from where its lines cross, even when they don't meet.
        assertEquals(10.0 to 0.0, dimensionAnchor(Constraint.Angle(a, b, Math.PI / 2), s))
        val circle = s.addCircle(s.addPoint(50.0, 5.0), 4.0)
        assertEquals(50.0 to 5.0, dimensionAnchor(Constraint.Radius(circle, false, 4.0), s))
        assertEquals(15.0 to 10.0, dimensionAnchor(Constraint.PointLineDistance(s.addPoint(15.0, 20.0), a, 20.0), s))
    }

    /** A polyline from (-10, 0) to the corner and on at 120 degrees, a 60 degree inside corner: the turn between the lines' directions is 120 degrees. */
    private fun bend(): Pair<Sketch, Constraint.Angle> {
        val s = Sketch()
        val corner = s.addPoint(0.0, 0.0)
        val l1 = s.addLine(s.addPoint(-10.0, 0.0), corner)
        val l2 = s.addLine(corner, s.addPoint(10 * cos(2 * PI / 3), 10 * sin(2 * PI / 3)))
        val k = Constraint.Angle(l1, l2, PI / 3 * 2)
        s.add(k)
        return s to k
    }

    @Test
    fun anAnglesArcSpansWhatItMeasures() {
        val (s, k) = bend()
        val g = angleLayout(k, s, 0.1, 1f)!!
        assertEquals(2 * PI / 3, abs(g.sweep), 1e-9)
        assertEquals(0.0, g.leadSweep)
    }

    @Test
    fun aNumberDraggedIntoTheOtherAngleKeepsTheArcOnTheValue() {
        val (s, k) = bend()
        // Inside the 60 degree corner, between the two lines.
        k.labelOffset = 5 * cos(PI * 2 / 3 + 0.3) to 5 * sin(PI * 2 / 3 + 0.3)
        val g = angleLayout(k, s, 0.1, 1f)!!
        assertEquals(2 * PI / 3, abs(g.sweep), 1e-9)
        assertEquals(5.0, g.r, 1e-9)
        assertTrue(g.leadSweep != 0.0)
        // Dragged into the measured angle itself: the arc goes through it with no lead.
        k.labelOffset = 5 * cos(PI / 6) to 5 * sin(PI / 6)
        val h = angleLayout(k, s, 0.1, 1f)!!
        assertEquals(2 * PI / 3, abs(h.sweep), 1e-9)
        assertEquals(0.0, h.leadSweep)
    }
}
