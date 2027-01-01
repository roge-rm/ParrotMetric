package com.rm.parrotmetric.ui

import androidx.compose.ui.graphics.vector.ImageVector
import com.rm.parrotmetric.design.PlaneFeature
import com.rm.parrotmetric.design.PrimitiveKind
import com.rm.parrotmetric.sketch.SketchPlane
import com.rm.parrotmetric.ui.design.DesignEditor

/** What a tool needs to run: the screen's state, the design, the platform's actions and a way to open a sheet. */
class ToolContext(val state: ModelState, val design: DesignEditor, val actions: ModelActions, val openSheet: (String) -> Unit) {
    /** One flat face or one plane picked, and nothing else: something to sketch on. */
    val oneFace get() = (state.selectedFaces == 1 && state.selectedPlanes == 0 || state.selectedPlanes == 1 && state.selectedFaces == 0) &&
        state.selectedEdges == 0 && design.flatPick
}

/**
 * A tool on the model screen, for the tool sheets and bars, the right-click
 * menu, keyboard shortcuts and tool search. [solid] and [mesh] say which
 * Modify list it's in; [key] is its keyboard shortcut; [suggest] is when the
 * right-click menu offers it for what's selected.
 */
class ToolDef(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val group: ToolGroup,
    val key: String? = null,
    val solid: Boolean = true,
    val mesh: Boolean = false,
    val enabled: (ToolContext) -> Boolean = { true },
    val suggest: (ModelState) -> Boolean = { false },
    /** Tools that belong together: next to each other on the toolbar, and under this heading in its menu. */
    val cluster: String? = null,
    val aliases: String = "",
    val run: (ToolContext) -> Unit,
)

object Tools {
    private fun edges(s: ModelState) = s.selectedEdges > 0
    private fun faces(s: ModelState) = s.selectedFaces > 0
    private fun areas(s: ModelState) = s.selectedAreas > 0

