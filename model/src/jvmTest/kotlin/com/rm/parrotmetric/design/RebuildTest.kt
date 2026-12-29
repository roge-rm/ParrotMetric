package com.rm.parrotmetric.design

import com.rm.parrotmetric.sketch.ProfileCurve
import com.rm.parrotmetric.sketch.Sketch
import com.rm.parrotmetric.sketch.SketchPlane
import com.rm.parrotmetric.sketch.Vec3
import kotlin.math.PI
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A kernel that makes no geometry: bodies are boxes along x, so overlap is
 * easy to reason about, and every call is counted.
 */
private class FakeKernel : Kernel {
    data class Box(val from: Double, val to: Double, val faces: List<String>)

    val bodies = mutableMapOf<Long, Box>()
    val counts = mutableMapOf<Long, Int>()
    val calls = mutableListOf<String>()
    /** What extrudes call their side, to take a name away. */
    var side = "s1"
    var lastForward = 0.0
    private var next = 1L

    private fun make(b: Box): Long {
        val h = next++
        bodies[h] = b
        counts[h] = 1
        return h
    }

    var lastBack = 0.0
    var lastThin = 0.0

    override fun extrude(id: Int, plane: SketchPlane, curves: List<ProfileCurve>, regions: List<RegionRef>, forward: Double, back: Double, taper: Double, thin: Double): Long {
        calls += "extrude $id"
        lastRegions = regions
        lastPlane = plane
        lastForward = forward
        lastBack = back
        lastThin = thin
        // With [facingBack] set, a sketch plane there whose front looks towards -x.
        facingBack?.let { at -> return make(Box(at - forward, at + back, listOf("F$id.$side", "F$id.end"))) }
        val x = curves.minOf { minOf(it.x1, it.x2) }
        val w = curves.maxOf { maxOf(it.x1, it.x2) } - x
        return make(Box(x, x + w, listOf("F$id.$side", "F$id.end")))
    }
    var facingBack: Double? = null
    var lastRegions: List<RegionRef> = emptyList()
    var lastPlane: SketchPlane? = null
    /** What faceOutline gives for any face. */
    var outline: List<ProfileCurve>? = null
    override fun faceOutline(body: Long, face: String, plane: SketchPlane) = outline
    override fun replaceFaces(id: Int, body: Long, faces: List<String>, target: Long, targetFace: String): Long {
        calls += "replaceFaces $id $faces ${bodies.getValue(target).faces.contains(targetFace)} $targetFace"
        return make(bodies.getValue(body))
    }

    /** A box's place along x, for faces and edges it has. */
    override fun signature(body: Long, name: String, edge: Boolean) = bodies.getValue(body).let { b ->
        if (name.split('|').all { it in b.faces }) doubleArrayOf(b.from, b.to, if (edge) 1.0 else 0.0) else null
    }

    override fun relocate(body: Long, signature: DoubleArray) = bodies.getValue(body).let { b ->
        if (b.from != signature[0] || b.to != signature[1]) null
        else if (signature[2] == 1.0) b.faces.take(2).sorted().joinToString("|") else b.faces.first()
    }

    override fun revolve(id: Int, plane: SketchPlane, curves: List<ProfileCurve>, regions: List<RegionRef>, ax: Double, ay: Double, dx: Double, dy: Double, angle: Double) =
        make(Box(0.0, curves.maxOf { it.y1 }, listOf("F$id.rev"))).also { calls += "revolve $id ${curves.size} $angle" }

    override fun combine(id: Int, target: Long, tool: Long, how: Operation): Long {
        calls += "combine $id $how"
        val a = bodies.getValue(target); val b = bodies.getValue(tool)
        return when (how) {
            Operation.Cut -> make(Box(a.from, b.from, a.faces + b.faces))
            else -> make(Box(minOf(a.from, b.from), maxOf(a.to, b.to), a.faces + b.faces))
        }
    }

    override fun offsetFaces(id: Int, body: Long, faces: List<String>, distance: Double): Long {
        calls += "offsetFaces $id $faces $distance"
        return make(bodies.getValue(body).let { it.copy(to = it.to + distance) })
    }

    override fun meshEdit(id: Int, body: Long, kind: Int, size: Double, steps: Int): Long {
        calls += "meshEdit $id $kind $size $steps"
        return make(bodies.getValue(body))
    }

    override fun deleteFaces(id: Int, body: Long, faces: List<String>): Long {
        calls += "deleteFaces $id $faces"
        return make(bodies.getValue(body).let { b -> b.copy(faces = b.faces - faces.toSet()) })
    }

    /** Places 10 apart along x. */
    override fun pathPlaces(path: KernelPath, count: Int, spacing: Double, turn: Boolean, reverse: Boolean) =
        (0 until count).map { i -> doubleArrayOf(1.0, 0.0, 0.0, 10.0 * i, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0) }

    override fun fillet(id: Int, body: Long, edges: List<String>, radius: Double, kind: Int, second: Double): Long {
        calls += "fillet $id $edges"
        if (radius > 5) throw KernelException("The fillet doesn't fit")
        return make(bodies.getValue(body).let { it.copy(faces = it.faces + "F$id.r") })
    }

    override fun chamfer(id: Int, body: Long, edges: List<String>, distance: Double, kind: Int, second: Double, flip: Boolean) = fillet(id, body, edges, distance, 0, 0.0)

    override fun overlaps(a: Long, b: Long): Boolean {
        val x = bodies.getValue(a); val y = bodies.getValue(b)
        return x.from <= y.to && y.from <= x.to
    }

    override fun overlapVolume(a: Long, b: Long): Double {
        val x = bodies.getValue(a); val y = bodies.getValue(b)
        return maxOf(0.0, minOf(x.to, y.to) - maxOf(x.from, y.from))
    }

    var plane = doubleArrayOf(0.0, 0.0, 10.0, 0.0, 0.0, 1.0)
    override fun facePlane(body: Long, face: String) = plane
    override fun faceNames(body: Long) = bodies.getValue(body).faces
    var importBounds: DoubleArray? = null
    val meshBounds = mutableMapOf<Long, DoubleArray>()
    var failImportBounds = false
    var failImportTransform = false
    override fun import(id: Int, data: ByteArray, format: Int) = make(Box(0.0, 1.0, listOf("F$id.i0"))).also { h ->
        calls += "import $id"
        importBounds?.let { meshBounds[h] = it.copyOf() }
    }
    override fun shell(id: Int, body: Long, open: List<String>, thickness: Double) = make(bodies.getValue(body))
    override fun draft(id: Int, body: Long, faces: List<String>, neutral: String, angle: Double) = make(bodies.getValue(body))

    val matrices = mutableListOf<DoubleArray>()

    /** Moves along x by the matrix's x translation, or mirrors when the first entry is negative. */
    override fun transform(id: Int, body: Long, m: DoubleArray, tag: String): Long {
        calls += "transform $id $tag"
        matrices += m
        meshBounds[body]?.let { bounds ->
            if (failImportTransform) throw KernelException("Import transform failed")
            val out = DoubleArray(6)
            for (r in 0 until 3) {
                out[r] = m[r * 4 + 3]
                out[r + 3] = m[r * 4 + 3]
                for (c in 0 until 3) {
                    val a = m[r * 4 + c] * bounds[c]
                    val b = m[r * 4 + c] * bounds[c + 3]
                    out[r] += minOf(a, b)
                    out[r + 3] += maxOf(a, b)
                }
            }
            return make(Box(out[0], out[3], bodies.getValue(body).faces)).also { meshBounds[it] = out }
        }
        val b0 = bodies.getValue(body)
        // A joint wraps the names, as the core does.
        val b = if (tag == "j") b0.copy(faces = b0.faces.map { "F$id.j($it)" }) else b0
        return if (m[0] < 0) make(Box(m[3] - b.to, m[3] - b.from, b.faces)) else make(Box(b.from + m[3], b.to + m[3], b.faces))
    }

    override fun split(id: Int, body: Long, origin: Vec3, normal: Vec3): List<Long> {
        val b = bodies.getValue(body)
        if (origin.x <= b.from || origin.x >= b.to) throw KernelException("The plane doesn't cut through the body")
        return listOf(make(Box(b.from, origin.x, b.faces)), make(Box(origin.x, b.to, b.faces)))
    }

