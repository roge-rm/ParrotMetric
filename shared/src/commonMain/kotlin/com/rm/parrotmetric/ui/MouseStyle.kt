package com.rm.parrotmetric.ui

/** What a mouse drag does to the 3D view. */
enum class DragAction { Orbit, Pan, None }

/** Which buttons and keys turn and move the view with a mouse. The left button always picks and drags a box. */
enum class MouseStyle(val label: String, val hint: String) {
    RightOrbits("Right drag turns, middle drag pans", "Right drag: rotate · Middle or Shift + right drag: pan"),
    MiddleOrbitsShift("Middle drag turns, Shift + middle pans", "Middle drag: rotate · Shift + middle drag: pan"),
    MiddleOrbitsCtrl("Middle drag turns, Ctrl + middle pans", "Middle drag: rotate · Ctrl + middle drag: pan"),
    RightPans("Right drag pans, Ctrl + right turns", "Right or middle drag: pan · Ctrl + right drag: rotate"),
}

/** What dragging [button] (2 right, 3 middle) does in [style] with the given keys held when it went down. */
fun mouseDragAction(style: MouseStyle, button: Int, shift: Boolean, ctrl: Boolean): DragAction = when (style) {
    MouseStyle.RightOrbits -> when (button) {
        2 -> if (shift) DragAction.Pan else DragAction.Orbit
        3 -> if (shift) DragAction.Orbit else DragAction.Pan
        else -> DragAction.None
    }
    MouseStyle.MiddleOrbitsShift -> if (button == 3) (if (shift) DragAction.Pan else DragAction.Orbit) else DragAction.None
    MouseStyle.MiddleOrbitsCtrl -> if (button == 3) (if (ctrl) DragAction.Pan else DragAction.Orbit) else DragAction.None
    MouseStyle.RightPans -> when (button) {
        2 -> if (ctrl) DragAction.Orbit else DragAction.Pan
        3 -> DragAction.Pan
        else -> DragAction.None
    }
}

/** The mouse settings the view gestures read; set from the saved settings by the model screen. */
object MouseSettings {
    var style = MouseStyle.RightOrbits
    /** The wheel zooms towards the pointer; off zooms about the centre of the view. */
    var wheelAtPointer = true
}
