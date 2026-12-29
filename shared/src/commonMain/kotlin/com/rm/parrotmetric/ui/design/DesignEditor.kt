package com.rm.parrotmetric.ui.design

import com.rm.parrotmetric.ui.tap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rm.parrotmetric.design.Axis3
import com.rm.parrotmetric.design.AxisRef
import com.rm.parrotmetric.design.CombineFeature
import com.rm.parrotmetric.design.DraftFeature
import com.rm.parrotmetric.design.HoleFeature
import com.rm.parrotmetric.design.HoleKind
import com.rm.parrotmetric.design.MirrorFeature
import com.rm.parrotmetric.design.MoveFeature
import com.rm.parrotmetric.design.PatternFeature
import com.rm.parrotmetric.design.PlaneFeature
import com.rm.parrotmetric.design.AxisFeature
import com.rm.parrotmetric.design.ShellFeature
import com.rm.parrotmetric.design.SplitFeature
import com.rm.parrotmetric.design.Built
import com.rm.parrotmetric.design.ChamferFeature
import com.rm.parrotmetric.design.ChamferKind
import com.rm.parrotmetric.design.PointFeature
import com.rm.parrotmetric.design.PointRef
import com.rm.parrotmetric.design.Design
import com.rm.parrotmetric.design.ExtrudeFeature
import com.rm.parrotmetric.design.Feature
import com.rm.parrotmetric.design.FilletFeature
import com.rm.parrotmetric.design.ImportFeature
import com.rm.parrotmetric.design.Kernel
import com.rm.parrotmetric.design.Operation
import com.rm.parrotmetric.design.PlaneRef
import com.rm.parrotmetric.design.Rebuilder
import com.rm.parrotmetric.design.canMove
import com.rm.parrotmetric.design.moveStep
import com.rm.parrotmetric.design.RegionRef
import com.rm.parrotmetric.design.RevolveFeature
import com.rm.parrotmetric.design.SketchFeature
import com.rm.parrotmetric.io.DesignFile
import com.rm.parrotmetric.sketch.ProfileCurve
import com.rm.parrotmetric.sketch.RegionFinder
import com.rm.parrotmetric.sketch.Sketch
import com.rm.parrotmetric.sketch.SketchPlane
import com.rm.parrotmetric.sketch.Vec3
import com.rm.parrotmetric.sketch.profileCurves
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The 3D view, as the design editor uses it. The platform supplies it. */
interface Viewport {
    /** Threads to draw as a symbol from the next show(): each on a body's face. */
    fun threadMarks(marks: List<Pair<Long, com.rm.parrotmetric.design.ThreadMark>>) {}
    /** Bodies drawn moved from where they are, from the next show(), for an exploded view. */
    fun bodyOffsets(offsets: Map<Long, Vec3>) {}
    /** The point on a shown mesh body under the last tap, and its place among the bodies shown; null if there's none or it was asked for already. */
    fun tappedMeshPoint(): Pair<Vec3, Int>? = null
    /**
     * Shows these bodies, these sketches with their areas pickable, and construction planes, axes and points. Clears the selection.
     * [preview] is an open panel's preview, which the view doesn't frame when it grows.
     */
    fun show(
        bodies: List<Long>, sketches: List<Pair<SketchPlane, List<ProfileCurve>>>,
        planes: List<SketchPlane>, axes: List<Pair<Vec3, Vec3>>, points: List<Vec3>, colours: List<Int>,
        canvases: List<com.rm.parrotmetric.design.PlacedCanvas>, refit: Boolean, preview: Boolean = false,
    )
    /** Reads a picture and keeps it under key for canvases; its width and height in pixels, or null if it can't be read. */
    fun canvasImage(key: Int, bytes: ByteArray): IntArray?
    /** Selected construction planes, by their place in the list shown. */
    fun selectedPlanes(): List<Int>
    /** The selected flat part of a mesh: its middle and outward normal, or null. */
    fun selectedMeshPlane(): Pair<Vec3, Vec3>?
    /** Where these bodies cross a plane, as curves on it. */
    fun section(bodies: List<Long>, plane: SketchPlane): List<ProfileCurve>
    /** Lines describing what's selected, for Measure. */
    fun measure(): List<String>
    /** Hides what's behind a plane through origin facing normal, or shows everything again. */
    fun setSection(on: Boolean, origin: Vec3, normal: Vec3)
    /** Colours bodies to check them for printing: 0 off, 1 overhangs past limit radians, 2 walls thinner than limit mm. */
    fun setAnalysis(mode: Int, limit: Double) {}
    /** The way a part is pulled from its mould, for the draft check. */
    fun setPull(pull: Vec3) {}
    /** Sketch areas are picked over bodies in front of them. */
    fun setAreasFirst(on: Boolean) {}
    /** A face's edges as curves on a plane, for projecting into a sketch. Throws if the face is gone. */
    fun faceOutline(body: Long, face: String, plane: SketchPlane): List<ProfileCurve>
    fun selectedEdges(): List<String>
    /** Names of the selected corners of solids. */
    fun selectedCorners(): List<String>
    /** Selected faces as body number (in the order shown) and face name. */
    fun selectedFaces(): List<Pair<Int, String>>
    /** The names of the edges round faces given as body number and name; empty if the core can't say. */
    fun faceEdges(faces: List<Pair<Int, String>>): List<String> = emptyList()
    /** Selected sketch areas as sketch number (in the order shown) and area number. */
    fun selectedRegions(): List<Pair<Int, Int>>
    fun select(edges: List<String>, regions: List<Pair<Int, Int>>, faces: List<String> = emptyList(), corners: List<String> = emptyList())
    fun clearSelection()
    fun viewFrom(yaw: Float, pitch: Float)
    fun fit()
    fun isMesh(body: Long): Boolean
    fun triangles(): Int
}

/** A step for the history bar. [warning] is set when it built only after finding something again by its shape; [off] when turned off. */
data class HistoryEntry(
    val id: Int, val name: String, val kind: Kind, val error: String?, val active: Boolean,
    val warning: String? = null, val off: Boolean = false,
    /** The tool that makes this kind of step, for its icon, or null. */
    val tool: String? = null,
) {
    enum class Kind { Sketch, Create, Modify, Construct, Import }
}

/**
 * Editing the design: the history, rebuilding it, the feature panels and
 * undo. Rebuilds run off the main thread, one at a time.
 */