    override fun convertToSolid(id: Int, body: Long) = make(bodies.getValue(body))
    override fun sweep(id: Int, plane: SketchPlane, curves: List<ProfileCurve>, regions: List<RegionRef>, path: KernelPath): Long {
        calls += "sweep $id ${if (path.plane != null) "sketch" else "edges ${path.edges}"}"
        return make(Box(0.0, 5.0, listOf("F$id.s1", "F$id.end")))
    }
    override fun pipe(id: Int, path: KernelPath, diameter: Double, inner: Double): Long {
        calls += "pipe $id"
        return make(Box(100.0, 101.0, listOf("F$id.p0")))
    }
    override fun gear(id: Int, plane: SketchPlane, u: Double, v: Double, turn: Double, module: Double, teeth: Int, pressureAngle: Double, thickness: Double,
                      helix: Double, herringbone: Boolean, bore: Double, clearance: Double): Long {
        calls += "gear $id"
        return make(Box(u - module * (teeth + 2) / 2, u + module * (teeth + 2) / 2, listOf("F$id.g0")))
    }
    override fun fastener(id: Int, seat: SketchPlane, kind: Int, d: Double, length: Double, head: Double, headHeight: Double, socket: Double, angle: Double): Long {
        calls += "fastener $id $kind ${seat.origin} ${seat.normal} $d"
        return make(Box(seat.origin.z - length, seat.origin.z + headHeight, listOf("F$id.thread", "F$id.f0")))
    }
    override fun meshErase(id: Int, body: Long, spots: List<Double>): Long {
        calls += "erase $id ${spots.size / 4}"
        return make(bodies.getValue(body))
    }
    override fun separate(id: Int, body: Long): List<Long> {
        calls += "separate $id"
        val b = bodies.getValue(body)
        return listOf(make(b.copy(to = b.from + 1)), make(b.copy(from = b.to - 1)))
    }
    override fun surfaceFromLines(id: Int, plane: SketchPlane, curves: List<ProfileCurve>, revolve: Boolean, forward: Double, back: Double, axis: List<Double>, angle: Double): Long {
        calls += "surface $id ${if (revolve) "revolve" else "extrude"} ${curves.size}"
        return make(Box(0.0, 1.0, curves.map { "F$id.s${it.id}" }))
    }
    override fun offsetSurface(id: Int, body: Long, faces: List<String>, distance: Double): Long {
        calls += "offsetSurface $id $faces $distance"
        return make(Box(0.0, 1.0, listOf("F$id.o0")))
    }
    override fun coil(id: Int, plane: SketchPlane, u: Double, v: Double, diameter: Double, pitch: Double, turns: Double, section: Double, square: Boolean): Long {
        calls += "coil $id"
        return make(Box(u - diameter / 2, u + diameter / 2, listOf("F$id.c0")))
    }
    override fun snapFitTool(id: Int, plane: SketchPlane, at: List<Pair<Double, Double>>, middle: Vec3, sizes: SnapFitSizes, catchPart: Boolean, tag: String): Long {
        calls += "snapFitTool $id ${at.size} $catchPart $tag"
        return make(Box(10.0, 10.0 + sizes.length, listOf("F$id.${tag}0")))
    }

    override fun lipTool(id: Int, body: Long, face: String, inside: Double, outside: Double, height: Double, tag: String): Long {
        calls += "lipTool $id $face $inside $outside $height $tag"
        val b = bodies.getValue(body)
        return make(Box(b.to, b.to + height, listOf("F$id.${tag}0")))
    }

    override fun thread(id: Int, body: Long, face: String, pitch: Double, clearance: Double): Long {
        calls += "thread $id $face $pitch" + (if (clearance > 0) " $clearance" else "")
        return make(bodies.getValue(body).let { it.copy(faces = it.faces + "F$id.t0") })
    }
    override fun loft(id: Int, sections: List<Triple<SketchPlane, List<ProfileCurve>, RegionRef>>, ruled: Boolean, twist: Double, guide: KernelPath?): Long {
        calls += "loft $id ${sections.size}"
        return make(Box(200.0, 210.0, listOf("F$id.start", "F$id.end")))
    }
    override fun splitBy(id: Int, body: Long, tool: Long): List<Long> {
        calls += "splitBy $id"
        val b = bodies.getValue(body); val t = bodies.getValue(tool)
        if (t.to <= b.from || t.from >= b.to) throw KernelException("The bodies don't cross")
        return listOf(make(Box(b.from, t.from, b.faces)), make(Box(t.from, minOf(b.to, t.to), b.faces)))
    }
    override fun primitive(id: Int, plane: SketchPlane, kind: Int, u: Double, v: Double, a: Double, b: Double, c: Double): Long {
        calls += "primitive $id $kind"
        return make(Box(u - a / 2, u + a / 2, listOf("F$id.start", "F$id.end")))
    }
    /** Boxes are 10 deep and 10 high, on z from 0. */
    override fun bounds(body: Long): DoubleArray {
        if (failImportBounds && body in meshBounds) throw KernelException("Import bounds failed")
        return meshBounds[body] ?: bodies.getValue(body).let { doubleArrayOf(it.from, 0.0, 0.0, it.to, 10.0, 10.0) }
    }
    override fun centre(body: Long) = bodies.getValue(body).let { Vec3((it.from + it.to) / 2, 0.0, 0.0) }
    override fun holeTool(id: Int, plane: SketchPlane, at: List<Pair<Double, Double>>, diameter: Double, depth: Double, kind: Int, topDiameter: Double, topDepth: Double) =
        make(Box(at.minOf { it.first }, at.maxOf { it.first } + diameter, emptyList()))
    override fun retain(body: Long) { counts[body] = counts.getValue(body) + 1 }
    override fun release(body: Long) {
        val n = counts.getValue(body) - 1
        if (n == 0) { counts.remove(body); bodies.remove(body); meshBounds.remove(body) } else counts[body] = n
    }
}

class RebuildTest {
    @Test
    fun importPlacementUsesTheScaledAndTurnedBounds() {
        val k = FakeKernel()
        k.importBounds = doubleArrayOf(60.0, 45.0, 2.8, 107.0, 112.0, 11.2)
        val r = Rebuilder(k)
        val bytes = byteArrayOf(1)
        fun imported(position: ImportPosition, scale: Double = 1.0, up: Axis3 = Axis3.Z) = ImportFeature(1, "part.stl", bytes, 0, position, scale, up)
        fun bounds(f: ImportFeature): DoubleArray {
            val built = r.rebuild(listOf(f))
            assertTrue(built.errors.isEmpty())
            assertEquals(1, k.counts.size)
            return k.bounds(built.bodies.single().handle)
        }
        fun assertBounds(expected: DoubleArray, actual: DoubleArray) {
            expected.indices.forEach { assertEquals(expected[it], actual[it], 1e-9, "bound $it") }
        }
        assertBounds(k.importBounds!!, bounds(imported(ImportPosition.File)))
        assertTrue(k.matrices.isEmpty())
        assertBounds(doubleArrayOf(600.0, -112.0, 450.0, 1070.0, -28.0, 1120.0), bounds(imported(ImportPosition.File, 10.0, Axis3.Y)))
        assertBounds(doubleArrayOf(-23.5, -33.5, 0.0, 23.5, 33.5, 8.4), bounds(imported(ImportPosition.Top)))
        assertBounds(doubleArrayOf(-23.5, -33.5, -4.2, 23.5, 33.5, 4.2), bounds(imported(ImportPosition.Origin)))
        assertBounds(doubleArrayOf(-235.0, -42.0, 0.0, 235.0, 42.0, 670.0), bounds(imported(ImportPosition.Top, 10.0, Axis3.Y)))
        val f = imported(ImportPosition.Top, 25.4, Axis3.X)
        val b = bounds(f)
        assertEquals(0.0, b[2], 1e-9)
        assertEquals(8.4 * 25.4, b[3] - b[0], 1e-9)
        assertEquals(47.0 * 25.4, b[5] - b[2], 1e-9)
        val size = r.rebuild(listOf(f)).importSizes.getValue(1)
        assertEquals(b[3] - b[0], size.x, 1e-9)
        val calls = k.calls.size
        r.rebuild(listOf(f))
        assertEquals(calls, k.calls.size)
        r.clear()
        assertTrue(k.counts.isEmpty())
    }

    @Test
    fun failedImportPlacementReleasesItsBody() {
        for (failBounds in listOf(true, false)) {
            val k = FakeKernel()
            k.importBounds = doubleArrayOf(60.0, 45.0, 2.8, 107.0, 112.0, 11.2)
            k.failImportBounds = failBounds
            k.failImportTransform = !failBounds
            val r = Rebuilder(k)
            val built = r.rebuild(listOf(ImportFeature(1, "part.stl", byteArrayOf(1), 0, ImportPosition.Top)))
            assertTrue(built.errors.containsKey(1))
            assertTrue(built.bodies.isEmpty())
            assertTrue(k.counts.isEmpty())
            r.clear()
        }
    }

    @Test
    fun aPlacedStepImportKeepsItsFaceNames() {
        val k = FakeKernel()
        val built = Rebuilder(k).rebuild(listOf(ImportFeature(1, "part.step", byteArrayOf(1), 1, ImportPosition.Top, 2.0, Axis3.Y)))
        assertTrue(built.errors.isEmpty())
        // No tag asks the core to keep each face's name (see transformed in operations.cpp).
        assertTrue("transform 1 " in k.calls)
        assertEquals(listOf("F1.i0"), k.faceNames(built.bodies.single().handle))
    }

    @Test
    fun importScaleAndCanvasShownTakeExpressions() {
        val scaled = Parametrics.withValue(ImportFeature(1, "part.step", byteArrayOf(1), 1), "scale", 2.5) as ImportFeature
        assertEquals(2.5, scaled.scale)
        val canvas = CanvasFeature(2, "Canvas", PlaneRef.Fixed(SketchPlane.Front), byteArrayOf(1), 1.0, 100.0, 0.0, 0.0, 0.0, 0.5)
        assertEquals(0.4, (Parametrics.withValue(canvas, "opacity", 40.0) as CanvasFeature).opacity, 1e-9)
    }

