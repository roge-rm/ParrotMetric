package com.rm.parrotmetric.ui.design

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PanelHistoryTest {
    private var clock = 0L
    private var value = 20
    private val panel = Any()
    private fun history() = PanelHistory(1000) { clock }

    private fun edit(h: PanelHistory, key: String, to: Int, of: Any = panel) {
        val from = value
        value = to
        h.record(of, key, { value = from }, { value = to })
    }

    @Test fun undoAndRedoStepThroughEdits() {
        val h = history()
        edit(h, "a", 30)
        clock += 5000
        edit(h, "b", 40)
        assertTrue(h.undo(panel)); assertEquals(30, value)
        assertTrue(h.undo(panel)); assertEquals(20, value)
        assertFalse(h.canUndo(panel))
        assertFalse(h.undo(panel))
        assertTrue(h.redo(panel)); assertEquals(30, value)
        assertTrue(h.redo(panel)); assertEquals(40, value)
        assertFalse(h.redo(panel))
    }

    @Test fun editsInABurstOnOneFieldAreOneStep() {
        val h = history()
        edit(h, "a", 4)
        clock += 400
        edit(h, "a", 40)
        h.undo(panel)
        assertEquals(20, value)
        assertFalse(h.canUndo(panel))
        h.redo(panel)
        assertEquals(40, value)
    }

    @Test fun anotherFieldIsAnotherStep() {
        val h = history()
        edit(h, "a", 4)
        edit(h, "b", 5)
        h.undo(panel)
        assertEquals(4, value)
    }

    @Test fun anEditAfterUndoDropsTheRedo() {
        val h = history()
        edit(h, "a", 30)
        clock += 5000
        h.undo(panel)
        clock += 5000
        edit(h, "a", 50)
        assertFalse(h.canRedo(panel))
    }

    @Test fun anotherPanelStartsAfresh() {
        val h = history()
        edit(h, "a", 30)
        val other = Any()
        assertFalse(h.canUndo(other))
        edit(h, "a", 31, other)
        assertFalse(h.canUndo(panel))
        assertTrue(h.canUndo(other))
        assertFalse(h.canUndo(null))
    }

    private class Draft { var op = "Join"; var cut = false; val exprs = mutableMapOf<String, String>() }

    private fun choose(h: PanelHistory, d: Draft, key: String, change: () -> Unit) =
        h.recordSettings(d, key, listOf(d::op, d::cut), d.exprs, {}, change)

    @Test fun aChoiceOfSeveralSettingsUndoesTogether() {
        val h = history()
        val d = Draft()
        d.exprs["size"] = "w/2"
        choose(h, d, "op") { d.op = "Cut"; d.cut = true; d.exprs.remove("size") }
        assertTrue(h.undo(d))
        assertEquals("Join", d.op); assertFalse(d.cut); assertEquals("w/2", d.exprs["size"])
        assertTrue(h.redo(d))
        assertEquals("Cut", d.op); assertTrue(d.cut); assertEquals(null, d.exprs["size"])
    }

    @Test fun choosingWhatsAlreadyChosenRecordsNothing() {
        val h = history()
        val d = Draft()
        choose(h, d, "op") { d.op = "Join" }
        assertFalse(h.canUndo(d))
    }

    @Test fun choicesAndTypedValuesAreSeparateSteps() {
        val h = history()
        val d = Draft()
        edit(h, "size", 30, d)
        choose(h, d, "op") { d.op = "Cut" }
        h.undo(d)
        assertEquals("Join", d.op); assertEquals(30, value)
        h.undo(d)
        assertEquals(20, value)
    }

    private class Construction {
        var kind = "Edge"; var edge: String? = "E1"; var points = listOf<String>(); var pickingPivot = false
        val exprs = mutableMapOf<String, String>()
        val picks get() = listOf(::edge, ::points, ::pickingPivot)
    }

    @Test fun aKindChangePutsItsPicksBackOnUndo() {
        val h = history()
        val d = Construction()
        // Switching kind takes new picks from the selection, as setConstructionKind does.
        h.recordSettings(d, "kind", listOf(d::kind) + d.picks, d.exprs, {}) { d.kind = "TwoPoints"; d.edge = null; d.points = listOf("C1", "C2") }
        assertTrue(h.undo(d))
        assertEquals("Edge", d.kind); assertEquals("E1", d.edge); assertEquals(emptyList(), d.points)
        assertTrue(h.redo(d))
        assertEquals("TwoPoints", d.kind); assertEquals(null, d.edge); assertEquals(listOf("C1", "C2"), d.points)
    }

    /** A tap in the view, as DesignEditor.selectionChanged records it. */
    private fun tap(h: PanelHistory, d: Construction, change: () -> Unit) = h.recordPicks(d, d.picks, {}, change)

    @Test fun undoingAPickModeTakesBackTheTapThenTheMode() {
        val h = history()
        val d = Construction()
        h.recordSettings(d, "pickingPivot", d.picks, d.exprs, {}) { d.pickingPivot = true }
        // A tap picks the pivot and ends the mode.
        tap(h, d) { d.edge = "E2"; d.pickingPivot = false }
        assertTrue(h.undo(d))
        assertEquals("E1", d.edge); assertTrue(d.pickingPivot)
        assertTrue(h.undo(d))
        assertEquals("E1", d.edge); assertFalse(d.pickingPivot)
        assertFalse(h.canUndo(d))
        assertTrue(h.redo(d)); assertTrue(d.pickingPivot); assertEquals("E1", d.edge)
        assertTrue(h.redo(d)); assertFalse(d.pickingPivot); assertEquals("E2", d.edge)
    }

    private class Fillet {
        var kind = "Radius"; var edges = listOf<String>()
        val exprs = mutableMapOf<String, String>()
        val picks get() = listOf(::edges)
    }

    @Test fun aTapAfterASettingKeepsBothThroughUndoAndRedo() {
        val h = history()
        val d = Fillet()
        h.recordPicks(d, d.picks, {}) { d.edges = listOf("A") }
        h.recordSettings(d, "kind", listOf(d::kind) + d.picks, d.exprs, {}) { d.kind = "StartToEnd" }
        h.recordPicks(d, d.picks, {}) { d.edges = listOf("A", "B") }
        assertTrue(h.undo(d))
        assertEquals("StartToEnd", d.kind); assertEquals(listOf("A"), d.edges)
        assertTrue(h.undo(d))
        assertEquals("Radius", d.kind); assertEquals(listOf("A"), d.edges)
        assertTrue(h.redo(d)); assertTrue(h.redo(d))
        assertEquals("StartToEnd", d.kind); assertEquals(listOf("A", "B"), d.edges)
    }

    @Test fun eachTapIsUndoneOnItsOwn() {
        val h = history()
        val d = Fillet()
        h.recordPicks(d, d.picks, {}) { d.edges = listOf("A") }
        h.recordPicks(d, d.picks, {}) { d.edges = listOf("A", "B") }
        // A tap that picks nothing new records nothing.
        h.recordPicks(d, d.picks, {}) { }
        assertTrue(h.undo(d)); assertEquals(listOf("A"), d.edges)
        assertTrue(h.undo(d)); assertEquals(emptyList(), d.edges)
        assertFalse(h.canUndo(d))
    }

    private fun dragger(h: PanelHistory, d: Any) = PanelDrag(h, d, "slider", { value }, { value = it as Int }) {}

    private fun slide(drag: PanelDrag, values: List<Int>) {
        for (v in values) { drag.start(); value = v }
        drag.end()
    }

    @Test fun aDragIsOneUndoStep() {
        val h = history()
        val d = Construction()
        slide(dragger(h, d), listOf(21, 25, 40, 55))
        assertTrue(h.undo(d)); assertEquals(20, value)
        assertFalse(h.canUndo(d))
        assertTrue(h.redo(d)); assertEquals(55, value)
    }

    @Test fun twoDragsAreTwoSteps() {
        val h = history()
        val d = Construction()
        val drag = dragger(h, d)
        slide(drag, listOf(30))
        clock += 5000
        slide(drag, listOf(35, 50))
        h.undo(d); assertEquals(30, value)
        h.undo(d); assertEquals(20, value)
    }

    @Test fun aDragBackToWhereItStartedRecordsNothing() {
        val h = history()
        val d = Construction()
        val drag = dragger(h, d)
        slide(drag, listOf(30, 20))
        assertFalse(h.canUndo(d))
        // Let go with no drag before it: nothing.
        drag.end()
        assertFalse(h.canUndo(d))
    }

    @Test fun undoDuringADragUndoesTheDragFirst() {
        val h = history()
        val d = Construction()
        edit(h, "a", 30, d)
        clock += 5000
        val drag = dragger(h, d)
        drag.start(); value = 45; drag.start(); value = 60
        assertTrue(h.undo(d)); assertEquals(30, value)
        // Let go after the undo: nothing more is recorded, and redo still has the drag.
        drag.end()
        assertTrue(h.redo(d)); assertEquals(60, value)
        assertTrue(h.undo(d)); assertTrue(h.undo(d)); assertEquals(20, value)
    }

    @Test fun movingOnAfterAnUndoMidDragIsAnotherStep() {
        val h = history()
        val d = Construction()
        val drag = dragger(h, d)
        drag.start(); value = 40
        assertTrue(h.undo(d)); assertEquals(20, value)
        // The handle is still held: the next move starts a fresh step from the undone value.
        drag.start(); value = 50
        drag.end()
        assertTrue(h.undo(d)); assertEquals(20, value)
        assertFalse(h.canUndo(d))
        assertTrue(h.redo(d)); assertEquals(50, value)
    }

    @Test fun aCancelledDragRecordsNothing() {
        val h = history()
        val d = Construction()
        val drag = dragger(h, d)
        drag.start(); value = 40
        drag.cancel()
        assertFalse(h.canUndo(d))
        // Undo after it doesn't end it again.
        assertFalse(h.undo(d))
        assertEquals(40, value)
    }
}
