package com.rm.parrotmetric.ui.sketch

import com.rm.parrotmetric.sketch.Constraint
import com.rm.parrotmetric.sketch.Line
import com.rm.parrotmetric.sketch.ProfileCurve
import com.rm.parrotmetric.sketch.ProjectedOutline
import com.rm.parrotmetric.sketch.RegionFinder
import com.rm.parrotmetric.sketch.Sketch
import com.rm.parrotmetric.sketch.SketchPlane
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BodyEdgeSnapTest {
    private val tol = 1.0

    /** A 20 mm square face with a hole of radius 3 in its middle, and a board lying beside it. */
    private val face = ProjectedOutline(
        listOf(
            ProfileCurve(ProfileCurve.Kind.Line, 0, 0.0, 0.0, 20.0, 0.0),
            ProfileCurve(ProfileCurve.Kind.Line, 0, 20.0, 0.0, 20.0, 20.0),
            ProfileCurve(ProfileCurve.Kind.Line, 0, 20.0, 20.0, 0.0, 20.0),
            ProfileCurve(ProfileCurve.Kind.Line, 0, 0.0, 20.0, 0.0, 0.0),
            ProfileCurve(ProfileCurve.Kind.Circle, 0, 10.0, 10.0, r = 3.0),
        ),
        false, emptyList(),
    )
    private val board = ProjectedOutline(listOf(ProfileCurve(ProfileCurve.Kind.Line, 0, 40.0, 0.0, 40.0, 20.0)), true, listOf("Body 2"))

    private var gathered = 0

    private fun editor(edges: List<ProjectedOutline> = listOf(face, board)) =
        SketchEditor(SketchPlane.Top, "Sketch", Sketch(), RegionFinder { emptyList() }, snapEdges = { gathered++; edges })

    private fun SketchEditor.tap(u: Double, v: Double) {
        press(u, v, tol)
        release(u, v, tol, moved = false)
    }

    @Test
    fun snapsToEndsMiddlesCentresAndAlongWithoutBringingAnythingIn() {
        val e = editor()
        e.selectTool(SketchTool.Line)
        assertEquals(SnapKind.End, e.snap(20.3, 0.2, tol).kind)
        assertEquals(SnapKind.Middle, e.snap(10.2, 0.3, tol).kind)
        assertEquals(SnapKind.Centre, e.snap(10.3, 9.8, tol).kind)
        val along = e.snap(5.0, 0.4, tol)
        assertEquals(SnapKind.OnCurve, along.kind)
        assertEquals(0.0, along.v, 1e-12)
        assertEquals(SnapKind.OnCurve, e.snap(40.3, 7.0, tol).kind)
        e.hover(20.3, 0.2, tol)
        // Snapping and hovering bring nothing in, and the edges are gathered once.
        assertEquals(0, e.sketch.curves.size)
        assertTrue(e.sketch.links.isEmpty())
        assertEquals(1, gathered)
    }

    @Test
    fun edgesNotReadyYetAreAskedForAgain() {
        var ready = false
        var asked = 0
        val e = SketchEditor(SketchPlane.Top, "Sketch", Sketch(), RegionFinder { emptyList() }, snapEdges = { asked++; if (ready) listOf(face, board) else null })
        e.selectTool(SketchTool.Line)
        // While the edges aren't ready, nothing of the body snaps.
        assertTrue(e.snap(20.3, 0.2, tol).edge == null)
        ready = true
        assertEquals(SnapKind.End, e.snap(20.3, 0.2, tol).kind)
        val after = asked
        assertEquals(SnapKind.Middle, e.snap(10.2, 0.3, tol).kind)
        // Once got, they're kept.
        assertEquals(after, asked)
    }

    @Test
    fun aClickOnAnEdgeBringsInThatEdgeAndHoldsToIt() {
        val e = editor()
        e.selectTool(SketchTool.Line)
        e.tap(20.2, 0.1)
        e.tap(10.1, 20.2)
        val links = e.sketch.links
        assertEquals(2, links.size)
        assertEquals(listOf(0, 2), links.map { it.pick }.sorted())
        assertTrue(links.all { it.of == 5 && !it.section })
        // The two face edges and the line drawn.
        assertEquals(3, e.sketch.curves.size)
        // The line starts on the face's corner and ends on the middle of its top edge.
        val k = e.sketch.constraints.filterIsInstance<Constraint.Midpoint>().single()
        val drawn = e.sketch.curves.filterIsInstance<Line>().single { it.b === k.p }
        assertEquals(20.0, e.sketch.x(drawn.a), 1e-9)
        assertEquals(0.0, e.sketch.y(drawn.a), 1e-9)
        assertTrue(e.sketch.constraints.any { it is Constraint.Fixed && it.p === drawn.a })
    }

    @Test
    fun theSameEdgeComesInOnce() {
        val e = editor()
        e.selectTool(SketchTool.Point)
        e.tap(5.0, 0.3)
        e.tap(15.0, 0.3)
        assertEquals(1, e.sketch.links.size)
        assertEquals(1, e.sketch.curves.size)
        assertEquals(2, e.sketch.constraints.count { it is Constraint.OnLine })
    }

    @Test
    fun anotherBodysEdgeComesInTiedToThatBody() {
        val e = editor()
        e.selectTool(SketchTool.Point)
        e.tap(40.2, 19.9)
        val link = e.sketch.links.single()
        assertTrue(link.section)
        assertEquals(listOf("Body 2"), link.bodies)
        assertEquals(0, link.pick)
    }

    @Test
    fun oneUndoTakesTheEdgeBackWithWhatWasDrawn() {
        val e = editor()
        e.selectTool(SketchTool.Point)
        e.tap(5.0, 0.3)
        assertEquals(1, e.sketch.curves.size)
        e.undo()
        assertEquals(0, e.sketch.curves.size)
        assertTrue(e.sketch.links.isEmpty())
        assertEquals(1, e.sketch.points.size)
    }

    @Test
    fun aShapeLeftHalfDrawnTakesItsEdgesBack() {
        val e = editor()
        e.selectTool(SketchTool.Rectangle)
        e.tap(10.1, 9.9)
        assertEquals(1, e.sketch.links.size)
        e.endDrawing()
        assertEquals(0, e.sketch.curves.size)
        assertTrue(e.sketch.links.isEmpty())
        assertEquals(1, e.sketch.points.size)
    }

    @Test
    fun projectAfterASnapDoesNotDoubleTheEdge() {
        val e = SketchEditor(SketchPlane.Top, "Sketch", Sketch(), RegionFinder { emptyList() }, outline = { face }, snapEdges = { listOf(face, board) })
        e.selectTool(SketchTool.Point)
        e.tap(5.0, 0.3)
        e.tap(10.2, 12.9)
        val onEdge = e.sketch.constraints.filterIsInstance<Constraint.OnLine>().single().line
        e.projectOutline()
        // The face's four sides and hole once each, the snapped ones kept with what's on them.
        assertEquals(5, e.sketch.curves.size)
        assertTrue(onEdge in e.sketch.curves)
        val link = e.sketch.links.single()
        assertEquals(-1, link.pick)
        assertEquals(1, link.circles.size)
        assertTrue(link.circles.single() in e.sketch.curves)
    }

    @Test
    fun withNoBodiesNothingChanges() {
        val e = editor(emptyList())
        e.selectTool(SketchTool.Line)
        assertEquals(SnapKind.None, e.snap(20.3, 7.2, tol).kind)
        e.tap(20.0, 7.0); e.tap(30.0, 17.0)
        assertTrue(e.sketch.links.isEmpty())
        assertEquals(1, e.sketch.curves.size)
        val end = e.snap(20.1, 7.1, tol)
        assertEquals(SnapKind.End, end.kind)
        assertTrue(hypot(end.u - 20.0, end.v - 7.0) < 1e-9)
    }

    /** A cubic piece from (0, 30) to (30, 30), bowed up to y 45 in the middle. */
    private val bow = ProfileCurve(ProfileCurve.Kind.Bezier, 0, 0.0, 30.0, 30.0, 30.0, cx1 = 10.0, cy1 = 50.0, cx2 = 20.0, cy2 = 50.0)
    private val spline = ProjectedOutline(listOf(bow), false, emptyList())

    @Test
    fun aSplineEdgeSnapsAtItsEndsAndAlongIt() {
        val e = editor(listOf(spline))
        e.selectTool(SketchTool.Line)
        val end = e.snap(30.2, 30.3, tol)
        assertEquals(SnapKind.End, end.kind)
        assertEquals(30.0, end.u, 1e-9)
        val along = e.snap(15.0, 45.4, tol)
        assertEquals(SnapKind.OnCurve, along.kind)
        assertEquals(15.0, along.u, 1e-6)
        assertEquals(45.0, along.v, 1e-6)
        // Nothing else: no middle or centre.
        assertEquals(SnapKind.None, e.snap(15.0, 30.0, tol).kind)
        assertEquals(0, e.sketch.curves.size)
    }

    @Test
    fun aClickOnASplineEndBringsItInOnceAndStartsOnItsEnd() {
        val e = editor(listOf(spline))
        e.selectTool(SketchTool.Point)
        e.tap(0.1, 30.1)
        e.tap(30.1, 29.9)
        e.tap(15.0, 45.2)
        assertEquals(1, e.sketch.links.size)
        assertEquals(1, e.sketch.curves.filterIsInstance<com.rm.parrotmetric.sketch.Spline>().size)
        // The point along it is left free: nothing holds a point on a spline.
        assertTrue(e.sketch.constraints.none { it is Constraint.OnLine || it is Constraint.OnCircle })
        assertEquals(1, e.sketch.points.count { hypot(e.sketch.x(it) - 15.0, e.sketch.y(it) - 45.0) < 1e-6 })
    }

    private val ring = ProjectedOutline(listOf(ProfileCurve(ProfileCurve.Kind.Circle, 0, 50.0, 50.0, r = 5.0)), false, emptyList())
    private val rail = ProjectedOutline(listOf(ProfileCurve(ProfileCurve.Kind.Line, 0, 0.0, 80.0, 40.0, 80.0)), false, emptyList())

    @Test
    fun aLineToABodyCircleSnapsTangentAndHoldsIt() {
        val e = editor(listOf(ring))
        e.selectTool(SketchTool.Line)
        e.tap(30.0, 50.0)
        val a = kotlin.math.acos(5.0 / 20.0)
        val tx = 50.0 - 5.0 * kotlin.math.cos(a); val ty = 50.0 + 5.0 * kotlin.math.sin(a)
        val s = e.snap(tx + 0.2, ty - 0.2, tol)
        assertEquals(SnapKind.Tangent, s.kind)
        assertEquals(tx, s.u, 1e-9)
        e.tap(tx + 0.2, ty - 0.2)
        assertEquals(1, e.sketch.links.size)
        val circle = e.sketch.curves.filterIsInstance<com.rm.parrotmetric.sketch.Circle>().single()
        val line = e.sketch.curves.filterIsInstance<Line>().single()
        assertTrue(e.sketch.constraints.any { it is Constraint.OnCircle && it.p === line.b && it.curve === circle })
        assertTrue(e.sketch.constraints.any { it is Constraint.TangentJoin })
    }

    @Test
    fun aLineToABodyLineSnapsSquareAndHoldsIt() {
        val e = editor(listOf(rail))
        e.selectTool(SketchTool.Line)
        e.tap(10.0, 60.0)
        val s = e.snap(10.3, 79.8, tol)
        assertEquals(SnapKind.Perpendicular, s.kind)
        assertEquals(10.0, s.u, 1e-9)
        assertEquals(80.0, s.v, 1e-9)
        e.tap(10.3, 79.8)
        val bar = e.sketch.curves.filterIsInstance<Line>().single { it.a.let { p -> e.sketch.x(p) } != 0.0 || e.sketch.y(it.a) != 80.0 }
        assertTrue(e.sketch.constraints.any { it is Constraint.Perpendicular })
        assertTrue(e.sketch.constraints.any { it is Constraint.OnLine && it.p === bar.b })
    }

    @Test
    fun aSecondSquareSnapToTheSameEdgeDoesNotProjectItAgain() {
        val e = editor(listOf(rail))
        e.selectTool(SketchTool.Line)
        e.tap(10.0, 60.0)
        e.tap(10.3, 79.8)
        e.endDrawing()
        e.tap(30.0, 65.0)
        assertEquals(SnapKind.Perpendicular, e.snap(30.2, 79.9, tol).kind)
        e.tap(30.2, 79.9)
        assertEquals(1, e.sketch.links.size)
        assertEquals(3, e.sketch.curves.size)
        assertEquals(2, e.sketch.constraints.count { it is Constraint.Perpendicular })
    }

    @Test
    fun projectAfterASplineSnapDoesNotDoubleTheSpline() {
        val e = SketchEditor(SketchPlane.Top, "Sketch", Sketch(), RegionFinder { emptyList() }, outline = { spline }, snapEdges = { listOf(spline) })
        e.selectTool(SketchTool.Point)
        e.tap(0.1, 30.1)
        e.projectOutline()
        assertEquals(1, e.sketch.curves.filterIsInstance<com.rm.parrotmetric.sketch.Spline>().size)
        assertEquals(1, e.sketch.links.size)
    }
}
