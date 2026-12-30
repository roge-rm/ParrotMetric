package com.rm.parrotmetric.ui.drawing

import com.rm.parrotmetric.ui.tap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rm.parrotmetric.drawing.DimensionKind
import com.rm.parrotmetric.drawing.Drawing
import com.rm.parrotmetric.drawing.DrawingDimension
import com.rm.parrotmetric.drawing.DrawingExport
import com.rm.parrotmetric.drawing.DrawingNote
import com.rm.parrotmetric.drawing.DrawingView
import com.rm.parrotmetric.drawing.Mark
import com.rm.parrotmetric.drawing.Sheet
import com.rm.parrotmetric.drawing.ViewGeometry
import com.rm.parrotmetric.drawing.ViewKey
import com.rm.parrotmetric.drawing.ViewSide
import com.rm.parrotmetric.sketch.ProfileCurve
import com.rm.parrotmetric.ui.design.DesignEditor
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** What the drawing screen's taps do. */
enum class DrawingTool { Select, Dimension, Note }

/** Something picked on the sheet. */
sealed class DrawingPick {
    data class View(val id: Int) : DrawingPick()
    data class Dimension(val id: Int) : DrawingPick()
    data class Note(val id: Int) : DrawingPick()
}

/**
 * The drawing screen's state: the views worked out from the model, what's picked, and the tool. Sheet
 * points are mm from the sheet's lower left, y up. Changes go through [editor] so undo takes them back.
 */
class DrawingState(val editor: DesignEditor) {
    val drawing: Drawing get() = editor.design.drawing ?: Drawing()

    /** Each side's view of the model as it is now, and each section's. */
    val geometry = mutableStateMapOf<ViewKey, ViewGeometry>()

    /** The holes the model has, for callouts; worked out with the views. */
    var callouts by mutableStateOf<List<DesignEditor.HoleCallout>>(emptyList())

    var sheetOpen by mutableStateOf(false)
    private var currentTool by mutableStateOf(DrawingTool.Select)
    var repairing by mutableStateOf<Int?>(null)
        private set
    var tool: DrawingTool
        get() = currentTool
        set(value) {
            currentTool = value
            firstPoint = null
            repairing = null
        }

    fun repairDimension(id: Int) {
        tool = DrawingTool.Dimension
        repairing = id
        picked = null
    }

    private fun measure(m: DrawingDimension) {
        val target = repairing
        if (target == null) {
            editor.changeDrawing { d -> d.copy(dimensions = d.dimensions + m) }
            firstPoint = null
        } else {
            editor.changeDrawing { d ->
                d.copy(dimensions = d.dimensions.map { if (it.id == target) it.reattach(m) else it })
            }
            tool = DrawingTool.Select
        }
        picked = DrawingPick.Dimension(target ?: m.id)
    }

    private var first by mutableStateOf<DrawingPick?>(null)
    /** What's picked; setting it drops any [more]. */
    var picked: DrawingPick?
        get() = first
        set(p) {
            first = p
            more = emptyList()
        }
    /** Picked as well as [picked], with a box or Shift and Ctrl clicks. */
    var more by mutableStateOf<List<DrawingPick>>(emptyList())
        private set
    /** Under the mouse with the Select tool, lit before it's clicked. */
    var hovered by mutableStateOf<DrawingPick?>(null)

    /** Everything picked. */
    fun allPicked(): List<DrawingPick> = listOfNotNull(first) + more

    private fun setPicks(list: List<DrawingPick>) {
        val all = list.distinct()
        first = all.firstOrNull()
        more = all.drop(1)
    }

    /** A click with the Select tool: [p] takes the picks' place, or with [add] is added or taken out. */
    fun click(p: DrawingPick?, add: Boolean) {
        if (!add) picked = p
        else if (p != null) setPicks(if (p in allPicked()) allPicked() - p else allPicked() + p)
    }