class DesignEditor(
    private val kernel: Kernel,
    private val finder: RegionFinder,
    private val viewport: Viewport,
    private val scope: CoroutineScope,
) {
    val design = Design()
    private val rebuilder = Rebuilder(kernel)
    private val lock = Mutex()

    /** Goes up when the history changes. */
    var version by mutableIntStateOf(0)
        private set
    var built by mutableStateOf<Built?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    /** Triangles in the mesh bodies shown, for the top bar. */
    var triangles by mutableIntStateOf(0)
        private set
    var message by mutableStateOf<String?>(null)

    /** Why Done didn't go through: shown in the open panel until the next change to it. */
    var panelMessage by mutableStateOf<String?>(null)
    private var panelMessageFor: Any? = null

    /** [panelMessage], if it was for the panel that's open now. */
    fun panelNote(): String? = panelMessage.takeIf { panelMessageFor === panel }
    /** The tool last started, by its id in Tools, for Repeat. */
    var lastTool by mutableStateOf<String?>(null)
    /** Asks the toolbar's Sketch button to drop down its planes (the N key with no face or plane picked). */
    var sketchMenu by mutableStateOf(false)
    /** The pick is one construction plane or one flat face, the same test as sketchPlaneUnderSelection. Kept on each selection change. */
    var flatPick by mutableStateOf(false)
        private set
    var panel by mutableStateOf<FeatureDraft?>(null)
        private set

    /** Called when the history changes, for autosave. */
    var onHistoryChanged: () -> Unit = {}

    /** Called on the main thread after each rebuild is shown, which clears the view's selection. */
    var onShown: () -> Unit = {}

    /** The bodies shown, in the order the viewport numbers them. Hidden ones aren't. */
    private var shownBodies: List<com.rm.parrotmetric.design.BodyState> = emptyList()

    /** The construction planes shown, in the order the viewport numbers them. */
    private var shownPlanes: List<PlaneFeature> = emptyList()

    /** The sketches shown, in the order the viewport numbers them. */
    private var shownSketches: List<SketchFeature> = emptyList()

    private val undoStack = ArrayDeque<Design.Snapshot>()
    private val redoStack = ArrayDeque<Design.Snapshot>()
    // With a panel open, undo and redo work on the panel's own value edits, never the design.
    val canUndo get() = panel?.let { panelHistory.canUndo(it) } ?: (version >= 0 && undoStack.isNotEmpty())
    val canRedo get() = panel?.let { panelHistory.canRedo(it) } ?: (version >= 0 && redoStack.isNotEmpty())

    fun history(): List<HistoryEntry> {
        val errors = built?.errors ?: emptyMap()
        val warnings = built?.warnings ?: emptyMap()
        return design.features.mapIndexed { i, f ->
            val kind = when (f) {
                is SketchFeature -> HistoryEntry.Kind.Sketch
                is ExtrudeFeature, is RevolveFeature, is com.rm.parrotmetric.design.PrimitiveFeature, is com.rm.parrotmetric.design.SweepFeature,
                is com.rm.parrotmetric.design.PipeFeature, is com.rm.parrotmetric.design.CoilFeature, is com.rm.parrotmetric.design.LoftFeature,
                is com.rm.parrotmetric.design.GearFeature, is com.rm.parrotmetric.design.LinkFeature,
                is com.rm.parrotmetric.design.SculptFeature -> HistoryEntry.Kind.Create
                is ImportFeature -> HistoryEntry.Kind.Import
                is PlaneFeature, is AxisFeature, is PointFeature, is com.rm.parrotmetric.design.CanvasFeature -> HistoryEntry.Kind.Construct
                else -> HistoryEntry.Kind.Modify
            }
            val off = f.id in design.suppressed
            HistoryEntry(f.id, f.name, kind, if (off) null else errors[f.id], i < design.marker, if (off) null else warnings[f.id], off, toolFor(f))
        }
    }

    /** The tool a step comes from, by the tool ids in Tools, for its icon. Named here, since release builds rename classes. */
    private fun toolFor(f: Feature): String? = when (f) {
        is com.rm.parrotmetric.design.PrimitiveFeature -> f.kind.name.lowercase()
        is com.rm.parrotmetric.design.MeshEditFeature -> f.kind.name.lowercase()
        is com.rm.parrotmetric.design.MeshEraseFeature -> "erase"
        is com.rm.parrotmetric.design.SeparateFeature -> "separate"
        is ExtrudeFeature -> "extrude"
        is RevolveFeature -> "revolve"
        is com.rm.parrotmetric.design.SweepFeature -> "sweep"
        is com.rm.parrotmetric.design.LoftFeature -> "loft"
        is com.rm.parrotmetric.design.PipeFeature -> if (f.frame == null) "pipe" else "frame"
        is com.rm.parrotmetric.design.CoilFeature -> "coil"
        is com.rm.parrotmetric.design.GearFeature -> "gear"
        is com.rm.parrotmetric.design.FastenerFeature -> "fastener"
        is com.rm.parrotmetric.design.LinkFeature -> "insert"
        is com.rm.parrotmetric.design.PatchFeature -> "patch"
        is com.rm.parrotmetric.design.StitchFeature -> "stitch"
        is com.rm.parrotmetric.design.ThickenFeature -> "thicken"
        is FilletFeature -> "fillet"
        is ChamferFeature -> "chamfer"
        is com.rm.parrotmetric.design.ShellFeature -> "shell"
        is com.rm.parrotmetric.design.OffsetFaceFeature -> "presspull"
        is com.rm.parrotmetric.design.OffsetSurfaceFeature -> "offsetsurface"
        is com.rm.parrotmetric.design.DeleteFaceFeature -> "deleteface"
        is com.rm.parrotmetric.design.ReplaceFaceFeature -> "replaceface"
        is com.rm.parrotmetric.design.DraftFeature -> "draft"
        is com.rm.parrotmetric.design.RibFeature -> if (f.web) "web" else "rib"
        is com.rm.parrotmetric.design.EmbossFeature -> "emboss"
        is HoleFeature -> "hole"
        is com.rm.parrotmetric.design.SheetMetalFeature -> "sheetMetal"
        is com.rm.parrotmetric.design.BossFeature -> "boss"
        is com.rm.parrotmetric.design.SnapFitFeature -> "snapfit"
        is com.rm.parrotmetric.design.ThreadFeature -> "thread"
        is com.rm.parrotmetric.design.LipFeature -> "lip"
        is MirrorFeature -> "mirror"
        is PatternFeature -> "pattern"
        is com.rm.parrotmetric.design.JointFeature -> "joint"
        is CombineFeature -> "combine"
        is com.rm.parrotmetric.design.SplitFeature -> "split"
        is com.rm.parrotmetric.design.MoveFeature -> "move"
        is com.rm.parrotmetric.design.AlignFeature -> "align"
        is com.rm.parrotmetric.design.ConvertFeature -> "tosolid"
        is com.rm.parrotmetric.design.SculptFeature -> "sculpt"
        is PlaneFeature -> "plane.offset"
        is AxisFeature -> "axis"
        is PointFeature -> "point"
        is com.rm.parrotmetric.design.CanvasFeature -> "canvas"
        is ImportFeature -> "open"
        else -> null
    }

    /** Every body there is now, labels and handles, hidden ones too. */
    fun allBodies(): List<com.rm.parrotmetric.design.BodyState> = built?.bodies ?: emptyList()


    /** The bodies that aren't hidden, for export. */
    fun bodies(): List<Long> = shownBodies.map { it.handle }

    // Measure and section, which change only what's shown.

    var measuring by mutableStateOf(false)
        private set
    var measureLines by mutableStateOf<List<String>>(emptyList())
        private set

    fun startMeasuring() {
        measuring = true
        measureLines = viewport.measure()
    }

    fun stopMeasuring() {
        measuring = false
    }

    /** Colouring bodies to check them: 0 off, 1 overhangs, 2 thin walls, 3 zebra stripes, 4 curvature, 5 draft. */
    var printCheck by mutableStateOf(0)
    var zebraStripes by mutableStateOf(8.0)
    /** Curves this tight or tighter show in full colour, mm. */
    var curvatureRadius by mutableStateOf(10.0)
    /** Overhangs steeper than this from straight up need support, degrees. */
    var overhangAngle by mutableStateOf(45.0)
    var thinWall by mutableStateOf(1.2)
    /** Faces sloping less than this from the pull's line can't come out of a mould, degrees. */
    var draftAngle by mutableStateOf(1.0)
    /** Which way the part is pulled: square to Top, Front or Right, or to the flat face picked (3). */
    var pullFrom by mutableStateOf(0)
    var pullFlipped by mutableStateOf(false)
    /** The picked flat face's normal, kept when pulling from it. */
    private var pickedPull: Vec3? = null

    /** Pulls square to the flat face picked; false if none is. */
    fun pullFromPicked(): Boolean {
        val (_, face) = viewport.selectedFaces().firstOrNull { it.second.isNotEmpty() } ?: return false
        val n = shownBodies.firstNotNullOfOrNull { kernel.facePlane(it.handle, face) } ?: return false
        pickedPull = Vec3(n[3], n[4], n[5])
        pullFrom = 3
        updatePrintCheck()
        return true
    }

    fun updatePrintCheck() {
        val limit = when (printCheck) {
            1 -> (90 - overhangAngle) * kotlin.math.PI / 180
            2 -> thinWall
            3 -> zebraStripes
            5 -> draftAngle * kotlin.math.PI / 180
            else -> curvatureRadius
        }
        if (printCheck == 5) {
            val pull = (if (pullFrom == 3) pickedPull else null) ?: listOf(SketchPlane.Top, SketchPlane.Front, SketchPlane.Right)[pullFrom.coerceIn(0, 2)].normal
            viewport.setPull(if (pullFlipped) pull * -1.0 else pull)
        }
        viewport.setAnalysis(printCheck, limit)
        rebuild()
    }

    fun stopPrintCheck() {
        printCheck = 0
        updatePrintCheck()
    }

    var sectionOn by mutableStateOf(false)
        private set
    var sectionPlane by mutableStateOf<PlaneRef>(PlaneRef.Fixed(SketchPlane.Front))
    var sectionOffset by mutableStateOf(0.0)
    var sectionFlip by mutableStateOf(false)
    var sectionPlanes: List<Pair<String, PlaneRef>> = emptyList()
        private set

    fun startSection() {
        sectionPlanes = planeChoices()
        sectionOn = true
        updateSection()
    }

    fun stopSection() {
        sectionOn = false
        viewport.setSection(false, Vec3(0.0, 0.0, 0.0), Vec3(0.0, 0.0, 1.0))
    }

    fun updateSection() {
        if (!sectionOn) return
        val plane = resolve(sectionPlane) ?: return
        val n = if (sectionFlip) -plane.normal else plane.normal
        viewport.setSection(true, plane.origin + plane.normal * sectionOffset, n)
    }

    /** Where a plane reference is now: fixed planes as they are, construction planes and faces as last built. */
    private fun resolve(ref: PlaneRef): SketchPlane? = when (ref) {
        is PlaneRef.Fixed -> ref.plane
        is PlaneRef.Construction -> built?.sketchPlanes?.get(ref.featureId)
        is PlaneRef.OnFace -> {
            val body = shownBodies.firstOrNull { ref.face in kernel.faceNames(it.handle) }
            val d = body?.let { try { kernel.facePlane(it.handle, ref.face) } catch (e: Exception) { null } }
            d?.let {
                val n = Vec3(it[3], it[4], it[5])
                val x = if (kotlin.math.abs(n.z) < 0.9) Vec3(0.0, 0.0, 1.0).cross(n) else Vec3(1.0, 0.0, 0.0).cross(n)
                SketchPlane("Face", ref.origin(Vec3(it[0], it[1], it[2]), n), x, n.cross(x))
            }
        }
    }

    // The parts list.

    private fun setInfo(label: String, change: (Design.BodyInfo) -> Design.BodyInfo) {
        checkpoint()
        design.bodies[label] = change(design.info(label))
        changed()
    }

    fun setHidden(label: String, hidden: Boolean) = setInfo(label) { it.copy(hidden = hidden) }

    /** Shows or hides every body in a component. */
    fun setComponentHidden(component: String, hidden: Boolean) {
        checkpoint()
        for (b in allBodies()) if (design.info(b.label).component == component) design.bodies[b.label] = design.info(b.label).copy(hidden = hidden)
        changed()
    }

    /** The component new bodies go into as they're made, or null for none. */
    var activeComponent by mutableStateOf<String?>(null)

    // The bodies there were after the last build, so ones a step has just made can be told apart.
    private var knownLabels: Set<String>? = null
    private val placed = mutableSetOf<String>()

    /** Construction planes there are, by id and name, for the parts list. */
    fun planes(): List<Pair<Int, String>> = design.active.filterIsInstance<PlaneFeature>().map { it.id to it.name }

    fun setPlaneHidden(id: Int, hidden: Boolean) {
        checkpoint()
        if (hidden) design.hiddenPlanes += id else design.hiddenPlanes -= id
        changed()
    }

    /** 0xRRGGBB, or null for the usual grey. */
    fun setColour(label: String, colour: Int?) = setInfo(label) { it.copy(colour = colour) }

    /** Picked for Measure's mass: by its index in Materials. */
    var material by mutableStateOf(0)

    /** The body under the first selected face or edge, else the only body shown: its label and properties (Kernel.properties). */
    fun measuredBody(): Pair<String, DoubleArray>? {
        val shown = shownBodies
        val index = viewport.selectedFaces().firstOrNull()?.first ?: if (shown.size == 1) 0 else return null
        val b = shown.getOrNull(index) ?: return null
        return b.label to (kernel.properties(b.handle)?.takeIf { it.size >= 5 } ?: return null)
    }

    /** Hides the bodies under the selected faces. */
    fun hideSelectedBodies() {
        val labels = pickedBodies()
        if (labels.isEmpty()) return
        checkpoint()
        for (l in labels) design.bodies[l] = design.info(l).copy(hidden = true)
        changed()
    }

    /** Shows only these bodies until [showAll]. */
    fun isolate(labels: Collection<String>) {
        if (labels.isEmpty()) return
        checkpoint()
        design.isolated.clear()
        design.isolated += labels
        changed()
    }

    /** Shows only the bodies under the selected faces. */
    fun isolateSelectedBodies() = isolate(pickedBodies())

    /** Turns isolating off. */
    fun showAll() {
        if (design.isolated.isEmpty()) return
        checkpoint()
        design.isolated.clear()
        changed()
    }

    /** Whether any body is hidden or bodies are isolated. */
    val anyHidden get() = design.isolated.isNotEmpty() || design.bodies.values.any { it.hidden }

    /** Shows every body: ends isolating and shows the hidden ones. */
    fun showEverything() {
        if (!anyHidden) return
        checkpoint()
        design.isolated.clear()
        for ((label, info) in design.bodies.toList()) if (info.hidden) design.bodies[label] = info.copy(hidden = false)
        changed()
    }

    /** A body's place among the bodies shown, or -1. */
    fun shownIndex(label: String) = shownBodies.indexOfFirst { it.label == label }

    /**
     * The step that made the first selected face, or the later of an edge's
     * two faces, by its id; null with neither. Face names start with the
     * making step's id, as "F3.s12".
     */
    fun pickedStep(): Int? {
        val order = design.features.mapIndexed { i, f -> f.id to i }.toMap()
        fun stepOf(name: String) = Regex("F(\\d+)").find(name)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in order }
        viewport.selectedFaces().firstNotNullOfOrNull { stepOf(it.second) }?.let { return it }
        return viewport.selectedEdges().firstNotNullOfOrNull { e -> e.split('|').mapNotNull(::stepOf).maxByOrNull { order[it] ?: -1 } }
    }

    fun rename(label: String, name: String) = setInfo(label) { it.copy(name = name.trim().ifEmpty { null }) }

    fun setSeeThrough(labels: List<String>, on: Boolean) = labels.forEach { l -> setInfo(l) { it.copy(seeThrough = on) } }

    /**
     * A body's colour for the view as the core takes it: 0xRRGGBB, or -1 for the usual grey.
     * See-through adds bit 30, bit 29 keeps the usual grey, and the finish goes in bits 24 to 28.
     */
    private fun tintOf(label: String): Int {
        val info = design.info(label)
        val c = info.colour
        if (!info.seeThrough && info.finish == com.rm.parrotmetric.design.Finish.Plain) return c ?: -1
        return (if (info.seeThrough) 0x40000000 else 0) or (info.finish.ordinal shl 24) or (c ?: 0x20000000)
    }

    fun setFinish(labels: List<String>, finish: com.rm.parrotmetric.design.Finish) = labels.forEach { l -> setInfo(l) { it.copy(finish = finish) } }
    fun setComponent(label: String, component: String?) = setInfo(label) { it.copy(component = component) }

    /** Components in use, in the order their first body comes. */
    fun components(): List<String> = (allBodies().mapNotNull { design.info(it.label).component } + listOfNotNull(activeComponent)).distinct()

    /** A body's name, with its component when it's in one, for lists of bodies to pick from. */
    fun bodyTitle(label: String): String = design.nameOf(label) + (design.info(label).component?.let { " ($it)" } ?: "")

    // Changing the history.

    /** Call before a change that undo should take back. */
    fun checkpoint() {
        undoStack.addLast(design.snapshot())
        if (undoStack.size > 100) undoStack.removeFirst()
        redoStack.clear()
    }

    fun undo() {
        panel?.let { panelHistory.undo(it); return }
        val s = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(design.snapshot())
        design.restore(s)
        changed()
    }

    fun redo() {
        panel?.let { panelHistory.redo(it); return }
        val s = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(design.snapshot())
        design.restore(s)
        changed()
    }

    private fun changed(refit: Boolean = false) {
        version++
        drawingVersion++
        onHistoryChanged()
        rebuild(refit = refit)
    }

    // The drawing.

    /** The newest rebuild's result, set while holding [lock]: its bodies stay alive until the next one. */
    private var current: Built? = null

    /** Goes up when the drawing changes. */
    var drawingVersion by mutableIntStateOf(0)
        private set

    /** Changes the drawing ([change] gets a new one if there isn't one yet). Undo takes it back; nothing is rebuilt. */
    fun changeDrawing(undoable: Boolean = true, change: (com.rm.parrotmetric.drawing.Drawing) -> com.rm.parrotmetric.drawing.Drawing) {
        if (undoable) checkpoint()
        design.drawing = change(design.drawing ?: com.rm.parrotmetric.drawing.Drawing())
        drawingVersion++
        onHistoryChanged()
    }

    /**
     * How the shown solid bodies look from [side], for the drawing; null if they can't be worked out.
     * Off the main thread, while no rebuild is using the kernel.
     */
    suspend fun projectView(side: com.rm.parrotmetric.drawing.ViewSide, cut: Double? = null): com.rm.parrotmetric.drawing.ViewGeometry? =
        withContext(Dispatchers.Default) {
            lock.withLock {
                val bodies = current?.bodies?.filter { !design.info(it.label).hidden }?.map { it.handle } ?: return@withLock null
                if (cut == null) return@withLock kernel.projectView(bodies, side.towards, side.right, true)?.let { (seen, hidden) -> com.rm.parrotmetric.drawing.ViewGeometry(seen, hidden) }
                // A section: what's behind the plane, and the outline where the plane cuts through.
                val t = side.towards
                val origin = t * cut
                // A body the plane misses is kept whole, if it's behind.
                val pieces = bodies.flatMap { h -> runCatching { kernel.split(0, h, origin, t) }.getOrNull()?.takeIf { it.isNotEmpty() } ?: run { kernel.retain(h); listOf(h) } }
                try {
                    val behind = pieces.filter { p ->
                        val box = runCatching { kernel.bounds(p) }.getOrNull() ?: return@filter false
                        Vec3((box[0] + box[3]) / 2, (box[1] + box[4]) / 2, (box[2] + box[5]) / 2).dot(t) < cut
                    }
                    val plane = SketchPlane("Section", origin, side.right, t.cross(side.right))
                    val outline = kernel.section(bodies, plane) ?: emptyList()
                    kernel.projectView(behind, side.towards, side.right, true)?.let { (seen, hidden) -> com.rm.parrotmetric.drawing.ViewGeometry(seen, hidden, outline) }
                } finally {
                    pieces.forEach { kernel.release(it) }
                }
            }
        }

    /** The middle of the shown bodies along [direction], for where a section cuts. */
    fun middleAlong(direction: Vec3): Double {
        val boxes = (current?.bodies ?: return 0.0).filter { !design.info(it.label).hidden }.mapNotNull { runCatching { kernel.bounds(it.handle) }.getOrNull()?.takeIf { b -> b.size >= 6 } }
        if (boxes.isEmpty()) return 0.0
        // The box's corners along the direction.
        val values = boxes.flatMap { b -> listOf(Vec3(b[0], b[1], b[2]), Vec3(b[3], b[4], b[5]), Vec3(b[0], b[4], b[2]), Vec3(b[3], b[1], b[5])) }.map { it.dot(direction) }
        return (values.min() + values.max()) / 2
    }

    /** A hole a drawing can call out: a point on its axis, the axis, its diameter there, and what to say about it. */
    class HoleCallout(val at: Vec3, val axis: Vec3, val diameter: Double, val lines: List<String>)

    /** The holes made with Hole, and threads in holes, for drawing callouts; threads first. */
    fun holeCallouts(): List<HoleCallout> {
        val b = built ?: return emptyList()
        val threads = mutableListOf<HoleCallout>()
        val holes = mutableListOf<HoleCallout>()
        fun n(v: Double) = (kotlin.math.round(v * 100) / 100).toString().removeSuffix(".0")
        for (f in design.built) when (f) {
            is HoleFeature -> {
                val plane = b.sketchPlanes[f.sketchId] ?: continue
                val s = (design.feature(f.sketchId) as? SketchFeature)?.sketch ?: continue
                val points = s.holePoints()
                val count = if (points.size > 1) "${points.size}× " else ""
                val lines = listOf(count + "Ø${n(f.diameter)} " + if (f.depth <= 0) "THRU" else "DEEP ${n(f.depth)}") + when (f.kind) {
                    com.rm.parrotmetric.design.HoleKind.Counterbore -> listOf("CBORE Ø${n(f.topDiameter)} DEEP ${n(f.topDepth)}")
                    com.rm.parrotmetric.design.HoleKind.Countersink -> listOf("CSK Ø${n(f.topDiameter)} × 90°")
                    else -> emptyList()
                }
                for (p in points) {
                    val at = plane.toWorld(s.x(p), s.y(p))
                    holes += HoleCallout(at, plane.normal, f.diameter, lines)
                    if (f.kind != com.rm.parrotmetric.design.HoleKind.Simple) holes += HoleCallout(at, plane.normal, f.topDiameter, lines)
                }
            }
            is com.rm.parrotmetric.design.ThreadFeature -> {
                val shape = b.bodies.firstNotNullOfOrNull { kernel.shapeOf(it.handle, f.face, false) }?.takeIf { it[0] == 2.0 && it.size > 8 && it[8] == 1.0 } ?: continue
                val across = 2 * shape[7]
                // A tapped hole is the thread's size less 1.0825 pitches.
                val size = across + 1.0825 * f.pitch
                val named = (ThreadSizes.metric + ThreadSizes.inch).firstOrNull { kotlin.math.abs(it.pitch - f.pitch) < 1e-6 && kotlin.math.abs(it.across - size) < 0.3 }
                threads += HoleCallout(Vec3(shape[1], shape[2], shape[3]), Vec3(shape[4], shape[5], shape[6]), across, listOf(named?.let { if (it.name.startsWith("M")) "${it.name}×${n(it.pitch)}" else "${it.name} UNC" } ?: "M${n(size)}×${n(f.pitch)}"))
            }
            else -> {}
        }
        return threads + holes
    }

    /**
     * The design as a .pmet file. A new sketch still being drawn ([drawing]:
     * its name, plane and sketch) goes in as if finished, so autosave keeps it.
     */
    fun fileText(title: String, drawing: Triple<String, PlaneRef, Sketch>? = null, sculpted: ByteArray? = null): String {
        if (sculpted != null && sculpted.isNotEmpty() && sculpting != null) {
            // As if Done were pressed, keeping the session going.
            val before = design.snapshot()
            val (editing, body) = sculpting!!
            val old = editing?.let { design.feature(it) } as? com.rm.parrotmetric.design.SculptFeature
            if (old != null) design.replace(com.rm.parrotmetric.design.SculptFeature(old.id, old.name, old.body, sculpted))
            else design.add(com.rm.parrotmetric.design.SculptFeature(design.newId(), "Sculpt", body, sculpted))
            return try { DesignFile.write(design, title) } finally { design.restore(before) }
        }
        if (drawing == null || drawing.third.curves.isEmpty()) return DesignFile.write(design, title)
        val before = design.snapshot()
        design.add(SketchFeature(design.newId(), drawing.first, drawing.second, drawing.third))
        return try {
            DesignFile.write(design, title)
        } finally {
            design.restore(before)
        }
    }

    /** Replaces the design with a file's. Returns its title; throws IllegalArgumentException if it can't be read. */
    fun openFile(text: String): String {
        val title = DesignFile.read(text, design)
        afterReplace()
        return title
    }

    /** Starts again with nothing. Undo brings the old design back, but not its versions, which stay in its file. */
    fun newDesign() {
        checkpoint()
        design.load(emptyList(), 0)
        design.versions.clear()
        panel = null
        forgetSteps()
        changed(refit = true)
    }

    private fun afterReplace() {
        undoStack.clear()
        redoStack.clear()
        panel = null
        forgetSteps()
        changed(refit = true)
    }

    /** Drops the step picked in the history list and the copied step: their ids mean other steps in another design. */
    private fun forgetSteps() {
        selectedStep = null
        renamingStep = null
        stepClipboard = null
        stepExpressions = null
    }

    fun addSketch(name: String, plane: PlaneRef, sketch: Sketch): SketchFeature {
        val f = SketchFeature(design.newId(), name, plane, sketch)
        design.add(f)
        changed()
        return f
    }

    /** A sketch was edited in place; its feature is already in the history. */
    fun sketchChanged() = changed()

    fun importFile(name: String, data: ByteArray, format: Int) {
        if (format == 0 || format == 3 || format == 4) {
            leavePanel {
                panel = ImportDraft(null, name, data, format)
                rebuild(refit = true)
            }
            return
        }
        checkpoint()
        design.add(ImportFeature(design.newId(), name, data, format))
        changed(refit = true)
    }

    /**
     * Builds another design into this one, from [text], its file's contents,
     * as a new component. [file] is its name, to bring it up to date from later.
     */
    fun insertDesign(file: String, text: String) {
        val title = file.removeSuffix(".pmet")
        val taken = design.bodies.values.mapNotNull { it.component }.toSet() + design.features.filterIsInstance<com.rm.parrotmetric.design.LinkFeature>().map { it.component }
        var component = title
        var n = 2
        while (component in taken) component = "$title ${n++}"
        checkpoint()
        design.add(com.rm.parrotmetric.design.LinkFeature(newId(), component, file, text, component))
        changed(refit = true)
    }

    /**
     * Brings inserted designs up to date from their files, as [read] gives
     * them (null if one can't be read). How many changed.
     */
    suspend fun updateLinks(read: suspend (String) -> String?): Int {
        val links = design.features.filterIsInstance<com.rm.parrotmetric.design.LinkFeature>()
        if (links.isEmpty()) return 0
        val texts = links.map { it.file }.distinct().associateWith { read(it) }
        val changes = links.mapNotNull { l -> texts[l.file]?.takeIf { it != l.text }?.let { l.copy(text = it) } }
        if (changes.isEmpty()) return 0
        checkpoint()
        changes.forEach { design.replace(it) }
        changed()
        return changes.size
    }

    /** How far apart components are drawn, 0 where they are. */
    var explode by mutableStateOf(0.0)
        private set

    fun explodeBy(amount: Double) {
        explode = amount
        rebuild()
    }

    /**
     * For an exploded view: each component, or body not in one, moved out
     * from the middle of them all by [explode] times its own distance from it.
     */
    private fun explodeOffsets(bodies: List<com.rm.parrotmetric.design.BodyState>): Map<Long, Vec3> {
        if (explode <= 0.0 || bodies.size < 2) return emptyMap()
        val boxes = bodies.mapNotNull { b -> runCatching { kernel.bounds(b.handle) }.getOrNull()?.takeIf { it.size >= 6 }?.let { b to it } }
        fun middle(list: List<DoubleArray>) = Vec3(
            (list.minOf { it[0] } + list.maxOf { it[3] }) / 2, (list.minOf { it[1] } + list.maxOf { it[4] }) / 2, (list.minOf { it[2] } + list.maxOf { it[5] }) / 2,
        )
        if (boxes.isEmpty()) return emptyMap()
        val all = middle(boxes.map { it.second })
        val out = mutableMapOf<Long, Vec3>()
        for ((_, group) in boxes.groupBy { (b, _) -> design.info(b.label).component ?: b.label }) {
            val move = (middle(group.map { it.second }) - all) * explode
            for ((b, _) in group) out[b.handle] = move
        }
        return out
    }

    /** A line of the parts list: what it is, how many, its size across x, y and z (mm) and volume of one (mm³). */
    class PartLine(val name: String, val count: Int, val size: Triple<Double, Double, Double>?, val volume: Double?)

    /** The parts: components, bodies not in one, and screws, nuts and washers, the same ones counted together. */
    fun partsList(): List<PartLine> {
        val b = built ?: return emptyList()
        val shown = b.bodies.filter { !design.info(it.label).hidden }
        val hardware = shown.filter { it.label in b.hardware }
        val rest = shown - hardware.toSet()
        // An inserted design's copies count as one part; so do components made alike from the same file.
        val fileOf = design.features.filterIsInstance<com.rm.parrotmetric.design.LinkFeature>().associate { it.component to it.file }
        val groups = rest.groupBy { design.info(it.label).component ?: design.nameOf(it.label) }
        val lines = groups.entries.groupBy { (name, _) -> fileOf[name] ?: name }.map { (_, same) ->
            val (name, members) = same.first()
            val boxes = members.mapNotNull { m -> runCatching { kernel.bounds(m.handle) }.getOrNull()?.takeIf { it.size >= 6 } }
            val size = if (boxes.isEmpty()) null else Triple(boxes.maxOf { it[3] } - boxes.minOf { it[0] }, boxes.maxOf { it[4] } - boxes.minOf { it[1] }, boxes.maxOf { it[5] } - boxes.minOf { it[2] })
            val volume = members.sumOf { m -> kernel.properties(m.handle)?.getOrNull(0) ?: 0.0 }.takeIf { it > 0 }
            PartLine(fileOf[name]?.removeSuffix(".pmet") ?: name, same.size, size, volume)
        }
        val fasteners = hardware.groupBy { b.hardware.getValue(it.label) }.map { (what, list) -> PartLine(what, list.size, null, null) }
        return lines + fasteners.sortedBy { it.name }
    }

    /** Keeps a copy of the design as it is now, named, for going back to. [title] and [date] go with it. */
    fun saveVersion(name: String, title: String, date: String) {
        design.versions += com.rm.parrotmetric.design.Design.Version(name.trim().ifEmpty { "Version ${design.versions.size + 1}" }, date, DesignFile.write(design, title, withVersions = false))
        versionsChanged++
        onHistoryChanged()
    }

    /** Makes the design what it was in a version. Undo brings back what it was before. */
    fun goBackTo(v: com.rm.parrotmetric.design.Design.Version) {
        checkpoint()
        try {
            DesignFile.read(v.text, design, keepVersions = true)
        } catch (e: IllegalArgumentException) {
            undoStack.removeLastOrNull()?.let { design.restore(it) }
            message = "That version can't be read"
            return
        }
        panel = null
        changed(refit = true)
    }

    fun deleteVersion(v: com.rm.parrotmetric.design.Design.Version) {
        design.versions.remove(v)
        versionsChanged++
        onHistoryChanged()
    }

    fun keepView(name: String, camera: List<Double>) {
        design.views += com.rm.parrotmetric.design.Design.NamedView(name.trim().ifEmpty { "View ${design.views.size + 1}" }, camera)
        viewsChanged++
        onHistoryChanged()
    }

    fun deleteView(v: com.rm.parrotmetric.design.Design.NamedView) {
        design.views.remove(v)
        viewsChanged++
        onHistoryChanged()
    }

    /** Goes up when the named views change. */
    var viewsChanged by mutableIntStateOf(0)
        private set

    /** Goes up when the versions change, to show them again. */
    var versionsChanged by mutableIntStateOf(0)
        private set

    /** A sketch's shapes as a DXF file's text. */
    fun sketchDxf(id: Int): String? = (design.feature(id) as? SketchFeature)?.let { com.rm.parrotmetric.drawing.SketchDxf.write(it.sketch) }

    fun delete(id: Int) {
        checkpoint()
        design.remove(id)
        changed()
    }

    /** Removes the step behind the picked body part, or the picked construction plane. False if nothing picked has one. */
    fun deletePicked(): Boolean {
        val id = pickedStep() ?: viewport.selectedPlanes().firstNotNullOfOrNull { shownPlanes.getOrNull(it)?.id }
            ?: selectedStep?.takeIf { design.feature(it) != null } ?: return false
        delete(id)
        return true
    }

    /** Turns a step off, leaving it in the history unbuilt, or on again. */
    fun setOff(id: Int, off: Boolean) {
        checkpoint()
        if (off) design.suppressed += id else design.suppressed -= id
        changed()
    }

    /** Rolls the marker to just after the feature at this place in the history. */
    fun rollTo(index: Int) {
        checkpoint()
        design.moveMarker(index + 1)
        changed()
    }

    /** Rolls the marker to just after a step, found again once an open panel has been dealt with. */
    fun rollToStep(id: Int) = leavePanel { design.indexOf(id).takeIf { it >= 0 }?.let(::rollTo) }

    /** Rolls the marker forward to the end of the history. */
    fun rollToEnd() = leavePanel { rollTo(design.features.size - 1) }

    // Steps in the history list: naming, order, copy and paste.

    /** The step picked in the history list, for copy and duplicate. */
    var selectedStep by mutableStateOf<Int?>(null)

    /** The step being renamed, or null. */
    var renamingStep by mutableStateOf<Int?>(null)

    private var stepClipboard: Feature? = null
    private var stepExpressions: Map<String, String>? = null

    /** The name a step shows. Steps have always had one, so old files keep theirs. */
    fun renameStep(id: Int, name: String) {
        // A panel open on this step would put its old name back on Done, so it's kept first.
        if (panel?.feature()?.id == id) { leavePanel { renameStep(id, name) }; return }
        val f = design.feature(id) ?: return
        val n = name.trim()
        if (n.isEmpty() || n == f.name) return
        val renamed = if (f is SketchFeature) SketchFeature(f.id, n, f.plane, f.sketch) else DesignFile.copyOf(f, f.id, n)
        if (renamed == null) { message = "This step can't be renamed"; return }
        checkpoint()
        design.replace(renamed)
        changed()
    }

    /** Picks a step in the history list, in place of what's picked in the view. */
    fun pickStep(id: Int) {
        viewport.clearSelection()
        selectedStep = id
    }

    /** Moves a step to the place now held by [to] in the history, once an open panel has been dealt with. */
    fun moveStepToPlaceOf(id: Int, to: Int) {
        val target = design.features.getOrNull(to)?.id ?: return
        leavePanel { moveStep(id, design.indexOf(target)) }
    }

    /** Moves a step to place [to] in the history if its neighbours allow it: one undo step. */
    fun moveStep(id: Int, to: Int): Boolean {
        if (!design.canMove(id, to)) return false
        if (design.indexOf(id) == to) return true
        checkpoint()
        design.moveStep(id, to)
        changed()
        return true
    }

    /** Rolls the marker to sit before place [at] (0 is before everything). */
    fun moveMarkerTo(at: Int) {
        val n = at.coerceIn(0, design.features.size)
        if (n == design.marker) return
        // The step it goes after is found again once an open panel is done, as a new step may shift the places.
        val after = design.features.getOrNull(n - 1)?.id
        if (after == null) leavePanel { rollTo(-1) } else rollToStep(after)
    }

    /** The step Ctrl+C takes: what's picked in the view, or else the one picked in the list. */
    private fun copyableStep(): Int? = pickedStep() ?: selectedStep?.takeIf { design.feature(it) != null }

    val canCopyStep get() = copyableStep() != null
    val canPasteStep get() = stepClipboard != null

    fun copyStep(step: Int? = null): Boolean {
        val id = step ?: copyableStep() ?: return false
        val f = design.feature(id) ?: return false
        val kept = DesignFile.copyOf(f, f.id, f.name)
        if (kept == null) { message = "This step can't be copied"; return false }
        stepClipboard = kept
        stepExpressions = design.expressions[f.id]
        message = "Copied ${f.name}"
        return true
    }

    /** Puts a copy of the copied step in with a new id, after the last built step (the end, unless rolled back). It keeps what it refers to. */
    fun pasteStep(): Boolean {
        val f = stepClipboard ?: return false
        val id = design.newId()
        val copy = DesignFile.copyOf(f, id, "${f.name} copy") ?: return false
        checkpoint()
        design.add(copy)
        stepExpressions?.let { design.expressions[id] = it }
        selectedStep = id
        changed()
        return true
    }

    fun duplicateStep(step: Int? = null): Boolean = copyStep(step) && pasteStep()

    fun nextSketchName() = "Sketch ${design.features.count { it is SketchFeature } + 1}"

    /** Where a sketch is now, after the last rebuild. */
    fun planeOf(sketch: SketchFeature): SketchPlane? = built?.sketchPlanes?.get(sketch.id)

    /**
     * Where a new sketch on the selection goes: a selected construction plane,
     * or the one selected flat face. Null, with a message, if neither.
     */
    fun sketchPlaneUnderSelection(yaw: Float, name: String): Pair<PlaneRef, SketchPlane>? {
        viewport.selectedPlanes().firstOrNull()?.let { i ->
            val f = shownPlanes.getOrNull(i) ?: return null
            val p = built?.sketchPlanes?.get(f.id) ?: return null
            return PlaneRef.Construction(f.id) to p.copy(name = f.name)
        }
        val ref = faceUnderSelection(yaw) as? PlaneRef.OnFace ?: run {
            // A flat part of a mesh: a fixed plane where it is now, x squared up to the view.
            val (o, n) = viewport.selectedMeshPlane() ?: return null
            val quarter = PI / 2
            val square = kotlin.math.round(yaw / quarter) * quarter
            val hint = Vec3(-sin(square), cos(square), 0.0)
            var x = hint - n * hint.dot(n)
            if (x.dot(x) < 1e-12) x = if (kotlin.math.abs(n.z) < 0.9) Vec3(0.0, 0.0, 1.0).cross(n) else Vec3(1.0, 0.0, 0.0).cross(n)
            x = x * (1 / kotlin.math.sqrt(x.dot(x)))
            val plane = SketchPlane("On a mesh", o, x, n.cross(x))
            return PlaneRef.Fixed(plane) to plane
        }
        val (bodyIndex, _) = viewport.selectedFaces().first { it.second.isNotEmpty() }
        val body = shownBodies.getOrNull(bodyIndex) ?: return null
        val d = try {
            kernel.facePlane(body.handle, ref.face)
        } catch (e: com.rm.parrotmetric.design.KernelException) {
            message = e.message
            null
        } ?: return null
        val n = Vec3(d[3], d[4], d[5])
        var x = ref.x - n * ref.x.dot(n)
        if (x.dot(x) < 1e-12) x = if (kotlin.math.abs(n.z) < 0.9) Vec3(0.0, 0.0, 1.0).cross(n) else Vec3(1.0, 0.0, 0.0).cross(n)
        x = x * (1 / kotlin.math.sqrt(x.dot(x)))
        // A face that isn't flat on top is looked at square on, with up kept up; x runs to the right that way,
        // even when the face points away from how it was being looked at.
        var face = ref
        if (kotlin.math.abs(n.z) <= 0.999 && x.dot(Vec3(0.0, 0.0, 1.0).cross(n)) < 0) {
            x = x * -1.0
            face = ref.copy(x = ref.x * -1.0)
        }
        return face to SketchPlane("On a face", ref.origin(Vec3(d[0], d[1], d[2]), n), x, n.cross(x))
    }

    /** The bodies shown now, by label and the name they're shown by. */
    fun shownNames(): List<Pair<String, String>> = shownBodies.map { it.label to design.nameOf(it.label) }

    /**
     * The bodies a sketch is built against, as rebuilding follows its
     * projections: those just before its step in the last rebuild, or all of
     * them now for a new sketch ([sketch] null). Null while a rebuild is running.
     */
    private fun bodiesAt(sketch: Int?): List<com.rm.parrotmetric.design.BodyState>? {
        if (sketch == null) return built?.bodies
        if (!lock.tryLock()) return null
        return try {
            bodiesBuiltAt(sketch)
        } finally {
            lock.unlock()
        }
    }

    /**
     * [bodiesAt] for a sketch, with [lock] held. A sketch the last rebuild left
     * out (the marker moved before it) gets the bodies built so far. A turned off
     * sketch gets none, as what's built so far may come after it.
     */
    private fun bodiesBuiltAt(sketch: Int): List<com.rm.parrotmetric.design.BodyState>? =
        rebuilder.bodiesBefore(sketch) ?: if (sketch in design.suppressed) null else current?.bodies

    /** [bodiesAt], only those shown now. */
    private fun shownAt(sketch: Int?): List<com.rm.parrotmetric.design.BodyState> {
        if (sketch == null) return shownBodies
        val all = bodiesAt(sketch) ?: return emptyList()
        val shown = design.shown(all.map { it.label }).toSet()
        return all.filter { it.label in shown }
    }

    /** The shown bodies' labels and names, at the sketch's step: those a Project body can name. */
    fun shownNamesAt(sketch: Int?): List<Pair<String, String>> {
        if (sketch == null) return shownAt(null).map { it.label to design.nameOf(it.label) }
        // While a rebuild holds the lock, the last list got is kept so the rows stay.
        val all = bodiesAt(sketch) ?: return lastNamesAt[sketch].orEmpty()
        val shown = design.shown(all.map { it.label }).toSet()
        return all.filter { it.label in shown }.map { it.label to design.nameOf(it.label) }.also { lastNamesAt[sketch] = it }
    }

    private val lastNamesAt = HashMap<Int, List<Pair<String, String>>>()

    /**
     * A shown body's outline flattened onto a plane: where its middle, along
     * the plane's normal, crosses it. The body as it was at the sketch's step, see [bodiesAt].
     */
    fun bodyOutline(label: String, plane: SketchPlane, sketch: Int? = null): List<ProfileCurve>? = try {
        val b = shownAt(sketch).firstOrNull { it.label == label }
        b?.let {
            val box = kernel.bounds(it.handle)
            val centre = com.rm.parrotmetric.sketch.Vec3((box[0] + box[3]) / 2, (box[1] + box[4]) / 2, (box[2] + box[5]) / 2)
            viewport.section(listOf(it.handle), plane.copy(origin = plane.origin + plane.normal * (centre - plane.origin).dot(plane.normal)))
        }?.ifEmpty { null }
    } catch (e: RuntimeException) {
        null
    }

    /** The labels of the bodies shown, at the sketch's step, as a projection through them remembers them. */
    fun shownLabels(sketch: Int? = null): List<String> = shownAt(sketch).map { it.label }

    /** For projecting into a sketch on a plane: where the shown bodies cross it, at the sketch's step. */
    fun sectionThrough(plane: SketchPlane, sketch: Int? = null): List<ProfileCurve>? = try {
        // Each body a hair behind the plane, so a sketch on a body's flat top still finds its
        // outline; else a hair in front, for a body standing on the plane.
        fun at(body: Long, offset: Double) = viewport.section(listOf(body), plane.copy(origin = plane.origin + plane.normal * offset))
        shownAt(sketch).flatMap { b -> at(b.handle, -0.01).ifEmpty { at(b.handle, 0.01) } }.ifEmpty { null }
    } catch (e: RuntimeException) {
        null
    }

    /** For projecting into a sketch on a face: that face's edges as curves on the sketch's plane, at the sketch's step. */
    fun outlineOf(ref: PlaneRef, plane: SketchPlane, sketch: Int? = null): List<ProfileCurve>? {
        val face = (ref as? PlaneRef.OnFace)?.face ?: return null
        val body = bodiesAt(sketch)?.firstOrNull { face in kernel.faceNames(it.handle) } ?: return null
        return try {
            viewport.faceOutline(body.handle, face, plane)
        } catch (e: RuntimeException) {
            null
        }
    }

    /**
     * For snapping in a sketch on a face: the face's edges, then each other
     * shown body lying on the sketch's plane, by its outline there. Found as
     * Project and rebuilding find them, from the bodies at the sketch's step
     * (see [bodiesAt]), so one snapped edge can follow its body. Empty for a
     * sketch not on a face.
     *
     * Gathered in the background from now, once no rebuild holds the kernel;
     * what's given back is null until they're ready. Read it on the main thread.
     */
    fun edgesToSnap(ref: PlaneRef, plane: SketchPlane, sketch: Int? = null): () -> List<com.rm.parrotmetric.sketch.ProjectedOutline>? {
        if (ref !is PlaneRef.OnFace) return { emptyList() }
        var edges: List<com.rm.parrotmetric.sketch.ProjectedOutline>? = null
        scope.launch {
            edges = withContext(Dispatchers.Default) {
                lock.withLock {
                    try {
                        edgesToSnapNow(ref.face, plane, sketch)
                    } catch (e: RuntimeException) {
                        emptyList()
                    }
                }
            }
        }
        return { edges }
    }

    /** [edgesToSnap], with [lock] held. */
    private fun edgesToSnapNow(face: String, plane: SketchPlane, sketch: Int?): List<com.rm.parrotmetric.sketch.ProjectedOutline> {
        val all = (if (sketch == null) current?.bodies else bodiesBuiltAt(sketch)) ?: return emptyList()
        val own = all.firstOrNull { face in kernel.faceNames(it.handle) } ?: return emptyList()
        val shown = if (sketch == null) shownBodies else design.shown(all.map { it.label }).toSet().let { s -> all.filter { it.label in s } }
        val out = mutableListOf<com.rm.parrotmetric.sketch.ProjectedOutline>()
        try {
            viewport.faceOutline(own.handle, face, plane)
        } catch (e: RuntimeException) {
            null
        }?.let { out += com.rm.parrotmetric.sketch.ProjectedOutline(it, false, emptyList()) }
        for (b in shown) {
            if (b.label == own.label) continue
            try {
                val box = kernel.bounds(b.handle)
                // How far the box's corners reach along the normal, from the plane; a body away from it is skipped.
                val along = (0..7).map { i ->
                    (Vec3(box[if (i and 1 == 0) 0 else 3], box[if (i and 2 == 0) 1 else 4], box[if (i and 4 == 0) 2 else 5]) - plane.origin).dot(plane.normal)
                }
                if (along.min() > 1e-3 || along.max() < -1e-3) continue
                // As sectionThrough, a hair either side: lying on the plane, it's met on one side only.
                fun at(offset: Double) = viewport.section(listOf(b.handle), plane.copy(origin = plane.origin + plane.normal * offset))
                val behind = at(-0.01)
                val front = at(0.01)
                if (behind.isNotEmpty() == front.isNotEmpty()) continue
                out += com.rm.parrotmetric.sketch.ProjectedOutline(behind.ifEmpty { front }, true, listOf(b.label))
            } catch (e: RuntimeException) {
                continue
            }
        }
        return out
    }

    /**
     * A plane on the selected flat face, with its x along the view's right
     * squared up to the nearest side, or null if one flat face isn't selected.
     */
    fun faceUnderSelection(yaw: Float): PlaneRef? {
        val faces = viewport.selectedFaces().filter { it.second.isNotEmpty() }
        if (faces.size != 1) return null
        val quarter = PI / 2
        val square = kotlin.math.round(yaw / quarter) * quarter
        val x = Vec3(-sin(square), cos(square), 0.0)
        return PlaneRef.OnFace(faces[0].second, x)
    }

    private fun pickIsFlat(): Boolean {
        val planes = viewport.selectedPlanes()
        if (planes.isNotEmpty()) return planes.size == 1 && viewport.selectedFaces().isEmpty()
        val faces = viewport.selectedFaces().filter { it.second.isNotEmpty() }
        // No named face: a flat part of a mesh, if one is picked.
        if (faces.isEmpty()) return viewport.selectedMeshPlane() != null
        if (faces.size != 1) return false
        val (bodyIndex, face) = faces[0]
        val body = shownBodies.getOrNull(bodyIndex) ?: return false
        return try {
            kernel.facePlane(body.handle, face) != null
        } catch (e: com.rm.parrotmetric.design.KernelException) {
            false
        }
    }

    /** A plane or flat face is picked, that a sketch could be moved onto. */
    fun hasPickedPlane(): Boolean =
        viewport.selectedPlanes().size == 1 || viewport.selectedFaces().count { it.second.isNotEmpty() } == 1

    /**
     * Puts a sketch on the picked construction plane or flat face, keeping
     * what's drawn in it, its x running as near as it can to the way it did.
     */
    fun moveSketch(id: Int) {
        val f = design.features.firstOrNull { it.id == id } as? SketchFeature ?: return
        val was = built?.sketchPlanes?.get(id)
        val ref = viewport.selectedPlanes().singleOrNull()?.let { i -> shownPlanes.getOrNull(i)?.let { PlaneRef.Construction(it.id) } }
            ?: viewport.selectedFaces().filter { it.second.isNotEmpty() }.singleOrNull()?.let { PlaneRef.OnFace(it.second, was?.x ?: Vec3(1.0, 0.0, 0.0)) }
            ?: run { message = "Pick a plane or a flat face to move it onto"; return }
        if (ref is PlaneRef.Construction && ref.featureId == id) return
        checkpoint()
        design.replace(SketchFeature(f.id, f.name, ref, f.sketch))
        changed()
    }

    // Rebuilding.

    private var pending = false
    private var pendingRefit = false
    /** The display was just replaced, clearing the selection, and the panel's picks aren't back on it yet. */
    @kotlin.concurrent.Volatile private var redrawing = false
    /** Edges and faces already taken from the view's selection since the display was replaced. */
    @kotlin.concurrent.Volatile private var redrawTaken: Pair<List<String>, List<String>> = emptyList<String>() to emptyList()

    /** Rebuilds what's active, with the open panel's feature in place if it has one. */
    fun rebuild(refit: Boolean = false) {
        pendingRefit = pendingRefit || refit
        if (busy) {
            pending = true
            return
        }
        busy = true
        scope.launch {
            do {
                pending = false
                val refitNow = pendingRefit
                pendingRefit = false
                val features = featuresToBuild()
                val hints = design.hints.toMap()
                val components = design.bodies.mapNotNull { (label, info) -> info.component?.let { label to it } }.toMap()
                val draft = panel
                // The first body to appear is framed.
                val hadBodies = built?.bodies?.isNotEmpty() == true
                val query = handleQuery(draft)
                var base: HandleBase? = null
                val result = withContext(Dispatchers.Default) {
                    lock.withLock {
                        val b = rebuilder.rebuild(features, hints, components)
                        // The drag handle goes by the bodies before the panel's step, since its preview may have fused the face away.
                        base = query?.let { q -> findHandleBase(q, rebuilder.bodiesBefore(q.id) ?: b.bodies) }
                        current = b
                        val sketches = sketchesToShow(features, draft)
                        val shown = sketches.mapNotNull { s -> b.sketchPlanes[s.id]?.let { s to it } }
                        val refit = refitNow || (!hadBodies && b.bodies.isNotEmpty())
                        val planeFeatures = features.filterIsInstance<PlaneFeature>().filter { b.sketchPlanes.containsKey(it.id) && it.id !in design.hiddenPlanes }
                        val hide = sculpting?.second
                        val drawn = design.shown(b.bodies.map { it.label }).toSet()
                        val visible = b.bodies.filter { it.label in drawn && it.label != hide }
                        shownBodies = visible
                        // Until the panel's picks are put back, a tap adds to them rather than starting afresh.
                        redrawing = draft != null
                        redrawTaken = emptyList<String>() to emptyList()
                        viewport.setAreasFirst(draft is LoftDraft)
                        viewport.bodyOffsets(explodeOffsets(visible))
                        viewport.threadMarks(b.threads.mapNotNull { t -> visible.firstOrNull { t.face in kernel.faceNames(it.handle) }?.let { it.handle to t } })
                        viewport.show(
                            visible.map { it.handle }, shown.map { it.second to it.first.sketch.profileCurves() },
                            planeFeatures.map { b.sketchPlanes.getValue(it.id) }, b.axes.values.toList(), b.points.values.toList(), visible.map { tintOf(it.label) }, canvasesToShow(b), refit,
                            preview = draft != null,
                        )
                        shownPlanes = planeFeatures
                        Triple(b, shown.map { it.first }, draft)
                    }
                }
                built = result.first
                handleBase = base
                // A message about the panel's last attempt goes once it has built again.
                panelMessage = null
                // An inserted design's bodies go into its own component.
                for ((l, component) in result.first.linked) if (design.info(l).component == null) design.bodies[l] = design.info(l).copy(component = component)
                // New bodies go into the component that's taking them.
                val labels = result.first.bodies.map { it.label }.toSet()
                val into = activeComponent
                if (into != null) knownLabels?.let { known ->
                    for (l in labels - known) if (design.info(l).component == null) {
                        design.bodies[l] = design.info(l).copy(component = into)
                        placed += l
                    }
                }
                // A body put in a component that's gone again (a cancelled preview) is let go.
                for (l in placed - labels) if (design.info(l).component != null) design.bodies[l] = design.info(l).copy(component = null)
                placed.retainAll(labels)
                knownLabels = labels
                design.hints.clear()
                design.hints.putAll(result.first.hints)
                shownSketches = result.second
                triangles = viewport.triangles()
                onShown()
                // Show what the panel has picked on the fresh display.
                result.third?.let { d -> if (d === panel) highlight(d) }
                redrawing = false
            } while (pending)
            busy = false
        }
    }

    /** The parameters' values, for number fields. */
    fun names(): Map<String, Double> = com.rm.parrotmetric.design.Parametrics.values(design.parameters)

    fun useConfiguration(name: String) {
        checkpoint()
        design.useConfiguration(name)
        changed()
    }

    fun saveConfiguration(name: String) {
        checkpoint()
        design.saveConfiguration(name)
        changed()
    }

    fun removeConfiguration(name: String) {
        checkpoint()
        design.removeConfiguration(name)
        changed()
    }

    fun setParameters(list: List<com.rm.parrotmetric.design.Parameter>) {
        checkpoint()
        design.parameters.clear()
        design.parameters += list
        changed()
    }

    /** Sets parameters from a CSV of name, expression and value, adding new ones, and says what changed. */
    fun readParameterCsv(text: String) {
        val r = com.rm.parrotmetric.io.ParameterCsv.read(text, design.parameters)
        if (r.changed + r.added > 0) setParameters(r.parameters)
        message = listOfNotNull(
            "Changed ${r.changed}, added ${r.added}",
            if (r.skipped > 0) "skipped ${r.skipped} without a usable name or value" else null,
        ).joinToString(", ")
    }

    private fun featuresToBuild(): List<Feature> {
        val features = com.rm.parrotmetric.design.Parametrics.apply(design, rawFeatures())
        val joint = panel as? JointDraft ?: return features
        val position = joint.studyPosition ?: return features
        return features.map {
            if (it.id == joint.id && it is com.rm.parrotmetric.design.JointFeature)
                it.copy(value = if (joint.turns) position * PI / 180 else position)
            else it
        }
    }

    /**
     * Being sculpted: the Sculpt step being changed, if it's one already made,
     * and the body, which isn't shown meanwhile. Steps from that one on are left out.
     */
    var sculpting: Pair<Int?, String?>? = null

    /** Puts what was sculpted into the history: in place of the step being changed, or as a new one. */
    fun keepSculpt(packed: ByteArray) {
        val (editing, body) = sculpting ?: return
        sculpting = null
        checkpoint()
        val old = editing?.let { design.feature(it) } as? com.rm.parrotmetric.design.SculptFeature
        if (old != null) design.replace(com.rm.parrotmetric.design.SculptFeature(old.id, old.name, old.body, packed))
        else design.add(com.rm.parrotmetric.design.SculptFeature(newId(), nextName("Sculpt", design.features.count { it is com.rm.parrotmetric.design.SculptFeature }), body, packed))
        changed()
    }

    /** Leaves sculpting without changing the history. */
    fun dropSculpt() {
        sculpting = null
        rebuild()
    }

    /**
     * The body labelled [label] as the steps before the one being sculpted make
     * it now, once they're built: what a Sculpt step being changed was made from.
     */
    suspend fun sculptedFrom(label: String): com.rm.parrotmetric.design.BodyState? {
        rebuild()
        while (busy) kotlinx.coroutines.delay(15)
        return built?.bodies?.firstOrNull { it.label == label }
    }

    /** The body under the first picked face, for sculpting: its label and handle. */
    fun pickedBody(): com.rm.parrotmetric.design.BodyState? = viewport.selectedFaces().firstOrNull()?.let { shownBodies.getOrNull(it.first) }

    private fun rawFeatures(): List<Feature> {
        sculpting?.first?.let { id ->
            val i = design.built.indexOfFirst { it.id == id }
            if (i >= 0) return design.built.subList(0, i)
        }
        val active = design.built
        val draft = panel ?: return active
        // Fillets and chamfers pick edges on the body before them, so they're left out while being picked.
        // An offset surface leaves its body as it is, so it shows.
        val f = draft.feature() ?: return active
        val i = active.indexOfFirst { it.id == f.id }
        return when {
            draft is EdgeDraft || (draft is FaceDraft && draft.tool != FaceTool.OffsetSurface) -> if (i >= 0) active.subList(0, i) else active
            i >= 0 -> active.toMutableList().also { it[i] = f }
            else -> active + f
        }
    }

    /** Sketches nothing has used yet, and the panel's sketch. */
    private fun sketchesToShow(features: List<Feature>, draft: FeatureDraft?): List<SketchFeature> {
        fun pathSketch(p: com.rm.parrotmetric.design.PathRef?) = (p as? com.rm.parrotmetric.design.PathRef.Sketch)?.sketchId
        val used = features.flatMap {
            when (it) {
                is ExtrudeFeature -> listOf(it.sketchId)
                is RevolveFeature -> listOf(it.sketchId)
                is HoleFeature -> listOf(it.sketchId)
                is com.rm.parrotmetric.design.RibFeature -> listOf(it.sketchId)
                is com.rm.parrotmetric.design.EmbossFeature -> listOf(it.sketchId)
                is com.rm.parrotmetric.design.SweepFeature -> listOfNotNull(it.sketchId, pathSketch(it.path))
                is com.rm.parrotmetric.design.PipeFeature -> listOfNotNull(pathSketch(it.path))
                is com.rm.parrotmetric.design.LoftFeature -> it.sections.map { s -> s.sketchId }
                is com.rm.parrotmetric.design.PatchFeature -> listOfNotNull(it.sketchId)
                is PatternFeature -> listOfNotNull(pathSketch(it.path))
                else -> emptyList()
            }
        }.toSet()
        // The open panel's own sketches stay, so their picks can be shown and added to.
        if (sculpting != null) return emptyList()
        val keep = setOfNotNull((draft as? AreaDraft)?.sketchId, (draft as? LoftDraft)?.guideSketch) + ((draft as? LoftDraft)?.sections?.map { it.sketchId } ?: emptyList())
        return features.filterIsInstance<SketchFeature>().filter { it.id !in used || it.id in keep }
    }

    // Panels.

    /** Opens Extrude or Revolve, starting from any sketch areas already selected. */
    fun startExtrude() = openArea(ExtrudeDraft(null).also { it.planes = planeChoices() })
    fun startRevolve() = openArea(RevolveDraft(null))
    fun startSweep() {
        val d = SweepDraft(null)
        openArea(d)
        // The path is most often the newest other sketch.
        if (!d.pathByEdges && d.pathSketch == null) {
            d.pathSketch = sketchChoices(d.sketchId).lastOrNull()?.second
            if (d.pathSketch != null) rebuild()
        }
    }

    fun startPatch() {
        val d = PatchDraft(null)
        d.edges = viewport.selectedEdges()
        d.byEdges = d.edges.isNotEmpty()
        openArea(d)
    }

    fun startStitch() = openBodies(StitchDraft(null))

    fun startEmboss() {
        val d = EmbossDraft(null)
        embossFace(d)
        openArea(d)
        // Text drawn through a part is inside it, where its areas can't be tapped.
        if (d.regions.isEmpty()) wholeSketch(d)
    }

    /** The newest sketch's areas, leaving out holes such as the middle of a letter. */
    private fun wholeSketch(d: AreaDraft) {
        for (f in design.active.filterIsInstance<SketchFeature>().reversed()) {
            val regions = finder.find(f.sketch.profileCurves())
            if (regions.isEmpty()) continue
            // An area inside an odd number of other outlines is a hole in one of them.
            val solid = regions.filter { r -> regions.count { o -> o !== r && insideLoop(o.loops[0], r.insideU, r.insideV) } % 2 == 0 }
            d.sketchId = f.id
            d.regions = solid.map { RegionRef(it.curveIds, it.insideU, it.insideV) }
            rebuild()
            return
        }
    }

    /** Whether (u, v) is inside a loop of x, y pairs. */
    private fun insideLoop(loop: FloatArray, u: Double, v: Double): Boolean {
        var inside = false
        var j = loop.size - 2
        for (i in 0 until loop.size step 2) {
            val xi = loop[i].toDouble(); val yi = loop[i + 1].toDouble()
            val xj = loop[j].toDouble(); val yj = loop[j + 1].toDouble()
            if ((yi > v) != (yj > v) && u < (xj - xi) * (v - yi) / (yj - yi) + xi) inside = !inside
            j = i
        }
        return inside
    }

    private fun embossFace(d: EmbossDraft) {
        viewport.selectedFaces().lastOrNull { it.second.isNotEmpty() }?.let { d.face = it.second }
    }

    fun startJoint() {
        val comps = components()
        if (comps.isEmpty()) {
            message = "Put bodies into components first, in the parts list"
            return
        }
        val d = JointDraft(null)
        // The component of the body tapped, if any, moves.
        pickedBodies().firstOrNull()?.let { design.info(it).component }?.let { d.moving = it }
        jointPick(d)
        panel = d
        rebuild()
    }

    private fun jointPick(d: JointDraft) {
        viewport.selectedEdges().lastOrNull()?.let { d.edge = it; d.face = null }
            ?: viewport.selectedFaces().lastOrNull { it.second.isNotEmpty() }?.let { d.face = it.second; d.edge = null }
    }
    fun startThicken() = openBodies(ThickenDraft(null))

    fun startPipe(frame: Boolean = false) {
        val d = PipeDraft(null, frame)
        d.pathEdges = viewport.selectedEdges()
        d.pathByEdges = d.pathEdges.isNotEmpty() || sketchChoices(null).isEmpty()
        if (!d.pathByEdges) d.pathSketch = sketchChoices(null).lastOrNull()?.second
        panel = d
        rebuild()
    }

    fun startCoil() {
        val d = CoilDraft(null)
        d.planes = planeChoices()
        d.planes.firstOrNull { it.first == "The face" }?.let { d.plane = it.second }
        panel = d
        rebuild()
    }

    fun startGear() {
        val d = GearDraft(null)
        d.planes = planeChoices()
        d.planes.firstOrNull { it.first == "The face" }?.let { d.plane = it.second }
        panel = d
        rebuild()
    }

    fun startFastener() {
        val d = FastenerDraft(null)
        d.planes = planeChoices()
        fastenerPick(d)
        panel = d
        rebuild()
    }

    /** A fastener goes in the round hole picked, sized to fit it and as long as it's deep. */
    private fun fastenerPick(d: FastenerDraft) {
        val face = viewport.selectedFaces().map { it.second }.firstOrNull { it.isNotEmpty() && faceKind(it) == 2.0 } ?: return
        val shape = allBodies().firstNotNullOfOrNull { kernel.shapeOf(it.handle, face, false) }?.takeIf { it.size > 10 } ?: return
        if (shape[8] != 1.0) return
        d.hole = face
        // A countersink's cone seats it flush; its size comes from the hole below it.
        if (shape.size > 11 && shape[11] == 1.0) return
        val across = 2 * shape[7]
        val sizes = if (d.inches) com.rm.parrotmetric.design.Fasteners.inch else com.rm.parrotmetric.design.Fasteners.metric
        // The biggest that goes through, or failing that the one its tapping hole is nearest.
        d.size = (sizes.filter { it.d <= across + 1e-6 }.maxByOrNull { it.d } ?: sizes.first()).name
        if (d.kind.screw && d.exprs["length"] == null) d.length = kotlin.math.ceil(kotlin.math.abs(shape[10] - shape[9]))
    }

    fun startThread() {
        val d = ThreadDraft(null)
        threadPick(d)
        panel = d
        rebuild()
    }

    fun startLip() {
        val d = LipDraft(null)
        lipPick(d)
        panel = d
        rebuild()
    }

    /** A lip's rim from the selection: the first flat face. */
    private fun lipPick(d: LipDraft) {
        d.face = viewport.selectedFaces().map { it.second }.firstOrNull { it.isNotEmpty() && faceKind(it) == 4.0 } ?: return
        d.base = baseOf(d.face)
    }

    /** The body with this face, shown or not. */
    private fun baseOf(face: String?): String? = face?.let { f -> allBodies().firstOrNull { f in kernel.faceNames(it.handle) }?.label }

    fun startLoft() {
        val d = LoftDraft(null)
        d.sections = loftPicks()
        panel = d
        rebuild()
    }

    /** Sketches to sweep along, by name, leaving out [except]. */
    /** Sketches with drawn lines that don't close round an area, for ribs and webs. */
    fun lineSketches(): List<Pair<String, Int>> = design.active.filterIsInstance<SketchFeature>()
        .filter { f -> f.sketch.curves.any { !it.construction } && finder.find(f.sketch.profileCurves()).isEmpty() }
        .map { it.name to it.id }

    fun sketchChoices(except: Int?): List<Pair<String, Int>> =
        design.active.filterIsInstance<SketchFeature>().filter { it.id != except }.map { it.name to it.id }

    /** The areas picked, as one per sketch in the order tapped, for a loft. */
    private fun loftPicks(): List<com.rm.parrotmetric.design.LoftSection> {
        val out = mutableListOf<com.rm.parrotmetric.design.LoftSection>()
        for ((s, r) in viewport.selectedRegions()) {
            val sketch = shownSketches.getOrNull(s) ?: continue
            if (out.any { it.sketchId == sketch.id }) continue
            val region = finder.find(sketch.sketch.profileCurves()).getOrNull(r) ?: continue
            out += com.rm.parrotmetric.design.LoftSection(sketch.id, RegionRef(region.curveIds, region.insideU, region.insideV))
        }
        return out
    }

    /** A thread's face from the selection, the first round one, and the ISO size that fits it. */
    private fun threadPick(d: ThreadDraft) {
        val face = viewport.selectedFaces().map { it.second }.firstOrNull { it.isNotEmpty() && faceKind(it) == 2.0 } ?: return
        d.face = face
        threadShape(d)
        if (d.across > 0) d.pitch = ThreadSizes.fitting(d.across, d.inches).pitch
    }

    /** How big the thread's face is across, and whether it's a hole. */
    private fun threadShape(d: ThreadDraft) {
        val shape = d.face?.let { f -> allBodies().firstNotNullOfOrNull { kernel.shapeOf(it.handle, f, false) } } ?: return
        d.across = 2 * shape[7]
        d.hole = shape.size > 8 && shape[8] == 1.0
    }

    /** Areas for a sweep, from the selection; kept as they were if none are picked, as when picking its path. */
    private fun takeAreas(d: AreaDraft) {
        val picked = viewport.selectedRegions()
        if (picked.isEmpty()) return
        val sketch = shownSketches.getOrNull(picked[0].first) ?: return
        val regions = finder.find(sketch.sketch.profileCurves())
        d.sketchId = sketch.id
        d.regions = picked.filter { it.first == picked[0].first }.mapNotNull { (_, r) ->
            regions.getOrNull(r)?.let { RegionRef(it.curveIds, it.insideU, it.insideV) }
        }
        joinOnFace(d)
    }

    private fun usesSketch(f: Feature, id: Int) = when (f) {
        is com.rm.parrotmetric.design.BossFeature -> f.sketchId == id
        is ExtrudeFeature -> f.sketchId == id
        is RevolveFeature -> f.sketchId == id
        is HoleFeature -> f.sketchId == id
        is com.rm.parrotmetric.design.SweepFeature -> f.sketchId == id
        else -> false
    }

    /** A new step from a sketch on a body's face joins that body unless told otherwise; decided once, on its first areas. */
    private fun joinOnFace(d: AreaDraft) {
        if (!d.fresh) return
        d.fresh = false
        val onFace = (d as? ExtrudeDraft)?.face != null || d.sketchId?.let { (design.feature(it) as? SketchFeature)?.plane is PlaneRef.OnFace } == true
        if (onFace) d.operation = Operation.Join
    }

    /** The one flat face selected, not one the step [id] made, or null. */
    private fun selectedFlatFace(id: Int): String? {
        val face = viewport.selectedFaces().map { it.second }.filter { it.isNotEmpty() }.singleOrNull() ?: return null
        if (face.startsWith("F$id.")) return null
        val body = shownBodies.firstOrNull { face in kernel.faceNames(it.handle) } ?: return null
        return face.takeIf { kernel.facePlane(body.handle, face) != null }
    }

    private fun openArea(d: AreaDraft) {
        panel = d
        selectionChanged()
        // Nothing picked: the newest sketch's area, when it has just the one and nothing uses it yet.
        if (d.regions.isEmpty() && (d as? ExtrudeDraft)?.face == null) design.active.lastOrNull { it is SketchFeature }?.takeIf { f -> design.active.none { usesSketch(it, f.id) } }?.let { f ->
            val areas = finder.find((f as SketchFeature).sketch.profileCurves())
            // Only open lines: an extrude makes them a thin wall.
            if (areas.isEmpty() && d is ExtrudeDraft && f.sketch.curves.any { !it.construction }) {
                d.sketchId = f.id
                d.thinOn = true
                return@let
            }
            // A revolve of open lines can only be a surface.
            if (areas.isEmpty() && d is RevolveDraft && f.sketch.curves.any { !it.construction }) {
                d.sketchId = f.id
                d.surfaceOn = true
                return@let
            }
            // Several areas: none taken yet, but Extrude offers to take them all.
            if (areas.size > 1 && d is ExtrudeDraft) {
                d.sketchId = f.id
                return@let
            }
            val only = areas.singleOrNull() ?: return@let
            d.sketchId = f.id
            d.regions = listOf(RegionRef(only.curveIds, only.insideU, only.insideV))
            joinOnFace(d)
        }
        rebuild()
    }

    /** Opens Fillet or Chamfer with the selected edges. */
    fun startFillet() = openEdges(EdgeDraft(null, chamfer = false))
    fun startChamfer() = openEdges(EdgeDraft(null, chamfer = true))

    private fun openEdges(d: EdgeDraft) {
        // With faces picked and no edges, the faces' edges are rounded.
        d.edges = viewport.selectedEdges().ifEmpty { viewport.faceEdges(viewport.selectedFaces()) }
        panel = d
        rebuild()
    }

    fun startShell() = openFaces(FaceDraft(null, FaceTool.Shell))
    fun startDraft() = openFaces(FaceDraft(null, FaceTool.Draft))
    fun startPressPull() = openFaces(FaceDraft(null, FaceTool.PressPull))
    fun startDeleteFace() = openFaces(FaceDraft(null, FaceTool.Delete))
    fun startReplaceFace() = openFaces(FaceDraft(null, FaceTool.Replace))
    fun startOffsetSurface() = openFaces(FaceDraft(null, FaceTool.OffsetSurface))

    private fun openFaces(d: FaceDraft) {
        d.faces = viewport.selectedFaces().map { it.second }.filter { it.isNotEmpty() }
        panel = d
        rebuild()
    }

    fun startPlane(kind: PlaneFeature.Kind) {
        val d = PlaneDraft(null, kind)
        d.planes = planeChoices()
        // Start from what's selected: a plane, else a face, else the top plane.
        val pick = viewport.selectedPlanes().firstOrNull()?.let { shownPlanes.getOrNull(it) }?.let { PlaneRef.Construction(it.id) }
            ?: d.planes.firstOrNull { it.first == "The face" }?.second
        if (pick != null && kind != PlaneFeature.Kind.Tangent) d.base = pick
        constructionPicks(d)
        panel = d
        rebuild()
    }

    /** A construction draft's picks, shown selected again, so more can be added to them. */
    private fun showPicks(points: List<PointRef>, edges: List<String>, faces: List<String>) = viewport.select(
        edges + points.mapNotNull { (it as? PointRef.CentreOf)?.edge }, emptyList(), faces,
        points.mapNotNull { (it as? PointRef.Corner)?.name },
    )

    /** Corners and the centres of round edges picked in the view, in that order. */
    private fun pickedPoints(): List<PointRef> =
        viewport.selectedCorners().map { PointRef.Corner(it) } + viewport.selectedEdges().filter { edgeKind(it) == 1.0 }.map { PointRef.CentreOf(it) }

    /** What shape a named edge is (Kernel.shapeOf's kind), or null. */
    private fun edgeKind(name: String): Double? = shownBodies.firstNotNullOfOrNull { kernel.shapeOf(it.handle, name, true) }?.get(0)

    /** What shape a named face is (Kernel.shapeOf's kind), or null. */
    private fun faceKind(name: String): Double? = shownBodies.firstNotNullOfOrNull { kernel.shapeOf(it.handle, name, false) }?.get(0)

    /** Planes picked in the view: construction planes and flat faces. */
    private fun pickedPlanes(): List<PlaneRef> =
        viewport.selectedPlanes().mapNotNull { shownPlanes.getOrNull(it)?.let { p -> PlaneRef.Construction(p.id) } } +
            viewport.selectedFaces().map { it.second }.filter { it.isNotEmpty() && faceKind(it) == 4.0 }.map { PlaneRef.OnFace(it, Vec3(1.0, 0.0, 0.0)) }

    /** Fills a construction draft's picks from the selection, for kinds that use them. */
    private fun constructionPicks(d: FeatureDraft) {
        when (d) {
            is PlaneDraft -> when (d.kind) {
                PlaneFeature.Kind.ThreePoints -> d.points = pickedPoints()
                PlaneFeature.Kind.TwoEdges -> d.edges = viewport.selectedEdges().filter { edgeKind(it) == 0.0 }
                PlaneFeature.Kind.AlongEdge -> d.edges = viewport.selectedEdges().take(1)
                PlaneFeature.Kind.Tangent -> viewport.selectedFaces().map { it.second }.firstOrNull { it.isNotEmpty() && faceKind(it) == 2.0 }?.let { d.face = it }
                else -> {}
            }
            is AxisDraft -> when (d.kind) {
                AxisFeature.Kind.Edge -> d.edge = viewport.selectedEdges().firstOrNull { edgeKind(it) == 0.0 }
                AxisFeature.Kind.Round -> {
                    d.face = viewport.selectedFaces().map { it.second }.firstOrNull { it.isNotEmpty() && faceKind(it) == 2.0 }
                    d.edge = if (d.face == null) viewport.selectedEdges().firstOrNull { edgeKind(it) == 1.0 } else null
                }
                AxisFeature.Kind.TwoPoints -> d.points = pickedPoints()
                else -> {}
            }
            is PointDraft -> when (d.kind) {
                PointFeature.Kind.At -> pickedPoints().firstOrNull()?.let { d.ref = it }
                PointFeature.Kind.ThreePlanes -> d.planes = pickedPlanes()
                else -> {}
            }
            else -> {}
        }
    }

    /** A box, cylinder, sphere, torus or cone, on the selected face or plane, else the top plane. */
    fun startPrimitive(kind: com.rm.parrotmetric.design.PrimitiveKind) {
        val d = PrimitiveDraft(null, kind)
        d.planes = planeChoices()
        val pick = viewport.selectedPlanes().firstOrNull()?.let { shownPlanes.getOrNull(it) }?.let { PlaneRef.Construction(it.id) }
            ?: d.planes.firstOrNull { it.first == "The face" }?.second
        if (pick != null) d.plane = pick
        panel = d
        rebuild()
    }

    fun startPoint() {
        val d = PointDraft(null)
        // The kind that suits what's picked: a corner or round edge, three planes, else where a flat face's middle is.
        d.kind = when {
            pickedPoints().isNotEmpty() -> PointFeature.Kind.At
            pickedPlanes().size >= 3 -> PointFeature.Kind.ThreePlanes
            else -> PointFeature.Kind.Fixed
        }
        if (d.kind == PointFeature.Kind.Fixed) viewport.selectedFaces().firstOrNull { it.second.isNotEmpty() }?.let { (b, face) ->
            shownBodies.getOrNull(b)?.let { body -> kernel.facePlane(body.handle, face) }?.let { c -> d.x = c[0]; d.y = c[1]; d.z = c[2] }
        }
        constructionPicks(d)
        panel = d
        rebuild()
    }

    /** Switches a construction draft to another kind, taking its picks from the selection; one undo step in the panel. */
    fun setConstructionKind(d: FeatureDraft, kind: Enum<*>) {
        val k = when (d) {
            is AxisDraft -> d::kind
            is PointDraft -> d::kind
            else -> return
        }
        change(d, "kind", k) {
            when (d) {
                is AxisDraft -> d.kind = kind as AxisFeature.Kind
                is PointDraft -> d.kind = kind as PointFeature.Kind
                else -> {}
            }
            constructionPicks(d)
        }
    }

    fun startAxis() {
        val d = AxisDraft(null)
        // The kind that suits what's picked.
        val edges = viewport.selectedEdges()
        d.kind = when {
            pickedPoints().size >= 2 -> AxisFeature.Kind.TwoPoints
            viewport.selectedFaces().any { it.second.isNotEmpty() && faceKind(it.second) == 2.0 } || edges.any { edgeKind(it) == 1.0 } -> AxisFeature.Kind.Round
            edges.any { edgeKind(it) == 0.0 } -> AxisFeature.Kind.Edge
            else -> AxisFeature.Kind.Fixed
        }
        constructionPicks(d)
        panel = d
        rebuild()
    }

    /** Pictures given to the view, by feature id, so each is read once. */
    private val registered = mutableMapOf<Int, ByteArray>()

    /** The canvases built, their pictures given to the view first. */
    private fun canvasesToShow(b: Built): List<com.rm.parrotmetric.design.PlacedCanvas> = b.canvases.values.filter { c ->
        if (registered[c.featureId] !== c.image) {
            if (viewport.canvasImage(c.featureId, c.image) == null) return@filter false
            registered[c.featureId] = c.image
        }
        true
    }

    /** Starts a canvas from a picture file. */
    fun startCanvas(name: String, bytes: ByteArray) {
        val d = CanvasDraft(null, bytes)
        val size = viewport.canvasImage(d.id, bytes)
        if (size == null || size[0] <= 0) {
            message = "That picture couldn't be read: use PNG or JPEG"
            return
        }
        registered[d.id] = bytes
        d.aspect = size[1].toDouble() / size[0]
        d.label = name.substringBeforeLast('.')
        d.planes = planeChoices()
        d.planes.firstOrNull { it.first == "The face" }?.let { d.plane = it.second }
        panel = d
        rebuild()
    }

    /** Construction points as last built, for Project in sketches. */
    fun constructionPoints(): List<Vec3> = built?.points?.values?.toList().orEmpty()

    /** Features before [id] that add or take away a shape, to pattern or mirror. */
    fun toolFeatures(id: Int): List<Feature> {
        val all = design.active
        val i = all.indexOfFirst { it.id == id }.let { if (it < 0) all.size else it }
        return all.subList(0, i).filter {
            it is ExtrudeFeature || it is RevolveFeature || it is HoleFeature || it is com.rm.parrotmetric.design.SweepFeature ||
                it is com.rm.parrotmetric.design.PipeFeature || it is com.rm.parrotmetric.design.CoilFeature || it is com.rm.parrotmetric.design.GearFeature ||
                it is com.rm.parrotmetric.design.LoftFeature || it is com.rm.parrotmetric.design.PrimitiveFeature ||
                (it is com.rm.parrotmetric.design.MirrorFeature && it.features.isNotEmpty()) ||
                (it is com.rm.parrotmetric.design.PatternFeature && it.features.isNotEmpty())
        }
    }

    /** Construction axes so far, for patterns round them. */
    fun axisFeatures(): List<AxisFeature> = design.active.filterIsInstance<AxisFeature>()

    fun startHole() {
        panel = HoleDraft(null).also { d ->
            lastHole?.let { h ->
                d.kind = h.kind
                d.diameter = h.diameter
                d.through = h.depth == 0.0
                if (h.depth > 0) d.depth = h.depth
                d.topDiameter = h.topDiameter
                d.topDepth = h.topDepth
                com.rm.parrotmetric.design.HolePresets.match(h.diameter)?.let { (fit, size) -> d.fit = fit; d.size = size } ?: run { d.fit = null }
            }
        }
        rebuild()
    }

    /** The last hole made, which a new one starts like. */
    private var lastHole: HoleFeature? = null

    fun startSheetMetal() { panel = SheetMetalDraft(null); rebuild() }

    fun flatDxf(id: Int): String? {
        val sheet = design.feature(id) as? com.rm.parrotmetric.design.SheetMetalFeature ?: return null
        val resolved = com.rm.parrotmetric.design.Parametrics.apply(design, listOf(sheet)).single() as com.rm.parrotmetric.design.SheetMetalFeature
        return try {
            com.rm.parrotmetric.drawing.DrawingExport.dxf(com.rm.parrotmetric.drawing.SketchDxf.marks(resolved.blank()))
        } catch (e: com.rm.parrotmetric.design.KernelException) {
            null
        }
    }

    fun startBoss() { panel = BossDraft(null); rebuild() }

    fun startSnapFit() {
        panel = SnapFitDraft(null).also { snapBase(it) }
        rebuild()
    }

    /** Sketches with points on a body's face, where clips can go, newest first. */
    fun snapSketches(): List<SketchFeature> = holeSketches().filter { it.plane is PlaneRef.OnFace }

    /** Picks the sketch the clips come from, and with it the body they stand on. */
    fun pickSnapSketch(d: SnapFitDraft, id: Int) {
        d.sketchId = id
        snapBase(d)
        if (d.catchIn == d.base) d.catchIn = null
    }

    private fun snapBase(d: SnapFitDraft) {
        d.base = ((d.sketchId?.let { design.feature(it) } as? SketchFeature)?.plane as? PlaneRef.OnFace)?.let { baseOf(it.face) }
    }

    fun startMirror() = openBodies(MirrorDraft(null))
    fun startPattern() = openBodies(PatternDraft(null))
    fun startCombine() = openBodies(CombineDraft(null))
    fun startSplit() = openBodies(SplitDraft(null))
    fun startMove() = openBodies(MoveDraft(null))
    fun startScale() = openBodies(MoveDraft(null, scaling = true))

    fun startAlign() {
        val d = AlignDraft(null)
        alignPicks(d)
        panel = d
        rebuild()
    }

    /** Align's picks from the selection: the first face tapped moves, the second is where to. */
    private fun alignPicks(d: AlignDraft) {
        val faces = viewport.selectedFaces().filter { it.second.isNotEmpty() }
        faces.getOrNull(0)?.let { d.face = it.second }
        val choices = planeChoices().filter { it.first != "The face" }.toMutableList()
        faces.getOrNull(1)?.let { (_, f) ->
            val ref = PlaneRef.OnFace(f, Vec3(1.0, 0.0, 0.0))
            choices.add(3, "The face" to ref)
            d.target = ref
        }
        (d.target as? PlaneRef.OnFace)?.let { t -> if (choices.none { it.second == t }) choices.add(3, "The face" to t) }
        d.planes = choices
    }

    /** Pairs of shown bodies that overlap, and by how much (mm³); less than 0.1 mm³ is faces touching, too small to print. */
    suspend fun gapLocation(a: String, b: String) = withContext(Dispatchers.Default) {
        lock.withLock {
            val x = shownBodies.firstOrNull { it.label == a }
            val y = shownBodies.firstOrNull { it.label == b }
            if (x == null || y == null) emptyList() else kernel.gapLocation(x.handle, y.handle)
        }
    }

    suspend fun interference(minGap: Double? = null): List<Triple<String, String, Double>> = withContext(Dispatchers.Default) {
        lock.withLock {
            val shown = shownBodies
            val out = mutableListOf<Triple<String, String, Double>>()
            for (i in shown.indices) for (j in i + 1 until shown.size) {
                val v = if (minGap == null) kernel.overlapVolume(shown[i].handle, shown[j].handle)
                    else kernel.minimumGap(shown[i].handle, shown[j].handle)
                if (if (minGap == null) v > 0.1 else v < minGap) out += Triple(shown[i].label, shown[j].label, v)
            }
            out
        }
    }

    suspend fun motionView() = withContext(Dispatchers.Default) {
        lock.withLock {
            val side = com.rm.parrotmetric.drawing.ViewSide.Iso
            kernel.projectView(shownBodies.map { it.handle }, side.towards, side.right, false, 0.15)?.first
        }
    }

    fun startPlaneCut() = openBodies(SplitDraft(null).also { it.keep = 1 })
    fun startConvert() {
        val d = ConvertDraft(null)
        d.planes = planeChoices()
        // With nothing picked, the only mesh shown.
        d.bodies = pickedBodies().ifEmpty { listOfNotNull(shownBodies.filter { viewport.isMesh(it.handle) }.singleOrNull()?.label) }
        panel = d
        rebuild()
    }

    fun startRib(web: Boolean) {
        panel = RibDraft(null, web)
        rebuild()
    }
    fun startMeshEdit(kind: com.rm.parrotmetric.design.MeshEdit) = openBodies(MeshEditDraft(null, kind))
    fun startErase() = openBodies(EraseDraft(null))
    fun startSeparate() = openBodies(SeparateDraft(null))

    private fun openBodies(d: BodyDraft) {
        d.planes = planeChoices()
        d.bodies = pickedBodies()
        panel = d
        rebuild()
    }

    /** Bodies under the selected faces, in the order they were tapped. */
    private fun pickedBodies(): List<String> =
        viewport.selectedFaces().mapNotNull { shownBodies.getOrNull(it.first)?.label }.distinct()

    /** Planes to mirror or split across: the origin planes, and the selected flat face if there is one. */
    private fun planeChoices(): List<Pair<String, PlaneRef>> {
        val out = mutableListOf(
            "Top" to PlaneRef.Fixed(SketchPlane.Top) as PlaneRef,
            "Front" to PlaneRef.Fixed(SketchPlane.Front),
            "Right" to PlaneRef.Fixed(SketchPlane.Right),
        )
        viewport.selectedFaces().firstOrNull { it.second.isNotEmpty() }?.let { out += "The face" to PlaneRef.OnFace(it.second, Vec3(1.0, 0.0, 0.0)) }
        for (p in design.active.filterIsInstance<PlaneFeature>()) out += p.name to PlaneRef.Construction(p.id)
        return out
    }

    /** Sketches with lone points, for holes, newest first. */
    fun holeSketches(): List<SketchFeature> = design.active.filterIsInstance<SketchFeature>().filter { f ->
        val s = f.sketch
        // Lone points, or construction on its own: a sketch with drawn outlines is for something else.
        val at = s.holePoints()
        at.any { p -> s.curves.none { p in it.points() } } || (at.isNotEmpty() && s.curves.all { it.construction })
    }.reversed()

    /** Opens a feature's panel to change it. */
    fun edit(id: Int): Feature? {
        val f = design.feature(id) ?: return null
        val d: FeatureDraft = when (f) {
            is ImportFeature -> ImportDraft(f, f.name, f.data, f.format)
            is ExtrudeFeature -> ExtrudeDraft(f)
            is RevolveFeature -> RevolveDraft(f)
            is FilletFeature -> EdgeDraft(f, chamfer = false)
            is ChamferFeature -> EdgeDraft(f, chamfer = true)
            is ShellFeature -> FaceDraft(f, FaceTool.Shell)
            is DraftFeature -> FaceDraft(f, FaceTool.Draft)
            is com.rm.parrotmetric.design.OffsetFaceFeature -> FaceDraft(f, FaceTool.PressPull)
            is com.rm.parrotmetric.design.OffsetSurfaceFeature -> FaceDraft(f, FaceTool.OffsetSurface)
            is com.rm.parrotmetric.design.DeleteFaceFeature -> FaceDraft(f, FaceTool.Delete)
            is com.rm.parrotmetric.design.ReplaceFaceFeature -> FaceDraft(f, FaceTool.Replace)
            is HoleFeature -> HoleDraft(f)
            is com.rm.parrotmetric.design.SheetMetalFeature -> SheetMetalDraft(f)
            is com.rm.parrotmetric.design.BossFeature -> BossDraft(f)
            is com.rm.parrotmetric.design.SnapFitFeature -> SnapFitDraft(f).also { snapBase(it) }
            is MirrorFeature -> MirrorDraft(f)
            is PatternFeature -> PatternDraft(f)
            is CombineFeature -> CombineDraft(f)
            is SplitFeature -> SplitDraft(f)
            is MoveFeature -> MoveDraft(f, scaling = f.dx == 0.0 && f.dy == 0.0 && f.dz == 0.0 && f.angle == 0.0 && f.scaled)
            is com.rm.parrotmetric.design.AlignFeature -> AlignDraft(f).also { alignPicks(it) }
            is com.rm.parrotmetric.design.ConvertFeature -> ConvertDraft(f)
            is com.rm.parrotmetric.design.MeshEditFeature -> MeshEditDraft(f, f.kind)
            is com.rm.parrotmetric.design.MeshEraseFeature -> EraseDraft(f)
            is com.rm.parrotmetric.design.SeparateFeature -> SeparateDraft(f)
            is com.rm.parrotmetric.design.RibFeature -> RibDraft(f, f.web)
            is com.rm.parrotmetric.design.PatchFeature -> PatchDraft(f)
            is com.rm.parrotmetric.design.EmbossFeature -> EmbossDraft(f)
            is com.rm.parrotmetric.design.JointFeature -> JointDraft(f)
            is com.rm.parrotmetric.design.StitchFeature -> StitchDraft(f)
            is com.rm.parrotmetric.design.ThickenFeature -> ThickenDraft(f)
            is PointFeature -> PointDraft(f)
            is PlaneFeature -> PlaneDraft(f, f.kind).also { it.planes = planeChoices().filter { c -> c.second != PlaneRef.Construction(f.id) } }
            is AxisFeature -> AxisDraft(f)
            is com.rm.parrotmetric.design.PrimitiveFeature -> PrimitiveDraft(f, f.kind).also { it.planes = planeChoices() }
            is com.rm.parrotmetric.design.SweepFeature -> SweepDraft(f)
            is com.rm.parrotmetric.design.PipeFeature -> PipeDraft(f)
            is com.rm.parrotmetric.design.CoilFeature -> CoilDraft(f).also { it.planes = planeChoices() }
            is com.rm.parrotmetric.design.GearFeature -> GearDraft(f).also { it.planes = planeChoices() }
            is com.rm.parrotmetric.design.FastenerFeature -> FastenerDraft(f).also { it.planes = planeChoices() }
            is com.rm.parrotmetric.design.LinkFeature -> LinkDraft(f)
            is com.rm.parrotmetric.design.ThreadFeature -> ThreadDraft(f).also { threadShape(it) }
            is com.rm.parrotmetric.design.LipFeature -> LipDraft(f).also { it.base = baseOf(f.face) }
            is com.rm.parrotmetric.design.LoftFeature -> LoftDraft(f)
            is com.rm.parrotmetric.design.CanvasFeature -> CanvasDraft(f, f.image).also { it.planes = planeChoices() }
            else -> return f
        }
        design.expressions[id]?.let { d.exprs.putAll(it) }
        // Faces and edges found again by shape are picked in place of their lost names, to check.
        built?.found?.get(id)?.let { found ->
            fun now(n: String) = found[n] ?: n
            when (d) {
                is EdgeDraft -> d.edges = d.edges.map(::now)
                is FaceDraft -> { d.faces = d.faces.map(::now); d.neutral = d.neutral?.let(::now) }
                else -> {}
            }
        }
        if (d is ExtrudeDraft) d.planes = planeChoices().let { choices ->
            val own = d.upTo
            if (own != null && choices.none { it.second == own }) choices + ("Its face" to own) else choices
        }
        if (d is BodyDraft) d.planes = planeChoices().let { choices ->
            val own = (f as? MirrorFeature)?.plane ?: (f as? SplitFeature)?.plane
            if (own != null && choices.none { it.second == own }) choices + ("Its face" to own) else choices
        }
        panel = d
        rebuild()
        return f
    }

    /** The selection in the view changed. */
    fun selectionChanged() {
        if (measuring) measureLines = viewport.measure()
        flatPick = pickIsFlat()
        val d = panel
        // A tap that changes the panel's picks is a step in its undo. Undo puts them back and rebuilds, and the
        // rebuild shows them with viewport.select, which doesn't come back here.
        if (d == null) takeSelection(null) else panelHistory.recordPicks(d, d.picks, { draftChanged() }) { takeSelection(d) }
    }

    /**
     * Until the panel's picks are put back on a fresh display, the view's selection holds only what was tapped since:
     * each pick that came or went between [before] and [after] toggles it in [picks], so a tap can add or take away.
     */
    private fun toggled(picks: List<String>, before: List<String>, after: List<String>): List<String> {
        val changed = (after - before.toSet()) + (before - after.toSet())
        return picks.filter { it !in changed } + changed.filter { it !in picks }
    }

    /** Takes the view's selection into the open draft [d], as its picks. */
    private fun takeSelection(d: FeatureDraft?) {
        when (d) {
            is EraseDraft -> {
                // Each tap on the mesh is a spot to erase; the pick itself isn't kept.
                val (at, index) = viewport.tappedMeshPoint() ?: return
                viewport.clearSelection()
                val label = shownBodies.getOrNull(index)?.label ?: return
                if (d.bodies.isEmpty()) d.bodies = listOf(label)
                if (label != d.bodies.first()) return
                d.spots = d.spots + listOf(at.x, at.y, at.z, d.radius)
                rebuild()
            }
            is JointDraft -> {
                jointPick(d)
                rebuild()
            }
            is EmbossDraft -> {
                takeAreas(d)
                embossFace(d)
                rebuild()
            }
            is PatchDraft -> {
                if (d.byEdges) d.edges = viewport.selectedEdges() else takeAreas(d)
                rebuild()
            }
            is SweepDraft -> {
                takeAreas(d)
                if (d.pathByEdges) d.pathEdges = viewport.selectedEdges()
                rebuild()
            }
            is PipeDraft -> if (d.pathByEdges) {
                d.pathEdges = viewport.selectedEdges()
                rebuild()
            }
            is LoftDraft -> {
                if (d.guideOn && d.guideByEdges) {
                    d.guideEdges = viewport.selectedEdges()
                    rebuild()
                    return
                }
                // A tap on empty space keeps what's picked, as Sweep does.
                loftPicks().takeIf { it.isNotEmpty() }?.let { picks ->
                    d.sections = if (redrawing) d.sections + picks.filter { p -> d.sections.none { it.sketchId == p.sketchId } } else picks
                }
                rebuild()
            }
            is ThreadDraft -> {
                threadPick(d)
                rebuild()
            }
            is FastenerDraft -> {
                fastenerPick(d)
                rebuild()
            }
            is LipDraft -> {
                lipPick(d)
                rebuild()
            }
            is AreaDraft -> {
                // Up to a face: the face tapped last.
                if (d is ExtrudeDraft && d.upToOn) viewport.selectedFaces().lastOrNull { it.second.isNotEmpty() }?.let { (_, face) ->
                    val ref = PlaneRef.OnFace(face, Vec3(1.0, 0.0, 0.0))
                    d.planes = d.planes.filter { it.first != "The face" } + ("The face" to ref)
                    d.upTo = ref
                }
                val picked = viewport.selectedRegions()
                if (d is ExtrudeDraft && !d.upToOn) {
                    // A flat face on its own is pushed out as it is; a tap on what it's making leaves it be.
                    val tapped = viewport.selectedFaces().map { it.second }.filter { it.isNotEmpty() }
                    if (d.face != null && picked.isEmpty() && tapped.singleOrNull()?.startsWith("F${d.id}.") == true) return
                    val face = if (picked.isEmpty()) selectedFlatFace(d.id) else null
                    if (face != d.face) {
                        d.face = face
                        if (face != null) {
                            d.sketchId = null
                            d.regions = emptyList()
                            joinOnFace(d)
                        }
                        rebuild()
                    }
                    if (face != null) return
                }
                if (picked.isEmpty()) {
                    if (d.regions.isNotEmpty()) {
                        d.regions = emptyList()
                        rebuild()
                    }
                    return
                }
                val sketch = shownSketches.getOrNull(picked[0].first) ?: return
                val regions = finder.find(sketch.sketch.profileCurves())
                val keep = if (redrawing && d.sketchId == sketch.id) d.regions else emptyList()
                d.sketchId = sketch.id
                d.regions = keep + picked.filter { it.first == picked[0].first }.mapNotNull { (_, r) ->
                    regions.getOrNull(r)?.let { RegionRef(it.curveIds, it.insideU, it.insideV) }
                }.filter { r -> keep.none { it.curveIds == r.curveIds } }
                joinOnFace(d)
                rebuild()
            }
            is EdgeDraft -> {
                val edges = viewport.selectedEdges()
                val now = if (redrawing) {
                    val (taken, faces) = redrawTaken
                    redrawTaken = edges to faces
                    toggled(d.edges, taken, edges)
                } else edges
                if (now != d.edges) {
                    d.edges = now
                    rebuild()
                }
            }
            is FaceDraft -> {
                val faces = viewport.selectedFaces().map { it.second }.filter { it.isNotEmpty() }
                if (d.second && d.pickingPivot) {
                    faces.lastOrNull()?.let { d.neutral = it }
                    d.pickingPivot = false
                    viewport.select(emptyList(), emptyList())
                    rebuild()
                } else {
                    val now = if (redrawing) {
                        val (edges, taken) = redrawTaken
                        redrawTaken = edges to faces
                        toggled(d.faces, taken, faces)
                    } else faces
                    if (now != d.faces) {
                        d.faces = now
                        rebuild()
                    }
                }
            }
            is AlignDraft -> {
                alignPicks(d)
                rebuild()
            }
            is PlaneDraft, is AxisDraft, is PointDraft -> {
                constructionPicks(d)
                rebuild()
            }
            is BodyDraft -> {
                if (d is PatternDraft && d.alongPath && d.pathByEdges) {
                    d.pathEdges = viewport.selectedEdges()
                    rebuild()
                    if (d.byFeatures) return
                }
                if ((d as? PatternDraft)?.byFeatures == true || (d as? MirrorDraft)?.byFeatures == true) return
                val picked = pickedBodies()
                if (picked.isNotEmpty() || viewport.selectedFaces().isEmpty()) {
                    // In the order tapped: Combine keeps the first.
                    d.bodies = d.bodies.filter { redrawing || it in picked } + picked.filter { it !in d.bodies }
                    rebuild()
                }
            }
            else -> {}
        }
    }

    /** Puts the panel's picks back on the display after a rebuild. */
    private fun highlight(d: FeatureDraft) {
        when (d) {
            is PatchDraft -> viewport.select(d.edges, regionPairs(d.sketchId, d.regions))
            is EmbossDraft -> viewport.select(emptyList(), regionPairs(d.sketchId, d.regions), listOfNotNull(d.face))
            is JointDraft -> viewport.select(listOfNotNull(d.edge), emptyList(), listOfNotNull(d.face))
            is SweepDraft -> viewport.select(d.pathEdges, regionPairs(d.sketchId, d.regions))
            is PipeDraft -> viewport.select(d.pathEdges, emptyList())
            is LoftDraft -> viewport.select(if (d.guideOn && d.guideByEdges) d.guideEdges else emptyList(), d.sections.flatMap { regionPairs(it.sketchId, listOf(it.region)) })
            is ThreadDraft -> viewport.select(emptyList(), emptyList(), listOfNotNull(d.face))
            is LipDraft -> viewport.select(emptyList(), emptyList(), listOfNotNull(d.face))
            is AreaDraft -> {
                if (d is ExtrudeDraft && d.face != null) {
                    viewport.select(emptyList(), emptyList(), listOfNotNull(d.face, (d.upTo as? PlaneRef.OnFace)?.face))
                    return
                }
                val s = shownSketches.indexOfFirst { it.id == d.sketchId }
                if (s < 0) return
                val regions = finder.find(shownSketches[s].sketch.profileCurves())
                val pairs = d.regions.mapNotNull { ref ->
                    val i = regions.indexOfFirst { it.curveIds == ref.curveIds }
                    if (i >= 0) s to i else null
                }
                viewport.select(emptyList(), pairs)
            }
            is EdgeDraft -> viewport.select(d.edges, emptyList())
            is FaceDraft -> viewport.select(emptyList(), emptyList(), d.faces + listOfNotNull(d.neutral))
            is AlignDraft -> viewport.select(emptyList(), emptyList(), listOfNotNull(d.face, (d.target as? PlaneRef.OnFace)?.face))
            is PlaneDraft -> showPicks(d.points, d.edges, listOfNotNull(d.face))
            is AxisDraft -> showPicks(d.points, listOfNotNull(d.edge), listOfNotNull(d.face))
            is PointDraft -> showPicks(listOfNotNull(d.ref), emptyList(), d.planes.mapNotNull { (it as? PlaneRef.OnFace)?.face })
            is BodyDraft -> if ((d as? PatternDraft)?.byFeatures != true && (d as? MirrorDraft)?.byFeatures != true) {
                // A face of each picked body stays selected, so the next tap with Shift adds to them.
                // Meshes have no named faces; their picks are left as they are.
                val faces = d.bodies.mapNotNull { l -> shownBodies.firstOrNull { it.label == l }?.let { kernel.faceNames(it.handle).firstOrNull() } }
                if (faces.size == d.bodies.size) viewport.select(emptyList(), emptyList(), faces)
            }
        }
    }

    /** Picked areas of a shown sketch, as the view numbers them. */
    private fun regionPairs(sketchId: Int?, refs: List<RegionRef>): List<Pair<Int, Int>> {
        val s = shownSketches.indexOfFirst { it.id == sketchId }
        if (s < 0) return emptyList()
        val regions = finder.find(shownSketches[s].sketch.profileCurves())
        return refs.mapNotNull { ref -> regions.indexOfFirst { it.curveIds == ref.curveIds }.takeIf { it >= 0 }?.let { s to it } }
    }

    /** Which way press pull goes for what's picked, as it isn't plain from the sign. */
    fun pressPullNote(d: FaceDraft): String? {
        if (d.tool != FaceTool.PressPull || d.faces.isEmpty() || d.size == 0.0) return null
        val holes = d.faces.all { f -> shownBodies.firstNotNullOfOrNull { kernel.shapeOf(it.handle, f, false) }?.let { it.size > 8 && it[8] == 1.0 } == true }
        val grows = d.size > 0
        return when {
            holes -> if (grows) "The hole gets smaller" else "The hole gets bigger"
            else -> if (grows) "The body gets bigger" else "The body gets smaller"
        }
    }

    /** What the open panel's drag handle needs from the kernel, worked out with each rebuild (see handleQuery). */
    var handleBase by mutableStateOf<HandleBase?>(null)
        private set

    // Kernel answers by body handle, kept from one rebuild to the next; handles aren't used twice.
    private var placeCache = emptyMap<Triple<Long, String, Boolean>, DoubleArray?>()
    private var boxCache = emptyMap<Long, DoubleArray?>()

    /** Answers a handle query on [bodies], the ones before the panel's step. On the rebuild's thread, with the lock held. */
    private fun findHandleBase(q: HandleQuery, bodies: List<com.rm.parrotmetric.design.BodyState>): HandleBase {
        val places = mutableMapOf<Triple<Long, String, Boolean>, DoubleArray?>()
        val found = mutableMapOf<Pair<String, Boolean>, DoubleArray>()
        for ((name, edge) in q.names) bodies.firstNotNullOfOrNull { b ->
            val k = Triple(b.handle, name, edge)
            val p = if (k in placeCache) placeCache[k] else try { kernel.handlePlace(b.handle, name, edge) } catch (e: RuntimeException) { null }
            places[k] = p
            p
        }?.let { found[name to edge] = it }
        val boxes = mutableMapOf<Long, DoubleArray?>()
        val byLabel = mutableMapOf<String, DoubleArray>()
        if (q.boxes) for (b in bodies) {
            val box = if (b.handle in boxCache) boxCache[b.handle] else try { kernel.bounds(b.handle).takeIf { it.size >= 6 } } catch (e: RuntimeException) { null }
            boxes[b.handle] = box
            if (box != null) byLabel[b.label] = box
        }
        placeCache = places
        boxCache = boxes
        return HandleBase(q.draft, found, byLabel)
    }

    /** The open panel picks whole bodies, which can be picked by name too. */
    fun picksBodies(): BodyDraft? = (panel as? BodyDraft)?.takeIf { (it as? PatternDraft)?.byFeatures != true && (it as? MirrorDraft)?.byFeatures != true }

    /** Picks a body by name, or lets it go, for the open panel. */
    fun toggleBody(label: String) {
        val d = picksBodies() ?: return
        d.bodies = if (label in d.bodies) d.bodies - label else d.bodies + label
        rebuild()
    }

    /** A body's size along x, y and z, mm. */
    fun sizeOf(label: String): Triple<Double, Double, Double>? {
        val b = allBodies().firstOrNull { it.label == label } ?: return null
        val box = try { kernel.bounds(b.handle) } catch (e: RuntimeException) { return null }
        if (box.size < 6) return null
        return Triple(box[3] - box[0], box[4] - box[1], box[5] - box[2])
    }

    /** Every area of the extrude's sketch. */
    fun pickAllAreas(d: AreaDraft) {
        val sketch = design.feature(d.sketchId ?: return) as? SketchFeature ?: return
        d.regions = finder.find(sketch.sketch.profileCurves()).map { RegionRef(it.curveIds, it.insideU, it.insideV) }
        joinOnFace(d)
        rebuild()
    }

    /** How many areas the draft's sketch has. */
    fun areaCount(d: AreaDraft): Int = (design.feature(d.sketchId ?: return 0) as? SketchFeature)?.let { finder.find(it.sketch.profileCurves()).size } ?: 0

    /** A value in the panel changed: show it, with [refit] framing the view again. */
    fun draftChanged(refit: Boolean = false) {
        panelMessage = null
        rebuild(refit = refit)
    }

    /** Sets a choice in the open panel's draft, so undo inside the panel takes it back. */
    fun <T> choose(d: FeatureDraft, key: String, was: T, now: T, refit: Boolean = false, set: (T) -> Unit) {
        if (was == now) return
        panelHistory.record(d, key, { set(was); draftChanged(refit) }, { set(now); draftChanged(refit) })
        set(now)
        draftChanged(refit)
    }

    /**
     * Changes several of the open panel's settings at once in [change], so undo inside the panel puts all of
     * [props], the draft's [FeatureDraft.picks] and its expressions back. Undo rebuilds, and the rebuild shows
     * the picks it put back as the view's selection. [preview] false is for a change the preview doesn't show,
     * like what a tap picks next, so the change itself rebuilds nothing.
     */
    fun change(
        d: FeatureDraft, key: String, vararg props: kotlin.reflect.KMutableProperty0<*>, refit: Boolean = false, preview: Boolean = true,
        change: () -> Unit,
    ) {
        // Undo and redo always rebuild, as the picks they put back may differ from the shown ones.
        panelHistory.recordSettings(d, key, (props.toList() + d.picks).distinct(), d.exprs, { draftChanged(refit) }, change)
        if (preview) draftChanged(refit)
    }

    /** The open panel's value edits, for undo and redo inside it. */
    val panelHistory = PanelHistory()

    /** What a panel's number field can do for the editor: put in what's typed but not yet applied. */
    class FieldHook(val applyTyped: () -> Unit)

    private val fieldHooks = mutableListOf<FieldHook>()
    fun addField(h: FieldHook) { fieldHooks += h }
    fun removeField(h: FieldHook) { fieldHooks -= h }

    /** Puts what's been typed into the panel's fields into the draft; they otherwise apply when they lose focus. */
    fun applyTypedFields() = fieldHooks.toList().forEach { it.applyTyped() }

    /** Set while asking whether to keep an open panel that isn't ready: what to do once it's dropped. */
    var leaving by mutableStateOf<(() -> Unit)?>(null)

    /**
     * Runs [then] once no panel is open. An open panel that's ready is kept as a step; one that isn't
     * asks first (Keep editing or Drop it).
     */
    fun leavePanel(then: () -> Unit) {
        val d = panel
        if (d == null) { then(); return }
        applyTypedFields()
        if (d.feature() != null && confirmPanel()) then() else if (d.feature() == null) leaving = then
    }

    fun cancelPanel() {
        panel = null
        panelMessage = null
        rebuild()
    }

    /** Why the panel's feature didn't build, if it didn't. */
    fun panelProblem(): String? = panel?.feature()?.id?.let { built?.errors?.get(it) }

    /** Puts the panel's feature into the history. False, with a message, if it isn't ready. */
    fun confirmPanel(): Boolean {
        val d = panel ?: return false
        applyTypedFields()
        val f = d.feature() ?: run {
            panelMessage = d.missing()
            panelMessageFor = d
            return false
        }
        panelMessage = null
        checkpoint()
        if (f is HoleFeature) lastHole = f
        if (design.feature(f.id) != null) design.replace(f) else design.add(f)
        if (d.exprs.isEmpty()) design.expressions.remove(f.id) else design.expressions[f.id] = d.exprs.toMap()
        panel = null
        changed()
        return true
    }

    /** Ids for new features come from the design; drafts ask for one when they first make a feature. */
    internal fun newId() = design.newId()

    abstract inner class FeatureDraft {
        /** Fields typed as expressions, by the names Parametrics.withValue uses. */
        val exprs = androidx.compose.runtime.mutableStateMapOf<String, String>()

        /** The bodies a join, cut or intersect may change, or empty for any it reaches. */
        var only by mutableStateOf<List<String>>(emptyList())

        /** What's picked in the view for it, and how a tap picks, put back by undo inside the panel along with a change. */
        open val picks: List<kotlin.reflect.KMutableProperty0<*>> get() = emptyList()

        /** The feature as set up so far, or null if something's missing. */
        abstract fun feature(): Feature?
        abstract fun missing(): String
    }

    abstract inner class AreaDraft(editing: Feature?) : FeatureDraft() {
        val id = editing?.id ?: newId()
        var sketchId by mutableStateOf<Int?>(null)
        var regions by mutableStateOf<List<RegionRef>>(emptyList())
        var operation by mutableStateOf(Operation.NewBody)
        /** New, with its operation not yet chosen for it. */
        var fresh = editing == null
        override fun missing() = "${tap()} an area of a sketch"

        init { only = editing?.only ?: emptyList() }
    }

    enum class Direction { OneSide, Symmetric, TwoSides }

    inner class ExtrudeDraft(editing: ExtrudeFeature?) : AreaDraft(editing) {
        private val name = editing?.name ?: "Extrude ${design.features.count { it is ExtrudeFeature } + 1}"
        var distance by mutableStateOf(10.0)
        var other by mutableStateOf(10.0)
        var direction by mutableStateOf(Direction.OneSide)
        var taperDegrees by mutableStateOf((editing?.taper ?: 0.0) * 180 / PI)
        /** Going as far as [upTo] in place of a distance. */
        var upToOn by mutableStateOf(editing?.upTo != null)
        var upTo by mutableStateOf<PlaneRef?>(editing?.upTo)
        /** What it can go up to: the origin planes, the tapped face and construction planes. */
        var planes by mutableStateOf<List<Pair<String, PlaneRef>>>(emptyList())
        /** Right through every body. */
        var throughAll by mutableStateOf(editing?.throughAll ?: false)
        /** Through all the other way (behind the sketch). */
        var backwards by mutableStateOf(editing != null && editing.throughAll && editing.forward < 0)
        var offset by mutableStateOf(editing?.offset ?: 0.0)
        var thinOn by mutableStateOf((editing?.thin ?: 0.0) > 0)
        var thin by mutableStateOf(editing?.thin?.takeIf { it > 0 } ?: 1.0)
        /** The sketch's lines made a surface, not a solid. */
        var surfaceOn by mutableStateOf(editing?.surface ?: false)
        /** A flat face extruded in place of sketch areas. */
        var face by mutableStateOf(editing?.face)

        init {
            if (editing != null) {
                if (editing.face == null) sketchId = editing.sketchId
                regions = editing.regions
                operation = editing.operation
                when {
                    editing.back == 0.0 -> distance = editing.forward
                    editing.forward == editing.back -> { direction = Direction.Symmetric; distance = editing.forward * 2 }
                    else -> { direction = Direction.TwoSides; distance = editing.forward; other = editing.back }
                }
            }
        }

        override fun feature(): Feature? = made()?.let { if (face != null) it.copy(face = face, regions = emptyList()) else it }

        private fun made(): ExtrudeFeature? {
            val s = sketchId ?: if (face != null) -1 else return null
            if (surfaceOn && face == null) {
                val (fwd, back) = when (direction) {
                    Direction.OneSide -> distance to 0.0
                    Direction.Symmetric -> distance / 2 to distance / 2
                    Direction.TwoSides -> distance to other
                }
                return ExtrudeFeature(id, name, s, emptyList(), fwd, back, Operation.NewBody, offset = offset, surface = true)
            }
            // With no areas, a thin wall goes along the sketch's open line.
            if (regions.isEmpty() && !thinOn && face == null) return null
            val taper = taperDegrees * PI / 180
            val wall = if (thinOn) thin else 0.0
            if (throughAll) {
                // Only the directions count; the rebuild works out how far.
                val (fwd, back) = when {
                    direction != Direction.OneSide -> 1.0 to 1.0
                    backwards -> -1.0 to 0.0
                    else -> 1.0 to 0.0
                }
                return ExtrudeFeature(id, name, s, regions, fwd, back, operation, taper, null, true, offset, wall, only)
            }
            if (upToOn) {
                val target = upTo ?: return null
                return ExtrudeFeature(id, name, s, regions, 0.0, 0.0, operation, taper, target, false, offset, wall, only)
            }
            val (fwd, back) = when (direction) {
                Direction.OneSide -> distance to 0.0
                Direction.Symmetric -> distance / 2 to distance / 2
                Direction.TwoSides -> distance to other
            }
            return ExtrudeFeature(id, name, s, regions, fwd, back, operation, taper, null, false, offset, wall, only)
        }

        override fun missing() = if (regions.isEmpty() && face == null) "${tap()} an area of a sketch or a flat face" else "${tap()} the face to go up to"
    }

    /** Areas swept along a path: another sketch, or picked edges. */
    inner class SweepDraft(editing: com.rm.parrotmetric.design.SweepFeature?) : AreaDraft(editing) {
        private val name = editing?.name ?: nextName("Sweep", design.features.count { it is com.rm.parrotmetric.design.SweepFeature })
        var pathByEdges by mutableStateOf(editing?.path is com.rm.parrotmetric.design.PathRef.Edges)
        var pathSketch by mutableStateOf((editing?.path as? com.rm.parrotmetric.design.PathRef.Sketch)?.sketchId)
        var pathEdges by mutableStateOf((editing?.path as? com.rm.parrotmetric.design.PathRef.Edges)?.names ?: emptyList())
        init {
            if (editing != null) {
                sketchId = editing.sketchId
                regions = editing.regions
                operation = editing.operation
            }
        }
        override fun feature(): Feature? {
            val s = sketchId ?: return null
            if (regions.isEmpty()) return null
            val path = if (pathByEdges) pathEdges.takeIf { it.isNotEmpty() }?.let { com.rm.parrotmetric.design.PathRef.Edges(it) }
            else pathSketch?.let { com.rm.parrotmetric.design.PathRef.Sketch(it) }
            return com.rm.parrotmetric.design.SweepFeature(id, name, s, regions, path ?: return null, operation)
        }
        override fun missing() = if (regions.isEmpty()) "${tap()} an area of a sketch" else "Pick the path to follow"
    }

    /** A pipe or a straight frame member. */
    inner class PipeDraft(editing: com.rm.parrotmetric.design.PipeFeature?, val frame: Boolean = editing?.frame != null) : FeatureDraft() {
        var profile by mutableStateOf(editing?.frame?.profile ?: com.rm.parrotmetric.design.FrameProfile.Box)
        var width by mutableStateOf(editing?.frame?.width ?: 20.0)
        var height by mutableStateOf(editing?.frame?.height ?: 20.0)
        var wall by mutableStateOf(editing?.frame?.wall ?: 2.0)
        var turn by mutableStateOf((editing?.frame?.turn ?: 0.0) * 180 / PI)
        val id = editing?.id ?: newId()
        private val name = editing?.name ?: nextName(if (frame) "Frame member" else "Pipe", design.features.count { it is com.rm.parrotmetric.design.PipeFeature && (it.frame != null) == frame })
        var pathByEdges by mutableStateOf(editing?.path is com.rm.parrotmetric.design.PathRef.Edges)
        var pathSketch by mutableStateOf((editing?.path as? com.rm.parrotmetric.design.PathRef.Sketch)?.sketchId)
        var pathEdges by mutableStateOf((editing?.path as? com.rm.parrotmetric.design.PathRef.Edges)?.names ?: emptyList())
        var diameter by mutableStateOf(editing?.diameter ?: 6.0)
        var hollow by mutableStateOf((editing?.inner ?: 0.0) > 0)
        var inner by mutableStateOf(editing?.inner?.takeIf { it > 0 } ?: 4.0)
        var operation by mutableStateOf(editing?.operation ?: Operation.NewBody)
        override fun feature(): Feature? {
            val path = if (pathByEdges) pathEdges.takeIf { it.isNotEmpty() }?.let { com.rm.parrotmetric.design.PathRef.Edges(it) }
            else pathSketch?.let { com.rm.parrotmetric.design.PathRef.Sketch(it) }
            if (frame) return com.rm.parrotmetric.design.PipeFeature(id, name, path ?: return null, 0.0, 0.0, operation,
                com.rm.parrotmetric.design.FrameSection(profile, width, height, wall, turn * PI / 180))
            return com.rm.parrotmetric.design.PipeFeature(id, name, path ?: return null, diameter, if (hollow) inner else 0.0, operation)
        }
        override fun missing() = "Pick the path to follow"
    }

    inner class CoilDraft(editing: com.rm.parrotmetric.design.CoilFeature?) : FeatureDraft() {
        val id = editing?.id ?: newId()
        private val name = editing?.name ?: nextName("Coil", design.features.count { it is com.rm.parrotmetric.design.CoilFeature })
        var planes: List<Pair<String, PlaneRef>> = emptyList()
        var plane by mutableStateOf<PlaneRef>(editing?.plane ?: PlaneRef.Fixed(SketchPlane.Top))
        var u by mutableStateOf(editing?.u ?: 0.0)
        var v by mutableStateOf(editing?.v ?: 0.0)
        var diameter by mutableStateOf(editing?.diameter ?: 20.0)
        var pitch by mutableStateOf(editing?.pitch ?: 5.0)
        var turns by mutableStateOf(editing?.turns ?: 5.0)
        var section by mutableStateOf(editing?.section ?: 2.0)
        var square by mutableStateOf(editing?.square ?: false)
        var operation by mutableStateOf(editing?.operation ?: Operation.NewBody)
        override fun feature() = com.rm.parrotmetric.design.CoilFeature(id, name, plane, u, v, diameter, pitch, turns, section, square, operation)
        override fun missing() = ""
    }

    inner class GearDraft(editing: com.rm.parrotmetric.design.GearFeature?) : FeatureDraft() {
        val id = editing?.id ?: newId()
        private val name = editing?.name ?: nextName("Gear", design.features.count { it is com.rm.parrotmetric.design.GearFeature })
        var planes: List<Pair<String, PlaneRef>> = emptyList()
        var plane by mutableStateOf<PlaneRef>(editing?.plane ?: PlaneRef.Fixed(SketchPlane.Top))
        var u by mutableStateOf(editing?.u ?: 0.0)
        var v by mutableStateOf(editing?.v ?: 0.0)
        var turnDegrees by mutableStateOf((editing?.turn ?: 0.0) * 180 / PI)
        var module by mutableStateOf(editing?.module ?: 2.0)
        var teeth by mutableStateOf((editing?.teeth ?: 20).toDouble())
        var thickness by mutableStateOf(editing?.thickness ?: 8.0)
        var pressureDegrees by mutableStateOf((editing?.pressureAngle ?: (20 * PI / 180)) * 180 / PI)
        /** 0 straight, 1 helical, 2 herringbone. */
        var kind by mutableStateOf(if (editing == null || editing.helix == 0.0) 0 else if (editing.herringbone) 2 else 1)
        var helixDegrees by mutableStateOf(if (editing == null || editing.helix == 0.0) 20.0 else editing.helix * 180 / PI)
        var bore by mutableStateOf(editing?.bore ?: 5.0)
        var clearance by mutableStateOf(editing?.clearance ?: 0.1)
        var meshWith by mutableStateOf(editing?.meshWith)
        var aroundDegrees by mutableStateOf((editing?.around ?: 0.0) * 180 / PI)
        var operation by mutableStateOf(editing?.operation ?: Operation.NewBody)
        /** Gears before this one it can go beside. */
        val others: List<com.rm.parrotmetric.design.GearFeature>
            get() {
                val all = design.features
                val i = all.indexOfFirst { it.id == id }.let { if (it < 0) all.size else it }
                return all.subList(0, i).filterIsInstance<com.rm.parrotmetric.design.GearFeature>()
            }
        override fun feature() = com.rm.parrotmetric.design.GearFeature(
            id, name, plane, u, v, module, teeth.toInt(), thickness, pressureDegrees * PI / 180, if (kind == 0) 0.0 else helixDegrees * PI / 180,
            kind == 2, bore, clearance, operation, turnDegrees * PI / 180, meshWith, aroundDegrees * PI / 180,
        )
        /** As it will be made, beside the gear it meshes with if any. */
        fun placed() = runCatching { com.rm.parrotmetric.design.meshed(feature(), design.features) }.getOrNull()
        override fun missing() = ""
    }

    inner class LinkDraft(val editing: com.rm.parrotmetric.design.LinkFeature) : FeatureDraft() {
        var dx by mutableStateOf(editing.dx)
        var dy by mutableStateOf(editing.dy)
        var dz by mutableStateOf(editing.dz)
        override fun feature() = editing.copy(dx = dx, dy = dy, dz = dz)
        override fun missing() = ""
    }

    inner class FastenerDraft(editing: com.rm.parrotmetric.design.FastenerFeature?) : FeatureDraft() {
        val id = editing?.id ?: newId()
        private val name = editing?.name ?: nextName("Fastener", design.features.count { it is com.rm.parrotmetric.design.FastenerFeature })
        var planes: List<Pair<String, PlaneRef>> = emptyList()
        var kind by mutableStateOf(editing?.kind ?: com.rm.parrotmetric.design.FastenerKind.SocketCap)
        var size by mutableStateOf(editing?.size ?: "M3")
        var inches by mutableStateOf(editing?.size?.startsWith("M") == false)
        var length by mutableStateOf(editing?.length ?: 10.0)
        var hole by mutableStateOf(editing?.hole)
        var otherEnd by mutableStateOf(editing?.otherEnd ?: false)
        var plane by mutableStateOf<PlaneRef>(editing?.plane ?: PlaneRef.Fixed(SketchPlane.Top))
        var u by mutableStateOf(editing?.u ?: 0.0)
        var v by mutableStateOf(editing?.v ?: 0.0)
        var modelled by mutableStateOf(editing?.modelled ?: false)
        var clearance by mutableStateOf(editing?.clearance ?: 0.0)
        var operation by mutableStateOf(editing?.operation ?: Operation.NewBody)
        override fun feature() = com.rm.parrotmetric.design.FastenerFeature(id, name, kind, size, length, hole, otherEnd, plane, u, v, modelled, clearance, operation)
        override fun missing() = ""
    }

    inner class ThreadDraft(editing: com.rm.parrotmetric.design.ThreadFeature?) : FeatureDraft() {
        val id = editing?.id ?: newId()
        private val name = editing?.name ?: nextName("Thread", design.features.count { it is com.rm.parrotmetric.design.ThreadFeature })
        var face by mutableStateOf(editing?.face)
        var pitch by mutableStateOf(editing?.pitch ?: 1.0)
        var clearance by mutableStateOf(editing?.clearance ?: 0.0)
        var symbol by mutableStateOf(editing?.symbol ?: false)
        /** Inch sizes shown rather than metric. */
        var inches by mutableStateOf(editing != null && ThreadSizes.isInch(editing.pitch))
        /** The face's size across before threading (0 if not known), and whether it's a hole. */
        var across by mutableStateOf(0.0)
        var hole by mutableStateOf(false)
        override fun feature(): Feature? = face?.let { com.rm.parrotmetric.design.ThreadFeature(id, name, it, pitch, clearance, symbol) }
        override fun missing() = "${tap()} the round face of a shaft or hole"
    }

    inner class SheetMetalDraft(editing: com.rm.parrotmetric.design.SheetMetalFeature?) : FeatureDraft() {
        private val start = editing ?: com.rm.parrotmetric.design.SheetMetalFeature(newId(),
            nextName("Sheet", design.features.count { it is com.rm.parrotmetric.design.SheetMetalFeature }))
        var width by mutableStateOf(start.width)
        var length by mutableStateOf(start.length)
        var thickness by mutableStateOf(start.thickness)
        var radius by mutableStateOf(start.radius)
        var left by mutableStateOf(start.left)
        var right by mutableStateOf(start.right)
        var angle by mutableStateOf(start.angle)
        var factor by mutableStateOf(start.factor)
        var relief by mutableStateOf(start.relief)
        var tab by mutableStateOf(start.tab)
        var slot by mutableStateOf(start.slot)
        var flat by mutableStateOf(start.flat)
        override fun feature() = start.copy(width = width, length = length, thickness = thickness,
            radius = radius, left = left, right = right, angle = angle, factor = factor,
            relief = relief, tab = tab, slot = slot, flat = flat)
        override fun missing() = "Set the sheet sizes"
    }

    inner class BossDraft(editing: com.rm.parrotmetric.design.BossFeature?) : FeatureDraft() {
        private val start = editing ?: com.rm.parrotmetric.design.BossFeature(newId(),
            nextName("Post", design.features.count { it is com.rm.parrotmetric.design.BossFeature }), -1)
        var sketchId by mutableStateOf(editing?.sketchId ?: snapSketches().firstOrNull()?.id)
        var height by mutableStateOf(start.height)
        var diameter by mutableStateOf(start.diameter)
        var bore by mutableStateOf(start.bore)
        var depth by mutableStateOf(start.depth)
        var round by mutableStateOf(start.round)
        var rib by mutableStateOf(start.rib)
        override fun feature() = sketchId?.let { start.copy(sketchId = it, height = height, diameter = diameter,
            bore = bore, depth = depth, round = round, rib = rib) }
        override fun missing() = "Sketch points on the mounting face first"
    }

    inner class SnapFitDraft(editing: com.rm.parrotmetric.design.SnapFitFeature?) : FeatureDraft() {
        val id = editing?.id ?: newId()
        private val name = editing?.name ?: nextName("Snap fit", design.features.count { it is com.rm.parrotmetric.design.SnapFitFeature })
        var sketchId by mutableStateOf(editing?.sketchId ?: snapSketches().firstOrNull()?.id)
        private val start = editing?.sizes ?: com.rm.parrotmetric.design.SnapFitSizes()
        var length by mutableStateOf(start.length)
        var width by mutableStateOf(start.width)
        var thickness by mutableStateOf(start.thickness)
        var overhang by mutableStateOf(start.overhang)
        var catchHeight by mutableStateOf(start.catchHeight)
        var gap by mutableStateOf(start.gap)
        var catchIn by mutableStateOf(editing?.catchIn)
        /** The body the clips stand on, so the catches aren't offered in it. */
        var base by mutableStateOf<String?>(null)
        override fun feature(): Feature? = sketchId?.let {
            com.rm.parrotmetric.design.SnapFitFeature(id, name, it, com.rm.parrotmetric.design.SnapFitSizes(length, width, thickness, overhang, catchHeight, gap), catchIn)
        }
        override fun missing() = "Sketch points on the face the clips stand on first"
    }

    inner class LipDraft(editing: com.rm.parrotmetric.design.LipFeature?) : FeatureDraft() {
        val id = editing?.id ?: newId()
        private val name = editing?.name ?: nextName("Lip", design.features.count { it is com.rm.parrotmetric.design.LipFeature })
        var face by mutableStateOf(editing?.face)
        var width by mutableStateOf(editing?.width ?: 1.0)
        var height by mutableStateOf(editing?.height ?: 2.0)
        var gap by mutableStateOf(editing?.gap ?: 0.2)
        var lid by mutableStateOf(editing?.lid)
        /** The body the rim is on, so the groove isn't offered in it. */
        var base by mutableStateOf<String?>(null)
        override fun feature(): Feature? = face?.let { com.rm.parrotmetric.design.LipFeature(id, name, it, width, height, gap, lid) }
        override fun missing() = "${tap()} the top of a wall, round the opening"
    }

    /** A loft through areas of sketches, in the order they're tapped. */
    inner class LoftDraft(editing: com.rm.parrotmetric.design.LoftFeature?) : FeatureDraft() {
        val id = editing?.id ?: newId()
        private val name = editing?.name ?: nextName("Loft", design.features.count { it is com.rm.parrotmetric.design.LoftFeature })
        var sections by mutableStateOf(editing?.sections ?: emptyList())
        var ruled by mutableStateOf(editing?.ruled ?: false)
        var operation by mutableStateOf(editing?.operation ?: Operation.NewBody)
        var twistDegrees by mutableStateOf((editing?.twist ?: 0.0) * 180 / PI)
        /** A guide the areas grow and shrink to touch: a sketch's line, or edges picked in the view. */
        var guideOn by mutableStateOf(editing?.guide != null)
        var guideByEdges by mutableStateOf(editing?.guide is com.rm.parrotmetric.design.PathRef.Edges)
        var guideSketch by mutableStateOf((editing?.guide as? com.rm.parrotmetric.design.PathRef.Sketch)?.sketchId)
        var guideEdges by mutableStateOf((editing?.guide as? com.rm.parrotmetric.design.PathRef.Edges)?.names ?: emptyList())
        override fun feature(): Feature? {
            if (sections.size < 2) return null
            val guide = if (!guideOn) null
            else if (guideByEdges) guideEdges.takeIf { it.isNotEmpty() }?.let { com.rm.parrotmetric.design.PathRef.Edges(it) } ?: return null
            else guideSketch?.let { com.rm.parrotmetric.design.PathRef.Sketch(it) } ?: return null
            return com.rm.parrotmetric.design.LoftFeature(id, name, sections, ruled, operation, twistDegrees * PI / 180, guide)
        }
        override fun missing() = if (sections.size < 2) "${tap()} an area in each of two or more sketches" else "Pick the guide"
    }

    inner class RevolveDraft(editing: RevolveFeature?) : AreaDraft(editing) {
        private val name = editing?.name ?: "Revolve ${design.features.count { it is RevolveFeature } + 1}"
        var axis by mutableStateOf<AxisRef>(AxisRef.SketchY)
        var degrees by mutableStateOf(360.0)
        /** The sketch's lines made a surface, not a solid. */
        var surfaceOn by mutableStateOf(editing?.surface ?: false)

        init {
            if (editing != null) {
                sketchId = editing.sketchId
                regions = editing.regions
                operation = editing.operation
                axis = editing.axis
                degrees = editing.angle * 180 / PI
            }
        }

        override fun feature(): Feature? {
            val s = sketchId ?: return null
            if (surfaceOn) return RevolveFeature(id, name, s, emptyList(), axis, degrees * PI / 180, Operation.NewBody, surface = true)
            if (regions.isEmpty()) return null
            return RevolveFeature(id, name, s, regions, axis, degrees * PI / 180, operation, only)
        }
    }

    private fun nextName(prefix: String, count: Int) = "$prefix ${count + 1}"

    enum class FaceTool(val title: String) { Shell("Shell"), Draft("Draft"), PressPull("Press pull"), Delete("Delete face"), OffsetSurface("Offset surface"), Replace("Replace face") }

    /**
     * Features on picked faces: Shell (faces left open), Draft (faces tilted,
     * and the face they pivot on), Press pull (faces moved) and Delete face.
     */
    inner class FaceDraft(editing: Feature?, val tool: FaceTool) : FeatureDraft() {
        val tilt get() = tool == FaceTool.Draft
        /** A second pick after the faces: Draft's pivot face, or the surface Replace face goes up to. */
        val second get() = tool == FaceTool.Draft || tool == FaceTool.Replace
        val id = editing?.id ?: newId()
        private val name = editing?.name ?: nextName(tool.title, design.features.count {
            when (tool) {
                FaceTool.Shell -> it is ShellFeature
                FaceTool.Draft -> it is DraftFeature
                FaceTool.PressPull -> it is com.rm.parrotmetric.design.OffsetFaceFeature
                FaceTool.Delete -> it is com.rm.parrotmetric.design.DeleteFaceFeature
                FaceTool.OffsetSurface -> it is com.rm.parrotmetric.design.OffsetSurfaceFeature
                FaceTool.Replace -> it is com.rm.parrotmetric.design.ReplaceFaceFeature
            }
        })
        var faces by mutableStateOf<List<String>>(emptyList())
        var neutral by mutableStateOf<String?>(null)
        var pickingPivot by mutableStateOf(false)
        override val picks get() = listOf(::faces, ::neutral, ::pickingPivot)
        // Degrees for a draft, mm otherwise.
        var size by mutableStateOf(when (tool) { FaceTool.Draft -> 3.0; FaceTool.PressPull -> 1.0; else -> 2.0 })

        init {
            when (editing) {
                is ShellFeature -> { faces = editing.faces; size = editing.thickness }
                is DraftFeature -> { faces = editing.faces; neutral = editing.neutral; size = editing.angle * 180 / PI }
                is com.rm.parrotmetric.design.OffsetFaceFeature -> { faces = editing.faces; size = editing.distance }
                is com.rm.parrotmetric.design.DeleteFaceFeature -> faces = editing.faces
                is com.rm.parrotmetric.design.ReplaceFaceFeature -> { faces = editing.faces; neutral = editing.target }
                is com.rm.parrotmetric.design.OffsetSurfaceFeature -> { faces = editing.faces; size = editing.distance }
                else -> {}
            }
        }

        override fun feature(): Feature? = when (tool) {
            FaceTool.Draft -> {
                val n = neutral
                if (faces.isEmpty() || n == null) null else DraftFeature(id, name, faces - n, n, size * PI / 180)
            }
            FaceTool.Shell -> if (faces.isEmpty()) null else ShellFeature(id, name, faces, size)
            FaceTool.PressPull -> if (faces.isEmpty()) null else com.rm.parrotmetric.design.OffsetFaceFeature(id, name, faces, size)
            FaceTool.Delete -> if (faces.isEmpty()) null else com.rm.parrotmetric.design.DeleteFaceFeature(id, name, faces)
            FaceTool.Replace -> {
                val n = neutral
                if (faces.isEmpty() || n == null) null else com.rm.parrotmetric.design.ReplaceFaceFeature(id, name, faces - n, n)
            }
            FaceTool.OffsetSurface -> if (faces.isEmpty()) null else com.rm.parrotmetric.design.OffsetSurfaceFeature(id, name, faces, size)
        }

        override fun missing() = when {
            faces.isEmpty() -> "${tap()} the faces"
            tilt && neutral == null -> "Pick the face they pivot on"
            tool == FaceTool.Replace && neutral == null -> "Pick the surface they go up to"
            else -> "${tap()} the faces"
        }
    }

    inner class HoleDraft(editing: HoleFeature?) : FeatureDraft() {
        val id = editing?.id ?: newId()
        private val name = editing?.name ?: nextName("Hole", design.features.count { it is HoleFeature })
        var sketchId by mutableStateOf(editing?.sketchId ?: holeSketches().firstOrNull()?.id)
        var diameter by mutableStateOf(editing?.diameter ?: 3.0)
        var depth by mutableStateOf(editing?.depth ?: 10.0)
        var through by mutableStateOf(editing?.depth == 0.0)
        var kind by mutableStateOf(editing?.kind ?: HoleKind.Simple)
        var topDiameter by mutableStateOf(editing?.topDiameter ?: 6.0)
        var topDepth by mutableStateOf(editing?.topDepth ?: 3.0)
        private val matched = editing?.let { com.rm.parrotmetric.design.HolePresets.match(it.diameter) }
        /** What the hole is for, or null for a size typed in. */
        var fit by mutableStateOf(matched?.first)
        var size by mutableStateOf(matched?.second ?: "M3")

        init { only = editing?.only ?: emptyList() }

        /** Sets the size, and the depth for an insert, from what it's for. */
        fun usePreset(newFit: com.rm.parrotmetric.design.HoleFit?, newSize: String) {
            fit = newFit
            size = newSize
            if (newFit == null) return
            diameter = com.rm.parrotmetric.design.HolePresets.diameter(newFit, newSize)
            exprs.remove("diameter")
            com.rm.parrotmetric.design.HolePresets.depth(newFit, newSize)?.let {
                depth = it
                through = false
                exprs.remove("depth")
            }
            if (newFit == com.rm.parrotmetric.design.HoleFit.Clearance) com.rm.parrotmetric.design.HolePresets.top(kind, newSize)?.let { (across, deep) ->
                topDiameter = across
                exprs.remove("topDiameter")
                if (kind == com.rm.parrotmetric.design.HoleKind.Counterbore) {
                    topDepth = deep
                    exprs.remove("topDepth")
                }
            }
        }

        override fun feature(): Feature? {
            val s = sketchId ?: return null
            return HoleFeature(id, name, s, diameter, if (through) 0.0 else depth, kind, topDiameter, topDepth, only)
        }

        override fun missing() = "Draw points with the Point tool in a sketch first"
    }

    /** Features that work on whole bodies. An empty pick means every body, except where noted. */
    abstract inner class BodyDraft(editing: Feature?) : FeatureDraft() {
        val id = editing?.id ?: newId()
        var bodies by mutableStateOf<List<String>>(emptyList())
        var planes: List<Pair<String, PlaneRef>> = emptyList()
        override fun missing() = "${tap()} a face of each body to use"
    }

    inner class MirrorDraft(editing: MirrorFeature?) : BodyDraft(editing) {
        private val name = editing?.name ?: nextName("Mirror", design.features.count { it is MirrorFeature })
        var plane by mutableStateOf<PlaneRef>(editing?.plane ?: PlaneRef.Fixed(SketchPlane.Right))
        var join by mutableStateOf(editing?.join ?: true)
        var byFeatures by mutableStateOf(editing?.features?.isNotEmpty() ?: false)
        var features by mutableStateOf(editing?.features ?: emptyList())
        init { if (editing != null) bodies = editing.bodies }
        override fun feature() = if (byFeatures && features.isEmpty()) null
        else MirrorFeature(id, name, bodies, plane, join, if (byFeatures) features else emptyList())
        override fun missing() = if (byFeatures) "Tick the features to mirror" else super.missing()
    }

    inner class PatternDraft(editing: PatternFeature?) : BodyDraft(editing) {
        private val name = editing?.name ?: nextName("Pattern", design.features.count { it is PatternFeature })
        var circular by mutableStateOf(editing?.circular ?: false)
        var axis by mutableStateOf(editing?.axis ?: Axis3.X)
        var count by mutableStateOf((editing?.count ?: 3).toDouble())
        var spacing by mutableStateOf(editing?.spacing ?: 20.0)
        var degrees by mutableStateOf((editing?.angle ?: (2 * PI)) * 180 / PI)
        var axis2 by mutableStateOf<Axis3?>(editing?.axis2)
        var count2 by mutableStateOf((editing?.count2 ?: 2).toDouble())
        var spacing2 by mutableStateOf(editing?.spacing2 ?: 20.0)
        var join by mutableStateOf(editing?.join ?: true)
        var axisFeature by mutableStateOf(editing?.axisFeature)
        var alongPath by mutableStateOf(editing?.path != null)
        var pathByEdges by mutableStateOf(editing?.path is com.rm.parrotmetric.design.PathRef.Edges)
        var pathSketch by mutableStateOf((editing?.path as? com.rm.parrotmetric.design.PathRef.Sketch)?.sketchId)
        var pathEdges by mutableStateOf((editing?.path as? com.rm.parrotmetric.design.PathRef.Edges)?.names ?: emptyList())
        /** Along a path: spread over all of it, else [spacing] apart. */
        var spread by mutableStateOf(editing?.path == null || editing.spacing <= 0)
        var turn by mutableStateOf(editing?.turn ?: true)
        var reverse by mutableStateOf(editing?.reverse ?: false)
        var stagger by mutableStateOf(editing?.stagger ?: false)
        var byFeatures by mutableStateOf(editing?.features?.isNotEmpty() ?: false)
        var features by mutableStateOf(editing?.features ?: emptyList())
        init { if (editing != null) bodies = editing.bodies }
        override fun feature(): PatternFeature? {
            if (byFeatures && features.isEmpty()) return null
            val path = if (!alongPath) null
            else if (pathByEdges) pathEdges.takeIf { it.isNotEmpty() }?.let { com.rm.parrotmetric.design.PathRef.Edges(it) } ?: return null
            else pathSketch?.let { com.rm.parrotmetric.design.PathRef.Sketch(it) } ?: return null
            return PatternFeature(
                id, name, bodies, circular && !alongPath, axis, count.toInt(), if (alongPath && spread) 0.0 else spacing, degrees * PI / 180,
                if (alongPath) null else axis2, count2.toInt(), spacing2, join, if (circular && !alongPath) axisFeature else null,
                path, turn, if (byFeatures) features else emptyList(), reverse, !alongPath && axis2 != null && stagger,
            )
        }
        override fun missing() = when {
            byFeatures && features.isEmpty() -> "Tick the features to repeat"
            alongPath -> "Pick the path to follow"
            else -> super.missing()
        }
    }

    inner class CombineDraft(editing: CombineFeature?) : BodyDraft(editing) {
        private val name = editing?.name ?: nextName("Combine", design.features.count { it is CombineFeature })
        var operation by mutableStateOf(editing?.operation ?: Operation.Join)
        var keepTools by mutableStateOf(editing?.keepTools ?: false)
        init { if (editing != null) bodies = listOf(editing.target) + editing.tools }
        override fun feature(): Feature? =
            if (bodies.size < 2) null else CombineFeature(id, name, bodies[0], bodies.drop(1), operation, keepTools)
        override fun missing() = "${tap()} a face of the body to keep, then of each body to combine with it"
    }

    inner class SplitDraft(editing: SplitFeature?) : BodyDraft(editing) {
        var keep by mutableStateOf(editing?.keep ?: 0)
        private val name = editing?.name ?: nextName("Split", design.features.count { it is SplitFeature })
        var plane by mutableStateOf<PlaneRef>(editing?.plane ?: PlaneRef.Fixed(SketchPlane.Right))
        /** Split by another body, the second one picked, in place of a plane. */
        var byBody by mutableStateOf(editing?.tool != null)
        init { if (editing != null) bodies = listOfNotNull(editing.body, editing.tool) }
        override fun feature(): Feature? {
            val body = bodies.firstOrNull() ?: return null
            if (!byBody) return SplitFeature(id, name, body, plane, keep)
            val tool = bodies.getOrNull(1) ?: return null
            return SplitFeature(id, name, body, plane, keep, tool)
        }
        override fun missing() = if (byBody) "${tap()} the body to split, then the one to split it by" else "${tap()} a face of the body to split"
    }

    /** Lines up a face of a body with another face or a plane. */
    inner class AlignDraft(editing: com.rm.parrotmetric.design.AlignFeature?) : FeatureDraft() {
        val id = editing?.id ?: newId()
        private val name = editing?.name ?: nextName("Align", design.features.count { it is com.rm.parrotmetric.design.AlignFeature })
        var bodies by mutableStateOf(editing?.bodies ?: emptyList())
        var face by mutableStateOf(editing?.face)
        var target by mutableStateOf<PlaneRef?>(editing?.target)
        var planes by mutableStateOf<List<Pair<String, PlaneRef>>>(emptyList())
        var sameWay by mutableStateOf(editing?.sameWay ?: false)
        var centred by mutableStateOf(editing?.centred ?: false)
        var gap by mutableStateOf(editing?.gap ?: 0.0)
        override fun feature(): Feature? {
            val f = face ?: return null
            val t = target ?: return null
            return com.rm.parrotmetric.design.AlignFeature(id, name, bodies, f, t, sameWay, centred, gap)
        }
        override fun missing() = if (face == null) "${tap()} the flat face to move" else "${tap()} the face to line it up with, or pick a plane"
    }

    inner class ConvertDraft(editing: com.rm.parrotmetric.design.ConvertFeature?) : BodyDraft(editing) {
        private val name = editing?.name ?: nextName("To solid", design.features.count { it is com.rm.parrotmetric.design.ConvertFeature })
        init { if (editing != null) bodies = listOf(editing.body) }
        override fun feature(): Feature? = bodies.firstOrNull()?.let { com.rm.parrotmetric.design.ConvertFeature(id, name, it) }
        override fun missing() = "${tap()} the mesh to make solid"
    }

    /** A joint between components; see JointFeature. Angles here are in degrees. */
    inner class JointDraft(editing: com.rm.parrotmetric.design.JointFeature?) : FeatureDraft() {
        val id = editing?.id ?: newId()
        private val name = editing?.name ?: nextName("Joint", design.features.count { it is com.rm.parrotmetric.design.JointFeature })
        var kind by mutableStateOf(editing?.kind ?: com.rm.parrotmetric.design.JointKind.Turn)
        var moving by mutableStateOf(editing?.moving ?: components().first())
        var fixed by mutableStateOf(editing?.fixed)
        var edge by mutableStateOf(editing?.edge)
        var face by mutableStateOf(editing?.face)
        override val picks get() = listOf(::edge, ::face)
        var axis by mutableStateOf(editing?.axis ?: Axis3.Z)
        // A motion preview leaves the value and its expression alone.
        var studyPosition by mutableStateOf<Double?>(null)
        /** Degrees for a turn, mm for a slide. */
        var value by mutableStateOf(editing?.let { if (it.kind == com.rm.parrotmetric.design.JointKind.Slide) it.value else it.value * 180 / PI } ?: 0.0)
        var value2 by mutableStateOf(editing?.let { if (it.kind == com.rm.parrotmetric.design.JointKind.Ball) it.value2 * 180 / PI else it.value2 } ?: 0.0)
        var value3 by mutableStateOf(editing?.let { if (it.kind == com.rm.parrotmetric.design.JointKind.Ball || it.kind == com.rm.parrotmetric.design.JointKind.Slot) it.value3 * 180 / PI else it.value3 } ?: 0.0)
        var turnLimits by mutableStateOf(editing?.turnMin != null || editing?.turnMax != null)
        var turnMin by mutableStateOf(editing?.turnMin?.let { it * 180 / PI } ?: -90.0)
        var turnMax by mutableStateOf(editing?.turnMax?.let { it * 180 / PI } ?: 90.0)
        var slideLimits by mutableStateOf(editing?.slideMin != null || editing?.slideMax != null)
        var slideMin by mutableStateOf(editing?.slideMin ?: 0.0)
        var slideMax by mutableStateOf(editing?.slideMax ?: 50.0)
        /** The earlier Turn joint this one is geared to, and the ratio, or null to take it from the gears' teeth. */
        var linkedTo by mutableStateOf(editing?.linkedTo)
        var ratio by mutableStateOf(editing?.ratio)
        var camLift by mutableStateOf(editing?.camLift ?: 5.0)
        val turns get() = kind != com.rm.parrotmetric.design.JointKind.Rigid && kind != com.rm.parrotmetric.design.JointKind.Slide
        val slides get() = kind == com.rm.parrotmetric.design.JointKind.Slide || kind == com.rm.parrotmetric.design.JointKind.TurnSlide ||
            kind == com.rm.parrotmetric.design.JointKind.Planar || kind == com.rm.parrotmetric.design.JointKind.Slot

        /** Earlier Turn joints this one can be geared to: name and id. */
        fun leaders(): List<Pair<String, Int>> {
            val all = design.features
            val before = all.indexOfFirst { it.id == id }.let { if (it < 0) all else all.subList(0, it) }
            return before.filterIsInstance<com.rm.parrotmetric.design.JointFeature>()
                .filter { it.kind == com.rm.parrotmetric.design.JointKind.Turn && it.id !in design.suppressed }.map { it.name to it.id }
        }

        override fun feature(): Feature {
            val ball = kind == com.rm.parrotmetric.design.JointKind.Ball
            fun second(v: Double) = if (ball) v * PI / 180 else v
            return com.rm.parrotmetric.design.JointFeature(
                id, name, kind, moving, fixed, edge, face, null, axis,
                if (kind == com.rm.parrotmetric.design.JointKind.Slide) value else value * PI / 180, second(value2),
                if (kind == com.rm.parrotmetric.design.JointKind.Slot) value3 * PI / 180 else second(value3),
                if (turns && turnLimits) minOf(turnMin, turnMax) * PI / 180 else null,
                if (turns && turnLimits) maxOf(turnMin, turnMax) * PI / 180 else null,
                if (slides && slideLimits) minOf(slideMin, slideMax) else null,
                if (slides && slideLimits) maxOf(slideMin, slideMax) else null,
                linkedTo.takeIf { kind == com.rm.parrotmetric.design.JointKind.Turn || kind == com.rm.parrotmetric.design.JointKind.Slide }, ratio,
                camLift.takeIf { kind == com.rm.parrotmetric.design.JointKind.Slide && linkedTo != null },
            )
        }
        override fun missing() = "Pick the components"
    }

    /** Sketch areas raised from or sunk into a face. */
    inner class EmbossDraft(editing: com.rm.parrotmetric.design.EmbossFeature?) : AreaDraft(editing) {
        private val name = editing?.name ?: nextName("Emboss", design.features.count { it is com.rm.parrotmetric.design.EmbossFeature })
        var face by mutableStateOf(editing?.face)
        var depth by mutableStateOf(editing?.depth ?: 1.0)
        var sink by mutableStateOf(editing?.sink ?: false)
        init {
            if (editing != null) {
                sketchId = editing.sketchId
                regions = editing.regions
            }
        }
        override fun feature(): Feature? {
            val s = sketchId ?: return null
            val f = face ?: return null
            if (regions.isEmpty()) return null
            return com.rm.parrotmetric.design.EmbossFeature(id, name, s, regions, f, depth, sink)
        }
        override fun missing() = if (regions.isEmpty()) "${tap()} an area of a sketch" else "${tap()} the face to put it on"
    }

    /** A surface from sketch areas, or filling a loop of edges. */
    inner class PatchDraft(editing: com.rm.parrotmetric.design.PatchFeature?) : AreaDraft(editing) {
        private val name = editing?.name ?: nextName("Patch", design.features.count { it is com.rm.parrotmetric.design.PatchFeature })
        var byEdges by mutableStateOf(editing != null && editing.sketchId == null)
        var edges by mutableStateOf(editing?.edges ?: emptyList())
        init {
            if (editing != null) {
                sketchId = editing.sketchId
                regions = editing.regions
            }
        }
        override fun feature(): Feature? = if (byEdges) {
            if (edges.size < 2) null else com.rm.parrotmetric.design.PatchFeature(id, name, null, emptyList(), edges)
        } else {
            val s = sketchId
            if (s == null || regions.isEmpty()) null else com.rm.parrotmetric.design.PatchFeature(id, name, s, regions, emptyList())
        }
        override fun missing() = if (byEdges) "${tap()} the edges round the gap" else "${tap()} an area of a sketch"
    }

    inner class StitchDraft(editing: com.rm.parrotmetric.design.StitchFeature?) : BodyDraft(editing) {
        private val name = editing?.name ?: nextName("Stitch", design.features.count { it is com.rm.parrotmetric.design.StitchFeature })
        init { if (editing != null) bodies = editing.bodies }
        override fun feature(): Feature? = if (bodies.size < 2) null else com.rm.parrotmetric.design.StitchFeature(id, name, bodies)
        override fun missing() = "${tap()} the surfaces to stitch"
    }

    inner class ThickenDraft(editing: com.rm.parrotmetric.design.ThickenFeature?) : BodyDraft(editing) {
        private val name = editing?.name ?: nextName("Thicken", design.features.count { it is com.rm.parrotmetric.design.ThickenFeature })
        var thickness by mutableStateOf(editing?.thickness ?: 2.0)
        var both by mutableStateOf(editing?.both ?: false)
        init { if (editing != null) bodies = listOf(editing.body) }
        override fun feature(): Feature? = bodies.firstOrNull()?.let { com.rm.parrotmetric.design.ThickenFeature(id, name, it, thickness, both) }
        override fun missing() = "${tap()} the surface"
    }

    /** A rib or web from a sketch's open lines. */
    inner class RibDraft(editing: com.rm.parrotmetric.design.RibFeature?, web: Boolean) : FeatureDraft() {
        val id = editing?.id ?: newId()
        private val name = editing?.name ?: nextName(if (web) "Web" else "Rib", design.features.count { it is com.rm.parrotmetric.design.RibFeature && it.web == web })
        var sketchId by mutableStateOf(editing?.sketchId ?: lineSketches().lastOrNull()?.second)
        var thickness by mutableStateOf(editing?.thickness ?: 2.0)
        var flip by mutableStateOf(editing?.flip ?: false)
        var web by mutableStateOf(web)
        override fun feature(): Feature? = sketchId?.let { com.rm.parrotmetric.design.RibFeature(id, name, it, thickness, flip, web) }
        override fun missing() = "Draw an open line in a sketch first"
    }

    /** Reduce, remesh or smooth a body's triangles. */
    inner class MeshEditDraft(editing: com.rm.parrotmetric.design.MeshEditFeature?, kind: com.rm.parrotmetric.design.MeshEdit) : BodyDraft(editing) {
        private val name = editing?.name ?: nextName(kind.name, design.features.count { it is com.rm.parrotmetric.design.MeshEditFeature && it.kind == kind })
        var kind by mutableStateOf(kind)
        var size by mutableStateOf(editing?.size ?: defaultSize(kind))
        var steps by mutableStateOf((editing?.steps ?: 2).toDouble())
        init { if (editing != null) bodies = listOf(editing.body) }

        fun defaultSize(k: com.rm.parrotmetric.design.MeshEdit) = when (k) {
            com.rm.parrotmetric.design.MeshEdit.Reduce -> 0.05
            com.rm.parrotmetric.design.MeshEdit.Remesh -> 1.0
            com.rm.parrotmetric.design.MeshEdit.Smooth -> 30.0
            com.rm.parrotmetric.design.MeshEdit.Hollow -> 2.0
        }

        override fun feature(): Feature? = bodies.firstOrNull()?.let {
            com.rm.parrotmetric.design.MeshEditFeature(id, name, it, kind, size, steps.toInt())
        }
        override fun missing() = "${tap()} the body"
    }

    inner class EraseDraft(editing: com.rm.parrotmetric.design.MeshEraseFeature?) : BodyDraft(editing) {
        private val name = editing?.name ?: nextName("Erase", design.features.count { it is com.rm.parrotmetric.design.MeshEraseFeature })
        /** x, y, z and radius of each spot. */
        var spots by mutableStateOf(editing?.spots ?: emptyList())
        /** The size of the next spot. */
        var radius by mutableStateOf(editing?.spots?.getOrNull(3) ?: 5.0)
        init { if (editing != null) bodies = listOf(editing.body) }
        override fun feature(): Feature? = bodies.firstOrNull()?.takeIf { spots.size >= 4 }?.let {
            com.rm.parrotmetric.design.MeshEraseFeature(id, name, it, spots)
        }
        override fun missing() = "${tap()} the mesh where to erase"
    }

    inner class SeparateDraft(editing: com.rm.parrotmetric.design.SeparateFeature?) : BodyDraft(editing) {
        private val name = editing?.name ?: nextName("Separate", design.features.count { it is com.rm.parrotmetric.design.SeparateFeature })
        init { if (editing != null) bodies = listOf(editing.body) }
        override fun feature(): Feature? = bodies.firstOrNull()?.let { com.rm.parrotmetric.design.SeparateFeature(id, name, it) }
        override fun missing() = "${tap()} the body"
    }

    /** Move, or with [scaling] just Scale. */
    inner class MoveDraft(editing: MoveFeature?, val scaling: Boolean = false) : BodyDraft(editing) {
        private val name = editing?.name ?: nextName(if (scaling) "Scale" else "Move", design.features.count { it is MoveFeature })
        var dx by mutableStateOf(editing?.dx ?: 0.0)
        var dy by mutableStateOf(editing?.dy ?: 0.0)
        var dz by mutableStateOf(editing?.dz ?: 0.0)
        var axis by mutableStateOf(editing?.axis ?: Axis3.Z)
        var degrees by mutableStateOf((editing?.angle ?: 0.0) * 180 / PI)
        var copy by mutableStateOf(editing?.copy ?: false)
        var sx by mutableStateOf(editing?.sx ?: 1.0)
        var sy by mutableStateOf(editing?.sy ?: 1.0)
        var sz by mutableStateOf(editing?.sz ?: 1.0)
        /** The same scale every way, or one for each. */
        var evenly by mutableStateOf(editing == null || (editing.sx == editing.sy && editing.sy == editing.sz))
        init { if (editing != null) bodies = editing.bodies }
        override fun feature() =
            if (evenly) MoveFeature(id, name, bodies, dx, dy, dz, axis, degrees * PI / 180, copy, sx, sx, sx)
            else MoveFeature(id, name, bodies, dx, dy, dz, axis, degrees * PI / 180, copy, sx, sy, sz)
    }

    inner class PlaneDraft(editing: PlaneFeature?, val kind: PlaneFeature.Kind) : FeatureDraft() {
        val id = editing?.id ?: newId()
        private val name = editing?.name ?: nextName("Plane", design.features.count { it is PlaneFeature })
        var planes: List<Pair<String, PlaneRef>> = emptyList()
        var base by mutableStateOf<PlaneRef>(editing?.base ?: PlaneRef.Fixed(SketchPlane.Top))
        var other by mutableStateOf<PlaneRef?>(editing?.other)
        var offset by mutableStateOf(editing?.offset ?: 10.0)
        var degrees by mutableStateOf((editing?.angle ?: (if (kind == PlaneFeature.Kind.Tangent) 0.0 else PI / 4)) * 180 / PI)
        var turnRoundY by mutableStateOf(editing?.turnRoundY ?: false)
        var points by mutableStateOf(editing?.points ?: emptyList())
        var edges by mutableStateOf(editing?.edges ?: emptyList())
        var face by mutableStateOf(editing?.face)
        override val picks get() = listOf(::points, ::edges, ::face)
        /** How far along the edge, percent. */
        var alongPercent by mutableStateOf((editing?.along ?: 0.5) * 100)
        override fun feature(): Feature? {
            when (kind) {
                PlaneFeature.Kind.Midway -> if (other == null) return null
                PlaneFeature.Kind.ThreePoints -> if (points.size < 3) return null
                PlaneFeature.Kind.TwoEdges -> if (edges.size < 2) return null
                PlaneFeature.Kind.Tangent -> if (face == null) return null
                PlaneFeature.Kind.AlongEdge -> if (edges.isEmpty()) return null
                else -> {}
            }
            return PlaneFeature(id, name, kind, base, offset, degrees * PI / 180, turnRoundY, other, points, edges, face, alongPercent / 100)
        }
        override fun missing() = when (kind) {
            PlaneFeature.Kind.ThreePoints -> "${tap()} three corners or round edges"
            PlaneFeature.Kind.TwoEdges -> "${tap()} two straight edges"
            PlaneFeature.Kind.Tangent -> "${tap()} a cylinder's face"
            PlaneFeature.Kind.AlongEdge -> "${tap()} an edge"
            else -> "Pick the second plane"
        }
    }

    inner class PrimitiveDraft(editing: com.rm.parrotmetric.design.PrimitiveFeature?, kind: com.rm.parrotmetric.design.PrimitiveKind) : FeatureDraft() {
        val id = editing?.id ?: newId()
        val kind = editing?.kind ?: kind
        private val name = editing?.name ?: nextName(this.kind.name, design.features.count { it is com.rm.parrotmetric.design.PrimitiveFeature && it.kind == this.kind })
        var planes: List<Pair<String, PlaneRef>> = emptyList()
        var plane by mutableStateOf<PlaneRef>(editing?.plane ?: PlaneRef.Fixed(SketchPlane.Top))
        var u by mutableStateOf(editing?.u ?: 0.0)
        var v by mutableStateOf(editing?.v ?: 0.0)
        var a by mutableStateOf(editing?.a ?: when (this.kind) {
            com.rm.parrotmetric.design.PrimitiveKind.Torus -> 40.0
            else -> 20.0
        })
        var b by mutableStateOf(editing?.b ?: when (this.kind) {
            com.rm.parrotmetric.design.PrimitiveKind.Torus -> 8.0
            com.rm.parrotmetric.design.PrimitiveKind.Cone -> 0.0
            else -> 20.0
        })
        var c by mutableStateOf(editing?.c ?: 20.0)
        var operation by mutableStateOf(editing?.operation ?: Operation.NewBody)
        var flip by mutableStateOf(editing?.flip ?: false)

        init { only = editing?.only ?: emptyList() }
        override fun feature() = com.rm.parrotmetric.design.PrimitiveFeature(id, name, kind, plane, u, v, a, b, c, operation, flip, only)
        override fun missing() = ""
    }

    inner class ImportDraft(editing: ImportFeature?, val label: String, val data: ByteArray, val format: Int) : FeatureDraft() {
        val id = editing?.id ?: newId()
        var position by mutableStateOf(editing?.position ?: if (format == 0 || format == 3) com.rm.parrotmetric.design.ImportPosition.Top else com.rm.parrotmetric.design.ImportPosition.File)
        var scale by mutableStateOf(editing?.scale ?: 1.0)
        var up by mutableStateOf(editing?.up ?: Axis3.Z)
        val unitless get() = format == 0 || format == 3
        override fun feature() = ImportFeature(id, label, data, format, position, scale, up)
        override fun missing() = ""
    }

    /** A picture on a plane. */
    inner class CanvasDraft(editing: com.rm.parrotmetric.design.CanvasFeature?, val image: ByteArray) : FeatureDraft() {
        val id = editing?.id ?: newId()
        var label = editing?.name ?: "Canvas"
        var aspect = editing?.aspect ?: 1.0
        var planes: List<Pair<String, PlaneRef>> = emptyList()
        var plane by mutableStateOf<PlaneRef>(editing?.plane ?: PlaneRef.Fixed(SketchPlane.Front))
        var width by mutableStateOf(editing?.width ?: 100.0)
        var u by mutableStateOf(editing?.u ?: 0.0)
        var v by mutableStateOf(editing?.v ?: 0.0)
        var degrees by mutableStateOf((editing?.angle ?: 0.0) * 180 / PI)
        var opacityPercent by mutableStateOf((editing?.opacity ?: 0.5) * 100)
        override fun feature() = com.rm.parrotmetric.design.CanvasFeature(
            id, label, plane, image, aspect, width, u, v, degrees * PI / 180, (opacityPercent / 100).coerceIn(0.05, 1.0),
        )
        override fun missing() = ""
    }

    inner class PointDraft(editing: PointFeature?) : FeatureDraft() {
        val id = editing?.id ?: newId()
        private val name = editing?.name ?: nextName("Point", design.features.count { it is PointFeature })
        var x by mutableStateOf(editing?.x ?: 0.0)
        var y by mutableStateOf(editing?.y ?: 0.0)
        var z by mutableStateOf(editing?.z ?: 0.0)
        var kind by mutableStateOf(editing?.kind ?: PointFeature.Kind.Fixed)
        var ref by mutableStateOf(editing?.ref)
        var planes by mutableStateOf(editing?.planes ?: emptyList())
        override val picks get() = listOf(::ref, ::planes)
        override fun feature(): Feature? = when (kind) {
            PointFeature.Kind.Fixed -> PointFeature(id, name, x, y, z)
            PointFeature.Kind.At -> ref?.let { PointFeature(id, name, x, y, z, kind, it) }
            PointFeature.Kind.ThreePlanes -> if (planes.size < 3) null else PointFeature(id, name, x, y, z, kind, null, planes)
        }
        override fun missing() = if (kind == PointFeature.Kind.At) "${tap()} a corner or round edge" else "${tap()} three flat faces or planes"
    }

    inner class AxisDraft(editing: AxisFeature?) : FeatureDraft() {
        val id = editing?.id ?: newId()
        private val name = editing?.name ?: nextName("Axis", design.features.count { it is AxisFeature })
        var x by mutableStateOf(editing?.x ?: 0.0)
        var y by mutableStateOf(editing?.y ?: 0.0)
        var z by mutableStateOf(editing?.z ?: 0.0)
        var along by mutableStateOf(editing?.along ?: Axis3.Z)
        var kind by mutableStateOf(editing?.kind ?: AxisFeature.Kind.Fixed)
        var edge by mutableStateOf(editing?.edge)
        var face by mutableStateOf(editing?.face)
        var points by mutableStateOf(editing?.points ?: emptyList())
        override val picks get() = listOf(::edge, ::face, ::points)
        override fun feature(): Feature? = when (kind) {
            AxisFeature.Kind.Fixed -> AxisFeature(id, name, x, y, z, along)
            AxisFeature.Kind.Edge -> edge?.let { AxisFeature(id, name, x, y, z, along, kind, it) }
            AxisFeature.Kind.Round -> if (face == null && edge == null) null else AxisFeature(id, name, x, y, z, along, kind, edge, face)
            AxisFeature.Kind.TwoPoints -> if (points.size < 2) null else AxisFeature(id, name, x, y, z, along, kind, points = points)
        }
        override fun missing() = when (kind) {
            AxisFeature.Kind.Edge -> "${tap()} a straight edge"
            AxisFeature.Kind.Round -> "${tap()} a cylinder's face or a round edge"
            else -> "${tap()} two corners or round edges"
        }
    }

    inner class EdgeDraft(editing: Feature?, val chamfer: Boolean) : FeatureDraft() {
        val id = editing?.id ?: newId()
        private val name = when (editing) {
            null -> if (chamfer) "Chamfer ${design.features.count { it is ChamferFeature } + 1}" else "Fillet ${design.features.count { it is FilletFeature } + 1}"
            else -> editing.name
        }
        var edges by mutableStateOf<List<String>>(emptyList())
        override val picks get() = listOf(::edges)
        var size by mutableStateOf(if (chamfer) 1.0 else 2.0)
        var kind by mutableStateOf(ChamferKind.Equal)
        var filletKind by mutableStateOf(com.rm.parrotmetric.design.FilletKind.Constant)
        /** The second distance in mm (a fillet's end radius), or the angle in degrees. */
        var second by mutableStateOf(1.0)
        var flip by mutableStateOf(false)

        init {
            when (editing) {
                is FilletFeature -> { edges = editing.edges; size = editing.radius; filletKind = editing.kind; second = editing.second }
                is ChamferFeature -> {
                    edges = editing.edges; size = editing.distance; kind = editing.kind; flip = editing.flip
                    second = if (editing.kind == ChamferKind.DistanceAngle) editing.second * 180 / PI else editing.second
                }
                else -> {}
            }
        }

        override fun feature(): Feature? {
            if (edges.isEmpty()) return null
            if (!chamfer) return FilletFeature(id, name, edges, size, filletKind, if (filletKind == com.rm.parrotmetric.design.FilletKind.Variable) second else 0.0)
            return when (kind) {
                ChamferKind.Equal -> ChamferFeature(id, name, edges, size)
                ChamferKind.TwoDistances -> ChamferFeature(id, name, edges, size, kind, second, flip)
                ChamferKind.DistanceAngle -> ChamferFeature(id, name, edges, size, kind, second * PI / 180, flip)
            }
        }

        override fun missing() = "${tap()} the edges to ${if (chamfer) "bevel" else "round"}"
    }
}
