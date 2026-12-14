package com.rm.parrotmetric.ui.design

import androidx.compose.ui.geometry.Offset
import com.rm.parrotmetric.sketch.Vec3
import com.rm.parrotmetric.ui.sketch.CameraState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class DragHandleTest {
    private val alongX = HandleLine(Vec3(0.0, 0.0, 0.0), Vec3(1.0, 0.0, 0.0), 1.0)

    @Test fun nearestPointToARay() {
        assertEquals(3.0, HandleMaths.along(alongX, Vec3(3.0, 5.0, -10.0), Vec3(3.0, 5.0, 10.0))!!, 1e-9)
        // A slanted ray crossing the line's plane at x = -2.
        assertEquals(-2.0, HandleMaths.along(alongX, Vec3(-4.0, 0.0, -2.0), Vec3(0.0, 0.0, 2.0))!!, 1e-9)
    }

    @Test fun lineAlongTheRayGivesNothing() {
        val alongZ = HandleLine(Vec3(1.0, 1.0, 0.0), Vec3(0.0, 0.0, 1.0), 1.0)
        assertNull(HandleMaths.along(alongZ, Vec3(0.0, 0.0, -10.0), Vec3(0.0, 0.0, 10.0)))
    }

    @Test fun handleStaysUnderThePointer() {
        // Looking straight down -z with no scaling: x and y map straight to the screen.
        val identity = FloatArray(16) { if (it % 5 == 0) 1f else 0f }
        val rays = ViewRays(CameraState(0f, 0f, 200f, 200f, identity))
        val line = HandleLine(Vec3(-0.5, 0.0, 0.0), Vec3(1.0, 0.0, 0.0), 2.0)
        val start = rays.toScreen(line.at(0.4))!!
        val startAlong = assertNotNull(rays.along(line, start))
        val moved = start + Offset(30f, 7f)
        val value = HandleMaths.dragged(line, 0.4, startAlong, rays.along(line, moved)!!)
        // 30 pixels is 0.3 along the line, and the value is twice that.
        assertEquals(1.0, value, 1e-5)
        assertEquals(moved.x, rays.toScreen(line.at(value))!!.x, 1e-3f)
    }

    @Test fun stepsAreRound() {
        assertEquals(0.001, HandleMaths.step(0.0004))
        assertEquals(0.05, HandleMaths.step(0.03), 1e-12)
        assertEquals(0.1, HandleMaths.step(0.1), 1e-12)
        assertEquals(5.0, HandleMaths.step(3.0), 1e-12)
        assertEquals(20.0, HandleMaths.step(11.0), 1e-12)
    }

    @Test fun snapsToTheStep() {
        assertEquals(3.0, HandleMaths.snap(3.14, 0.5, positive = false))
        assertEquals(-1.5, HandleMaths.snap(-1.4, 0.5, positive = false))
        assertEquals(0.5, HandleMaths.snap(-1.4, 0.5, positive = true))
        assertEquals(0.3, HandleMaths.snap(0.30000000000000004, 0.1, positive = false))
    }

    @Test fun facingTheViewer() {
        assertEquals(0.0, HandleMaths.facing(alongX, Vec3(0.0, 0.0, -1.0), Vec3(0.0, 0.0, 1.0)), 1e-12)
        assertEquals(1.0, HandleMaths.facing(alongX, Vec3(5.0, 0.0, 0.0), Vec3(-5.0, 0.0, 0.0)), 1e-12)
    }

    @Test fun cutMissesWhenEveryBodyIsBehind() {
        val up = HandleLine(Vec3(0.0, 0.0, 10.0), Vec3(0.0, 0.0, 1.0), 1.0)
        val below = doubleArrayOf(-5.0, -5.0, 0.0, 5.0, 5.0, 10.0)
        val above = doubleArrayOf(-5.0, -5.0, 12.0, 5.0, 5.0, 20.0)
        // A box ending at the sketch's plane only touches the slab.
        assertEquals(true, HandleMaths.missesForward(listOf(below), up, 5.0))
        // One starting 2 above is reached by a 5 deep cut, not a 1 deep one.
        assertEquals(false, HandleMaths.missesForward(listOf(below, above), up, 5.0))
        assertEquals(true, HandleMaths.missesForward(listOf(below, above), up, 1.0))
        assertEquals(true, HandleMaths.missesForward(emptyList(), up, 5.0))
    }
}