    /** A box dragged from (x0, y0) to (x1, y1), sheet mm: picks what's wholly inside, or with [crossing] anything it overlaps. */
    fun pickBox(x0: Double, y0: Double, x1: Double, y1: Double, crossing: Boolean, add: Boolean) {
        val xa = minOf(x0, x1); val xb = maxOf(x0, x1); val ya = minOf(y0, y1); val yb = maxOf(y0, y1)
        val all = drawing.views.map { DrawingPick.View(it.id) } + drawing.dimensions.map { DrawingPick.Dimension(it.id) } + drawing.notes.map { DrawingPick.Note(it.id) }
        val taken = all.filter { p ->
            val b = boundsOf(p) ?: return@filter false
            if (crossing) b[0] <= xb && b[2] >= xa && b[1] <= yb && b[3] >= ya
            else b[0] >= xa && b[2] <= xb && b[1] >= ya && b[3] <= yb
        }
        setPicks((if (add) allPicked() else emptyList()) + taken)
    }

    /** A pick's box on the sheet, x0, y0, x1, y1 in mm, or null if it's gone. */
    fun boundsOf(p: DrawingPick): DoubleArray? = when (p) {
        is DrawingPick.View -> drawing.views.firstOrNull { it.id == p.id }?.let { boxOf(it) }
        is DrawingPick.Note -> drawing.notes.firstOrNull { it.id == p.id }?.let { noteBox(it) }
        is DrawingPick.Dimension -> {
            val m = drawing.dimensions.firstOrNull { it.id == p.id }
            val v = m?.let { d -> drawing.views.firstOrNull { it.id == d.view } }
            val g = v?.let { geometryOf(it) }
            if (m == null || v == null || g == null) null
            else {
                val marks = mutableListOf<Mark>()
                Sheet.dimension(drawing, v, g, m, marks, holeLines()[m.id])
                val xs = mutableListOf<Double>(); val ys = mutableListOf<Double>()
                for (k in marks) when (k) {
                    is Mark.Line -> { xs += k.x1; xs += k.x2; ys += k.y1; ys += k.y2 }
                    is Mark.Text -> {
                        val w = DrawingExport.textWidth(k.text, k.height)
                        xs += k.x - w; xs += k.x + w; ys += k.y; ys += k.y + k.height
                    }
                    else -> {}
                }
                if (xs.isEmpty()) null else doubleArrayOf(xs.min(), ys.min(), xs.max(), ys.max())
            }
        }
    }

    /** A note's box on the sheet, x0, y0, x1, y1 in mm. */
    fun noteBox(n: DrawingNote): DoubleArray {
        val lines = n.text.split('\n')
        val w = lines.maxOf { DrawingExport.textWidth(it, n.height) }
        return doubleArrayOf(n.x, n.y - (lines.size - 1) * n.height * 1.5 - n.height * 0.3, n.x + w, n.y + n.height)
    }

    /** The first point of a dimension being made: view id and model x, y. */
    var firstPoint by mutableStateOf<Triple<Int, Double, Double>?>(null)
    var message by mutableStateOf<String?>(null)

    /** Goes up to ask the sheet view to fit the sheet. */
    var fitAsked by mutableIntStateOf(0)

    /** Views are being worked out. */
    var working by mutableStateOf(false)

    /** A note being written: where, and the note it replaces if it's being changed. */
    var noteAt by mutableStateOf<Triple<Double, Double, DrawingNote?>?>(null)

    fun geometryOf(v: DrawingView) = geometry[v.key]

    /** Every view's geometry by view id, for [Sheet.marks]. */
    fun byView(): Map<Int, ViewGeometry> = drawing.views.mapNotNull { v -> geometry[v.key]?.let { v.id to it } }.toMap()

    fun marks(date: String): List<Mark> = Sheet.marks(drawing, byView(), date, holeLines())

    /** What each hole callout says: the hole whose axis is the view's and whose centre and size are the circle's. */
    fun holeLines(): Map<Int, List<String>> = drawing.dimensions.filter { it.kind == DimensionKind.Hole }.mapNotNull { m ->
        val v = drawing.views.firstOrNull { it.id == m.view } ?: return@mapNotNull null
        val up = v.side.towards.cross(v.side.right)
        val d = 2 * hypot(m.bx - m.ax, m.by - m.ay)
        val found = callouts.firstOrNull { c ->
            abs(abs(c.axis.dot(v.side.towards)) - 1) < 1e-3 && abs(c.diameter - d) < 0.05 &&
                hypot(c.at.dot(v.side.right) - m.ax, c.at.dot(up) - m.ay) < 0.05
        }
        m.id to (found?.lines ?: listOf("Ø" + Sheet.number(d)))
    }.toMap()