    @Test
    fun invalidImportScaleDoesNotReadTheFile() {
        for (scale in listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            val k = FakeKernel()
            val built = Rebuilder(k).rebuild(listOf(ImportFeature(1, "part.stl", byteArrayOf(1), 0, scale = scale)))
            assertTrue(built.errors.containsKey(1))
            assertTrue(k.calls.isEmpty())
            assertTrue(k.counts.isEmpty())
        }
    }

    private fun sketchAt(design: Design, x: Double, w: Double): SketchFeature {
        val s = Sketch()
        val a = s.addPoint(x, 0.0); val b = s.addPoint(x + w, 0.0); val c = s.addPoint(x + w, 10.0); val d = s.addPoint(x, 10.0)
        s.addLine(a, b); s.addLine(b, c); s.addLine(c, d); s.addLine(d, a)
        val f = SketchFeature(design.newId(), "Sketch", PlaneRef.Fixed(SketchPlane.Top), s)
        design.add(f)
        return f
    }

    private fun extrude(design: Design, sketch: SketchFeature, op: Operation): ExtrudeFeature {
        val f = ExtrudeFeature(design.newId(), "Extrude", sketch.id, listOf(RegionRef(listOf(1, 2, 3, 4), 0.0, 0.0)), 10.0, 0.0, op)
        design.add(f)
        return f
    }

    @Test
    fun editingALateFeatureOnlyRebuildsFromThere() {
        val k = FakeKernel()
        val d = Design()
        val s1 = sketchAt(d, 0.0, 40.0)
        val e1 = extrude(d, s1, Operation.NewBody)
        val fillet = FilletFeature(d.newId(), "Fillet", listOf("F${e1.id}.end|F${e1.id}.s1"), 2.0)
        d.add(fillet)
        val r = Rebuilder(k)
        val built = r.rebuild(d.active)
        assertEquals(1, built.bodies.size)
        assertTrue(built.errors.isEmpty())

        k.calls.clear()
        d.replace(fillet.copy(radius = 3.0))
        r.rebuild(d.active)
        assertEquals(listOf("fillet ${fillet.id} [F${e1.id}.end|F${e1.id}.s1]"), k.calls)
    }

    @Test
    fun changingASketchRebuildsWhatComesAfterIt() {
        val k = FakeKernel()
        val d = Design()
        val s1 = sketchAt(d, 0.0, 40.0)
        extrude(d, s1, Operation.NewBody)
        val r = Rebuilder(k)
        r.rebuild(d.active)
        k.calls.clear()
        s1.sketch.move(s1.sketch.points.toList()[2], 60.0, 0.0)
        r.rebuild(d.active)
        assertEquals(listOf("extrude 2"), k.calls)
    }

    @Test
    fun cutsAndJoinsGoToTheBodiesTheyTouch() {
        val k = FakeKernel()
        val d = Design()
        extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        extrude(d, sketchAt(d, 100.0, 10.0), Operation.NewBody)
        extrude(d, sketchAt(d, 5.0, 20.0), Operation.Cut)
        val built = Rebuilder(k).rebuild(d.active)
        assertEquals(listOf("Body 1", "Body 2"), built.bodies.map { it.label })
        assertEquals(1, k.calls.count { it.startsWith("combine") })
        assertEquals(5.0, k.bodies.getValue(built.bodies[0].handle).to)

        // A join that touches nothing makes a body of its own.
        extrude(d, sketchAt(d, 200.0, 10.0), Operation.Join)
        val again = Rebuilder(k).rebuild(d.active)
        assertEquals(3, again.bodies.size)
    }

    @Test
    fun aCutSetToChangeOneBodyLeavesTheOthers() {
        val k = FakeKernel()
        val d = Design()
        extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        extrude(d, sketchAt(d, 10.0, 10.0), Operation.NewBody)
        // Reaches into both, but only the second is to change.
        val s = sketchAt(d, 5.0, 10.0)
        d.add(ExtrudeFeature(d.newId(), "Extrude", s.id, listOf(RegionRef(listOf(1, 2, 3, 4), 0.0, 0.0)), 10.0, 0.0, Operation.Cut, only = listOf("Body 2")))
        val built = Rebuilder(k).rebuild(d.active)
        assertTrue(built.errors.isEmpty())
        assertEquals(1, k.calls.count { it.startsWith("combine") })
        assertEquals(10.0, k.bodies.getValue(built.bodies[0].handle).to)

        // Set to change a body it doesn't reach, it says so.
        val t = sketchAt(d, 50.0, 10.0)
        d.add(ExtrudeFeature(d.newId(), "Extrude", t.id, listOf(RegionRef(listOf(1, 2, 3, 4), 0.0, 0.0)), 10.0, 0.0, Operation.Cut, only = listOf("Body 1")))
        assertEquals("It doesn't reach the bodies it's set to change", Rebuilder(k).rebuild(d.active).errors.values.single())
    }

    @Test
    fun aLipGoesOnTheRimAndItsGrooveInTheLid() {
        val k = FakeKernel()
        // The rim 7 below the lid's top: room for a 2.2 deep groove.
        k.plane = doubleArrayOf(0.0, 0.0, 7.0, 0.0, 0.0, 1.0)
        val d = Design()
        val base = extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        extrude(d, sketchAt(d, 10.0, 2.0), Operation.NewBody)
        d.add(LipFeature(d.newId(), "Lip", "F${base.id}.end", 1.0, 2.0, 0.2, "Body 2"))
        val built = Rebuilder(k).rebuild(d.active)
        assertTrue(built.errors.isEmpty(), built.errors.toString())
        assertTrue("lipTool 5 F2.end 0.0 1.0 2.0 l" in k.calls, k.calls.toString())
        assertTrue(k.calls.any { it.startsWith("lipTool 5 F2.end -0.2 1.2") && it.endsWith(" g") }, k.calls.toString())
        assertEquals(12.0, k.bodies.getValue(built.bodies[0].handle).to)
        assertEquals(10.0, k.bodies.getValue(built.bodies[1].handle).to)

        // The groove can't go in the body the lip is on.
        d.replace(LipFeature(5, "Lip", "F${base.id}.end", 1.0, 2.0, 0.2, "Body 1"))
        assertEquals("The groove goes in another body", Rebuilder(k).rebuild(d.active).errors.values.single())
        // Too deep for the lid.
        d.replace(LipFeature(5, "Lip", "F${base.id}.end", 1.0, 7.0, 0.2, "Body 2"))
        assertTrue(Rebuilder(k).rebuild(d.active).errors.values.single().startsWith("The groove would go right through"))
    }

    @Test
    fun sheetMetalUsesBendAllowanceAndRebuildsFlat() {
        val sheet = SheetMetalFeature(1, "Sheet", thickness = 2.0, radius = 3.0, factor = 0.5, relief = 2.0, tab = 3.0, slot = 10.0)
        assertEquals(90.0 + 4 * kotlin.math.PI, sheet.blankWidth, 1e-8)
        val blank = sheet.blank()
        assertEquals(sheet.blankWidth, blank.maxOf { it.x1 } - blank.minOf { it.x1 }, 1e-8)
        assertEquals(-3.0, blank.minOf { it.y1 })
        val k = FakeKernel()
        val builder = Rebuilder(k)
        assertTrue(builder.rebuild(listOf(sheet)).errors.isEmpty())
        assertEquals(2, k.calls.count { it.startsWith("combine") })
        assertTrue(builder.rebuild(listOf(sheet.copy(flat = true))).errors.isEmpty())
        assertEquals(sheet.thickness, k.lastForward)
        assertTrue(builder.rebuild(listOf(sheet.copy(radius = -1.0))).errors.isNotEmpty())
    }

    @Test
    fun renamedMountingFaceCarriesProjectionAndPost() {
        val k = FakeKernel()
        val d = Design()
        val base = extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        val pts = Sketch().also { it.addPoint(4.0, 5.0) }
        fun outline(x: Double) = listOf(ProfileCurve(ProfileCurve.Kind.Line, 1, x, 0.0, 8.0, 0.0))
        k.outline = outline(1.0)
        val link = com.rm.parrotmetric.sketch.SketchOps.project(pts, outline(1.0), false, emptyList())
        pts.links += link
        val sk = SketchFeature(d.newId(), "Sketch", PlaneRef.OnFace("F${base.id}.s1", Vec3(1.0, 0.0, 0.0)), pts).also { d.add(it) }
        d.add(BossFeature(d.newId(), "Post", sk.id))
        val first = Rebuilder(k).rebuild(d.active)
        assertTrue(first.errors.isEmpty(), first.errors.toString())
        k.side = "s9"
        k.outline = outline(2.0)
        val next = Rebuilder(k).rebuild(d.active, first.hints)
        assertTrue(next.errors.isEmpty(), next.errors.toString())
        assertEquals(2.0, pts.x(link.points.first()))
        k.outline = null
        Rebuilder(k).rebuild(d.active, first.hints)
        assertTrue(link.missing)
    }

