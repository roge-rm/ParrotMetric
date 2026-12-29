package com.rm.parrotmetric.ui.design

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import com.rm.parrotmetric.drawing.DrawingExport.fmt
import com.rm.parrotmetric.sketch.ProfileCurve
import com.rm.parrotmetric.ui.ModelActions
import com.rm.parrotmetric.ui.Palette
import kotlinx.coroutines.delay
import kotlin.math.*

internal fun studyPositions(from: Double, to: Double, steps: Int, reverse: Boolean): List<Double> {
    val values = List(steps + 1) { from + (to - from) * it / steps }
    return if (reverse) values.reversed() else values
}

@Composable
internal fun MotionStudy(editor: DesignEditor, d: DesignEditor.JointDraft, range: ClosedFloatingPointRange<Float>, actions: ModelActions) {
    var open by remember(d) { mutableStateOf(false) }
    Toggle("Motion study", open) { open = it }
    if (!open) return
    key(d, d.kind, range.start, range.endInclusive) {
        var reverse by remember { mutableStateOf(false) }
        var loop by remember { mutableStateOf(false) }
        var check by remember { mutableStateOf(false) }
        var steps by remember { mutableStateOf(36) }
        var run by remember { mutableStateOf<String?>(null) }
        var result by remember { mutableStateOf("") }
        val unit = if (d.turns) "°" else " mm"
        if (run == null) {
            NumberRow("Steps", steps.toDouble(), "", false) { steps = it.coerceIn(1.0, 360.0).roundToInt() }
            Toggle("Reverse", reverse) { reverse = it }
            Toggle("Loop", loop) { loop = it }
            Toggle("Stop on collision", check) { check = it }
            Row {
                TextButton(onClick = { run = "play" }) { Text("Play") }
                TextButton(onClick = { run = "svg" }) { Text("Save animation") }
            }
        } else {
            TextButton(onClick = { run = null }) { Text("Stop") }
        }
        if (result.isNotEmpty()) Text(result, color = Palette.text)
        val mode = run
        LaunchedEffect(mode) {
            if (mode == null) return@LaunchedEffect
            val sequence = studyPositions(range.start.toDouble(), range.endInclusive.toDouble(), steps, reverse)
            val svg = MotionSvg()
            try {
                do {
                    for (position in sequence) {
                        if (editor.panel !== d) return@LaunchedEffect
                        d.studyPosition = position
                        editor.draftChanged()
                        while (editor.busy) delay(10)
                        editor.built?.errors?.values?.firstOrNull()?.let {
                            result = it
                            return@LaunchedEffect
                        }
                        result = "${fmt(position)}$unit"
                        if (check) {
                            val hit = editor.interference().firstOrNull()
                            if (hit != null) {
                                result += "  ${editor.bodyTitle(hit.first)} and ${editor.bodyTitle(hit.second)} overlap"
                                kotlinx.coroutines.awaitCancellation()
                            }
                        }
                        if (mode == "svg") {
                            val curves = editor.motionView()
                            if (curves.isNullOrEmpty() || !svg.add(curves)) {
                                result = "Couldn’t draw this animation. Try fewer steps or a simpler part."
                                return@LaunchedEffect
                            }
                        } else delay(80)
                    }
                } while (loop && mode == "play")
                if (mode == "svg") {
                    val bytes = svg.finish(loop).encodeToByteArray()
                    actions.saveFile("Motion.svg") { bytes }
                }
                result = ""
            } finally {
                run = null
                d.studyPosition = null
                if (editor.panel === d) editor.draftChanged()
            }
        }
    }
}

/** All frames share the same view box so moving parts stay to scale. */
internal class MotionSvg {
    private val frames = mutableListOf<String>()
    private var size = 0
    private var left = Double.POSITIVE_INFINITY
    private var right = Double.NEGATIVE_INFINITY
    private var bottom = Double.POSITIVE_INFINITY
    private var top = Double.NEGATIVE_INFINITY

    private fun point(x: Double, y: Double): String {
        left = min(left, x)
        right = max(right, x)
        bottom = min(bottom, y)
        top = max(top, y)
        return "${fmt(x)} ${fmt(y)}"
    }

    fun add(curves: List<ProfileCurve>): Boolean {
        val path = StringBuilder()
        for (c in curves) {
            when (c.kind) {
                ProfileCurve.Kind.Line -> path.append("M${point(c.x1, c.y1)}L${point(c.x2, c.y2)}")
                ProfileCurve.Kind.Bezier -> path.append("M${point(c.x1, c.y1)}C${point(c.cx1, c.cy1)} ${point(c.cx2, c.cy2)} ${point(c.x2, c.y2)}")
                else -> {
                    val start = if (c.kind == ProfileCurve.Kind.Circle) 0.0 else c.a0
                    val end = if (c.kind == ProfileCurve.Kind.Circle) 2 * PI else c.a1
                    val sweep = if (end <= start) end + 2 * PI - start else end - start
                    fun at(a: Double) = point(c.x1 + c.r * cos(a), c.y1 + c.r * sin(a))
                    point(c.x1 - c.r, c.y1 - c.r)
                    point(c.x1 + c.r, c.y1 + c.r)
                    val arc = "A${fmt(c.r)} ${fmt(c.r)} 0 0 1 "
                    path.append("M${at(start)}$arc${at(start + sweep / 2)}$arc${at(end)}")
                }
            }
            if (size + path.length > 8_000_000) return false
        }
        frames += path.toString()
        size += path.length
        return true
    }

    fun finish(loop: Boolean): String = buildString {
        val pad = max(1.0, max(right - left, top - bottom) / 30)
        val box = listOf(left - pad, -top - pad, right - left + pad * 2, top - bottom + pad * 2).joinToString(" ") { fmt(it) }
        append("<svg xmlns='http://www.w3.org/2000/svg' viewBox='$box'>")
        append("<g transform='scale(1 -1)' fill='none' stroke='black' stroke-width='${fmt(pad / 25)}'>")
        for ((i, path) in frames.withIndex()) {
            val repeat = if (loop) "indefinite" else "1"
            val start = i.toDouble() / frames.size
            val end = (i + 1.0) / frames.size
            val times = when (i) {
                0 -> "0;$end"
                frames.lastIndex -> "0;$start"
                else -> "0;$start;$end"
            }
            val values = when (i) {
                0 -> "visible;hidden"
                frames.lastIndex -> "hidden;visible"
                else -> "hidden;visible;hidden"
            }
            append("<path d='$path' visibility='hidden'><animate attributeName='visibility' calcMode='discrete' values='$values' keyTimes='$times' dur='${frames.size * 80}ms' repeatCount='$repeat' fill='freeze'/></path>")
        }
        append("</g></svg>")
    }
}
