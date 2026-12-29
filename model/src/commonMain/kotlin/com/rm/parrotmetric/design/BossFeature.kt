package com.rm.parrotmetric.design

import com.rm.parrotmetric.sketch.ProfileCurve
import com.rm.parrotmetric.sketch.ProfileCurve.Kind
import com.rm.parrotmetric.sketch.SketchPlane
import kotlin.math.PI

/** A zero bore makes a solid post. Zero depth takes the hole down to the mounting face. */
data class BossFeature(
    override val id: Int, override val name: String, val sketchId: Int,
    val height: Double = 8.0, val diameter: Double = 7.0, val bore: Double = 3.4,
    val depth: Double = 0.0, val round: Double = 0.0, val rib: Double = 0.0,
) : Feature() {
    override fun key() = this

    internal fun build(kernel: Kernel, base: Long, plane: SketchPlane, points: List<Triple<Int, Double, Double>>): Long {
        val r = diameter / 2
        val b = bore / 2
        if (points.isEmpty()) throw KernelException("Put points where the posts go")
        if (height <= 0 || b < 0 || b >= r || depth !in 0.0..height || round < 0 || round >= height ||
            rib < 0 || rib >= r - b) throw KernelException("Check the post, hole, rib and round sizes")
        val bottom = if (b > 0 && depth > 0) height - depth else 0.0
        val section = buildList {
            fun line(x: Double, y: Double, u: Double, v: Double) {
                add(ProfileCurve(Kind.Line, size + 1, x, y, u, v))
            }
            val start = if (bottom > 0) 0.0 else b
            line(start, 0.0, r + round, 0.0)
            if (round > 0) add(ProfileCurve(Kind.Arc, size + 1, r + round, round, r = round, a0 = PI, a1 = 1.5 * PI))
            line(r, round, r, height)
            line(r, height, b, height)
            line(b, height, b, bottom)
            if (bottom > 0) {
                line(b, bottom, 0.0, bottom)
                line(0.0, bottom, 0.0, 0.0)
            }
        }
        var body = base
        kernel.retain(body)
        fun join(tool: Long) {
            val next = try { kernel.combine(id, body, tool, Operation.Join) } finally { kernel.release(tool) }
            kernel.release(body)
            body = next
        }
        try {
            for ((point, u, v) in points) {
                val origin = plane.toWorld(u, v)
                val slice = SketchPlane(name, origin, plane.x, plane.normal)
                val area = RegionRef(section.map { it.id }, (b + r) / 2, height / 2)
                join(kernel.tagTool(id, "post$point", kernel.revolve(id, slice, section, listOf(area), 0.0, 0.0, 0.0, 1.0, 2 * PI)))
                if (rib > 0) {
                    val x = r - rib / 2
                    val end = r + height / 2 + round
                    val h = height * 0.75
                    val triangle = listOf(ProfileCurve(Kind.Line, 1, x, 0.0, end, 0.0),
                        ProfileCurve(Kind.Line, 2, end, 0.0, x, h), ProfileCurve(Kind.Line, 3, x, h, x, 0.0))
                    val region = RegionRef(listOf(1, 2, 3), (2 * x + end) / 3, h / 3)
                    for ((i, axis) in listOf(plane.x, plane.y, plane.x * -1.0, plane.y * -1.0).withIndex())
                        join(kernel.tagTool(id, "brace${point}x$i",
                            kernel.extrude(id, slice.copy(x = axis), triangle, listOf(region), rib / 2, rib / 2)))
                }
            }
            return body
        } catch (e: Throwable) {
            kernel.release(body)
            throw e
        }
    }
}
