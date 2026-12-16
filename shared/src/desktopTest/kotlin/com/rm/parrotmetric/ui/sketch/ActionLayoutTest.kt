package com.rm.parrotmetric.ui.sketch

import kotlin.test.Test
import kotlin.test.assertEquals

class ActionLayoutTest {
    private val named = 2400f
    private val icons = 800f

    @Test fun mouseGetsNamesOnAWideWindow() {
        assertEquals(ActionLayout.Named, actionLayout(1250f, named, icons, mouse = true))
        assertEquals(ActionLayout.Named, actionLayout(1900f, named, icons, mouse = true))
        assertEquals(ActionLayout.Icons, actionLayout(1000f, named, icons, mouse = true))
        assertEquals(ActionLayout.Groups, actionLayout(600f, named, icons, mouse = true))
    }

    @Test fun touchGetsNamesOnlyOnOneRow() {
        assertEquals(ActionLayout.Icons, actionLayout(1250f, named, icons, mouse = false))
        assertEquals(ActionLayout.Icons, actionLayout(1900f, named, icons, mouse = false))
        assertEquals(ActionLayout.Named, actionLayout(2400f, named, icons, mouse = false))
        assertEquals(ActionLayout.Groups, actionLayout(600f, named, icons, mouse = false))
    }
}
