package com.rm.parrotmetric.ui.sketch

import com.rm.parrotmetric.sketch.Constraint
import com.rm.parrotmetric.sketch.RegionFinder
import com.rm.parrotmetric.sketch.Sketch
import com.rm.parrotmetric.sketch.SketchPlane
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DimensionLabelTest {
    @Test
    fun aDraggedNumberIsOneUndoStep() {
        val s = Sketch()
        val k = Constraint.Length(s.addLine(s.addPoint(0.0, 0.0), s.addPoint(30.0, 0.0)), 30.0)
        s.add(k)
        val e = SketchEditor(SketchPlane.Top, "Sketch", s, RegionFinder { emptyList() }).also { it.selectTool(SketchTool.Select) }
        e.startLabelDrag()
        e.dragLabel(k, 1.0 to 5.0)
        e.dragLabel(k, 2.0 to 8.0)
        e.endLabelDrag()
        assertEquals(2.0 to 8.0, k.labelOffset)
        e.undo()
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
}