    @Test
    fun mountingPostsJoinEachPointWithFourRibs() {
        val k = FakeKernel()
        val d = Design()
        val base = extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        extrude(d, sketchAt(d, 10.0, 10.0), Operation.NewBody)
        val pts = Sketch().also { it.addPoint(1.0, 1.0); it.addPoint(21.0, 1.0) }
        val sk = SketchFeature(d.newId(), "Sketch", PlaneRef.OnFace("F${base.id}.end", Vec3(1.0, 0.0, 0.0)), pts).also { d.add(it) }
        d.add(BossFeature(d.newId(), "Posts", sk.id, depth = 4.0, rib = 1.0, round = 0.5))
        val builder = Rebuilder(k)
        val built = builder.rebuild(d.active)
        assertTrue(built.errors.isEmpty(), built.errors.toString())
        assertEquals(2, k.calls.count { it == "revolve ${sk.id + 1} 7 ${2 * kotlin.math.PI}" })
        assertEquals(10, k.calls.count { it.startsWith("combine") })
        assertEquals(10, k.calls.filter { it.startsWith("transform") }.distinct().size)
        pts.move(pts.holePoints().last(), 25.0, 5.0)
        assertTrue(builder.rebuild(d.active).errors.isEmpty())
        assertEquals(20, k.calls.count { it.startsWith("combine") })
    }

    @Test
    fun snapFitClipsJoinTheirFaceAndCatchesCutTheOtherBody() {
        val k = FakeKernel()
        val d = Design()
        val base = extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        extrude(d, sketchAt(d, 10.0, 10.0), Operation.NewBody)
        val pts = Sketch().also { it.addPoint(1.0, 1.0); it.addPoint(2.0, 1.0) }
        val sk = SketchFeature(d.newId(), "Sketch", PlaneRef.OnFace("F${base.id}.end", Vec3(1.0, 0.0, 0.0)), pts).also { d.add(it) }
        d.add(SnapFitFeature(d.newId(), "Snap fit", sk.id, SnapFitSizes(), "Body 2"))
        val built = Rebuilder(k).rebuild(d.active)
        assertTrue(built.errors.isEmpty(), built.errors.toString())
        assertTrue(k.calls.any { it.startsWith("snapFitTool") && it.endsWith(" 2 false c") }, k.calls.toString())
        assertTrue(k.calls.any { it.startsWith("snapFitTool") && it.endsWith(" 2 true k") }, k.calls.toString())
        assertEquals(2, k.calls.count { it.startsWith("combine") })
    }

    @Test
    fun aJoinThatOnlyTouchesAFaceStillJoins() {
        val k = FakeKernel()
        val d = Design()
        extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        // Starts where the first ends, like a post on a floor.
        extrude(d, sketchAt(d, 10.0, 10.0), Operation.Join)
        assertEquals(1, Rebuilder(k).rebuild(d.active).bodies.size)
        // A cut that only touches takes nothing away, and doesn't touch the body.
        extrude(d, sketchAt(d, 20.0, 5.0), Operation.Cut)
        assertEquals(1, k.calls.count { it.startsWith("combine") })
    }

    @Test
    fun aJoinThatTouchesTwoBodiesTakesTheOneItsSketchIsOn() {
        val k = FakeKernel()
        val d = Design()
        val floor = extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        extrude(d, sketchAt(d, 20.0, 10.0), Operation.NewBody)
        // Between the two, touching both, sketched on the first one's end.
        val onFloor = SketchFeature(d.newId(), "Sketch", PlaneRef.OnFace("F${floor.id}.end", Vec3(1.0, 0.0, 0.0)), sketchAt(Design(), 10.0, 10.0).sketch)
        d.add(onFloor)
        d.add(ExtrudeFeature(d.newId(), "Extrude", onFloor.id, listOf(RegionRef(onFloor.sketch.curves.map { it.id }, 15.0, 1.0)), 10.0, 0.0, Operation.Join))
        val built = Rebuilder(k).rebuild(d.active)
        assertEquals(2, built.bodies.size)
        assertEquals(20.0, k.bodies.getValue(built.bodies[0].handle).to)
    }

    @Test
    fun aFeatureThatFailsIsSkippedWithItsReason() {
        val k = FakeKernel()
        val d = Design()
        val e = extrude(d, sketchAt(d, 0.0, 40.0), Operation.NewBody)
        val bad = FilletFeature(d.newId(), "Fillet", listOf("F${e.id}.end|F${e.id}.s1"), 9.0)
        d.add(bad)
        val missing = FilletFeature(d.newId(), "Fillet", listOf("F99.end|F99.s1"), 1.0)
        d.add(missing)
        val built = Rebuilder(k).rebuild(d.active)
        assertEquals("The fillet doesn't fit", built.errors[bad.id])
        assertEquals("Its edges aren't there any more", built.errors[missing.id])
        assertEquals(1, built.bodies.size)
    }

    @Test
    fun aLostEdgeIsFoundAgainByItsShape() {
        val k = FakeKernel()
        val d = Design()
        val e = extrude(d, sketchAt(d, 0.0, 40.0), Operation.NewBody)
        val edge = "F${e.id}.end|F${e.id}.s1"
        val fillet = FilletFeature(d.newId(), "Fillet", listOf(edge), 2.0)
        d.add(fillet)
        val first = Rebuilder(k).rebuild(d.active)
        assertTrue(first.hints.containsKey("${fillet.id}:$edge"))
        assertTrue(first.warnings.isEmpty())

        // The extrude's side is named differently now, as if its sketch line had been redrawn.
        k.side = "s9"
        val again = Rebuilder(k).rebuild(d.active, first.hints)
        assertTrue(again.errors.isEmpty(), "${again.errors}")
        assertEquals(mapOf(edge to "F${e.id}.end|F${e.id}.s9"), again.found[fillet.id])
        assertTrue(again.warnings.containsKey(fillet.id))
        assertTrue(k.calls.last().endsWith("[F${e.id}.end|F${e.id}.s9]"))

        // Without knowing where it was, it fails as before.
        assertEquals("Its edges aren't there any more", Rebuilder(k).rebuild(d.active).errors[fillet.id])
    }

    @Test
    fun aStepTurnedOffIsLeftOut() {
        val k = FakeKernel()
        val d = Design()
        val e = extrude(d, sketchAt(d, 0.0, 40.0), Operation.NewBody)
        d.suppressed += e.id
        assertEquals(0, Rebuilder(k).rebuild(d.built).bodies.size)
        assertEquals(2, d.active.size)
        d.suppressed -= e.id
        assertEquals(1, Rebuilder(k).rebuild(d.built).bodies.size)
    }

    @Test
    fun anExtrudeGoesUpToAParallelPlane() {
        val k = FakeKernel()
        val d = Design()
        val s = sketchAt(d, 0.0, 40.0)
        val up = SketchPlane.Top.copy(origin = Vec3(0.0, 0.0, 25.0))
        d.add(ExtrudeFeature(d.newId(), "Extrude", s.id, listOf(RegionRef(listOf(1, 2, 3, 4), 0.0, 0.0)), 0.0, 0.0, Operation.NewBody, upTo = PlaneRef.Fixed(up)))
        val built = Rebuilder(k).rebuild(d.active)
        assertTrue(built.errors.isEmpty(), "${built.errors}")
        assertEquals(25.0, k.lastForward)

        // A plane through the sketch has nowhere to go.
        d.replace((d.features[1] as ExtrudeFeature).copy(upTo = PlaneRef.Fixed(SketchPlane.Top)))
        assertEquals("That face or plane goes through the sketch", Rebuilder(k).rebuild(d.active).errors[d.features[1].id])
    }

    @Test
    fun theMarkerLeavesLaterFeaturesOut() {
        val k = FakeKernel()
        val d = Design()
        val s = sketchAt(d, 0.0, 40.0)
        extrude(d, s, Operation.NewBody)
        d.moveMarker(1)
        assertEquals(0, Rebuilder(k).rebuild(d.active).bodies.size)
        // A feature added now goes in at the marker, before the extrude.
        val s2 = sketchAt(d, 100.0, 5.0)
        assertEquals(1, d.indexOf(s2.id))
        assertEquals(2, d.marker)
    }

    @Test
    fun everyBodyIsLetGoInTheEnd() {
        val k = FakeKernel()
        val d = Design()
        extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        extrude(d, sketchAt(d, 5.0, 10.0), Operation.Join)
        val r = Rebuilder(k)
        r.rebuild(d.active)
        d.replace((d.features[3] as ExtrudeFeature).copy(forward = 20.0))
        r.rebuild(d.active)
        r.clear()
        assertTrue(k.bodies.isEmpty(), "still held: ${k.bodies.keys}")
    }

    @Test
    fun edgeNamesSplitOnlyBetweenFaces() {
        val r = Rebuilder(FakeKernel())
        assertEquals(listOf("F2.r(F1.end|F1.s1)", "F1.s2"), r.facesOf("F2.r(F1.end|F1.s1)|F1.s2"))
    }

