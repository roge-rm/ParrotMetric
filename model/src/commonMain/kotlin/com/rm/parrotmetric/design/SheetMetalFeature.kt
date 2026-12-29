package com.rm.parrotmetric.design

import com.rm.parrotmetric.sketch.ProfileCurve
import com.rm.parrotmetric.sketch.ProfileCurve.Kind
import com.rm.parrotmetric.sketch.SketchPlane
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.cos

/** Width and flange lengths are straight runs, measured from the tangent of each bend. */
data class SheetMetalFeature(
    override val id: Int, override val name: String,
    val width: Double = 60.0, val length: Double = 100.0, val thickness: Double = 1.5,
    val radius: Double = 2.0, val left: Double = 15.0, val right: Double = 15.0,
    val angle: Double = 90.0, val factor: Double = 0.4, val relief: Double = 0.0,
    val tab: Double = 0.0, val slot: Double = 0.0, val flat: Boolean = false,
) : Feature() {
    override fun key() = this
    private val radians get() = angle * PI / 180
    val allowance get() = radians * (radius + factor * thickness)
    private fun extension(run: Double) = if (run > 0) run + allowance else 0.0
    val blankWidth get() = width + extension(left) + extension(right)

    private fun validate() {
        if (minOf(width, length, thickness, radius) <= 0 || angle <= 0 || angle > 90 ||
            factor !in 0.0..1.0 || minOf(left, right, relief, tab, slot) < 0 ||
            relief * 2 >= length || slot >= width || slot > 0 && thickness >= length)
            throw KernelException("Check the sheet sizes, bend angle and K factor")
    }

    private class Outline {
        val curves = mutableListOf<ProfileCurve>()
        fun line(x: Double, y: Double, u: Double, v: Double) {
            if (x != u || y != v) curves += ProfileCurve(Kind.Line, curves.size + 1, x, y, u, v)
        }
        fun arc(x: Double, y: Double, r: Double, start: Double, end: Double) {
            curves += ProfileCurve(Kind.Arc, curves.size + 1, x, y, r = r, a0 = start, a1 = end)
        }
    }

    fun blank(): List<ProfileCurve> = Outline().apply {
        validate()
        val a = width / 3
        val b = width - a
        line(0.0, 0.0, a, 0.0)
        line(a, 0.0, a, -tab)
        line(a, -tab, b, -tab)
        line(b, -tab, b, 0.0)
        line(b, 0.0, width, 0.0)
        line(0.0, length, width, length)
        for ((x, end) in listOf(0.0 to -extension(left), width to width + extension(right))) {
            val inset = if (x == end) 0.0 else relief
            line(x, 0.0, x, inset)
            line(x, inset, end, inset)
            line(end, inset, end, length - inset)
            line(end, length - inset, x, length - inset)
            line(x, length - inset, x, length)
        }
        if (slot > 0) {
            val x = (width - slot) / 2
            val y = (length - thickness) / 2
            line(x, y, x + slot, y)
            line(x + slot, y, x + slot, y + thickness)
            line(x + slot, y + thickness, x, y + thickness)
            line(x, y + thickness, x, y)
        }
    }.curves

    private fun bend(x: Double, sign: Double, run: Double) = Outline().apply {
        val c = radius + thickness
        val start = -PI / 2
        val end = start + sign * radians
        line(x, 0.0, x, thickness)
        for (r in listOf(radius, c)) {
            arc(x, c, r, minOf(start, end), maxOf(start, end))
            val u = x + sign * r * sin(radians)
            val v = c - r * cos(radians)
            line(u, v, u + sign * run * cos(radians), v + run * sin(radians))
        }
        fun tip(r: Double) = x + sign * (r * sin(radians) + run * cos(radians)) to
            c - r * cos(radians) + run * sin(radians)
        val a = tip(radius)
        val b = tip(c)
        line(a.first, a.second, b.first, b.second)
    }.curves

    internal fun build(k: Kernel): Long {
        validate()
        fun plate(edges: List<ProfileCurve>) = k.extrude(id, SketchPlane.Top, edges,
            listOf(RegionRef(edges.map { it.id }, width / 2, if (slot > 0) (length - thickness) / 4 else length / 4)), thickness, 0.0)
        if (flat) return plate(blank())
        var body = plate(copy(left = 0.0, right = 0.0).blank())
        try {
            for ((sign, run) in listOf(-1.0 to left, 1.0 to right)) {
                if (run == 0.0) continue
                val x = if (sign < 0) 0.0 else width
                val edges = bend(x, sign, run)
                val mid = radius + thickness / 2
                val pick = RegionRef(edges.map { it.id }, x + sign * mid * sin(radians / 2),
                    radius + thickness - mid * cos(radians / 2))
                val plane = SketchPlane.Front.copy(origin = SketchPlane.Top.toWorld(0.0, relief))
                val flange = k.tagTool(id, if (sign < 0) "left" else "right",
                    k.extrude(id, plane, edges, listOf(pick), 0.0, length - 2 * relief))
                val joined = try { k.combine(id, body, flange, Operation.Join) } finally { k.release(flange) }
                k.release(body)
                body = joined
            }
            return body
        } catch (e: Throwable) {
            k.release(body)
            throw e
        }
    }
}
