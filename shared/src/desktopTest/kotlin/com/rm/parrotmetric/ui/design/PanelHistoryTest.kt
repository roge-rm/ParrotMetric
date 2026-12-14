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
}