    /** Works out the views the drawing uses, and those [also] asks for, from the model as built now. */
    suspend fun project(also: List<ViewKey> = emptyList()) {
        working = true
        try {
            for (key in (drawing.views.map { it.key } + also).distinct()) {
                editor.projectView(key.side, key.cut)?.let { geometry[key] = it }
            }
            callouts = editor.holeCallouts()
        } finally {
            working = false
        }
    }

    /** Adds a section through the middle of view [of]'s part, looking the same way, lettered A, B and so on. */
    suspend fun addSection(of: DrawingView) {
        val cut = editor.middleAlong(of.side.towards)
        val used = drawing.views.mapNotNull { it.label }.toSet()
        val label = ('A'..'Z').map { it.toString() }.firstOrNull { it !in used } ?: "Z"
        project(listOf(ViewKey(of.side, cut)))
        val (l, b, r, t) = Sheet.area(drawing).toList()
        editor.changeDrawing { d -> d.copy(views = d.views + DrawingView(d.nextId(), of.side, (l + r) / 2, (b + Sheet.TITLE_H + t) / 2, hidden = false, cut = cut, label = label)) }
        picked = DrawingPick.View(drawing.views.last().id)
    }

    /** Moves a section's plane to [cut] mm along its direction. */
    suspend fun setCut(id: Int, cut: Double) {
        val v = drawing.views.firstOrNull { it.id == id } ?: return
        project(listOf(ViewKey(v.side, cut)))
        editor.changeDrawing { d -> d.copy(views = d.views.map { if (it.id == id) it.copy(cut = cut) else it }) }
    }

    /** Lays out the front, top, right and isometric views and picks a scale they fit at. */
    suspend fun layOut(title: String) {
        val sides = listOf(ViewSide.Front, ViewSide.Top, ViewSide.Right, ViewSide.Iso)
        project(sides.map { ViewKey(it) })
        val sizes = sides.mapNotNull { s -> geometry[ViewKey(s)]?.let { s to (it.width to it.height) } }.toMap()
        if (sizes[ViewSide.Front]?.let { it.first > 0 || it.second > 0 } != true) {
            message = "There's nothing solid to draw"
            return
        }
        editor.changeDrawing { d -> Sheet.arrange(d.copy(title = d.title.ifBlank { title }), sides, sizes) }
        picked = null
    }

    /** Adds a single view in the middle of the free space. */
    suspend fun addView(side: ViewSide) {
        project(listOf(ViewKey(side)))
        val (l, b, r, t) = Sheet.area(drawing).toList()
        editor.changeDrawing { d -> d.copy(views = d.views + DrawingView(d.nextId(), side, (l + r) / 2, (b + Sheet.TITLE_H + t) / 2, hidden = side != ViewSide.Iso)) }
        picked = DrawingPick.View(drawing.views.last().id)
    }

    // Picking.

    /** The sheet box a view covers: left, bottom, right, top. */
    fun boxOf(v: DrawingView): DoubleArray? {
        val g = geometryOf(v) ?: return null
        val s = drawing.scaleOf(v)
        return doubleArrayOf(v.x - g.width * s / 2, v.y - g.height * s / 2, v.x + g.width * s / 2, v.y + g.height * s / 2)
    }

    fun viewAt(x: Double, y: Double, slack: Double = 3.0): DrawingView? = drawing.views.lastOrNull { v ->
        val b = boxOf(v) ?: return@lastOrNull false
        x >= b[0] - slack && x <= b[2] + slack && y >= b[1] - slack && y <= b[3] + slack
    }

    /** The dimension whose lines or number pass within [reach] mm of (x, y). */
    fun dimensionAt(x: Double, y: Double, reach: Double): DrawingDimension? {
        var best: DrawingDimension? = null
        var bestD = reach
        val holes = holeLines()
        for (m in drawing.dimensions) {
            val v = drawing.views.firstOrNull { it.id == m.view } ?: continue
            val g = geometryOf(v) ?: continue
            val marks = mutableListOf<Mark>()
            Sheet.dimension(drawing, v, g, m, marks, holes[m.id])
            for (k in marks) {
                val d = when (k) {
                    is Mark.Line -> segment(x, y, k.x1, k.y1, k.x2, k.y2)
                    is Mark.Text -> textDistance(k, x, y)
                    else -> Double.MAX_VALUE
                }
                if (d < bestD) { bestD = d; best = m }
            }
        }
        return best
    }

