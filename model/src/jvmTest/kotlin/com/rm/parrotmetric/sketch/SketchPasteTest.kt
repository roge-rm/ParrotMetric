package com.rm.parrotmetric.sketch

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SketchPasteTest {
    private fun near(a: Double, b: Double) = assertTrue(abs(a - b) < 1e-6, "expected $a, got $b")

    @Test
    fun pastedShapesMoveOverAndKeepTheConstraintsBetweenThem() {
        val s = Sketch()
        val a = s.addPoint(0.0, 0.0); val b = s.addPoint(10.0, 0.0); val c = s.addPoint(10.0, 5.0)
        val l1 = s.addLine(a, b); val l2 = s.addLine(b, c)
        s.add(Constraint.Horizontal(l1))
        s.add(Constraint.Length(l1, 10.0).also { it.labelOffset = 2.0 to 7.0 })
        s.add(Constraint.Perpendicular(l1, l2))
        // A constraint to a line that isn't copied.
        val outside = s.addLine(s.addPoint(0.0, 20.0), s.addPoint(8.0, 20.0))
        s.add(Constraint.Parallel(l1, outside))
        val before = s.constraints.size
        val (curves, lone) = SketchOps.paste(s, listOf(l1, l2), emptyList(), s, 3.0, 4.0)
        assertEquals(2, curves.size)
        assertTrue(lone.isEmpty())
        val n1 = curves[0] as Line
        near(3.0, s.x(n1.a)); near(4.0, s.y(n1.a))
        near(13.0, s.x(n1.b))
        // Horizontal, the length and the right angle came along; the parallel to the outside line didn't.
        val added = s.constraints.drop(before)
        assertEquals(1, added.count { it is Constraint.Horizontal })
        assertEquals(1, added.count { it is Constraint.Length })
        assertEquals(2.0 to 7.0, added.filterIsInstance<Constraint.Length>().single().labelOffset)
        assertEquals(1, added.count { it is Constraint.Perpendicular })
        assertEquals(0, added.count { it is Constraint.Parallel })
        assertEquals(1, s.constraints.count { it is Constraint.Parallel })
    }

    @Test
    fun aConstraintToAShapeThatWasntCopiedStaysBehind() {
        val s = Sketch()
        val l1 = s.addLine(s.addPoint(0.0, 0.0), s.addPoint(10.0, 0.0))
        val l2 = s.addLine(s.addPoint(0.0, 5.0), s.addPoint(9.0, 5.0))
        s.add(Constraint.Parallel(l1, l2))
        val before = s.constraints.size
        SketchOps.paste(s, listOf(l1), emptyList(), s, 2.0, 2.0)
        assertEquals(before, s.constraints.size)
    }

    @Test
    fun shapesPasteIntoAnotherSketchWithLoneAndCircles() {
        val s = Sketch()
        val c = s.addCircle(s.addPoint(5.0, 5.0), 3.0)
        val p = s.addPoint(1.0, 1.0)
        val other = Sketch()
        val (curves, lone) = SketchOps.paste(s, listOf(c), listOf(p), other, 1.0, 1.0)
        near(3.0, other.radius(curves[0] as Circle))
        assertEquals(1, lone.size)
        near(2.0, other.x(lone[0]))
        assertEquals(1, s.curves.size)
    }
}
