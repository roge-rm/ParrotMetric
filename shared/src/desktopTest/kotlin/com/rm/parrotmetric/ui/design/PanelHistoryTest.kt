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
}
