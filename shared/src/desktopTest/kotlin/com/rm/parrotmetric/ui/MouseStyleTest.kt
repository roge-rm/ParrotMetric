package com.rm.parrotmetric.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class MouseStyleTest {
    private fun act(style: MouseStyle, button: Int, shift: Boolean = false, ctrl: Boolean = false) =
        mouseDragAction(style, button, shift, ctrl)

    @Test fun defaultStyle() {
        assertEquals(DragAction.Orbit, act(MouseStyle.RightOrbits, 2))
        assertEquals(DragAction.Pan, act(MouseStyle.RightOrbits, 2, shift = true))
        assertEquals(DragAction.Pan, act(MouseStyle.RightOrbits, 3))
        assertEquals(DragAction.Orbit, act(MouseStyle.RightOrbits, 3, shift = true))
    }

    @Test fun middleStyles() {
        assertEquals(DragAction.Orbit, act(MouseStyle.MiddleOrbitsShift, 3))
        assertEquals(DragAction.Pan, act(MouseStyle.MiddleOrbitsShift, 3, shift = true))
        assertEquals(DragAction.None, act(MouseStyle.MiddleOrbitsShift, 2))
        assertEquals(DragAction.Orbit, act(MouseStyle.MiddleOrbitsCtrl, 3, shift = true))
        assertEquals(DragAction.Pan, act(MouseStyle.MiddleOrbitsCtrl, 3, ctrl = true))
        assertEquals(DragAction.None, act(MouseStyle.MiddleOrbitsCtrl, 2, ctrl = true))
    }

    @Test fun rightPans() {
        assertEquals(DragAction.Pan, act(MouseStyle.RightPans, 2))
        assertEquals(DragAction.Orbit, act(MouseStyle.RightPans, 2, ctrl = true))
        assertEquals(DragAction.Pan, act(MouseStyle.RightPans, 3))
    }

    @Test fun leftNeverMovesTheView() {
        for (s in MouseStyle.entries) assertEquals(DragAction.None, act(s, 1, shift = true, ctrl = true))
    }
}