    fun noteAt(x: Double, y: Double, reach: Double): DrawingNote? = drawing.notes.lastOrNull { n ->
        val lines = n.text.split('\n')
        val w = lines.maxOf { DrawingExport.textWidth(it, n.height) }
        val top = n.y + n.height
        val bottom = n.y - (lines.size - 1) * n.height * 1.5 - n.height * 0.3
        x >= n.x - reach && x <= n.x + w + reach && y >= bottom - reach && y <= top + reach
    }

    /** What a tap at (x, y) with the Select tool picks: dimensions and notes before the views under them. */
    fun pickAt(x: Double, y: Double, reach: Double): DrawingPick? =
        dimensionAt(x, y, reach)?.let { DrawingPick.Dimension(it.id) }
            ?: noteAt(x, y, reach)?.let { DrawingPick.Note(it.id) }
            ?: viewAt(x, y)?.let { DrawingPick.View(it.id) }

    // Dimensions.

    /**
     * A tap with the Dimension tool: a corner, end or centre is a point to measure from or to; a circle
     * or arc's edge gives its diameter or radius. [reach] is how close counts, sheet mm.
     */
    fun dimensionTap(x: Double, y: Double, reach: Double) {
        val v = viewAt(x, y, reach) ?: run { message = "${tap()} a corner, an end or a circle in a view"; return }
        val g = geometryOf(v) ?: return
        val s = drawing.scaleOf(v)
        val (mx, my) = Sheet.unplace(drawing, v, g, x, y)
        // A corner, end or centre, or a circle's edge: whichever the tap is nearer.
        val snap = g.snap(mx, my, reach / s)
        val round = g.rounds.minByOrNull { abs(hypot(mx - it.x1, my - it.y1) - it.r) }
            ?.takeIf { abs(hypot(mx - it.x1, my - it.y1) - it.r) <= reach / s && (it.kind == ProfileCurve.Kind.Circle || ViewGeometry.onArc(it.a0, it.a1, atan2(my - it.y1, mx - it.x1))) }
        val snapGap = snap?.let { hypot(it.first - mx, it.second - my) } ?: Double.MAX_VALUE
        val roundGap = round?.let { abs(hypot(mx - it.x1, my - it.y1) - it.r) } ?: Double.MAX_VALUE
        if (snap != null && (snapGap <= roundGap || firstPoint?.first == v.id)) {
            val first = firstPoint
            if (first == null || first.first != v.id) {
                firstPoint = Triple(v.id, snap.first, snap.second)
                message = null
                return
            }
            if (hypot(first.second - snap.first, first.third - snap.second) < 1e-6) return
            val ax = first.second; val ay = first.third; val bx = snap.first; val by = snap.second
            val kind = when {
                abs(ay - by) < 1e-6 -> DimensionKind.Horizontal
                abs(ax - bx) < 1e-6 -> DimensionKind.Vertical
                abs(bx - ax) >= abs(by - ay) -> DimensionKind.Horizontal
                else -> DimensionKind.Vertical
            }
            val offset = outward(g, kind, ax, ay, bx, by)
            val id = drawing.nextId()
            measure(DrawingDimension(id, v.id, kind, ax, ay, bx, by, offset, box(g)))
            return
        }
        if (round != null) {
            val a = atan2(my - round.y1, mx - round.x1)
            // A hole the model knows of gets its callout.
            val up = v.side.towards.cross(v.side.right)
            val known = callouts.any { c ->
                abs(abs(c.axis.dot(v.side.towards)) - 1) < 1e-3 && abs(c.diameter - 2 * round.r) < 0.05 && hypot(c.at.dot(v.side.right) - round.x1, c.at.dot(up) - round.y1) < 0.05
            }
            val kind = if (round.kind == ProfileCurve.Kind.Circle) (if (known) DimensionKind.Hole else DimensionKind.Diameter) else DimensionKind.Radius
            val id = drawing.nextId()
            measure(DrawingDimension(id, v.id, kind, round.x1, round.y1, round.x1 + round.r * cos(a), round.y1 + round.r * sin(a), 8.0, box(g)))
            return
        }
        message = "${tap()} a corner, an end or a circle in a view"
    }

