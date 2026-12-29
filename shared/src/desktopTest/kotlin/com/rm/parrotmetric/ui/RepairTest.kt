package com.rm.parrotmetric.ui

import com.rm.parrotmetric.drawing.DimensionKind
import com.rm.parrotmetric.drawing.DrawingDimension
import com.rm.parrotmetric.sketch.*
import com.rm.parrotmetric.ui.drawing.reattach
import com.rm.parrotmetric.ui.sketch.SketchEditor
import com.rm.parrotmetric.ui.sketch.SketchItem
import com.rm.parrotmetric.ui.sketch.SketchTool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RepairTest {
    @Test
    fun reattachKeepsOffsetAndKindWherePossible() {
        val old = DrawingDimension(1, 3, DimensionKind.Aligned, 0.0, 2.0, 8.0, 2.0, -5.0)
        val next = DrawingDimension(2, 4, DimensionKind.Horizontal, 1.0, 1.0, 9.0, 1.0)
        assertEquals(next.copy(id = 1, kind = old.kind, offset = -5.0), old.reattach(next))
        val hole = next.copy(kind = DimensionKind.Hole)
        assertEquals(hole.copy(id = 1), old.reattach(hole))
    }

    @Test
    fun replaceThenDetachAndUndo() {
        fun side(x: Double) = listOf(ProfileCurve(ProfileCurve.Kind.Line, 0, x, 0.0, x, 10.0))
        val s = Sketch()
        val old = SketchOps.project(s, side(5.0), true, listOf("old"), pick = 0)
        s.links += old
        val editor = SketchEditor(SketchPlane.Top, "Sketch", s, RegionFinder { emptyList() },
            snapEdges = { listOf(ProjectedOutline(side(30.0), true, listOf("new"))) })
        editor.selectTool(SketchTool.Select)
        val edge = SketchItem.C(s.curves.single())
        editor.tap(edge)
        editor.repairProjection()
        editor.press(30.0, 5.0, 1.0)
        editor.release(30.0, 5.0, 1.0, moved = false)
        assertEquals(listOf("new"), s.links.single().bodies)
        editor.tap(edge)
        editor.detachProjection()
        assertTrue(s.links.isEmpty())
        assertEquals(30.0, s.x(old.points.first()), 1e-6)
        editor.undo()
        assertEquals(listOf("new"), s.links.single().bodies)
        editor.undo()
        assertEquals(old, s.links.single())
        assertEquals(5.0, s.x(old.points.first()), 1e-6)
    }
}
