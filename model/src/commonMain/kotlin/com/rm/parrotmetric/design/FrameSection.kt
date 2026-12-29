package com.rm.parrotmetric.design

import com.rm.parrotmetric.sketch.ProfileCurve
import com.rm.parrotmetric.sketch.SketchPlane
import com.rm.parrotmetric.sketch.Vec3
import kotlin.math.*

enum class FrameProfile(val title: String) { Box("Box"), Angle("Angle"), Channel("Channel"), Beam("I beam"), Bar("Bar") }

/** Sizes in mm, turn in radians. The path runs down the centre of the outside rectangle. */
data class FrameSection(
    val profile: FrameProfile = FrameProfile.Box, val width: Double = 20.0, val height: Double = 20.0,
    val wall: Double = 2.0, val turn: Double = 0.0,
) {
    fun build(kernel: Kernel, id: Int, path: KernelPath): Long {
        val start: Vec3
        val vector: Vec3
        val source = path.plane
        val invalid = "Pick one straight edge or a sketch with one straight line"
        if (source != null) {
            val line = path.curves.singleOrNull()?.takeIf { it.kind == ProfileCurve.Kind.Line } ?: throw KernelException(invalid)
            start = source.toWorld(line.x1, line.y1)
            vector = source.toWorld(line.x2, line.y2) - start
        } else {
            val edge = path.edges.singleOrNull() ?: throw KernelException(invalid)
            val a = kernel.shapeOf(path.body, edge, true)?.takeIf { it[0] == 0.0 } ?: throw KernelException(invalid)
            start = Vec3(a[1], a[2], a[3])
            vector = Vec3(a[4], a[5], a[6]) * a[7]
        }
        val length = sqrt(vector.dot(vector))
        if (length < 1e-6) throw KernelException(invalid)
        val z = vector * (1 / length)
        val up = source?.normal ?: if (abs(z.z) < 0.999) Vec3(0.0, 0.0, 1.0) else Vec3(0.0, 1.0, 0.0)
        val across = up.cross(z)
        val x = across * (1 / sqrt(across.dot(across)))
        val u = x * cos(turn) + z.cross(x) * sin(turn)
        val plane = SketchPlane("Frame", start, u, z.cross(u))
        val w = width / 2
        val h = height / 2
        val t = wall
        if (w <= 0 || h <= 0 || (profile != FrameProfile.Bar && (t <= 0 || t >= min(w, h))))
            throw KernelException("Check the width, height and wall thickness")
        val curves = mutableListOf<ProfileCurve>()
        fun loop(vararg points: Pair<Double, Double>) {
            for ((i, a) in points.withIndex()) {
                val b = points[(i + 1) % points.size]
                curves += ProfileCurve(ProfileCurve.Kind.Line, curves.size + 1, a.first, a.second, b.first, b.second)
            }
        }
        when (profile) {
            FrameProfile.Box, FrameProfile.Bar -> {
                loop(-w to -h, w to -h, w to h, -w to h)
                if (profile == FrameProfile.Box) loop(t-w to t-h, t-w to h-t, w-t to h-t, w-t to t-h)
            }
            FrameProfile.Angle -> loop(-w to -h, w to -h, w to t-h, t-w to t-h, t-w to h, -w to h)
            FrameProfile.Channel -> loop(-w to -h, w to -h, w to t-h, t-w to t-h, t-w to h-t, w to h-t, w to h, -w to h)
            FrameProfile.Beam -> loop(-w to -h, w to -h, w to t-h, t/2 to t-h, t/2 to h-t, w to h-t,
                w to h, -w to h, -w to h-t, -t/2 to h-t, -t/2 to t-h, -w to t-h)
        }
        val area = RegionRef(curves.map { it.id }, 0.0, if (profile == FrameProfile.Bar) 0.0 else t / 2 - h)
        return kernel.extrude(id, plane, curves, listOf(area), length, 0.0)
    }
}