    @Test
    fun mirrorsAndPatternsJoinOrAddBodies() {
        val k = FakeKernel()
        val d = Design()
        extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        d.add(MirrorFeature(d.newId(), "Mirror", emptyList(), PlaneRef.Fixed(SketchPlane.Right), join = false))
        val r = Rebuilder(k)
        assertEquals(2, r.rebuild(d.active).bodies.size)
        d.add(PatternFeature(d.newId(), "Pattern", listOf("Body 1"), false, Axis3.X, 3, 20.0, 0.0, null, 1, 0.0, join = false))
        val built = r.rebuild(d.active)
        assertEquals(listOf("Body 1", "Body 2", "Body 3", "Body 4"), built.bodies.map { it.label })
        assertEquals(40.0, k.bodies.getValue(built.bodies.last().handle).from)
        r.clear()
        assertTrue(k.bodies.isEmpty())
    }

    @Test
    fun aStaggeredGridShiftsEveryOtherRow() {
        val k = FakeKernel()
        val d = Design()
        extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        d.add(PatternFeature(d.newId(), "Pattern", listOf("Body 1"), false, Axis3.X, 2, 20.0, 0.0, Axis3.Y, 3, 15.0, join = false, stagger = true))
        val built = Rebuilder(k).rebuild(d.active)
        // Rows of two: along x at 0 and 20, the second row half a step on, the third back in line.
        val starts = built.bodies.map { k.bodies.getValue(it.handle).from }
        assertEquals(listOf(0.0, 0.0, 10.0, 20.0, 20.0, 30.0), starts.sorted())
    }

    @Test
    fun combineSplitAndMove() {
        val k = FakeKernel()
        val d = Design()
        extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        extrude(d, sketchAt(d, 50.0, 10.0), Operation.NewBody)
        d.add(CombineFeature(d.newId(), "Combine", "Body 1", listOf("Body 2"), Operation.Join, keepTools = false))
        d.add(SplitFeature(d.newId(), "Split", "Body 1", PlaneRef.Fixed(SketchPlane("x=30", Vec3(30.0, 0.0, 0.0), Vec3(0.0, 1.0, 0.0), Vec3(0.0, 0.0, 1.0)))))
        d.add(MoveFeature(d.newId(), "Move", listOf("Body 3"), 5.0, 0.0, 0.0, Axis3.Z, 0.0, copy = true))
        val r = Rebuilder(k)
        val built = r.rebuild(d.active)
        assertTrue(built.errors.isEmpty(), built.errors.toString())
        assertEquals(listOf("Body 1", "Body 3", "Body 4"), built.bodies.map { it.label })
        assertEquals(35.0, k.bodies.getValue(built.bodies[2].handle).from)
        r.clear()
        assertTrue(k.bodies.isEmpty())
    }

    @Test
    fun constructionPlanesCanBeBuiltOn() {
        val d = Design()
        val offset = PlaneFeature(d.newId(), "Plane 1", PlaneFeature.Kind.Offset, PlaneRef.Fixed(SketchPlane.Top), 15.0, 0.0, false, null)
        d.add(offset)
        val tilted = PlaneFeature(d.newId(), "Plane 2", PlaneFeature.Kind.Angle, PlaneRef.Fixed(SketchPlane.Top), 0.0, kotlin.math.PI / 2, false, null)
        d.add(tilted)
        val mid = PlaneFeature(d.newId(), "Plane 3", PlaneFeature.Kind.Midway, PlaneRef.Fixed(SketchPlane.Top), 0.0, 0.0, false, PlaneRef.Construction(offset.id))
        d.add(mid)
        val s = SketchFeature(d.newId(), "Sketch", PlaneRef.Construction(offset.id), Sketch())
        d.add(s)
        val built = Rebuilder(FakeKernel()).rebuild(d.active)
        assertTrue(built.errors.isEmpty(), built.errors.toString())
        assertEquals(15.0, built.sketchPlanes.getValue(s.id).origin.z)
        assertEquals(7.5, built.sketchPlanes.getValue(mid.id).origin.z)
        // The top plane turned a quarter round its x: its normal now lies along -y.
        val n = built.sketchPlanes.getValue(tilted.id).normal
        assertTrue(kotlin.math.abs(n.y + 1) < 1e-9 && kotlin.math.abs(n.z) < 1e-9, n.toString())
    }

    @Test
    fun aPlaneCutKeepsOneSide() {
        val k = FakeKernel()
        val d = Design()
        extrude(d, sketchAt(d, 0.0, 40.0), Operation.NewBody)
        val plane = PlaneRef.Fixed(SketchPlane("x=30", Vec3(30.0, 0.0, 0.0), Vec3(0.0, 1.0, 0.0), Vec3(0.0, 0.0, 1.0)))
        d.add(SplitFeature(d.newId(), "Cut", "Body 1", plane, keep = 1))
        val r = Rebuilder(k)
        val built = r.rebuild(d.active)
        assertTrue(built.errors.isEmpty(), built.errors.toString())
        // The plane's normal is y × z = +x, so the piece kept is past x = 30.
        assertEquals(1, built.bodies.size)
        assertEquals(30.0, k.bodies.getValue(built.bodies[0].handle).from)
        r.clear()
        assertTrue(k.bodies.isEmpty())
    }

    @Test
    fun throughAllGoesPastEveryBody() {
        val k = FakeKernel()
        val d = Design()
        extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        val s2 = sketchAt(d, 2.0, 4.0)
        val cut = ExtrudeFeature(d.newId(), "Cut", s2.id, listOf(RegionRef(listOf(1, 2, 3, 4), 0.0, 0.0)), 1.0, 0.0, Operation.Cut, throughAll = true, offset = 2.0, thin = 0.5)
        d.add(cut)
        val built = Rebuilder(k).rebuild(d.active)
        assertTrue(built.errors.isEmpty(), built.errors.toString())
        // Bodies reach z 10; from the plane moved up 2, that's 8 to go, and a little more.
        assertEquals(9.0, k.lastForward)
        assertEquals(0.0, k.lastBack)
        assertEquals(0.5, k.lastThin)
    }

    @Test
    fun aPrimitiveIsANewBodyOrCutsWhatItTouches() {
        val k = FakeKernel()
        val d = Design()
        extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        d.add(PrimitiveFeature(d.newId(), "Box", PrimitiveKind.Box, PlaneRef.Fixed(SketchPlane.Top), 30.0, 0.0, 4.0, 4.0, 4.0, Operation.NewBody))
        d.add(PrimitiveFeature(d.newId(), "Cylinder", PrimitiveKind.Cylinder, PlaneRef.Fixed(SketchPlane.Top), 5.0, 0.0, 2.0, 20.0, 0.0, Operation.Cut))
        val built = Rebuilder(k).rebuild(d.active)
        assertTrue(built.errors.isEmpty(), built.errors.toString())
        assertEquals(2, built.bodies.size)
        assertTrue("primitive 4 1" in k.calls)
    }

    @Test
    fun splittingByABodyKeepsTheToolAndAddsAPiece() {
        val k = FakeKernel()
        val d = Design()
        extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        extrude(d, sketchAt(d, 5.0, 10.0), Operation.NewBody)
        d.add(SplitFeature(d.newId(), "Split", "Body 1", PlaneRef.Fixed(SketchPlane.Right), 0, tool = "Body 2"))
        val built = Rebuilder(k).rebuild(d.active)
        assertTrue(built.errors.isEmpty(), built.errors.toString())
        assertEquals(listOf("Body 1", "Body 3", "Body 2"), built.bodies.map { it.label })
    }

    @Test
    fun aligningMovesTheBodyWithTheFace() {
        val k = FakeKernel()
        val d = Design()
        val e = extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        val align = AlignFeature(d.newId(), "Align", emptyList(), "F${e.id}.end", PlaneRef.Fixed(SketchPlane.Top), gap = 2.0)
        d.add(align)
        val built = Rebuilder(k).rebuild(d.active)
        assertTrue(built.errors.isEmpty(), built.errors.toString())
        assertTrue("transform ${align.id} a" in k.calls)
    }

