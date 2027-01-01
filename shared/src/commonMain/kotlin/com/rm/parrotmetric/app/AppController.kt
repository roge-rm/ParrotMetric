package com.rm.parrotmetric.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rm.parrotmetric.design.PlaneRef
import com.rm.parrotmetric.design.SketchFeature
import com.rm.parrotmetric.sketch.ProfileCurve
import com.rm.parrotmetric.sketch.Sketch
import com.rm.parrotmetric.sketch.SketchPlane
import com.rm.parrotmetric.io.DesignFile
import com.rm.parrotmetric.ui.AppScreen
import com.rm.parrotmetric.ui.DisplayDetail
import com.rm.parrotmetric.ui.LayoutMode
import com.rm.parrotmetric.ui.MouseStyle
import com.rm.parrotmetric.ui.Manual
import com.rm.parrotmetric.ui.ModelActions
import com.rm.parrotmetric.ui.ModelState
import com.rm.parrotmetric.ui.ToolbarLayout
import com.rm.parrotmetric.ui.design.DesignEditor
import com.rm.parrotmetric.ui.design.ExportRequest
import com.rm.parrotmetric.ui.sketch.CameraState
import com.rm.parrotmetric.ui.sketch.SketchEditor
import com.rm.parrotmetric.ui.sketch.SketchTool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** File name endings Import offers: the mesh and solid formats. */
val importTypes: List<String> = FileFormat.entries.flatMap { it.extensions }

/** A file the user picked to write to. */
interface FileSink {
    val name: String
    /** Writes the whole file, replacing what was there. False if it couldn't. */
    suspend fun write(bytes: ByteArray): Boolean
}

/** What each platform does with files: its pickers, and where the design is kept between sessions. */
interface PlatformFiles {
    /** Asks for a file to open and calls back with its name and contents (null if unreadable), on the main thread. */
    fun open(then: (name: String, bytes: ByteArray?) -> Unit)
    /** As [open], but the picker offers only files ending in one of [types] (such as "pmet"), where it can. */
    fun open(types: List<String>, then: (name: String, bytes: ByteArray?) -> Unit) = open(then)
    /** The file the last [open] picked, for writing changes back to it; null if the platform can't. */
    val lastOpened: FileSink? get() = null
    /** Asks where to save, suggesting a name, and calls back on the main thread if one was picked. */
    fun create(suggested: String, then: (FileSink) -> Unit)
    fun readAutosave(): String?
    suspend fun writeAutosave(text: String)
    /** The app's settings as "key=value" lines, or null if none are saved yet. */
    fun readSettings(): String?
    /** Today here, as year-month-day; null to go by UTC. */
    fun today(): String? = null
    suspend fun writeSettings(text: String)

    /** Asks for a projects folder; calls back on the main thread with a token for it, or null. Null here means there's no such thing. */
    fun chooseFolder(then: (token: String?) -> Unit) = then(null)
    /** Can a projects folder be chosen here at all. */
    val hasFolders: Boolean get() = false
    /** The folder a token from [chooseFolder] names, or null if it can't be reached any more. */
    fun folder(token: String): ProjectFolder? = null
    /** Apps an exported part can be handed to, such as slicers, by what their button says; empty if none. */
    val handOffs: List<String> get() = emptyList()
    /** Hands a 3MF called [name] to the app [to], one of [handOffs]. Why it couldn't, or null. Main thread. */
    suspend fun handOff(to: String, name: String, bytes: ByteArray): String? = "That isn't possible here"

    /** HTTP, for a projects folder on a WebDAV server, or null if this platform can't. */
    val http: Http? get() = null
    /** What to call this device in the name of a copy kept after a clash, such as "Pixel 5". */
    val deviceName: String get() = "this device"
}

/**
 * The app on every platform: the design, the screen's state and what its
 * buttons do. The platform gives it the core, its files, a scope on the main
 * thread and [gl], which runs a call on the GL thread and redraws.
 */
