package com.rm.parrotmetric.ui.design

import com.rm.parrotmetric.design.Kernel
import com.rm.parrotmetric.design.PlaneRef
import com.rm.parrotmetric.design.SketchFeature
import com.rm.parrotmetric.io.DesignFile
import com.rm.parrotmetric.sketch.RegionFinder
import com.rm.parrotmetric.sketch.Sketch
import com.rm.parrotmetric.sketch.SketchPlane
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The step picked in the history list and the copied step don't carry over to another design. */
class StepPickTest {
    /** Answers every call with nothing: these tests never build. */
    private inline fun <reified T> nothing(): T = java.lang.reflect.Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, m, _ ->
        when (m.returnType) {
            java.lang.Boolean.TYPE -> false
            Integer.TYPE -> 0
            java.lang.Long.TYPE -> 0L
            java.lang.Float.TYPE -> 0f
            java.lang.Double.TYPE -> 0.0
            List::class.java -> emptyList<Any>()
            else -> null
        }
    } as T

    /** An editor whose rebuilds never run, as its scope is already cancelled. */
    private fun editor(): DesignEditor {
        val e = DesignEditor(nothing<Kernel>(), RegionFinder { emptyList() }, nothing<Viewport>(), CoroutineScope(Job().apply { cancel() }))
        e.design.add(SketchFeature(e.design.newId(), "Sketch 1", PlaneRef.Fixed(SketchPlane.Top), Sketch()))
        return e
    }

    private fun picked(e: DesignEditor): Int {
        val id = e.design.features.first().id
        e.pickStep(id)
        assertEquals(id, e.selectedStep)
        assertTrue(e.copyStep(id))
        assertTrue(e.canPasteStep)
        return id
    }

    @Test fun openingAnotherDesignForgetsThePickedStep() {
        val e = editor()
        picked(e)
        val other = com.rm.parrotmetric.design.Design()
        other.add(SketchFeature(other.newId(), "Other", PlaneRef.Fixed(SketchPlane.Front), Sketch()))
        e.openFile(DesignFile.write(other, "Other"))
        assertNull(e.selectedStep)
        assertFalse(e.canPasteStep)
        // Delete with nothing picked leaves the new design alone.
        assertFalse(e.deletePicked())
        assertEquals(listOf("Other"), e.design.features.map { it.name })
    }

    @Test fun aNewDesignForgetsThePickedStep() {
        val e = editor()
        picked(e)
        e.newDesign()
        assertNull(e.selectedStep)
        assertFalse(e.canPasteStep)
    }
}