    @Test
    fun constructionThroughPointsAndPlanes() {
        val k = FakeKernel()
        val d = Design()
        val a = PointFeature(d.newId(), "A", 0.0, 0.0, 5.0).also { d.add(it) }
        val b = PointFeature(d.newId(), "B", 10.0, 0.0, 5.0).also { d.add(it) }
        val c = PointFeature(d.newId(), "C", 0.0, 10.0, 5.0).also { d.add(it) }
        val refs = listOf(a, b, c).map { PointRef.Construction(it.id) }
        val flat = PlaneFeature(d.newId(), "Flat", PlaneFeature.Kind.ThreePoints, PlaneRef.Fixed(SketchPlane.Top), 0.0, 0.0, false, null, refs).also { d.add(it) }
        val axis = AxisFeature(d.newId(), "AB", 0.0, 0.0, 0.0, Axis3.Z, AxisFeature.Kind.TwoPoints, points = refs.take(2)).also { d.add(it) }
        val up = PlaneFeature(d.newId(), "Up", PlaneFeature.Kind.Offset, PlaneRef.Fixed(SketchPlane.Front), 3.0, 0.0, false, null).also { d.add(it) }
        val across = PlaneFeature(d.newId(), "Across", PlaneFeature.Kind.Offset, PlaneRef.Fixed(SketchPlane.Right), 2.0, 0.0, false, null).also { d.add(it) }
        val planes = listOf(PlaneRef.Construction(flat.id), PlaneRef.Construction(up.id), PlaneRef.Construction(across.id))
        val corner = PointFeature(d.newId(), "Meet", 0.0, 0.0, 0.0, PointFeature.Kind.ThreePlanes, planes = planes).also { d.add(it) }
        val built = Rebuilder(k).rebuild(d.active)
        assertTrue(built.errors.isEmpty(), built.errors.toString())
        val plane = built.sketchPlanes.getValue(flat.id)
        assertEquals(1.0, kotlin.math.abs(plane.normal.z), 1e-9)
        assertEquals(5.0, plane.origin.z, 1e-9)
        val (from, dir) = built.axes.getValue(axis.id)
        assertEquals(0.0, from.x, 1e-9)
        assertEquals(1.0, dir.x, 1e-9)
        // Where the three meet is on each of them.
        val at = built.points.getValue(corner.id)
        for (id in listOf(flat.id, up.id, across.id)) {
            val p = built.sketchPlanes.getValue(id)
            assertEquals(0.0, (at - p.origin).dot(p.normal), 1e-9)
        }
    }

    @Test
    fun threePointsInALineMakeNoPlane() {
        val k = FakeKernel()
        val d = Design()
        val refs = listOf(0.0, 1.0, 2.0).map { x -> PointRef.Construction(PointFeature(d.newId(), "P", x, 0.0, 0.0).also { d.add(it) }.id) }
        val flat = PlaneFeature(d.newId(), "Flat", PlaneFeature.Kind.ThreePoints, PlaneRef.Fixed(SketchPlane.Top), 0.0, 0.0, false, null, refs).also { d.add(it) }
        val built = Rebuilder(k).rebuild(d.active)
        assertEquals("The points are in a line", built.errors[flat.id])
    }

    @Test
    fun linesMakeSurfacesAndFacesCopyOut() {
        val k = FakeKernel()
        val d = Design()
        val sketch = sketchAt(d, 0.0, 10.0)
        val box = extrude(d, sketch, Operation.NewBody)
        val sheet = ExtrudeFeature(d.newId(), "Sheet", sketch.id, emptyList(), 5.0, 0.0, Operation.Cut, surface = true).also { d.add(it) }
        val turned = RevolveFeature(d.newId(), "Turned", sketch.id, emptyList(), AxisRef.SketchY, PI, Operation.Join, surface = true).also { d.add(it) }
        val copy = OffsetSurfaceFeature(d.newId(), "Copy", listOf("F${box.id}.end"), 2.0).also { d.add(it) }
        val built = Rebuilder(k).rebuild(d.active)
        assertTrue(built.errors.isEmpty(), built.errors.toString())
        // Each is a new body whatever the operation says.
        assertEquals(4, built.bodies.size)
        assertTrue("surface ${sheet.id} extrude 4" in k.calls)
        assertTrue("surface ${turned.id} revolve 4" in k.calls)
        assertTrue("offsetSurface ${copy.id} [F${box.id}.end] 2.0" in k.calls)
    }

