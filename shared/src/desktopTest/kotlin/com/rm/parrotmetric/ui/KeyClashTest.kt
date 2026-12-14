package com.rm.parrotmetric.ui

import com.rm.parrotmetric.ui.sketch.SketchTool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class KeyClashTest {
    @Test
    fun fitKeyIsFreeInTheSketch() {
        val used = constraintKeys.values + sketchToolKeys.values
        assertFalse(fitKey in used)
        assertFalse("F6" in used)
    }

    @Test
    fun sketchToolKeysDoNotRepeat() {
        val keys = sketchToolKeys.values.toList()
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun modelToolsKeepClearOfFitAndDelete() {
        val keys = Tools.all.mapNotNull { it.key }
        assertEquals(keys.size, keys.toSet().size)
        assertFalse(fitKey in keys)
        assertFalse("Delete" in keys)
    }
}