    private fun box(g: ViewGeometry) = listOf(g.minX, g.minY, g.maxX, g.maxY)

    /** An offset that puts the dimension outside the view, on the side its points are nearest. */
    private fun outward(g: ViewGeometry, kind: DimensionKind, ax: Double, ay: Double, bx: Double, by: Double): Double {
        val mx = (ax + bx) / 2; val my = (ay + by) / 2
        return when (kind) {
            DimensionKind.Horizontal -> if (my >= g.cy) 10.0 else -10.0
            DimensionKind.Vertical -> if (mx <= g.cx) 10.0 else -10.0
            else -> {
                val dx = bx - ax; val dy = by - ay
                if ((-dy) * (mx - g.cx) + dx * (my - g.cy) >= 0) 10.0 else -10.0
            }
        }
    }

    fun setKind(id: Int, kind: DimensionKind) = editor.changeDrawing { d ->
        d.copy(dimensions = d.dimensions.map { if (it.id == id) it.copy(kind = kind) else it })
    }

    // Moving things.

    /** Drags what's picked by (dx, dy) sheet mm. The first step of a drag keeps an undo point. */
    fun drag(pick: DrawingPick, dx: Double, dy: Double, first: Boolean) {
        val d0 = drawing
        when (pick) {
            is DrawingPick.View -> {
                val v = d0.views.firstOrNull { it.id == pick.id } ?: return
                var nx = v.x + dx; var ny = v.y + dy
                // Lines up with another view when it's close, so projections stay in line.
                for (o in d0.views) if (o.id != v.id) {
                    if (abs(o.x - nx) < 2) nx = o.x
                    if (abs(o.y - ny) < 2) ny = o.y
                }
                editor.changeDrawing(first) { d -> d.copy(views = d.views.map { if (it.id == v.id) it.copy(x = nx, y = ny) else it }) }
            }
            is DrawingPick.Note -> editor.changeDrawing(first) { d ->
                d.copy(notes = d.notes.map { if (it.id == pick.id) it.copy(x = it.x + dx, y = it.y + dy) else it })
            }
            is DrawingPick.Dimension -> {
                val m = d0.dimensions.firstOrNull { it.id == pick.id } ?: return
                val v = d0.views.firstOrNull { it.id == m.view } ?: return
                val g = geometryOf(v) ?: return
                val change: DrawingDimension = when (m.kind) {
                    DimensionKind.Diameter, DimensionKind.Radius, DimensionKind.Hole -> {
                        // The label follows the pointer round the circle.
                        val s = d0.scaleOf(v)
                        val (fx, fy) = Sheet.follow(m, g, m.ax, m.ay)
                        val (cx, cy) = Sheet.place(d0, v, g, fx, fy)
                        val r = hypot(m.bx - m.ax, m.by - m.ay)
                        val a0 = atan2(m.by - m.ay, m.bx - m.ax)
                        val lx = cx + cos(a0) * (r * s + m.offset) + dx
                        val ly = cy + sin(a0) * (r * s + m.offset) + dy
                        val a = atan2(ly - cy, lx - cx)
                        m.copy(bx = m.ax + r * cos(a), by = m.ay + r * sin(a), offset = max(2.0, hypot(lx - cx, ly - cy) - r * s))
                    }
                    else -> {
                        // Moves the dimension line square to what it measures.
                        val (ux, uy) = when (m.kind) {
                            DimensionKind.Horizontal -> 1.0 to 0.0
                            DimensionKind.Vertical -> 0.0 to 1.0
                            else -> {
                                val l = hypot(m.bx - m.ax, m.by - m.ay).takeIf { it > 1e-9 } ?: 1.0
                                (m.bx - m.ax) / l to (m.by - m.ay) / l
                            }
                        }
                        val along = -uy * dx + ux * dy
                        var off = m.offset + along
                        // Stays clear of the points: past them it flips to the other side.
                        if (m.offset >= 0 && off < 2) off = if (off < -2) off else 2.0
                        if (m.offset < 0 && off > -2) off = if (off > 2) off else -2.0
                        m.copy(offset = off)
                    }
                }
                editor.changeDrawing(first) { d -> d.copy(dimensions = d.dimensions.map { if (it.id == m.id) change else it }) }
            }
        }
    }

