package com.rm.parrotmetric.design

import com.rm.parrotmetric.sketch.Sketch
import com.rm.parrotmetric.sketch.SketchPlane
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StepOrderTest {
    private fun sketch(d: Design, name: String, plane: PlaneRef = PlaneRef.Fixed(SketchPlane.Top)) =
        SketchFeature(d.newId(), name, plane, Sketch()).also { d.add(it) }

    private fun extrude(d: Design, sketchId: Int, op: Operation = Operation.NewBody) =
        ExtrudeFeature(d.newId(), "Extrude", sketchId, emptyList(), 5.0, 0.0, op).also { d.add(it) }

    @Test
    fun aStepKnowsWhatItUsesAndWhatUsesIt() {
        val d = Design()
        val s = sketch(d, "A")
        val e = extrude(d, s.id)
        val f = FilletFeature(d.newId(), "Fillet", listOf("F${e.id}.s3"), 1.0).also { d.add(it) }
        assertEquals(setOf(s.id), d.uses(e.id))
        assertEquals(setOf(e.id), d.uses(f.id))
        assertEquals(setOf(e.id), d.usedBy(s.id))
        assertEquals(setOf(f.id), d.usedBy(e.id))
    }

    @Test
    fun sketchesMoveButNotPastWhatTheyUseOrWhatUsesThem() {
        val d = Design()
        val s1 = sketch(d, "A")
        val e1 = extrude(d, s1.id)
        val s2 = sketch(d, "B")
        val e2 = extrude(d, s2.id, Operation.Join)
        // B can go up to just after the first extrude's place but not below its own extrude.
        assertEquals(0..2, d.moveRange(s2.id))
        assertTrue(d.moveStep(s2.id, 0))
        assertEquals(listOf(s2.id, s1.id, e1.id, e2.id), d.features.map { it.id })
        assertFalse(d.canMove(s2.id, 3))
        // The first sketch can swap with the other sketch but not go below its extrude.
        assertEquals(0..1, d.moveRange(s1.id))
        // Extrudes keep their order as they work on bodies.
        assertEquals(2..2, d.moveRange(e1.id))
        assertNull(d.moveRange(99))
    }

    @Test
    fun aStepStaysOnItsSideOfTheMarker() {
        val d = Design()
        val a = sketch(d, "A")
        val b = sketch(d, "B")
        val c = sketch(d, "C")
        d.moveMarker(2)
        assertEquals(0..1, d.moveRange(a.id))
        assertEquals(2..2, d.moveRange(c.id))
        d.moveMarker(3)
        assertEquals(0..2, d.moveRange(b.id))
        d.moveStep(a.id, 2)
        assertEquals(listOf(b.id, c.id, a.id), d.features.map { it.id })
        assertEquals(3, d.marker)
    }

    @Test
    fun aSketchOnAConstructionPlaneStaysBelowThePlane() {
        val d = Design()
        val plane = PlaneFeature(d.newId(), "Plane", PlaneFeature.Kind.Offset, PlaneRef.Fixed(SketchPlane.Top), 5.0, 0.0, false, null).also { d.add(it) }
        val s = sketch(d, "On plane", PlaneRef.Construction(plane.id))
        assertEquals(1..1, d.moveRange(s.id))
        assertEquals(0..0, d.moveRange(plane.id))
    }
}
