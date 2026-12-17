package com.rm.parrotmetric.ui.design

import com.rm.parrotmetric.design.ExtrudeFeature
import com.rm.parrotmetric.design.Kernel
import com.rm.parrotmetric.design.Operation
import com.rm.parrotmetric.design.PlaneRef
import com.rm.parrotmetric.design.RegionRef
import com.rm.parrotmetric.design.SketchFeature
import com.rm.parrotmetric.sketch.RegionFinder
import com.rm.parrotmetric.sketch.Sketch
import com.rm.parrotmetric.sketch.SketchPlane
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The bodies a sketch's Project body can name are those made before its step. */
class ShownNamesAtTest {
    private var handles = 0L

    /** A kernel that hands out a new body handle for each extrude and answers everything else with nothing. */
    private inline fun <reified T> fake(): T = java.lang.reflect.Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, m, _ ->
        when {
            m.name == "extrude" -> ++handles
            m.returnType == java.lang.Boolean.TYPE -> false
            m.returnType == Integer.TYPE -> 0
            m.returnType == java.lang.Long.TYPE -> 0L
            m.returnType == java.lang.Double.TYPE -> 0.0
            m.returnType == List::class.java -> emptyList<Any>()
            m.returnType == DoubleArray::class.java -> DoubleArray(6)
            m.returnType == Map::class.java -> emptyMap<Any, Any>()
            else -> null
        }
    } as T

    @Test
    fun aBodyMadeByALaterStepIsNotNamed() {
        val e = DesignEditor(fake<Kernel>(), RegionFinder { emptyList() }, fake<Viewport>(), CoroutineScope(Dispatchers.Unconfined))
        val d = e.design
        val s1 = d.newId(); d.add(SketchFeature(s1, "Sketch 1", PlaneRef.Fixed(SketchPlane.Top), Sketch()))
        d.add(ExtrudeFeature(d.newId(), "Extrude 1", s1, listOf(RegionRef(emptyList(), 0.0, 0.0)), 5.0, 0.0, Operation.NewBody))
        val s2 = d.newId(); d.add(SketchFeature(s2, "Sketch 2", PlaneRef.Fixed(SketchPlane.Top), Sketch()))
        d.add(ExtrudeFeature(d.newId(), "Extrude 2", s2, listOf(RegionRef(emptyList(), 0.0, 0.0)), 5.0, 0.0, Operation.NewBody))
        e.rebuild()
        val end = System.currentTimeMillis() + 10_000
        while ((e.busy || e.built == null) && System.currentTimeMillis() < end) Thread.sleep(20)
        assertEquals(2, e.shownNamesAt(null).size)
        assertEquals(0, e.shownNamesAt(s1).size)
        assertEquals(1, e.shownNamesAt(s2).size)
        assertTrue(e.shownNamesAt(s2).single() in e.shownNamesAt(null))
    }
}