    fun deletePicked() {
        val all = allPicked().ifEmpty { return }
        editor.changeDrawing { d ->
            all.fold(d) { out, p ->
                when (p) {
                    // A view goes with its dimensions.
                    is DrawingPick.View -> out.copy(views = out.views.filter { it.id != p.id }, dimensions = out.dimensions.filter { it.view != p.id })
                    is DrawingPick.Dimension -> out.copy(dimensions = out.dimensions.filter { it.id != p.id })
                    is DrawingPick.Note -> out.copy(notes = out.notes.filter { it.id != p.id })
                }
            }
        }
        picked = null
        hovered = null
    }

    fun saveNote(text: String) {
        val (x, y, old) = noteAt ?: return
        noteAt = null
        if (text.isBlank()) {
            if (old != null) editor.changeDrawing { d -> d.copy(notes = d.notes.filter { it.id != old.id }) }
            return
        }
        if (old != null) editor.changeDrawing { d -> d.copy(notes = d.notes.map { if (it.id == old.id) it.copy(text = text) else it }) }
        else {
            val id = drawing.nextId()
            editor.changeDrawing { d -> d.copy(notes = d.notes + DrawingNote(id, x, y, text)) }
            picked = DrawingPick.Note(id)
        }
    }

    companion object {
        fun segment(px: Double, py: Double, x1: Double, y1: Double, x2: Double, y2: Double): Double {
            val dx = x2 - x1; val dy = y2 - y1
            val l2 = dx * dx + dy * dy
            val t = if (l2 > 0) (((px - x1) * dx + (py - y1) * dy) / l2).coerceIn(0.0, 1.0) else 0.0
            return hypot(px - (x1 + t * dx), py - (y1 + t * dy))
        }

        /** How far (x, y) is from a text's box. */
        fun textDistance(t: Mark.Text, x: Double, y: Double): Double {
            val w = DrawingExport.textWidth(t.text, t.height)
            val a = t.angle * kotlin.math.PI / 180
            // Into the text's own frame: u along its baseline, v up.
            val rx = x - t.x; val ry = y - t.y
            val u = rx * cos(a) + ry * sin(a); val v = -rx * sin(a) + ry * cos(a)
            val left = when (t.anchor) { com.rm.parrotmetric.drawing.Anchor.Start -> 0.0; com.rm.parrotmetric.drawing.Anchor.Middle -> -w / 2; com.rm.parrotmetric.drawing.Anchor.End -> -w }
            val du = max(0.0, max(left - u, u - (left + w)))
            val dv = max(0.0, max(-0.3 * t.height - v, v - t.height))
            return hypot(du, dv)
        }

        /** Today as it's written in the title block: year, month, day. */
        fun today(): String {
            val days = kotlin.time.Clock.System.now().toEpochMilliseconds().floorDiv(86_400_000L)
            // Days since 1970 to a calendar date (Howard Hinnant's method).
            val z = days + 719468
            val era = z.floorDiv(146097)
            val doe = z - era * 146097
            val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
            val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
            val mp = (5 * doy + 2) / 153
            val d = doy - (153 * mp + 2) / 5 + 1
            val m = if (mp < 10) mp + 3 else mp - 9
            val y = yoe + era * 400 + if (m <= 2) 1 else 0
            return "$y-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
        }
    }
}

internal fun DrawingDimension.reattach(measured: DrawingDimension): DrawingDimension {
    val round = setOf(DimensionKind.Hole, DimensionKind.Radius, DimensionKind.Diameter)
    val compatible = if (kind in round) measured.kind in round else measured.kind !in round && when (kind) {
        DimensionKind.Horizontal -> abs(measured.ax - measured.bx) > 1e-6
        DimensionKind.Vertical -> abs(measured.ay - measured.by) > 1e-6
        else -> true
    }
    return if (compatible) measured.copy(id = id, kind = kind, offset = offset) else measured.copy(id = id)
}
