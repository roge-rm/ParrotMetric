package com.rm.parrotmetric.ui.sketch

import com.rm.parrotmetric.sketch.Arc
import com.rm.parrotmetric.sketch.Circle
import com.rm.parrotmetric.sketch.Constraint
import com.rm.parrotmetric.sketch.Line
import com.rm.parrotmetric.sketch.RegionFinder
import com.rm.parrotmetric.sketch.Sketch
import com.rm.parrotmetric.sketch.SketchPlane
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SketchPicksTest {
    /** A 20 by 10 rectangle from the origin, its sides bottom, right, top, left, and a circle beside it. */
    private class Drawing {
        val s = Sketch()
        val p = listOf(s.addPoint(0.0, 0.0), s.addPoint(20.0, 0.0), s.addPoint(20.0, 10.0), s.addPoint(0.0, 10.0))
        val sides = (0..3).map { s.addLine(p[it], p[(it + 1) % 4]) }
        val centre = s.addPoint(40.0, 5.0)
        val circle = s.addCircle(centre, 3.0)
        val editor = SketchEditor(SketchPlane.Top, "Sketch", s, RegionFinder { emptyList() }).also { it.selectTool(SketchTool.Select) }
    }

    private fun c(curve: com.rm.parrotmetric.sketch.Curve) = SketchItem.C(curve)
    private fun pt(p: com.rm.parrotmetric.sketch.Point) = SketchItem.P(p)

    @Test
    fun dimensionPicksSort() {
        val d = Drawing()
        assertEquals(DimensionPicks.Ready, dimensionPicks(listOf(c(d.sides[0]))))
        assertEquals(DimensionPicks.Ready, dimensionPicks(listOf(c(d.circle))))
        assertEquals(DimensionPicks.Waiting, dimensionPicks(listOf(pt(d.centre))))
        assertEquals(DimensionPicks.Ready, dimensionPicks(listOf(pt(d.centre), c(d.sides[1]))))
        assertEquals(DimensionPicks.Ready, dimensionPicks(listOf(pt(d.p[0]), pt(d.centre))))
        assertEquals(DimensionPicks.Ready, dimensionPicks(listOf(c(d.sides[0]), c(d.sides[1]))))
        assertEquals(DimensionPicks.None, dimensionPicks(listOf(c(d.circle), c(d.sides[1]))))
        assertEquals(DimensionPicks.None, dimensionPicks(listOf(c(d.sides[0]), c(d.sides[1]), c(d.sides[2]))))
        assertEquals(DimensionPicks.None, dimensionPicks(emptyList()))
    }

    @Test
    fun dimensionFromAPickedCentreToASide() {
        val d = Drawing()
        val e = d.editor
        e.tap(pt(d.centre), 40.0, 5.0)
        e.selectTool(SketchTool.Dimension)
        assertNull(e.editing)
        assertEquals(listOf<SketchItem>(pt(d.centre)), e.selection.toList())
        e.tap(c(d.sides[1]), 20.0, 5.0)
        val edit = assertNotNull(e.editing)
        assertEquals("Distance", edit.label)
        assertEquals(20.0, edit.initial, 1e-9)
        assertTrue(e.commitDimension("25"))
        assertTrue(d.s.constraints.any { it is Constraint.PointLineDistance })
    }

    @Test
    fun dimensionOfAPickedLineAndThenASecond() {
        val d = Drawing()
        val e = d.editor
        e.tap(c(d.sides[0]), 5.0, 0.0)
        e.selectTool(SketchTool.Dimension)
        assertEquals("Length", e.editing?.label)
        e.tap(c(d.sides[1]), 20.0, 5.0)
        assertEquals("Angle", e.editing?.label)
    }

    @Test
    fun dimensionOfTwoPickedLines() {
        val d = Drawing()
        val e = d.editor
        e.tap(c(d.sides[0]), 5.0, 0.0)
        e.tap(c(d.sides[1]), 20.0, 5.0)
        e.selectTool(SketchTool.Dimension)
        assertEquals("Angle", e.editing?.label)
    }

    @Test
    fun dimensionDropsPicksThatDontSuit() {
        val d = Drawing()
        val e = d.editor
        e.tap(c(d.circle), 43.0, 5.0)
        e.tap(c(d.sides[0]), 5.0, 0.0)
        e.selectTool(SketchTool.Dimension)
        assertNull(e.editing)
        assertTrue(e.selection.isEmpty())
    }

    @Test
    fun cornerPicksSort() {
        val d = Drawing()
        val ready = assertIs<CornerPicks.Ready>(cornerPicks(d.s, listOf(pt(d.p[0]), pt(d.p[2]))))
        assertEquals(listOf(d.p[0], d.p[2]), ready.corners)
        assertEquals(listOf(d.p[1]), assertIs<CornerPicks.Ready>(cornerPicks(d.s, listOf(c(d.sides[0]), c(d.sides[1])))).corners)
        assertEquals(d.sides[0], assertIs<CornerPicks.Waiting>(cornerPicks(d.s, listOf(c(d.sides[0])))).line)
        assertNull(cornerPicks(d.s, listOf(c(d.circle))))
        assertNull(cornerPicks(d.s, listOf(pt(d.centre))))
        assertNull(cornerPicks(d.s, emptyList()))
        assertEquals(d.p[1], cornerWith(d.s, d.sides[0], c(d.sides[1])))
        assertEquals(d.p[0], cornerWith(d.s, d.sides[0], c(d.sides[3])))
        assertNull(cornerWith(d.s, d.sides[0], c(d.sides[2])))
        assertEquals(d.p[1], cornerWith(d.s, d.sides[0], pt(d.p[1])))
    }

    @Test
    fun roundPickedCorners() {
        val d = Drawing()
        val e = d.editor
        e.tap(pt(d.p[0]), 0.0, 0.0)
        e.tap(pt(d.p[2]), 20.0, 10.0)
        e.startCornerFillet()
        assertEquals("Radius", e.editing?.label)
        assertTrue(e.commitDimension("2"))
        assertEquals(2, d.s.curves.count { it is Arc })
    }

    @Test
    fun cutCornerWaitsForTheOtherLine() {
        val d = Drawing()
        val e = d.editor
        e.tap(c(d.sides[0]), 10.0, 0.0)
        e.startCornerChamfer()
        assertIs<SketchEditor.Waiting.Corner>(e.waiting)
        assertNull(e.editing)
        e.tap(c(d.sides[2]), 10.0, 10.0)
        assertNotNull(e.waiting)
        e.tap(c(d.sides[1]), 20.0, 5.0)
        assertNull(e.waiting)
        assertEquals("Distance", e.editing?.label)
        assertTrue(e.commitDimension("1"))
        assertEquals(5, d.s.curves.count { it is Line })
    }

    @Test
    fun mirrorPicksSort() {
        val d = Drawing()
        val guide = d.s.addLine(d.s.addPoint(30.0, -10.0), d.s.addPoint(30.0, 20.0), construction = true)
        val ready = assertIs<MirrorPicks.Ready>(mirrorPicks(listOf(c(d.circle), c(guide))))
        assertEquals(guide, ready.axis)
        assertEquals(listOf<com.rm.parrotmetric.sketch.Curve>(d.circle), ready.shapes)
        assertIs<MirrorPicks.Waiting>(mirrorPicks(listOf(c(d.circle), c(d.sides[1]))))
        assertIs<MirrorPicks.Waiting>(mirrorPicks(listOf(c(guide))))
        assertNull(mirrorPicks(listOf(pt(d.centre))))
    }

    @Test
    fun mirrorWaitsForItsLine() {
        val d = Drawing()
        val e = d.editor
        e.tap(c(d.circle), 43.0, 5.0)
        e.mirrorSelection()
        assertIs<SketchEditor.Waiting.Mirror>(e.waiting)
        e.tap(c(d.sides[1]), 20.0, 5.0)
        assertNull(e.waiting)
        assertEquals(2, d.s.curves.count { it is Circle })
    }

    @Test
    fun deletingWhileMirrorWaitsEndsTheWait() {
        val d = Drawing()
        val e = d.editor
        e.tap(c(d.circle), 43.0, 5.0)
        e.mirrorSelection()
        assertNotNull(e.waiting)
        e.deleteSelection()
        assertNull(e.waiting)
        e.tap(c(d.sides[1]), 20.0, 5.0)
        assertEquals(0, d.s.curves.count { it is Circle })
        assertTrue(d.s.constraints.none { it is Constraint.Symmetric })
    }

    @Test
    fun mirrorAcrossAPickedConstructionLine() {
        val d = Drawing()
        val guide = d.s.addLine(d.s.addPoint(30.0, -10.0), d.s.addPoint(30.0, 20.0), construction = true)
        val e = d.editor
        e.tap(c(d.circle), 43.0, 5.0)
        e.tap(c(guide), 30.0, 0.0)
        e.mirrorSelection()
        assertNull(e.waiting)
        assertEquals(2, d.s.curves.count { it is Circle })
    }

    @Test
    fun trimAPickedCurveWhereItWasPicked() {
        val s = Sketch()
        val across = s.addLine(s.addPoint(0.0, 0.0), s.addPoint(10.0, 0.0))
        s.addLine(s.addPoint(5.0, -5.0), s.addPoint(5.0, 5.0))
        val e = SketchEditor(SketchPlane.Top, "Sketch", s, RegionFinder { emptyList() }).also { it.selectTool(SketchTool.Select) }
        assertNull(editPick(SketchTool.Trim, s, listOf(c(across)), null))
        e.tap(c(across), 8.0, 0.0)
        e.selectTool(SketchTool.Trim)
        assertEquals(SketchTool.Trim, e.tool)
        val lines = s.curves.filterIsInstance<Line>().map { s.length(it) }.sorted()
        assertEquals(listOf(5.0, 10.0), lines.map { kotlin.math.round(it * 1e6) / 1e6 })
    }

    @Test
    fun extendTakesTheOnlyFreeEnd() {
        val d = Drawing()
        val loose = d.s.addLine(d.s.addPoint(-10.0, 5.0), d.s.addPoint(-5.0, 5.0))
        assertNull(editPick(SketchTool.Extend, d.s, listOf(c(loose)), null))
        val joined = d.s.addLine(d.p[2], d.s.addPoint(25.0, 10.0))
        val (curve, at) = assertNotNull(editPick(SketchTool.Extend, d.s, listOf(c(joined)), null))
        assertEquals(joined, curve)
        assertTrue(at.first > 24.0)
        assertNull(editPick(SketchTool.Extend, d.s, listOf(c(d.circle)), 43.0 to 5.0))
        assertNull(editPick(SketchTool.Break, d.s, listOf(c(d.circle), c(loose)), 0.0 to 0.0))
    }

    @Test
    fun constraintKeyBeforeTheSecondPick() {
        assertTrue(constraintCanWait(listOf("Parallel"), listOf(c(Drawing().sides[0]))))
        val d = Drawing()
        assertTrue(constraintCanWait(listOf("Horizontal"), listOf(pt(d.centre))))
        assertTrue(constraintCanWait(listOf("On line", "On circle"), listOf(pt(d.centre))))
        assertTrue(constraintCanWait(listOf("Symmetric"), listOf(pt(d.p[0]), pt(d.p[2]))))
        assertTrue(!constraintCanWait(listOf("Parallel"), listOf(pt(d.centre))))
        assertTrue(!constraintCanWait(listOf("Parallel"), listOf(c(d.sides[0]), c(d.sides[1]))))
        assertTrue(!constraintCanWait(listOf("Concentric"), listOf(c(d.sides[0]))))
        assertTrue(!constraintCanWait(listOf("Parallel"), emptyList()))

        val e = d.editor
        e.tap(c(d.sides[0]), 10.0, 0.0)
        e.waitForConstraint(listOf("Equal"))
        e.tap(c(d.sides[2]), 10.0, 10.0)
        assertNull(e.waiting)
        assertTrue(d.s.constraints.any { it is Constraint.Equal })
    }

    @Test
    fun waitableConstraintsByWhatIsPicked() {
        val d = Drawing()
        val e = d.editor
        assertEquals(emptyList(), e.waitableConstraints())
        e.tap(c(d.sides[0]), 10.0, 0.0)
        val line = e.waitableConstraints()
        for (l in listOf("Parallel", "Perpendicular", "Collinear", "Equal", "Tangent", "On line", "Midpoint")) assertTrue(l in line, l)
        assertTrue("Horizontal" !in line)
        e.waitForConstraint(listOf("Parallel"))
        e.tap(c(d.sides[2]), 10.0, 10.0)
        assertTrue(d.s.constraints.any { it is Constraint.Parallel })

        val f = Drawing()
        f.editor.tap(pt(f.centre), 40.0, 5.0)
        val one = f.editor.waitableConstraints()
        for (l in listOf("Coincident", "Horizontal", "Vertical", "On line", "On circle", "Midpoint", "Symmetric")) assertTrue(l in one, l)
    }
}