    @Test
    fun aBodyIsErasedAtItsSpotsAndSeparatedIntoBodies() {
        val k = FakeKernel()
        val d = Design()
        extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        val erase = MeshEraseFeature(d.newId(), "Erase", "Body 1", listOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0, 2.0))
        d.add(erase)
        d.add(SeparateFeature(d.newId(), "Separate", "Body 1"))
        val built = Rebuilder(k).rebuild(d.active)
        assertTrue(built.errors.isEmpty(), built.errors.toString())
        assertTrue("erase ${erase.id} 2" in k.calls)
        // The first piece keeps the body's label.
        assertEquals(listOf("Body 1", "Body 2"), built.bodies.map { it.label })
        val none = Rebuilder(k).rebuild(listOf(MeshEraseFeature(9, "Erase", "Body 1", emptyList())))
        assertTrue(none.errors.containsKey(9))
    }

    @Test
    fun anInsertedDesignBringsItsShownBodiesIn() {
        val k = FakeKernel()
        val part = Design()
        extrude(part, sketchAt(part, 0.0, 10.0), Operation.NewBody)
        extrude(part, sketchAt(part, 20.0, 5.0), Operation.NewBody)
        part.bodies["Body 2"] = Design.BodyInfo(hidden = true)
        val text = com.rm.parrotmetric.io.DesignFile.write(part, "Part")
        val d = Design()
        extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        val link = LinkFeature(d.newId(), "Part", "Part.pmet", text, "Part", dx = 100.0)
        d.add(link)
        d.add(LinkFeature(d.newId(), "Part 2", "Part.pmet", text, "Part 2"))
        val built = Rebuilder(k).rebuild(d.active)
        assertTrue(built.errors.isEmpty(), built.errors.toString())
        // The hidden body stays out; each copy is a new body in its own component.
        assertEquals(listOf("Body 1", "Body 2", "Body 3"), built.bodies.map { it.label })
        assertEquals(mapOf("Body 2" to "Part", "Body 3" to "Part 2"), built.linked)
        assertTrue("transform ${link.id} l0." in k.calls)
        val broken = Rebuilder(k).rebuild(listOf(LinkFeature(9, "Bad", "Bad.pmet", "nonsense", "Bad")))
        assertEquals("Bad.pmet can't be read", broken.errors[9])
    }

    @Test
    fun threadsCanBeOnlyDrawnAndFastenersCarryTheirs() {
        val k = FakeKernel()
        val d = Design()
        val box = extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        val drawn = ThreadFeature(d.newId(), "Thread", "F${box.id}.end", 1.5, symbol = true).also { d.add(it) }
        val bolt = FastenerFeature(d.newId(), "Fastener", FastenerKind.SocketCap, "M6", 20.0, null, plane = PlaneRef.Fixed(SketchPlane.Top), u = 30.0)
        d.add(bolt)
        val nut = FastenerFeature(d.newId(), "Nut", FastenerKind.Nut, "1/4-20", 0.0, null, modelled = true)
        d.add(nut)
        val built = Rebuilder(k).rebuild(d.active)
        assertTrue(built.errors.isEmpty(), built.errors.toString())
        assertTrue(k.calls.none { it.startsWith("thread ${drawn.id}") })
        assertEquals(listOf(ThreadMark("F${box.id}.end", 1.5), ThreadMark("F${bolt.id}.thread", 1.0)), built.threads)
        assertTrue(k.calls.any { it.startsWith("fastener ${bolt.id} 0 Vec3(x=30.0, y=0.0, z=0.0)") })
        // A modelled nut's hole is the thread's smaller size, and the thread is cut.
        val minor = 0.25 * 25.4 - 1.0825 * 25.4 / 20
        assertTrue(k.calls.any { it.startsWith("fastener ${nut.id} 3") && it.endsWith(" $minor") }, k.calls.toString())
        assertTrue("thread ${nut.id} F${nut.id}.thread ${25.4 / 20}" in k.calls)
    }

    @Test
    fun aGearBesideAnotherMeshesWithIt() {
        val top = PlaneRef.Fixed(SketchPlane.Top)
        val a = GearFeature(1, "Gear 1", top, 10.0, 5.0, 2.0, 20, 8.0, helix = 0.3, turn = 0.1)
        val b = meshed(GearFeature(2, "Gear 2", PlaneRef.Fixed(SketchPlane.Front), 0.0, 0.0, 1.0, 30, 8.0, meshWith = 1, around = PI / 2), listOf(a))
        // 20 and 30 teeth of module 2: centres 50 mm apart, straight up from the first.
        assertEquals(10.0, b.u, 1e-9)
        assertEquals(55.0, b.v, 1e-9)
        assertEquals(top, b.plane)
        assertEquals(2.0, b.module)
        assertEquals(-0.3, b.helix)
        // Where they meet, the first is (pi/2 - 0.1) / (2pi/20) teeth round; the second half a tooth the other way.
        val phase = (PI / 2 - 0.1) / (2 * PI / 20)
        val mine = 0.5 - (phase - kotlin.math.floor(phase))
        assertEquals(PI / 2 + PI - mine * 2 * PI / 30, b.turn, 1e-9)
        assertFailsWith<KernelException> { meshed(GearFeature(3, "Gear 3", top, 0.0, 0.0, 1.0, 30, 8.0, meshWith = 9), listOf(a)) }
    }

    @Test
    fun frameMembersFollowTheirPath() {
        val s = Sketch()
        s.addLine(s.addPoint(0.0, 0.0), s.addPoint(30.0, 40.0))
        val line = SketchFeature(1, "Line", PlaneRef.Fixed(SketchPlane.Top), s)
        val k = FakeKernel()
        val builder = Rebuilder(k)
        for (profile in FrameProfile.entries) {
            val member = PipeFeature(2, "Member", PathRef.Sketch(1), 0.0, 0.0, Operation.NewBody, FrameSection(profile))
            val built = builder.rebuild(listOf(line, member))
            assertTrue(built.errors.isEmpty(), built.errors.toString())
            assertEquals(50.0, k.lastForward, 1e-9)
            assertEquals(0.6, k.lastPlane!!.normal.x, 1e-9)
            assertEquals(0.8, k.lastPlane!!.normal.y, 1e-9)
            if (profile == FrameProfile.Box) assertEquals(8, k.lastRegions.single().curveIds.size)
        }
        val invalid = PipeFeature(2, "Member", PathRef.Sketch(1), 0.0, 0.0, Operation.NewBody, FrameSection(wall = 10.0))
        assertTrue(2 in builder.rebuild(listOf(line, invalid)).errors)
    }

    @Test
    fun sweepsPipesCoilsLoftsAndThreadsBuild() {
        val k = FakeKernel()
        val d = Design()
        val profile = sketchAt(d, 0.0, 10.0)
        val path = sketchAt(d, 0.0, 30.0)
        val box = extrude(d, profile, Operation.NewBody)
        val region = RegionRef(listOf(1, 2, 3, 4), 0.0, 0.0)
        d.add(SweepFeature(d.newId(), "Sweep", profile.id, listOf(region), PathRef.Sketch(path.id), Operation.NewBody))
        d.add(PipeFeature(d.newId(), "Pipe", PathRef.Edges(listOf("F${box.id}.s1|F${box.id}.end")), 4.0, 2.0, Operation.NewBody))
        d.add(CoilFeature(d.newId(), "Coil", PlaneRef.Fixed(SketchPlane.Top), 50.0, 0.0, 10.0, 3.0, 5.0, 1.0, false, Operation.NewBody))
        d.add(LoftFeature(d.newId(), "Loft", listOf(LoftSection(profile.id, region), LoftSection(path.id, region)), false, Operation.NewBody))
        val thread = ThreadFeature(d.newId(), "Thread", "F${box.id}.end", 1.5).also { d.add(it) }
        val built = Rebuilder(k).rebuild(d.active)
        assertTrue(built.errors.isEmpty(), built.errors.toString())
        assertEquals(5, built.bodies.size)
        assertTrue(k.calls.any { it.startsWith("sweep") && it.endsWith("sketch") })
        assertTrue("pipe ${d.features[4].id}" in k.calls)
        assertTrue("thread ${thread.id} F${box.id}.end 1.5" in k.calls)
        assertTrue(k.calls.any { it.startsWith("loft") && it.endsWith(" 2") })
    }

    @Test
    fun aCutGoesIntoTheBodyItIsSetToChangeEvenWhenAnotherIsOnTheOtherSide() {
        val k = FakeKernel()
        val d = Design()
        // Body 1 from 0 to 10, Body 2 from 10 to 20; a cut sketched at 10 is set to change Body 2.
        extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        extrude(d, sketchAt(d, 10.0, 10.0), Operation.NewBody)
        val s = sketchAt(d, 10.0, 0.5)
        val r = Rebuilder(k)
        r.rebuild(d.active)
        // Only the cut is built from here on, its sketch facing Body 1.
        k.facingBack = 10.0
        d.add(ExtrudeFeature(d.newId(), "Extrude", s.id, listOf(RegionRef(listOf(1, 2, 3, 4), 0.0, 0.0)), 3.0, 0.0, Operation.Cut, only = listOf("Body 2")))
        val built = r.rebuild(d.active)
        assertTrue(built.errors.isEmpty(), built.errors.toString())
        // Cut from Body 2 (the fake cut keeps what lies before the tool).
        assertEquals(10.0, k.bodies.getValue(built.bodies[1].handle).to)
    }

    @Test
    fun aThreadWithClearanceEasesItsFaceFirst() {
        val k = FakeKernel()
        val d = Design()
        val box = extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        val thread = ThreadFeature(d.newId(), "Thread", "F${box.id}.end", 1.5, 0.3).also { d.add(it) }
        assertTrue(Rebuilder(k).rebuild(d.active).errors.isEmpty())
        assertTrue("thread ${thread.id} F${box.id}.end 1.5 0.3" in k.calls, k.calls.toString())
    }

    @Test
    fun aFlatFaceIsExtrudedWithItsOutline() {
        val k = FakeKernel()
        k.outline = listOf(ProfileCurve(ProfileCurve.Kind.Line, 0, 2.0, 0.0, 8.0, 0.0), ProfileCurve(ProfileCurve.Kind.Line, 0, 8.0, 0.0, 2.0, 0.0))
        val d = Design()
        val base = extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        val up = ExtrudeFeature(d.newId(), "Extrude 2", -1, emptyList(), 5.0, 0.0, Operation.Join, face = "F${base.id}.end")
        d.add(up)
        val built = Rebuilder(k).rebuild(d.active)
        assertTrue(built.errors.isEmpty(), built.errors.toString())
        assertTrue("extrude ${up.id}" in k.calls)
        // The face is the area round all its edges, on a plane on the face.
        assertEquals(listOf(RegionRef(listOf(1, 2), 0.0, 0.0)), k.lastRegions)
        assertEquals(Vec3(0.0, 0.0, 1.0), k.lastPlane!!.normal)
        assertEquals(10.0, k.lastPlane!!.origin.z)
        assertEquals(1, built.bodies.size)
    }

    @Test
    fun aFaceIsReplacedByAFaceOfAnotherBody() {
        val k = FakeKernel()
        val d = Design()
        val base = extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        val roof = extrude(d, sketchAt(d, 30.0, 10.0), Operation.NewBody)
        val swap = ReplaceFaceFeature(d.newId(), "Replace face", listOf("F${base.id}.end"), "F${roof.id}.s1")
        d.add(swap)
        val built = Rebuilder(k).rebuild(d.active)
        assertTrue(built.errors.isEmpty(), built.errors.toString())
        assertTrue("replaceFaces ${swap.id} [F${base.id}.end] true F${roof.id}.s1" in k.calls, k.calls.toString())
        // The surface gone: a reason, not a crash.
        d.add(ReplaceFaceFeature(d.newId(), "Replace face 2", listOf("F${base.id}.end"), "F99.s1"))
        assertEquals(1, Rebuilder(FakeKernel()).rebuild(d.active).errors.size)
    }

    @Test
    fun pressPullDeleteFaceAndFeaturePatterns() {
        val k = FakeKernel()
        val d = Design()
        val base = extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        val boss = extrude(d, sketchAt(d, 5.0, 3.0), Operation.Join)
        val pattern = PatternFeature(d.newId(), "Pattern", emptyList(), false, Axis3.X, 3, 0.0, 0.0, null, 1, 0.0, join = false,
            path = PathRef.Sketch(boss.sketchId), features = listOf(boss.id))
        d.add(pattern)
        val pull = OffsetFaceFeature(d.newId(), "Press pull", listOf("F${base.id}.end"), 2.0)
        d.add(pull)
        d.add(DeleteFaceFeature(d.newId(), "Delete face", listOf("F${boss.id}.s1")))
        val smooth = MeshEditFeature(d.newId(), "Smooth", "Body 2", MeshEdit.Smooth, 30.0, 3)
        d.add(smooth)
        d.add(MirrorFeature(d.newId(), "Mirror", emptyList(), PlaneRef.Fixed(SketchPlane.Right), false, features = listOf(boss.id)))
        val r = Rebuilder(k)
        val built = r.rebuild(d.active)
        assertTrue(built.errors.isEmpty(), built.errors.toString())
        // The boss again at 15 and 25 along the path, apart from the body so new bodies, then mirrored to -8.
        assertEquals(listOf("Body 1", "Body 2", "Body 3", "Body 4"), built.bodies.map { it.label })
        assertEquals(listOf(15.0, 25.0, -8.0), built.bodies.drop(1).map { k.bodies.getValue(it.handle).from })
        assertTrue("offsetFaces ${pull.id} [F${base.id}.end] 2.0" in k.calls)
        assertTrue(k.calls.any { it.startsWith("deleteFaces") })
        assertTrue("meshEdit ${smooth.id} 2 30.0 3" in k.calls)
        assertTrue("transform ${pattern.id} f${boss.id}.0" in k.calls)
        r.clear()
        assertTrue(k.bodies.isEmpty())
    }

    @Test
    fun aPatternRepeatsWhatAMirrorOfFeaturesPlaced() {
        val k = FakeKernel()
        val d = Design()
        extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        val boss = extrude(d, sketchAt(d, 5.0, 3.0), Operation.Join)
        val mirror = MirrorFeature(d.newId(), "Mirror", emptyList(), PlaneRef.Fixed(SketchPlane.Right), false, features = listOf(boss.id)).also { d.add(it) }
        val pattern = PatternFeature(d.newId(), "Pattern", emptyList(), false, Axis3.X, 2, 30.0, 0.0, null, 1, 0.0, join = false, features = listOf(mirror.id))
        d.add(pattern)
        val built = Rebuilder(k).rebuild(d.active)
        assertTrue(built.errors.isEmpty(), built.errors.toString())
        // The mirrored boss at -8, and again 30 along.
        assertEquals(listOf(-8.0, 22.0), built.bodies.drop(1).map { k.bodies.getValue(it.handle).from })
        assertTrue("transform ${pattern.id} f${boss.id}.0" in k.calls, k.calls.toString())
    }

    @Test
    fun jointsMoveComponentsAndRigidOnesGoTogether() {
        val k = FakeKernel()
        val d = Design()
        extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        extrude(d, sketchAt(d, 20.0, 10.0), Operation.NewBody)
        extrude(d, sketchAt(d, 40.0, 10.0), Operation.NewBody)
        d.add(JointFeature(d.newId(), "Held", JointKind.Rigid, "Knob", "Lid"))
        val slide = JointFeature(d.newId(), "Slide", JointKind.Slide, "Lid", "Base", axis = Axis3.X, value = 5.0)
        d.add(slide)
        val r = Rebuilder(k)
        val comps = mapOf("Body 1" to "Base", "Body 2" to "Lid", "Body 3" to "Knob")
        val built = r.rebuild(d.active, components = comps)
        assertTrue(built.errors.isEmpty(), built.errors.toString())
        assertEquals(listOf(0.0, 25.0, 45.0), built.bodies.map { k.bodies.getValue(it.handle).from })
        // Taking the knob out of its component leaves it behind.
        val again = r.rebuild(d.active, components = comps - "Body 3")
        assertEquals(40.0, k.bodies.getValue(again.bodies[2].handle).from)
        r.clear()
        assertTrue(k.bodies.isEmpty())
    }

    /** Where a matrix takes a point. */
    private fun DoubleArray.at(p: Vec3) = Vec3(
        this[0] * p.x + this[1] * p.y + this[2] * p.z + this[3],
        this[4] * p.x + this[5] * p.y + this[6] * p.z + this[7],
        this[8] * p.x + this[9] * p.y + this[10] * p.z + this[11],
    )

    private fun assertNear(want: Vec3, got: Vec3) =
        assertTrue((want - got).let { it.dot(it) } < 1e-18, "wanted $want, got $got")

    @Test
    fun eachKindOfJointMovesAsItShould() {
        val p = Vec3(10.0, 0.0, 0.0)
        val z = Vec3(0.0, 0.0, 1.0)
        fun joint(kind: JointKind, a: Double = 0.0, b: Double = 0.0, c: Double = 0.0) = JointFeature(1, "J", kind, "A", null, value = a, value2 = b, value3 = c)
        val pt = Vec3(11.0, 0.0, 0.0)
        assertNear(pt, jointMatrix(joint(JointKind.Rigid), p, z, 0.0).at(pt))
        // A quarter turn round the axis through p.
        assertNear(Vec3(10.0, 1.0, 0.0), jointMatrix(joint(JointKind.Turn), p, z, PI / 2).at(pt))
        assertNear(Vec3(11.0, 0.0, 5.0), jointMatrix(joint(JointKind.Slide, 5.0), p, z, 0.0).at(pt))
        assertNear(Vec3(10.0, 1.0, 3.0), jointMatrix(joint(JointKind.TurnSlide, PI / 2, 3.0), p, z, PI / 2).at(pt))
        // Planar on a face facing up: turned round its normal, then slid along x and y.
        assertNear(Vec3(12.0, 4.0, 0.0), jointMatrix(joint(JointKind.Planar, PI / 2, 2.0, 3.0), p, z, PI / 2).at(pt))
        // Ball: a quarter turn round y about p takes a point on x down to -z.
        assertNear(Vec3(10.0, 0.0, -1.0), jointMatrix(joint(JointKind.Ball, 0.0, PI / 2, 0.0), p, z, 0.0).at(pt))
        // Then round z: the three angles go x, y, z in turn.
        assertNear(Vec3(10.0, 0.0, -1.0), jointMatrix(joint(JointKind.Ball, 0.0, PI / 2, PI / 2), p, z, 0.0).at(pt))
        assertNear(Vec3(10.0, 1.0, 0.0), jointMatrix(joint(JointKind.Ball, PI / 2, 0.0, PI / 2), p, z, 0.0).at(pt))
        // Slot: a quarter turn round the pin, then 2 along a slot a quarter turn round from x, so along y; and held to 1.
        assertNear(Vec3(10.0, 3.0, 0.0), jointMatrix(joint(JointKind.Slot, PI / 2, 2.0, PI / 2), p, z, PI / 2).at(pt))
        assertNear(Vec3(10.0, 2.0, 0.0), jointMatrix(joint(JointKind.Slot, PI / 2, 2.0, PI / 2).copy(slideMax = 1.0), p, z, PI / 2).at(pt))
        // Planar's directions across a face facing x are y and z.
        assertEquals(Vec3(0.0, 1.0, 0.0) to Vec3(0.0, 0.0, 1.0), across(Vec3(1.0, 0.0, 0.0)))
    }

    @Test
    fun jointLimitsStopTheMove() {
        val pt = Vec3(1.0, 0.0, 0.0)
        val z = Vec3(0.0, 0.0, 1.0)
        val o = Vec3(0.0, 0.0, 0.0)
        val turn = JointFeature(1, "J", JointKind.Turn, "A", null, value = PI, turnMin = -PI / 2, turnMax = PI / 2)
        assertEquals(PI / 2, turn.turnWithin(turn.value))
        assertEquals(-PI / 2, turn.turnWithin(-PI))
        val ball = JointFeature(1, "J", JointKind.Ball, "A", null, value3 = PI, turnMax = PI / 2)
        assertNear(Vec3(0.0, 1.0, 0.0), jointMatrix(ball, o, z, 0.0).at(pt))
        val planar = JointFeature(1, "J", JointKind.Planar, "A", null, value2 = -20.0, value3 = 20.0, slideMin = -5.0, slideMax = 5.0)
        assertNear(Vec3(-4.0, 5.0, 0.0), jointMatrix(planar, o, z, 0.0).at(pt))

        // Through a rebuild: a slide of 50 held to 8.
        val k = FakeKernel()
        val d = Design()
        extrude(d, sketchAt(d, 0.0, 10.0), Operation.NewBody)
        extrude(d, sketchAt(d, 20.0, 10.0), Operation.NewBody)
        d.add(JointFeature(d.newId(), "Slide", JointKind.Slide, "Lid", "Base", axis = Axis3.X, value = 50.0, slideMax = 8.0))
        val built = Rebuilder(k).rebuild(d.active, components = mapOf("Body 1" to "Base", "Body 2" to "Lid"))
        assertTrue(built.errors.isEmpty(), built.errors.toString())
        assertEquals(28.0, k.bodies.getValue(built.bodies[1].handle).from)
    }

    @Test
    fun aGearedJointTurnsWithTheOneItFollows() {
        val top = PlaneRef.Fixed(SketchPlane.Top)
        val comps = mapOf("Body 1" to "Small", "Body 2" to "Big")
        fun build(follower: JointFeature): Pair<Built, FakeKernel> {
            val k = FakeKernel()
            val d = Design()
            d.add(GearFeature(d.newId(), "Gear 1", top, 0.0, 0.0, 1.0, 20, 5.0))
            d.add(GearFeature(d.newId(), "Gear 2", top, 25.0, 0.0, 1.0, 30, 5.0))
            val lead = JointFeature(d.newId(), "Drive", JointKind.Turn, "Small", null, value = 0.6)
            d.add(lead)
            d.add(follower.copy(id = d.newId(), linkedTo = lead.id))
            return Rebuilder(k).rebuild(d.active, components = comps) to k
        }
        fun angle(m: DoubleArray) = kotlin.math.atan2(m[4], m[0])
        val follower = JointFeature(0, "Driven", JointKind.Turn, "Big", null)
        // 20 teeth over 30, the other way.
        val (built, k) = build(follower)
        assertTrue(built.errors.isEmpty(), built.errors.toString())
        assertEquals(-0.4, angle(k.matrices.last()), 1e-12)
        // Its own turn adds on, and its limits still hold.
        assertEquals(-0.3, angle(build(follower.copy(value = 0.1)).second.matrices.last()), 1e-12)
        assertEquals(-0.35, angle(build(follower.copy(turnMin = -0.35)).second.matrices.last()), 1e-12)
        // A ratio given is used as it is.
        assertEquals(1.2, angle(build(follower.copy(ratio = 2.0)).second.matrices.last()), 1e-12)
        val cam = follower.copy(kind = JointKind.Slide, axis = Axis3.X, camLift = 10.0, value = 1.0)
        val (camBuilt, camKernel) = build(cam)
        assertTrue(camBuilt.errors.isEmpty(), camBuilt.errors.toString())
        assertEquals(1.0 + 5.0 * (1 - kotlin.math.cos(0.6)), camKernel.matrices.last()[3], 1e-9)
        assertEquals(1.5, build(cam.copy(slideMax = 1.5)).second.matrices.last()[3], 1e-9)
        // Only Turn joints gear together.
        val slid = build(follower.copy(kind = JointKind.Slide)).first
        assertEquals(1, slid.errors.size)
    }
}