class AppController(
    private val core: NativeCore,
    private val files: PlatformFiles,
    private val scope: CoroutineScope,
    private val gl: (() -> Unit) -> Unit,
    /** Ctrl+Q quits too, for the desktop app. */
    quitKey: Boolean = false,
    /** Closes the app, where the platform can; null hides Quit. */
    private val quit: (() -> Unit)? = null,
) {
    var state by mutableStateOf(ModelState())
        private set
    private val regionFinder = coreRegionFinder(core)
    val design = DesignEditor(CoreKernel(core), regionFinder, CoreViewport(core, gl), scope)

    /** A new sketch waiting for Finish to go into the history. */
    private var newSketch: Pair<PlaneRef, String>? = null
    /** Where Save writes: the design file last opened or saved, if any. */
    private var document: FileSink? = null
        set(value) {
            field = value
            documentDirty = false
        }
    /** The design has a file of its own and changes not yet written to it. */
    var documentDirty by mutableStateOf(false)
        private set
    private var autosaveJob: Job? = null
    /** A design was started or opened this session, so autosave may write over the last one. */
    private var designOpen = false
    // A save that finishes after another design opens belongs to the previous design.
    private var fileSession = 0
    /** Changes not yet autosaved. */
    private var unsaved = false
    /** Where Settings goes back to. */
    private var beforeSettings = AppScreen.Start
    private var beforeHelp = AppScreen.Start

    /** The projects folder, if one is chosen and can be reached. */
    private var folder: ProjectFolder? = null
    /** The design's file in the folder, once it's been saved or opened there. */
    private var folderFile: String? = null
    /** That file's modified time and contents as this device last wrote or read them, to tell when another changed it. */
    private var folderStamp: Long? = null
    private var folderText: String? = null

    /** The saved settings, as "key=value" lines in the platform's settings file. */
    private val settings = mutableMapOf<String, String>()

    init {
        files.readSettings()?.lines()?.forEach { line ->
            val at = line.indexOf('=')
            if (at > 0) settings[line.substring(0, at)] = line.substring(at + 1)
        }
        state = state.copy(
            layout = LayoutMode.entries.firstOrNull { it.name == settings["layout"] } ?: LayoutMode.Automatic,
            detail = DisplayDetail.entries.firstOrNull { it.name == settings["detail"] } ?: DisplayDetail.Automatic,
            navigationHints = settings["navigationHints"]?.toBooleanStrictOrNull() ?: true,
            mouseStyle = MouseStyle.entries.firstOrNull { it.name == settings["mouseStyle"] } ?: MouseStyle.RightOrbits,
            wheelAtPointer = settings["wheelAtPointer"]?.toBooleanStrictOrNull() ?: true,
            toolbar = ToolbarLayout.parse(settings["toolbarPins"], settings["toolbarFolded"], settings["toolbarSize"], settings["toolbarFill"]),
            autoDetail = settings["speed"]?.toDoubleOrNull()?.let(::detailFor),
            canQuit = quit != null,
            quitKey = quitKey && quit != null,
            lastDesign = files.readAutosave()?.let { DesignFile.summary(it) },
        )
        scope.launch {
            delay(60_000)
            state = state.copy(navigationHintActive = false)
        }
        applyDetail()
        if (state.autoDetail == null) measureSpeed()
        folder = settings["folder"]?.let(::folderFor)
        state = state.copy(
            folderName = folder?.name, canChooseFolder = files.hasFolders, canUseServer = files.http != null, handOffs = files.handOffs,
            server = settings["folder"]?.let(DavLogin::from),
        )
        refreshProjects()
        design.onShown = { state = state.copy(selectedFaces = 0, selectedEdges = 0, selectedAreas = 0, selectedPlanes = 0, selectedCorners = 0) }
        design.onHistoryChanged = ::scheduleAutosave
        // Saves now and then while there are changes, besides shortly after each.
        scope.launch {
            while (true) {
                delay(30_000)
                // An open sketch changes without telling the history, so it's saved each time.
                if (unsaved || state.sketch != null) write()
            }
        }
    }

    /** The projects folder a token in the settings names: a server's, or one the platform chose. */
    private fun folderFor(token: String): ProjectFolder? {
        val login = DavLogin.from(token) ?: return files.folder(token)
        return files.http?.let { WebDavFolder(login, it) }
    }

    /**
     * Frames an open sketch's points in the part of the view panels don't
     * cover, with some room round them. False if it has no points to frame.
     */
    /**
     * Frames the sketch, or with [only] just those points; with [onlyIfOutside], only when
     * some are out of view, and then for [only] by sliding them in, zooming out no more than they need.
     */
    private fun fitSketch(sketch: SketchEditor, camera: CameraState, onlyIfOutside: Boolean = false, only: List<com.rm.parrotmetric.sketch.Point> = emptyList()): Boolean {
        val s = sketch.sketch
        val points = only.ifEmpty { s.points }
        if (points.isEmpty()) return false
        val projection = com.rm.parrotmetric.ui.sketch.PlaneProjection(camera, sketch.plane)
        val onScreen = points.map { projection.toScreen(s.x(it), s.y(it)) }.toMutableList()
        if (only.isEmpty()) for (d in s.constraints.filterIsInstance<com.rm.parrotmetric.sketch.Constraint.Dimension>()) {
            com.rm.parrotmetric.ui.sketch.placed(d, s, projection)?.let { onScreen += it }
        }
        val x0 = onScreen.minOf { it.x }; val x1 = onScreen.maxOf { it.x }
        val y0 = onScreen.minOf { it.y }; val y1 = onScreen.maxOf { it.y }
        val (l, t, r, b) = covered
        val w = camera.width - l - r
        val h = camera.height - t - b
        if (w <= 0f || h <= 0f) return false
        if (onlyIfOutside && x0 >= l && y0 >= t && x1 <= camera.width - r && y1 <= camera.height - b) return true
        val dx = l + w / 2 - (x0 + x1) / 2
        val dy = t + h / 2 - (y0 + y1) / 2
        // A lone point only needs centring.
        val size = maxOf((x1 - x0) / w, (y1 - y0) / h)
        val factor = when {
            size <= 1e-3f -> 1f
            only.isNotEmpty() -> (0.9f / size).coerceIn(0.02f, 1f)
            else -> (0.75f / size).coerceIn(0.02f, 50f)
        }
        gl {
            core.pan(dx, dy)
            core.zoom(factor)
        }
        return true
    }

    private fun saveSettings() {
        val text = settings.entries.joinToString("") { "${it.key}=${it.value}\n" }
        scope.launch { files.writeSettings(text) }
    }

    /** Automatic display detail for a speed test's time in ms: a desktop takes about 60, a slow tablet 250. */
    private fun detailFor(ms: Double) = when {
        ms < 100 -> DisplayDetail.High
        ms < 200 -> DisplayDetail.Medium
        else -> DisplayDetail.Low
    }

    private fun measureSpeed() {
        scope.launch {
            // Once, the first time the app runs; the result is kept with the settings.
            val ms = withContext(Dispatchers.Default) { core.speedTest() }
            settings["speed"] = ms.toInt().toString()
            saveSettings()
            state = state.copy(autoDetail = detailFor(ms))
            applyDetail()
        }
    }

    private fun applyDetail() {
        val chosen = if (state.detail == DisplayDetail.Automatic) state.autoDetail ?: DisplayDetail.Medium else state.detail
        core.setDisplayDetail(chosen.ordinal - 1)
        if (design.design.features.isNotEmpty()) design.rebuild()
    }

    /** Writes the design to autosave now, if one is open: when the app goes to the background or closes. */
    suspend fun saveNow() {
        autosaveJob?.cancel()
        write(sculpted = true)
    }

    /** With [sculpted], what's being sculpted goes in too: packing it holds up drawing a moment, so not every time. */
    private suspend fun write(sculpted: Boolean = false) {
        if (!designOpen) return
        unsaved = false
        val session = fileSession
        files.writeAutosave(autosaveContent(sculpted))
        // Kept in the projects folder too, so sync apps carry each change: unless it was
        // saved to a file of its own somewhere else.
        if (session == fileSession && folder != null && document == null) writeToFolder(quiet = true)
    }

    private fun refreshProjects() {
        val f = folder ?: run { state = state.copy(projects = emptyList()); return }
        scope.launch {
            val list = withContext(Dispatchers.Default) { runCatching { f.list() }.getOrDefault(emptyList()) }
            state = state.copy(projects = list)
        }
    }

    /**
     * Writes the design to its file in the projects folder, picking a name the
     * first time. If another device changed the file since this one last read
     * or wrote it, this one's version goes into a copy named for this device,
     * which becomes the design's file, so neither is lost.
     */
    private suspend fun writeToFolder(quiet: Boolean) {
        val f = folder ?: return
        val session = fileSession
        val title = state.title
        val text = autosaveContent()
        val original = folderFile
        val previousStamp = folderStamp
        val previousText = folderText
        val result = withContext(Dispatchers.Default) {
            var name = original
            if (name == null) {
                val taken = runCatching { f.list().map { it.name }.toSet() }.getOrNull() ?: return@withContext null
                name = freeName(projectFileName(title), taken)
            } else {
                val now = runCatching { f.modified(name) }.getOrNull()
                if (now != null && now != previousStamp) {
                    // Changed since: a clash only if the contents did.
                    val there = runCatching { f.read(name) }.getOrNull()?.decodeToString()
                    if (there != null && there != previousText && there != text) {
                        val taken = runCatching { f.list().map { it.name }.toSet() }.getOrNull() ?: return@withContext null
                        val mine = freeName(projectFileName("$title (${files.deviceName})"), taken)
                        design.message = "Changed on another device too, so this is saved as $mine"
                        name = mine
                    }
                }
            }
            val stamp = runCatching { f.write(name, text.encodeToByteArray()) }.getOrNull()
            if (stamp != null) name to stamp else null
        }
        if (session != fileSession || folder !== f) return
        if (result == null) {
            if (!quiet) design.message = "Couldn't save to ${f.name}"
            return
        }
        val (name, stamp) = result
        folderFile = name
        folderStamp = stamp
        folderText = text
        if (!quiet) design.message = "Saved $name in ${f.name}"
        rememberLastFile()
    }

    /**
     * Back from the background: if another device has changed the open
     * design's file and there are no changes here yet, that version is loaded.
     */
    fun resumed() {
        val f = folder ?: return
        val name = folderFile ?: return
        val session = fileSession
        if (unsaved || state.screen != AppScreen.Model || state.sketch != null || design.panel != null) return
        scope.launch {
            val now = withContext(Dispatchers.Default) { runCatching { f.modified(name) }.getOrNull() } ?: return@launch
            if (now == folderStamp) return@launch
            val text = withContext(Dispatchers.Default) { runCatching { f.read(name) }.getOrNull()?.decodeToString() } ?: return@launch
            if (session != fileSession || folder !== f || folderFile != name) return@launch
            folderStamp = now
            if (text == folderText || unsaved) return@launch
            folderText = text
            try {
                state = state.copy(title = design.openFile(text))
                design.message = "Loaded the newer version from ${f.name}"
            } catch (e: IllegalArgumentException) {
                design.message = "The newer version in ${f.name} couldn't be read"
            }
        }
    }

    /**
     * The design's autosave text, if one is open, for a platform that must
     * write it at once, such as a browser tab closing; it counts as saved.
     */
    fun autosaveText(): String? {
        if (!designOpen) return null
        autosaveJob?.cancel()
        unsaved = false
        return autosaveContent(sculpted = true)
    }

    /** The design, with a new sketch that's still open, and with [sculpted] what's being sculpted. */
    private fun autosaveContent(sculpted: Boolean = false, title: String = state.title): String {
        val drawing = newSketch?.let { (ref, name) -> state.sketch?.let { Triple(name, ref, it.sketch) } }
        val mesh = if (sculpted && state.sculpt != null) core.sculptPack() else null
        return design.fileText(title, drawing, mesh)
    }

    private fun opening() {
        fileSession++
        designOpen = true
        state = state.copy(screen = AppScreen.Model)
    }

    /** The core's camera state changed (see NativeCore.cameraState). Main thread. */
    fun cameraChanged(c: FloatArray) {
        val camera = CameraState.from(c)
        state = state.copy(yaw = camera.yaw, pitch = camera.pitch, camera = camera)
    }

    /** A tap changed the selection; counts as NativeCore.tap gives them. Main thread. */
    fun selectionChanged(counts: IntArray) {
        state = state.copy(
            selectedFaces = counts[0], selectedEdges = counts[1], selectedAreas = counts[2], selectedPlanes = counts[3],
            selectedCorners = counts.getOrElse(4) { 0 },
        )
        // A click in the view replaces a step picked in the history list, so Delete and Enter don't act on it.
        design.selectedStep = null
        design.selectionChanged()
    }

    /** A right click on the view at (x, y), pixels: opens the menu for the selection. Main thread. */
    fun openMenu(x: Float, y: Float) {
        state = state.copy(menu = androidx.compose.ui.geometry.Offset(x, y))
    }

    private fun scheduleAutosave() {
        if (!designOpen) return
        unsaved = true
        if (document != null) documentDirty = true
        autosaveJob?.cancel()
        autosaveJob = scope.launch {
            delay(800)
            write()
        }
    }

    /** The window's title: the design's name, a star if its own file is behind, then the app's name. */
    val windowTitle: String
        get() = if (state.screen == AppScreen.Start) "ParrotMetric"
        else (state.title.ifBlank { "Untitled" } + (if (documentDirty) "*" else "")) + " - ParrotMetric"

    /** Writes the design's own file, if it has one. False if it has none or couldn't be written. */
    suspend fun saveDocument(): Boolean {
        val sink = document ?: return false
        val ok = sink.write(autosaveContent(sculpted = true).encodeToByteArray())
        if (ok) documentDirty = false
        return ok
    }

    /** Opens a design or imports a file, given its name and contents (null if it couldn't be read). */
    fun opened(name: String, bytes: ByteArray?, sink: FileSink? = files.lastOpened) {
        if (bytes == null) {
            design.message = "Couldn't read the file"
            return
        }
        // A design file, or anything opened from the start screen, takes the open design's place.
        val replaces = name.endsWith(".pmet", ignoreCase = true) || state.screen != AppScreen.Model
        if (replaces) beforeReplacing { openNow(name, bytes, sink) } else finishEditing { openNow(name, bytes, sink) }
    }

    private fun openNow(name: String, bytes: ByteArray, sink: FileSink?) {
        if (name.endsWith(".pmet", ignoreCase = true)) {
            try {
                // A design never named takes its file's name.
                val saved = design.openFile(bytes.decodeToString())
                val title = if (saved.isBlank() || saved == "Untitled") name.dropLast(5).ifBlank { saved } else saved
                state = state.copy(title = title)
                // Save writes back to the file it came from, unless a projects folder keeps the designs.
                document = sink?.takeIf { folder == null && it.name == name }
                folderFile = null
                opening()
            } catch (e: IllegalArgumentException) {
                design.message = e.message
            }
            return
        }
        // A picture goes on a plane as a canvas to trace over.
        if (name.substringAfterLast('.').lowercase() in setOf("png", "jpg", "jpeg")) {
            if (state.screen != AppScreen.Model) {
                design.newDesign()
                document = null
                state = state.copy(title = "Untitled")
            }
            opening()
            design.startCanvas(name, bytes)
            return
        }
        val format = FileFormat.forName(name)
        if (format == null) {
            design.message = "Open a design, a picture, or an STL, 3MF, OBJ, STEP, IGES or FCStd file"
            return
        }
        // From the start screen, a mesh or solid file starts a new design.
        if (state.screen != AppScreen.Model) {
            design.newDesign()
            document = null
            state = state.copy(title = "Untitled")
        }
        opening()
        scope.launch {
            if (design.design.features.isEmpty()) state = state.copy(title = name.substringBeforeLast('.'))
            // Meshes are repaired as they come in; say what was done.
            val report = if (format.isMesh) withContext(Dispatchers.Default) {
                try { core.repairReport(bytes, format.ordinal) } catch (e: RuntimeException) { e.message ?: "" }
            } else ""
            design.importFile(name, bytes, format.ordinal)
            if (report.isNotEmpty()) design.message = report
        }
    }

    /** What to do once the save prompt is answered. */
    private var afterSavePrompt: (() -> Unit)? = null

    /** The latest design waiting to come in once a sculpt still getting ready is dropped. */
    private var replaceAfterSculpt: (() -> Unit)? = null

    /**
     * Runs [replace], which puts another design in place of this one, once an open sketch or
     * sculpt is finished into this one and, if its own file is behind, Save or Don't save is picked.
     */
    private fun beforeReplacing(replace: () -> Unit) {
        // A sculpt still getting ready is for this design: it's dropped once ready, before the other design comes in.
        // Only the latest open waits for it.
        sculptLoad?.let { load ->
            load.dropped = true
            val waiting = replaceAfterSculpt != null
            replaceAfterSculpt = replace
            if (!waiting) scope.launch {
                load.job?.join()
                val next = replaceAfterSculpt ?: return@launch
                replaceAfterSculpt = null
                beforeReplacing(next)
            }
            return
        }
        finishEditing {
            if (!documentDirty) {
                replace()
            } else {
                afterSavePrompt = replace
                state = state.copy(savePrompt = state.title.ifBlank { "Untitled" })
            }
        }
    }

    /** A sculpt getting ready, and whether the design it was for is being replaced. */
    private class SculptLoad {
        var job: Job? = null
        var dropped = false
    }

    private var sculptLoad: SculptLoad? = null

    /** Runs [then] once no sketch or sculpt is open: either is finished and kept, as Back does. */
    private fun finishEditing(then: () -> Unit) {
        if (state.sketch != null) actions.finishSketch()
        val sculpting = endSculpt(keep = true)
        if (sculpting == null) then() else scope.launch { sculpting.join(); then() }
    }

    /** Ends sculpting, if it's on, keeping what was done with [keep]. The job finishes once it's in the history. */
    private fun endSculpt(keep: Boolean): Job? {
        val editor = state.sculpt ?: return null
        editor.end()
        state = state.copy(sculpt = null)
        return scope.launch {
            // Packing a big mesh takes a moment.
            val packed = withContext(Dispatchers.Default) { core.sculptFinish(keep) }
            // A step being changed stays as it was if nothing was done to it.
            if (keep && packed.isNotEmpty() && (editor.editing == null || editor.canUndo)) design.keepSculpt(packed) else design.dropSculpt()
            gl {}
        }
    }

    private fun writeDesign(sink: FileSink, title: String = state.title) {
        val text = autosaveContent(sculpted = true, title = title)
        val session = fileSession
        scope.launch {
            val written = sink.write(text.encodeToByteArray())
            if (session != fileSession) return@launch
            if (written) {
                document = sink
                if (title != state.title) {
                    state = state.copy(title = title)
                    saveNow()
                }
                design.message = "Saved ${sink.name}"
            } else {
                design.message = "Couldn't save the file"
            }
        }
    }

    /** What a body is called in an exported file: its component's name when it's the only body in it. */
    private fun exportName(label: String): String {
        val d = design.design
        val component = d.info(label).component ?: return d.nameOf(label)
        val alone = design.allBodies().count { d.info(it.label).component == component } == 1
        return if (alone) component else "$component ${d.nameOf(label)}"
    }

    /** Hands the bodies [request] picks to [to], such as a slicer, as a 3MF. */
    private fun handOff(to: String, request: ExportRequest) {
        val chosen = design.allBodies().filter { b ->
            if (request.labels.isEmpty()) !design.design.info(b.label).hidden else b.label in request.labels
        }
        val bodies = chosen.map { it.handle }.toLongArray()
        val names = chosen.map { exportName(it.label) }.toTypedArray()
        val colours = chosen.map { design.design.info(it.label).colour ?: -1 }.toIntArray()
        scope.launch {
            val error = try {
                val bytes = withContext(Dispatchers.Default) { core.exportBodies(bodies, names, colours, FileFormat.ThreeMf.ordinal, request.quality) }
                if (bytes == null) "There's nothing to export" else files.handOff(to, projectFileName(state.title).removeSuffix(".pmet") + ".3mf", bytes)
            } catch (e: RuntimeException) {
                e.message ?: "Couldn't export"
            }
            if (error != null) design.message = error
        }
    }

    private fun export(request: ExportRequest, sink: FileSink) {
        val format = FileFormat.forLabel(request.format)
        val chosen = design.allBodies().filter { b ->
            if (request.labels.isEmpty()) !design.design.info(b.label).hidden else b.label in request.labels
        }
        val bodies = chosen.map { it.handle }.toLongArray()
        val names = chosen.map { exportName(it.label) }.toTypedArray()
        val colours = chosen.map { design.design.info(it.label).colour ?: -1 }.toIntArray()
        scope.launch {
            val error = try {
                val bytes = withContext(Dispatchers.Default) { core.exportBodies(bodies, names, colours, format.ordinal, request.quality) }
                when {
                    bytes == null -> if (format == FileFormat.Step || format == FileFormat.Iges) "Meshes can't be saved as ${request.format}" else "There's nothing to export"
                    !sink.write(bytes) -> "Couldn't write the file"
                    else -> null
                }
            } catch (e: RuntimeException) {
                e.message ?: "Couldn't export"
            }
            design.message = error ?: "Saved ${sink.name}"
        }
    }

    /**
     * Continue picks the folder copy back up. If it's as this device left it,
     * saving carries on there. If another device changed it, that version is
     * opened and this one is kept as a copy named for this device.
     */
    private suspend fun rejoinFolder(f: ProjectFolder, name: String, mine: String) {
        val session = fileSession
        val stamp = withContext(Dispatchers.Default) { runCatching { f.modified(name) }.getOrNull() } ?: return
        val there = withContext(Dispatchers.Default) { runCatching { f.read(name) }.getOrNull()?.decodeToString() } ?: return
        if (session != fileSession) return
        if (there == mine) {
            folderFile = name
            folderStamp = stamp
            folderText = there
            return
        }
        val taken = withContext(Dispatchers.Default) { runCatching { f.list().map { it.name }.toSet() }.getOrNull() } ?: return
        if (session != fileSession) return
        val copy = freeName(projectFileName("${state.title} (${files.deviceName})"), taken)
        withContext(Dispatchers.Default) { runCatching { f.write(copy, mine.encodeToByteArray()) } }
        if (session != fileSession) return
        try {
            state = state.copy(title = design.openFile(there))
            folderFile = name
            folderStamp = stamp
            folderText = there
            design.message = "$name changed on another device, so it's opened as that; this device's version is in $copy"
            refreshProjects()
        } catch (e: IllegalArgumentException) {
            design.message = "$name changed on another device and couldn't be read"
        }
    }

    /** Remembers which folder file the open design is, for Continue. */
    private fun rememberLastFile() {
        val name = folderFile ?: return
        if (settings["lastFile"] == name) return
        settings["lastFile"] = name
        saveSettings()
    }

    /** The view's covered edges as last sent, so layout passes that don't change them send nothing. */
    private var covered = listOf(0f, 0f, 0f, 0f)

    private var closing = false

    /** Window close, Quit and Ctrl+Q share the same save prompt. */
    fun requestQuit() {
        val close = quit ?: return
        if (closing || afterSavePrompt != null) return
        closing = true
        scope.launch {
            try {
                saveNow()
                if (documentDirty && afterSavePrompt == null) {
                    afterSavePrompt = close
                    state = state.copy(savePrompt = state.title.ifBlank { "Untitled" })
                } else if (afterSavePrompt == null) close()
            } finally {
                closing = false
            }
        }
    }

    val actions = object : ModelActions {
        override fun newDesign() = beforeReplacing {
            design.newDesign()
            document = null
            folderFile = null
            state = state.copy(title = "Untitled")
            opening()
        }

        override fun openExample(file: String) = beforeReplacing {
            // A bundled design has no file to write back to.
            if (settings.remove("lastFile") != null) saveSettings()
            openNow(file.substringAfterLast('/'), Manual.example(file).encodeToByteArray(), null)
        }

        override fun continueLast() {
            val text = files.readAutosave() ?: return
            try {
                state = state.copy(title = design.openFile(text))
                document = null
                folderFile = null
                opening()
                // Carries on with the folder copy it came from, checking it against this one.
                val f = folder
                val name = settings["lastFile"]
                if (f != null && name != null) scope.launch { rejoinFolder(f, name, text) }
            } catch (e: IllegalArgumentException) {
                design.message = "The last design couldn't be read back"
            }
        }

        override fun showScreen(screen: AppScreen) {
            // Settings and Help go back to where they were opened from.
            if (screen == AppScreen.Help && state.screen != AppScreen.Help) beforeHelp = state.screen
            if (screen == AppScreen.Settings && state.screen !in pages) beforeSettings = state.screen
            if (screen == AppScreen.Start) {
                // Leaving the design: keep it for Continue.
                scope.launch { saveNow(); refreshProjects() }
                state = state.copy(lastDesign = if (designOpen) state.title to design.design.features.size else state.lastDesign)
            }
            state = state.copy(screen = if (screen == AppScreen.Model && !designOpen) AppScreen.Start else screen)
        }

        override fun closeSettings() {
            if (state.screen == AppScreen.Help) state = state.copy(screen = beforeHelp)
            else showScreen(beforeSettings)
        }

        private val pages = setOf(AppScreen.Settings, AppScreen.Help)

        override fun insertDesign(name: String?) {
            if (name == null) {
                files.open { file, bytes -> if (bytes == null) design.message = "Couldn't read the file" else insertText(file, bytes.decodeToString()) }
                return
            }
            if (name == folderFile) {
                design.message = "A design can't go in itself"
                return
            }
            val f = folder ?: return
            scope.launch {
                val bytes = withContext(Dispatchers.Default) { runCatching { f.read(name) }.getOrNull() }
                if (bytes == null) design.message = "Couldn't read $name" else insertText(name, bytes.decodeToString())
            }
        }

        private fun insertText(name: String, text: String) {
            if (runCatching { com.rm.parrotmetric.io.DesignFile.summary(text) }.getOrNull() == null) design.message = "$name isn't a design"
            else design.insertDesign(name, text)
        }

        override fun rename(title: String) {
            val name = title.trim()
            if (name.isEmpty() || name == state.title) return
            val f = folder
            val from = folderFile
            val session = fileSession
            if (f == null || from == null) {
                // Not in the projects folder yet: the name it's saved under follows the title.
                state = state.copy(title = name)
                scheduleAutosave()
                return
            }
            scope.launch {
                if (session != fileSession || folder !== f) return@launch
                val to = projectFileName(name)
                if (to != from) {
                    val taken = withContext(Dispatchers.Default) { runCatching { f.list().map { it.name }.toSet() }.getOrNull() }
                    if (taken == null) {
                        design.message = "Couldn't read ${f.name}"
                        return@launch
                    }
                    if (session != fileSession || folder !== f) return@launch
                    if (to in taken) {
                        design.message = "There's already a design called ${to.removeSuffix(".pmet")}"
                        return@launch
                    }
                    if (!withContext(Dispatchers.Default) { runCatching { f.rename(from, to) }.getOrDefault(false) }) {
                        design.message = "Couldn't rename it in ${f.name}"
                        return@launch
                    }
                    val stamp = withContext(Dispatchers.Default) { runCatching { f.modified(to) }.getOrNull() }
                    if (session != fileSession || folder !== f) return@launch
                    folderFile = to
                    folderStamp = stamp
                    rememberLastFile()
                }
                state = state.copy(title = name)
                writeToFolder(quiet = true)
                refreshProjects()
            }
        }

        override fun updateLinks() {
            scope.launch {
                val n = bringLinksUpToDate()
                design.message = if (n == 0) "Inserted designs are up to date" else "Brought $n up to date from their files"
            }
        }

        /** Inserted designs read again from the projects folder; how many changed. */
        private suspend fun bringLinksUpToDate(): Int {
            val f = folder ?: return 0
            return design.updateLinks { name -> withContext(Dispatchers.Default) { runCatching { f.read(name)?.decodeToString() }.getOrNull() } }
        }

        override fun insertCanvas() = files.open { name, bytes ->
            if (bytes == null) design.message = "Couldn't read the file" else design.startCanvas(name, bytes)
        }

        override fun setMouseStyle(style: MouseStyle) {
            state = state.copy(mouseStyle = style)
            settings["mouseStyle"] = style.name
            saveSettings()
        }

        override fun setWheelAtPointer(enabled: Boolean) {
            state = state.copy(wheelAtPointer = enabled)
            settings["wheelAtPointer"] = enabled.toString()
            saveSettings()
        }

        override fun setToolbar(layout: ToolbarLayout) {
            state = state.copy(toolbar = layout)
            // The usual buttons aren't saved, so they can change with a new version.
            if (layout.pins == ToolbarLayout.defaultPins) settings.remove("toolbarPins")
            else settings["toolbarPins"] = layout.pins.joinToString(",")
            settings["toolbarSize"] = layout.size.name
            settings["toolbarFill"] = layout.fill.toString()
            settings["toolbarFolded"] = layout.folded.joinToString(",") { it.name }
            saveSettings()
        }

        override fun setNavigationHints(enabled: Boolean) {
            state = state.copy(navigationHints = enabled)
            settings["navigationHints"] = enabled.toString()
            saveSettings()
        }

        override fun setDetail(detail: DisplayDetail) {
            state = state.copy(detail = detail)
            settings["detail"] = detail.name
            saveSettings()
            applyDetail()
        }

        override fun quit() = requestQuit()

        override fun save() {
            if (folder != null && document == null) scope.launch { writeToFolder(quiet = false) }
            else document?.let { writeDesign(it) } ?: saveAs()
        }

        override fun openProject(name: String) = beforeReplacing {
            val f = folder ?: return@beforeReplacing
            scope.launch {
                val bytes = withContext(Dispatchers.Default) { runCatching { f.read(name) }.getOrNull() }
                val stamp = withContext(Dispatchers.Default) { runCatching { f.modified(name) }.getOrNull() }
                if (bytes == null) {
                    design.message = "Couldn't read $name"
                    refreshProjects()
                    return@launch
                }
                val text = bytes.decodeToString()
                try {
                    design.openFile(text)
                    // In the projects folder a design goes by its file's name, as the list shows it.
                    state = state.copy(title = name.removeSuffix(".pmet"))
                    document = null
                    folderFile = name
                    folderStamp = stamp
                    folderText = text
                    rememberLastFile()
                    opening()
                    bringLinksUpToDate().let { n -> if (n > 0) design.message = "Brought $n inserted ${if (n == 1) "design" else "designs"} up to date" }
                } catch (e: IllegalArgumentException) {
                    design.message = e.message
                }
            }
        }

        override fun chooseFolder() = files.chooseFolder { token ->
            if (token == null) return@chooseFolder
            val f = files.folder(token)
            if (f == null) {
                design.message = "That folder can't be used"
                return@chooseFolder
            }
            folder = f
            settings["folder"] = token
            saveSettings()
            state = state.copy(folderName = f.name)
            refreshProjects()
        }

        override fun useServer(url: String, user: String, password: String) {
            val http = files.http ?: return
            val login = DavLogin(url.trim(), user.trim(), password)
            if (!login.url.startsWith("http://") && !login.url.startsWith("https://")) {
                state = state.copy(serverProblem = "Start the address with https://")
                return
            }
            state = state.copy(serverProblem = null, connecting = true)
            scope.launch {
                val f = WebDavFolder(login, http)
                val problem = withContext(Dispatchers.Default) { f.problem() }
                state = state.copy(connecting = false, serverProblem = problem)
                if (problem != null) return@launch
                folder = f
                folderFile = null
                settings["folder"] = login.token()
                saveSettings()
                state = state.copy(folderName = f.name, server = login)
                refreshProjects()
            }
        }

        override fun forgetFolder() {
            folder = null
            folderFile = null
            settings.remove("folder")
            saveSettings()
            state = state.copy(folderName = null, projects = emptyList())
        }

        override fun saveAs() = files.create(state.title + ".pmet") { sink ->
            writeDesign(sink, sink.name.substringBeforeLast('.').ifBlank { state.title })
        }
        override fun openFile() = files.open(listOf("pmet")) { name, bytes -> opened(name, bytes) }
        override fun importFile() = files.open(importTypes) { name, bytes -> opened(name, bytes, null) }
        override fun readFile(then: (String, ByteArray?) -> Unit) = files.open(then)
        override fun handOff(to: String, request: ExportRequest) = this@AppController.handOff(to, request)

        override fun today() = files.today() ?: com.rm.parrotmetric.ui.drawing.DrawingState.today()

        override fun presentation(light: Int, background: Int, edges: Boolean) {
            gl { core.presentation(light, background, edges) }
        }

        override fun savePicture(transparent: Boolean) {
            val picture = kotlinx.coroutines.CompletableDeferred<ByteArray?>()
            gl { picture.complete(core.picture(transparent)) }
            files.create(state.title + ".png") { sink ->
                scope.launch {
                    design.message = try {
                        val bytes = kotlinx.coroutines.withTimeoutOrNull(15000L) { picture.await() }
                        if (bytes != null && sink.write(bytes)) "Saved ${sink.name}" else "Couldn't save the picture"
                    } catch (e: RuntimeException) {
                        e.message ?: "Couldn't save the picture"
                    }
                }
            }
        }

        override fun saveFile(name: String, bytes: () -> ByteArray) = files.create(name) { sink ->
            scope.launch {
                val error = try {
                    if (sink.write(withContext(Dispatchers.Default) { bytes() })) null else "Couldn't write the file"
                } catch (e: RuntimeException) {
                    e.message ?: "Couldn't save"
                }
                design.message = error ?: "Saved ${sink.name}"
            }
        }

        override fun export(request: ExportRequest) =
            files.create(state.title + "." + FileFormat.forLabel(request.format).extensions.first()) { export(request, it) }

        override fun clearSelection() {
            core.clearSelection()
            gl {}
            state = state.copy(selectedFaces = 0, selectedEdges = 0, selectedAreas = 0, selectedPlanes = 0, selectedCorners = 0)
            design.selectionChanged()
        }

        override fun chainSelection() {
            selectionChanged(core.chainSelection())
            gl {}
        }

        override fun focusGap(a: String, b: String, gap: Double) {
            val version = design.version
            scope.launch {
                val hit = design.gapLocation(a, b)
                if (design.version != version) return@launch
                if (hit.size < 5) {
                    selectBody(a, false)
                    selectBody(b, true)
                    return@launch
                }
                val view = core.currentView()
                for (i in 0..2) view[i] = hit[i].toFloatOrNull() ?: return@launch
                view[5] = minOf(view[5], maxOf(20f, gap.toFloat() * 12))
                core.select(emptyArray(), intArrayOf(), hit.drop(3).toTypedArray(), emptyArray())
                selectionChanged(intArrayOf(core.selectedFaces().size, 0, 0, 0))
                gl { core.setView(view) }
            }
        }

        override fun selectBody(label: String, add: Boolean) {
            val i = design.shownIndex(label)
            if (i < 0) return
            selectionChanged(core.selectBody(i, add))
            gl {}
        }

        override fun keepSketchInView() {
            val sketch = state.sketch ?: return
            val camera = state.camera ?: return
            // Just what the size was set on, so a view zoomed in on part of the sketch stays as it is.
            if (sketch.resizedPoints.isNotEmpty()) fitSketch(sketch, camera, onlyIfOutside = true, only = sketch.resizedPoints)
        }

        override fun fit() {
            val sketch = state.sketch
            val camera = state.camera
            if (sketch == null || camera == null || !fitSketch(sketch, camera)) gl { core.fit() }
        }
        override fun setCovered(left: Float, top: Float, right: Float, bottom: Float) {
            val now = listOf(left, top, right, bottom)
            if (now == covered) return
            covered = now
            gl { core.setCovered(left, top, right, bottom) }
        }
        override fun viewFrom(yaw: Float, pitch: Float) = gl { core.viewFrom(yaw, pitch) }
        override fun currentView() = core.currentView().map { it.toDouble() }
        override fun goToView(camera: List<Double>) = gl { core.setView(camera.map { it.toFloat() }.toFloatArray()) }
        override fun pan(dx: Float, dy: Float) = gl { core.pan(dx, dy) }
        override fun zoom(factor: Float) = gl { core.zoom(factor) }
        override fun zoomAt(factor: Float, x: Float, y: Float) = gl { core.zoomAt(factor, x, y) }

        override fun startSketchOnPlane(id: Int) {
            val p = design.built?.sketchPlanes?.get(id) ?: return
            val f = design.design.active.firstOrNull { it.id == id } ?: return
            val name = design.nextSketchName()
            val ref = PlaneRef.Construction(id)
            val plane = p.copy(name = f.name)
            newSketch = ref to name
            openSketch(SketchEditor(plane, name, Sketch(), regionFinder, outlineFor(ref, plane), design::names, design::constructionPoints, files::open, ::textOutline, { design.shownNamesAt(null) }, bodyOutlineFor(plane), ::fontNames, ::keepFont, design.edgesToSnap(ref, plane)))
        }

        override fun startSketch(plane: SketchPlane?) {
            val name = design.nextSketchName()
            val (ref, p) = if (plane != null) PlaneRef.Fixed(plane) to plane else design.sketchPlaneUnderSelection(state.yaw, name) ?: return
            newSketch = ref to name
            openSketch(SketchEditor(p, name, Sketch(), regionFinder, outlineFor(ref, p), design::names, design::constructionPoints, files::open, ::textOutline, { design.shownNamesAt(null) }, bodyOutlineFor(p), ::fontNames, ::keepFont, design.edgesToSnap(ref, p)))
        }

        override fun finishSketch() {
            val editor = state.sketch ?: return
            editor.endDrawing()
            val pending = newSketch
            if (pending != null) {
                // Kept if anything was drawn: points alone are what Hole uses.
                val s = editor.sketch
                if (s.curves.isNotEmpty() || s.points.any { it !== s.origin }) {
                    design.checkpoint()
                    design.addSketch(pending.second, pending.first, editor.sketch)
                }
            } else {
                design.sketchChanged()
            }
            newSketch = null
            state = state.copy(sketch = null)
            // Back to the view from before the sketch, if there's a model to look at.
            viewBeforeSketch?.let { v -> if (design.built?.bodies?.isNotEmpty() == true) gl { core.setView(v) } }
            viewBeforeSketch = null
        }

        override fun setLayout(mode: LayoutMode) {
            state = state.copy(layout = mode)
            settings["layout"] = mode.name
            saveSettings()
        }

        override fun closeMenu() {
            state = state.copy(menu = null)
        }

        override fun openHistory(id: Int) = design.leavePanel { openStep(id) }

        private fun openStep(id: Int) {
            val f = design.design.feature(id)
            if (f is SketchFeature) {
                val plane = design.planeOf(f) ?: return
                design.checkpoint()
                newSketch = null
                // A sketch opened again starts with Select, to change what's there.
                openSketch(SketchEditor(plane, f.name, f.sketch, regionFinder, outlineFor(f.plane, plane, f.id), design::names, design::constructionPoints, files::open, ::textOutline, { design.shownNamesAt(f.id) }, bodyOutlineFor(plane, f.id), ::fontNames, ::keepFont, design.edgesToSnap(f.plane, plane, f.id)).also { it.selectTool(SketchTool.Select) })
            } else if (f is com.rm.parrotmetric.design.SculptFeature) {
                beginSculpt(f.id, f.body, 0, f.mesh, 0)
            } else {
                design.edit(id)
            }
        }

        override fun orbit(dx: Float, dy: Float) = gl { core.orbit(dx, dy) }

        override fun startSculpt(shape: Int) {
            if (state.sculpt != null || state.sketch != null) return
            val body = if (shape < 0) design.pickedBody() else null
            if (shape < 0 && body == null) {
                design.message = "Pick a face of the body to sculpt"
                return
            }
            beginSculpt(null, body?.label, body?.handle ?: 0L, ByteArray(0), shape.coerceAtLeast(0))
        }

        override fun finishSculpt(keep: Boolean) {
            endSculpt(keep)
        }

        override fun answerSavePrompt(choice: Int) {
            val then = afterSavePrompt
            afterSavePrompt = null
            state = state.copy(savePrompt = null)
            if (then == null) return
            when (choice) {
                0 -> scope.launch {
                    if (saveDocument()) then() else design.message = "Couldn't save the file"
                }
                1 -> then()
            }
        }
    }

    /**
     * Starts sculpting: a Sculpt step's packed mesh, else the body with [handle] (labelled
     * [label]), else a shape. The mesh is got ready away from the main thread.
     */
    private fun beginSculpt(editing: Int?, label: String?, handle: Long, packed: ByteArray, shape: Int) {
        design.sculpting = editing to label
        core.clearSelection()
        state = state.copy(selectedFaces = 0, selectedEdges = 0, selectedAreas = 0, selectedPlanes = 0, selectedCorners = 0)
        // How far detail can go, by how quick this device is.
        val most = when (state.detail.takeIf { it != DisplayDetail.Automatic } ?: state.autoDetail) {
            DisplayDetail.Low -> 500_000
            DisplayDetail.High -> 3_000_000
            else -> 1_200_000
        }
        design.message = "Getting it ready to sculpt"
        val load = SculptLoad()
        sculptLoad = load
        load.job = scope.launch {
            // A step being changed starts from the body as the steps before it make it now.
            val from = if (editing != null && label != null) design.sculptedFrom(label)?.handle ?: 0L else handle
            val ok = try {
                withContext(Dispatchers.Default) { core.sculptStart(from, packed, shape, 50.0, most) }
            } catch (e: RuntimeException) {
                design.message = e.message
                false
            } finally {
                if (sculptLoad === load) sculptLoad = null
            }
            if (load.dropped) {
                if (ok) withContext(Dispatchers.Default) { core.sculptFinish(false) }
                design.dropSculpt()
                return@launch
            }
            if (!ok) {
                design.dropSculpt()
                return@launch
            }
            val editor = com.rm.parrotmetric.ui.sculpt.SculptEditor(core, gl, scope, editing, label)
            editor.refresh()
            editor.showLook()
            state = state.copy(sculpt = editor)
            design.rebuild()
            gl {}
        }
    }

    /** The fonts text can be in: the built-in ones, then the design's font files. */
    private fun fontNames() = com.rm.parrotmetric.sketch.builtInFonts + design.design.fonts.keys.sorted()

    private fun keepFont(name: String, bytes: ByteArray) {
        design.design.fonts[name] = bytes
    }

    /** Text as outline curves at (0, 0), in a built-in font or one of the design's font files. */
    private fun textOutline(text: String, height: Double, bold: Boolean, font: String): List<ProfileCurve> {
        val builtIn = com.rm.parrotmetric.sketch.builtInFonts.indexOf(font)
        val file = if (builtIn >= 0) ByteArray(0) else design.design.fonts[font] ?: throw RuntimeException("The font $font isn't with this design any more")
        val n = core.textOutline(text, height, bold, builtIn.coerceAtLeast(0), file)
        return (0 until n.size / 9).map { i ->
            val o = i * 9
            ProfileCurve(
                if (n[o].toInt() == 3) ProfileCurve.Kind.Bezier else ProfileCurve.Kind.Line, 0,
                n[o + 1], n[o + 2], n[o + 3], n[o + 4], cx1 = n[o + 5], cy1 = n[o + 6], cx2 = n[o + 7], cy2 = n[o + 8],
            )
        }
    }

    /** For Project: a face's edges for a sketch on a face, else where the bodies cross the sketch's plane. [sketch] is the id of one opened again. */
    private fun bodyOutlineFor(plane: SketchPlane, sketch: Int? = null): (String) -> com.rm.parrotmetric.sketch.ProjectedOutline? = { label ->
        design.bodyOutline(label, plane, sketch)?.let { com.rm.parrotmetric.sketch.ProjectedOutline(it, true, listOf(label), middle = true) }
    }

    private fun outlineFor(ref: PlaneRef, plane: SketchPlane, sketch: Int? = null): (() -> com.rm.parrotmetric.sketch.ProjectedOutline?) =
        if (ref is PlaneRef.OnFace) ({ design.outlineOf(ref, plane, sketch)?.let { com.rm.parrotmetric.sketch.ProjectedOutline(it, false, emptyList()) } })
        else ({ design.sectionThrough(plane, sketch)?.let { com.rm.parrotmetric.sketch.ProjectedOutline(it, true, design.shownLabels(sketch)) } })

    /** The camera as it was when the sketch opened (see NativeCore.currentView). */
    private var viewBeforeSketch: FloatArray? = null

    private fun openSketch(editor: SketchEditor) {
        core.clearSelection()
        // Kept from the first sketch if another opens straight from it.
        if (state.sketch == null) viewBeforeSketch = core.currentView()
        val (yaw, pitch) = viewOf(editor.plane)
        gl { core.viewFrom(yaw, pitch) }
        state = state.copy(sketch = editor, selectedFaces = 0, selectedEdges = 0, selectedAreas = 0)
    }
}