    val all: List<ToolDef> = listOf(
        ToolDef("sketch.top", "Top", Icons.plane, ToolGroup.Sketch, cluster = "Sketch on a plane") { it.actions.startSketch(SketchPlane.Top) },
        ToolDef("sketch.front", "Front", Icons.plane, ToolGroup.Sketch, cluster = "Sketch on a plane") { it.actions.startSketch(SketchPlane.Front) },
        ToolDef("sketch.right", "Right", Icons.plane, ToolGroup.Sketch, cluster = "Sketch on a plane") { it.actions.startSketch(SketchPlane.Right) },
        ToolDef(
            "sketch.selected", "Sketch", Icons.sketch, ToolGroup.Sketch, key = "N",
            suggest = { s -> s.selectedFaces == 1 && s.selectedEdges == 0 || s.selectedPlanes == 1 },
        ) { if (it.oneFace) it.actions.startSketch(null) else it.design.sketchMenu = true },

        ToolDef("extrude", "Extrude", Icons.extrude, ToolGroup.Create, cluster = "From a sketch", key = "E", suggest = ::areas) { it.design.startExtrude() },
        ToolDef("revolve", "Revolve", Icons.revolve, ToolGroup.Create, cluster = "From a sketch", key = "Shift+E", suggest = ::areas) { it.design.startRevolve() },
        ToolDef("open", "Import", Icons.open, ToolGroup.Create, cluster = "Bring in") { it.actions.importFile() },
        ToolDef("insert", "Insert a design", Icons.insertDesign, ToolGroup.Create, cluster = "Bring in") { it.openSheet("insert") },
        ToolDef("sweep", "Sweep", Icons.sweep, ToolGroup.Create, cluster = "Sweep and loft", suggest = { it.selectedAreas > 0 }) { it.design.startSweep() },
        ToolDef("loft", "Loft", Icons.loft, ToolGroup.Create, cluster = "Sweep and loft") { it.design.startLoft() },
        ToolDef("frame", "Frame member", Icons.frame, ToolGroup.Create, cluster = "Sweep and loft", aliases = "beam channel angle bar extrusion") { it.design.startPipe(frame = true) },
        ToolDef("pipe", "Pipe", Icons.pipe, ToolGroup.Create, cluster = "Sweep and loft") { it.design.startPipe() },
        ToolDef("coil", "Coil", Icons.coil, ToolGroup.Create, cluster = "Sweep and loft") { it.design.startCoil() },
        ToolDef("patch", "Patch", Icons.patch, ToolGroup.Create, cluster = "Surfaces") { it.design.startPatch() },
        ToolDef("stitch", "Stitch", Icons.patch, ToolGroup.Create, cluster = "Surfaces") { it.design.startStitch() },
        ToolDef("thicken", "Thicken", Icons.patch, ToolGroup.Create, cluster = "Surfaces") { it.design.startThicken() },
        ToolDef("offsetsurface", "Offset surface", Icons.patch, ToolGroup.Create, cluster = "Surfaces", suggest = ::faces) { it.design.startOffsetSurface() },
        // The picked body, or with none picked a ball.
        ToolDef("sculpt", "Sculpt", Icons.sculpt, ToolGroup.Create, key = "K", cluster = "Sculpt", suggest = { it.selectedFaces == 1 && it.selectedEdges == 0 }) {
            it.actions.startSculpt(if (it.state.selectedFaces > 0) -1 else 0)
        },
        ToolDef("sculpt.ball", "Sculpt a ball", Icons.sphere, ToolGroup.Create, cluster = "Sculpt") { it.actions.startSculpt(0) },
        ToolDef("sculpt.block", "Sculpt a block", Icons.box, ToolGroup.Create, cluster = "Sculpt") { it.actions.startSculpt(1) },
        ToolDef("sheetMetal", "Sheet metal", Icons.box, ToolGroup.Create, cluster = "Shapes", aliases = "flange fold unfold flat pattern bend tab slot") { it.design.startSheetMetal() },
        ToolDef("box", "Box", Icons.box, ToolGroup.Create, cluster = "Shapes") { it.design.startPrimitive(PrimitiveKind.Box) },
        ToolDef("cylinder", "Cylinder", Icons.cylinder, ToolGroup.Create, cluster = "Shapes") { it.design.startPrimitive(PrimitiveKind.Cylinder) },
        ToolDef("sphere", "Sphere", Icons.sphere, ToolGroup.Create, cluster = "Shapes") { it.design.startPrimitive(PrimitiveKind.Sphere) },
        ToolDef("torus", "Torus", Icons.torus, ToolGroup.Create, cluster = "Shapes") { it.design.startPrimitive(PrimitiveKind.Torus) },
        ToolDef("cone", "Cone", Icons.cone, ToolGroup.Create, cluster = "Shapes") { it.design.startPrimitive(PrimitiveKind.Cone) },
        ToolDef("gear", "Gear", Icons.gear, ToolGroup.Create, cluster = "Shapes") { it.design.startGear() },

        ToolDef("fillet", "Fillet", Icons.fillet, ToolGroup.Modify, cluster = "Edges", key = "F", suggest = ::edges) { it.design.startFillet() },
        ToolDef("chamfer", "Chamfer", Icons.chamfer, ToolGroup.Modify, cluster = "Edges", key = "Shift+F", suggest = ::edges) { it.design.startChamfer() },
        ToolDef("shell", "Shell", Icons.shell, ToolGroup.Modify, key = "W", suggest = ::faces, cluster = "Faces") { it.design.startShell() },
        ToolDef("presspull", "Press pull", Icons.pressPull, ToolGroup.Modify, cluster = "Faces", key = "Q", suggest = ::faces) { it.design.startPressPull() },
        ToolDef("deleteface", "Delete face", Icons.deleteFace, ToolGroup.Modify, suggest = ::faces, cluster = "Faces") { it.design.startDeleteFace() },
        ToolDef("replaceface", "Replace face", Icons.pressPull, ToolGroup.Modify, suggest = ::faces, cluster = "Faces") { it.design.startReplaceFace() },
        ToolDef("rib", "Rib", Icons.rib, ToolGroup.Modify, cluster = "Ribs and emboss") { it.design.startRib(web = false) },
        ToolDef("web", "Web", Icons.rib, ToolGroup.Modify, cluster = "Ribs and emboss") { it.design.startRib(web = true) },
        ToolDef("emboss", "Emboss", Icons.emboss, ToolGroup.Modify, cluster = "Ribs and emboss", suggest = { it.selectedAreas > 0 && it.selectedFaces > 0 }) { it.design.startEmboss() },
        ToolDef("hole", "Hole", Icons.hole, ToolGroup.Modify, key = "H", mesh = true, cluster = "Holes and threads") { it.design.startHole() },
        ToolDef("thread", "Thread", Icons.thread, ToolGroup.Modify, cluster = "Holes and threads") { it.design.startThread() },
        ToolDef("fastener", "Fastener", Icons.fastener, ToolGroup.Modify, cluster = "Holes and threads") { it.design.startFastener() },
        ToolDef("lip", "Lip", Icons.lip, ToolGroup.Modify, suggest = ::faces, cluster = "Lids") { it.design.startLip() },
        ToolDef("boss", "Mounting post", Icons.hole, ToolGroup.Modify, cluster = "Holes and threads", aliases = "boss PCB standoff insert screw") { it.design.startBoss() },
        ToolDef("snapfit", "Snap fit", Icons.snapFit, ToolGroup.Modify, cluster = "Lids") { it.design.startSnapFit() },
        ToolDef("draft", "Draft", Icons.draft, ToolGroup.Modify, key = "Shift+D", suggest = ::faces, cluster = "Faces") { it.design.startDraft() },
        ToolDef("planecut", "Plane cut", Icons.cut, ToolGroup.Modify, solid = false, mesh = true, cluster = "Combine and split") { it.design.startPlaneCut() },
        ToolDef("reduce", "Reduce", Icons.meshEdit, ToolGroup.Modify, solid = false, mesh = true, cluster = "Triangles") {
            it.design.startMeshEdit(com.rm.parrotmetric.design.MeshEdit.Reduce)
        },
        ToolDef("remesh", "Remesh", Icons.meshEdit, ToolGroup.Modify, solid = false, mesh = true, cluster = "Triangles") {
            it.design.startMeshEdit(com.rm.parrotmetric.design.MeshEdit.Remesh)
        },
        ToolDef("smooth", "Smooth", Icons.meshEdit, ToolGroup.Modify, solid = false, mesh = true, cluster = "Triangles") {
            it.design.startMeshEdit(com.rm.parrotmetric.design.MeshEdit.Smooth)
        },
        ToolDef("hollow", "Hollow", Icons.hollow, ToolGroup.Modify, solid = false, mesh = true, cluster = "Mesh") {
            it.design.startMeshEdit(com.rm.parrotmetric.design.MeshEdit.Hollow)
        },
        ToolDef("erase", "Erase and fill", Icons.erase, ToolGroup.Modify, solid = false, mesh = true, cluster = "Mesh") { it.design.startErase() },
        ToolDef("separate", "Separate", Icons.separate, ToolGroup.Modify, mesh = true, cluster = "Mesh") { it.design.startSeparate() },
        ToolDef("tosolid", "To solid", Icons.convert, ToolGroup.Modify, cluster = "Mesh", solid = false, mesh = true) { it.design.startConvert() },
        ToolDef("mirror", "Mirror", Icons.mirror, ToolGroup.Modify, key = "Shift+M", mesh = true, cluster = "Mirror and pattern") { it.design.startMirror() },
        ToolDef("pattern", "Pattern", Icons.pattern, ToolGroup.Modify, key = "P", mesh = true, cluster = "Mirror and pattern") { it.design.startPattern() },
        ToolDef("joint", "Joint", Icons.joint, ToolGroup.Modify, cluster = "Move and join", mesh = true, aliases = "motion study animation gear cam") { it.design.startJoint() },
        ToolDef("combine", "Combine", Icons.combine, ToolGroup.Modify, cluster = "Combine and split", key = "J", mesh = true) { it.design.startCombine() },
        ToolDef("split", "Split", Icons.cut, ToolGroup.Modify, key = "X", mesh = true, cluster = "Combine and split") { it.design.startSplit() },
        ToolDef("move", "Move", Icons.move, ToolGroup.Modify, cluster = "Move and join", key = "M", mesh = true, suggest = ::faces) { it.design.startMove() },
        ToolDef("scale", "Scale", Icons.scale, ToolGroup.Modify, mesh = true, cluster = "Move and join") { it.design.startScale() },
        ToolDef("align", "Align", Icons.align, ToolGroup.Modify, mesh = true, cluster = "Move and join", suggest = { it.selectedFaces == 2 }) { it.design.startAlign() },

        ToolDef("plane.offset", "Offset plane", Icons.plane, ToolGroup.Construct, cluster = "Planes") { it.design.startPlane(PlaneFeature.Kind.Offset) },
        ToolDef("plane.angle", "Angled plane", Icons.plane, ToolGroup.Construct, cluster = "Planes") { it.design.startPlane(PlaneFeature.Kind.Angle) },
        ToolDef("plane.mid", "Midplane", Icons.plane, ToolGroup.Construct, cluster = "Planes") { it.design.startPlane(PlaneFeature.Kind.Midway) },
        ToolDef("plane.points", "Plane through three points", Icons.plane, ToolGroup.Construct, cluster = "Planes", suggest = { it.selectedCorners >= 3 }) {
            it.design.startPlane(PlaneFeature.Kind.ThreePoints)
        },
        ToolDef("plane.edges", "Plane through two edges", Icons.plane, ToolGroup.Construct, cluster = "Planes", suggest = { it.selectedEdges == 2 }) {
            it.design.startPlane(PlaneFeature.Kind.TwoEdges)
        },
        ToolDef("plane.tangent", "Tangent plane", Icons.plane, ToolGroup.Construct, cluster = "Planes") { it.design.startPlane(PlaneFeature.Kind.Tangent) },
        ToolDef("plane.along", "Plane along an edge", Icons.plane, ToolGroup.Construct, cluster = "Planes") { it.design.startPlane(PlaneFeature.Kind.AlongEdge) },
        ToolDef("axis", "Axis", Icons.axis, ToolGroup.Construct, cluster = "Reference") { it.design.startAxis() },
        ToolDef("point", "Point", Icons.pointTool, ToolGroup.Construct, cluster = "Reference") { it.design.startPoint() },
        ToolDef("canvas", "Canvas", Icons.canvas, ToolGroup.Construct, cluster = "Reference") { it.actions.insertCanvas() },

        ToolDef("measure", "Measure", Icons.measure, ToolGroup.Inspect, cluster = "Measure", key = "I", suggest = { faces(it) || edges(it) }) {
            it.design.startMeasuring(); it.openSheet("measure")
        },
        ToolDef("section", "Section", Icons.section, ToolGroup.Inspect, cluster = "Measure", key = "Shift+I") { it.design.startSection(); it.openSheet("section") },
        ToolDef("presentation", "Presentation", Icons.canvas, ToolGroup.Inspect, cluster = "Documents", aliases = "lighting render picture PNG") {
            it.actions.clearSelection()
            it.openSheet("presentation")
        },
        ToolDef("printcheck", "Print check", Icons.printCheck, ToolGroup.Inspect, cluster = "Checks") {
            it.design.printCheck = 1; it.design.updatePrintCheck(); it.openSheet("printcheck")
        },
        ToolDef("surfacecheck", "Surface check", Icons.zebra, ToolGroup.Inspect, cluster = "Checks") {
            it.design.printCheck = 3; it.design.updatePrintCheck(); it.openSheet("surfacecheck")
        },
        ToolDef("clearance", "Clearance", Icons.clearance, ToolGroup.Inspect, cluster = "Measure", aliases = "minimum gap spacing") { it.openSheet("clearance") },
        ToolDef("interference", "Interference", Icons.interference, ToolGroup.Inspect, cluster = "Measure") { it.openSheet("interference") },
        ToolDef("parameters", "Parameters", Icons.parameters, ToolGroup.Inspect, cluster = "Documents") { it.openSheet("parameters") },
        ToolDef("partslist", "Bill of materials", Icons.partsList, ToolGroup.Inspect, cluster = "Documents") { it.openSheet("partslist") },
        ToolDef("drawing", "Drawing", Icons.drawing, ToolGroup.Inspect, cluster = "Documents", key = "Shift+W") { it.actions.showScreen(AppScreen.Drawing) },
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }

    /** Sketching on each construction plane the design has, next to Top, Front and Right. */
    fun planes(design: DesignEditor): List<ToolDef> = design.planes().map { (id, name) ->
        ToolDef("sketch.plane.$id", name, Icons.plane, ToolGroup.Sketch, cluster = "Sketch on a plane") { it.actions.startSketchOnPlane(id) }
    }

    /** A group's tools; for Modify, those for solids or for meshes. */
    fun inGroup(group: ToolGroup, mesh: Boolean = false) =
        all.filter { it.group == group && (group != ToolGroup.Modify || (if (mesh) it.mesh else it.solid)) }

    /** Runs a tool, remembering it for Repeat. */
    fun run(tool: ToolDef, context: ToolContext) {
        if (!tool.enabled(context)) return
        context.design.lastTool = tool.id
        // An open panel is kept first, or asked about.
        context.design.leavePanel { tool.run(context) }
    }
}
