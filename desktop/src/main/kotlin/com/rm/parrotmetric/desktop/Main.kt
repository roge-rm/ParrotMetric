package com.rm.parrotmetric.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.window.MenuBar
import com.rm.parrotmetric.ui.AppScreen
import com.rm.parrotmetric.ui.Help
import com.rm.parrotmetric.ui.LayoutMode
import com.rm.parrotmetric.ui.Manual
import com.rm.parrotmetric.ui.MenuBridge
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.ui.draganddrop.awtTransferable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.rm.parrotmetric.Core
import com.rm.parrotmetric.app.AppController
import com.rm.parrotmetric.app.FileSink
import com.rm.parrotmetric.app.Http
import com.rm.parrotmetric.app.HttpReply
import com.rm.parrotmetric.app.PlatformFiles
import com.rm.parrotmetric.app.ProjectFile
import com.rm.parrotmetric.app.ProjectFolder
import com.rm.parrotmetric.ui.LaunchSplash
import com.rm.parrotmetric.ui.ModelScreen
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/** Running on Windows, where the app's folders differ. */
private val onWindows = System.getProperty("os.name").orEmpty().startsWith("Windows")

/** The app's own folder: %APPDATA%\ParrotMetric on Windows, else under XDG_DATA_HOME. */
private fun dataFolder(): File {
    val base = if (onWindows) {
        File(System.getenv("APPDATA")?.takeIf { it.isNotBlank() } ?: System.getProperty("user.home"), "ParrotMetric")
    } else {
        File(System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() } ?: (System.getProperty("user.home") + "/.local/share"), "parrotmetric")
    }
    return base.apply { mkdirs() }
}

/**
 * Turns off skiko's vsync on Linux when the screen gives no refresh rate, as on an X server with
 * no monitor. Skiko then limits frames to 0 a second and the window never draws past the first frame.
 */
private fun vsyncWithoutRefreshRate() {
    if (!System.getProperty("os.name").orEmpty().startsWith("Linux") || System.getProperty("skiko.vsync.enabled") != null) return
    val rate = runCatching {
        java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.displayMode.refreshRate
    }.getOrDefault(60)
    if (rate <= 0) System.setProperty("skiko.vsync.enabled", "false")
}

/** Whether the screen is too small for the usual window. */
private fun smallScreen(): Boolean = runCatching {
    val bounds = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
    bounds.width < 1300 || bounds.height < 860
}.getOrDefault(false)

/** An image from the app's resources: parrotmetric-small.png for small uses, parrotmetric.png in full. */
private fun image(name: String): BitmapPainter? = runCatching {
    val bytes = Thread.currentThread().contextClassLoader.getResourceAsStream(name)!!.use { it.readBytes() }
    BitmapPainter(org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap())
}.getOrNull()

private class LocalFile(private val file: File) : FileSink {
    override val name: String get() = file.name
    override suspend fun write(bytes: ByteArray) = withContext(Dispatchers.IO) {
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(file)) {
                file.writeBytes(bytes)
                tmp.delete()
            }
        }.isSuccess
    }
}

/** Files through the system's file dialogs, and the autosave in the app's folder. */
private class DesktopFiles(private val data: File) : PlatformFiles {
    private var folder: String? = null

    private fun dialog(title: String, mode: Int, suggested: String? = null, types: List<String> = emptyList()): File? {
        val d = FileDialog(null as Frame?, title, mode)
        if (types.isNotEmpty()) d.setFilenameFilter { _, n -> types.any { n.endsWith(".$it", ignoreCase = true) } }
        folder?.let { d.directory = it }
        suggested?.let { d.file = it }
        d.isVisible = true
        val name = d.file ?: return null
        folder = d.directory
        return File(d.directory, name)
    }

    override var lastOpened: FileSink? = null
        private set

    override fun open(then: (String, ByteArray?) -> Unit) = open(emptyList(), then)

    override fun open(types: List<String>, then: (String, ByteArray?) -> Unit) {
        val file = dialog("Open", FileDialog.LOAD, types = types) ?: return
        lastOpened = LocalFile(file)
        then(file.name, runCatching { file.readBytes() }.getOrNull())
    }

    override fun create(suggested: String, then: (FileSink) -> Unit) {
        val file = dialog("Save", FileDialog.SAVE, suggested) ?: return
        then(LocalFile(file))
    }

    private val autosave get() = File(data, "autosave.pmet")
    private val settings get() = File(data, "settings.txt")
    override fun readSettings() = settings.takeIf { it.exists() }?.readText()
    override fun today(): String = java.time.LocalDate.now().toString()
    override suspend fun writeSettings(text: String) {
        LocalFile(settings).write(text.encodeToByteArray())
    }
    override fun readAutosave() = autosave.takeIf { it.exists() }?.readText()
    override suspend fun writeAutosave(text: String) {
        LocalFile(autosave).write(text.encodeToByteArray())
    }

    override val hasFolders get() = true

    override fun chooseFolder(then: (String?) -> Unit) {
        val chooser = javax.swing.JFileChooser(folder ?: System.getProperty("user.home")).apply {
            dialogTitle = "Projects folder"
            fileSelectionMode = javax.swing.JFileChooser.DIRECTORIES_ONLY
        }
        val picked = if (chooser.showDialog(null, "Use this folder") == javax.swing.JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
        then(picked?.absolutePath)
    }

    override fun folder(token: String): ProjectFolder? = File(token).takeIf { it.isDirectory }?.let(::LocalFolder)

    override val http: Http = JdkHttp

    private val slicers = Slicers.find(onWindows)
    private val defaultApp = "Open with the default app"

    override val handOffs: List<String> =
        slicers.map { "Open in ${it.name}" } + listOfNotNull(defaultApp.takeIf { java.awt.Desktop.isDesktopSupported() })

    override suspend fun handOff(to: String, name: String, bytes: ByteArray): String? = withContext(Dispatchers.IO) {
        // Kept in the app's folder, where a sandboxed slicer can still read it.
        val file = File(data, "to-slicer").apply { mkdirs() }.resolve(name)
        runCatching { file.writeBytes(bytes) }.onFailure { return@withContext "Couldn't write the file" }
        runCatching {
            val slicer = slicers.firstOrNull { "Open in ${it.name}" == to }
            if (slicer != null) ProcessBuilder(slicer.command + file.path).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
            else java.awt.Desktop.getDesktop().open(file)
            null
        }.getOrElse { "Couldn't open it: ${it.message}" }
    }

    override val deviceName: String
        get() = runCatching { java.net.InetAddress.getLocalHost().hostName }.getOrNull()?.substringBefore('.')?.ifEmpty { null } ?: "this computer"
}

/** HTTP with the JDK's own client, which allows WebDAV's methods. */
private object JdkHttp : Http {
    private val client = java.net.http.HttpClient.newBuilder()
        .connectTimeout(java.time.Duration.ofSeconds(15))
        .followRedirects(java.net.http.HttpClient.Redirect.NORMAL)
        .build()

    override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): HttpReply? =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = java.net.http.HttpRequest.newBuilder(java.net.URI(url))
                    .timeout(java.time.Duration.ofSeconds(60))
                    .method(method, body?.let { java.net.http.HttpRequest.BodyPublishers.ofByteArray(it) } ?: java.net.http.HttpRequest.BodyPublishers.noBody())
                headers.forEach { (k, v) -> request.header(k, v) }
                val reply = client.send(request.build(), java.net.http.HttpResponse.BodyHandlers.ofByteArray())
                HttpReply(reply.statusCode(), reply.body())
            }.getOrNull()
        }
}

/** A projects folder on disk, as a sync client (Nextcloud, Syncthing, Dropbox) keeps. */
private class LocalFolder(private val dir: File) : ProjectFolder {
    override val name: String get() = dir.name

    override suspend fun list() = (dir.listFiles { f -> f.isFile && f.name.endsWith(".pmet", ignoreCase = true) } ?: emptyArray())
        .map { ProjectFile(it.name, it.lastModified()) }
        .sortedByDescending { it.modified }

    override suspend fun read(name: String) = runCatching { File(dir, name).readBytes() }.getOrNull()

    override suspend fun modified(name: String) = File(dir, name).takeIf { it.isFile }?.lastModified()

    override suspend fun write(name: String, bytes: ByteArray): Long? {
        val file = File(dir, name)
        return if (LocalFile(file).write(bytes)) file.lastModified() else null
    }

    override suspend fun rename(from: String, to: String): Boolean {
        val target = File(dir, to)
        return !target.exists() && File(dir, from).renameTo(target)
    }
}

/** Files dropped on the window: each is opened or imported, with the file itself to save back to. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun dropFiles(then: (String, ByteArray?, FileSink) -> Unit): Modifier = Modifier.dragAndDropTarget(
    shouldStartDragAndDrop = { true },
    target = object : androidx.compose.ui.draganddrop.DragAndDropTarget {
        override fun onDrop(event: androidx.compose.ui.draganddrop.DragAndDropEvent): Boolean {
            val transfer = event.awtTransferable
            if (!transfer.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.javaFileListFlavor)) return false
            @Suppress("UNCHECKED_CAST")
            val list = runCatching { transfer.getTransferData(java.awt.datatransfer.DataFlavor.javaFileListFlavor) as List<File> }.getOrNull() ?: return false
            val file = list.firstOrNull { it.isFile } ?: return false
            then(file.name, runCatching { file.readBytes() }.getOrNull(), LocalFile(file))
            return true
        }
    },
)

fun main(args: Array<String>) {
    vsyncWithoutRefreshRate()
    val data = dataFolder()
    val scratch = File(System.getProperty("java.io.tmpdir"), "parrotmetric-" + System.getProperty("user.name")).apply { mkdirs() }
    Core.setScratchDirectory(scratch.path)
    val files = DesktopFiles(data)

    application {
        val window = rememberWindowState(
            size = DpSize(1280.dp, 860.dp),
            placement = if (smallScreen()) WindowPlacement.Maximized else WindowPlacement.Floating,
        )
        var beforeFullscreen by remember { mutableStateOf(window.placement) }
        var fullscreenKeyHeld by remember { mutableStateOf(false) }
        val painter = remember { image("parrotmetric-small.png") }
        val full = remember { image("parrotmetric.png") }
        var running: AppController? = null
        var title by remember { mutableStateOf("ParrotMetric") }
        var frame: java.awt.Window? = null
        // Closing the window saves the design for next time first. A design with a file of its
        // own and changes not written to it asks first.
        val close = close@{
            val a = running
            if (a != null) {
                runBlocking { a.saveNow() }
                if (a.documentDirty) {
                    val choice = javax.swing.JOptionPane.showOptionDialog(
                        frame, "Save the changes to ${a.state.title}?", "ParrotMetric",
                        javax.swing.JOptionPane.YES_NO_CANCEL_OPTION, javax.swing.JOptionPane.QUESTION_MESSAGE, null,
                        arrayOf("Save", "Don't save", "Cancel"), "Save",
                    )
                    if (choice == 0) {
                        if (!runBlocking { a.saveDocument() }) {
                            javax.swing.JOptionPane.showMessageDialog(frame, "Couldn't save the file", "ParrotMetric", javax.swing.JOptionPane.ERROR_MESSAGE)
                            return@close
                        }
                    } else if (choice != 1) return@close
                }
            }
            exitApplication()
        }
        val menu = remember { MenuBridge() }
        Window(
            onCloseRequest = close, title = title, icon = painter, state = window,
            onPreviewKeyEvent = { event ->
                if (event.key != Key.F11) false
                else if (event.type == KeyEventType.KeyUp) {
                    val handled = fullscreenKeyHeld
                    fullscreenKeyHeld = false
                    handled
                } else if (event.type == KeyEventType.KeyDown &&
                    !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed && !event.isShiftPressed
                ) {
                    if (!fullscreenKeyHeld) {
                        if (window.placement == WindowPlacement.Fullscreen) window.placement = beforeFullscreen
                        else {
                            beforeFullscreen = window.placement
                            window.placement = WindowPlacement.Fullscreen
                        }
                    }
                    fullscreenKeyHeld = true
                    true
                } else false
            },
        ) {
            val scope = rememberCoroutineScope()
            lateinit var app: AppController
            val view = remember { DesktopView(onCamera = { app.cameraChanged(it) }, onSelection = { app.selectionChanged(it) }) }
            app = remember { AppController(Core, files, scope, { work -> view.gl(work) }, quitKey = true, quit = close) }
            running = app
            frame = this@Window.window
            LaunchedEffect(app) { snapshotFlow { app.windowTitle }.collect { title = it } }
            // A file named on the command line, as when opened from a file manager.
            LaunchedEffect(Unit) {
                args.firstOrNull()?.let { File(it) }?.takeIf { it.isFile }?.let { app.opened(it.name, runCatching { it.readBytes() }.getOrNull(), LocalFile(it)) }
            }
            MenuBar {
                val actions = app.actions
                val inModel = app.state.screen == AppScreen.Model
                Menu("File") {
                    Item("New\u2003\u2003Ctrl+N", onClick = actions::newDesign)
                    Item("Open…\u2003\u2003Ctrl+O", onClick = actions::openFile)
                    Menu("Open recent", enabled = app.state.projects.isNotEmpty()) {
                        for (p in app.state.projects.take(12)) Item(p.name.removeSuffix(".pmet")) { actions.openProject(p.name) }
                    }
                    Separator()
                    Item("Save\u2003\u2003Ctrl+S", enabled = inModel, onClick = actions::save)
                    Item("Save as…\u2003\u2003Ctrl+Shift+S", enabled = inModel, onClick = actions::saveAs)
                    Separator()
                    Item("Import…", onClick = actions::importFile)
                    Item("Export…\u2003\u2003Ctrl+E", enabled = inModel) { menu.openSheet("export") }
                    Item("Versions…", enabled = inModel) { menu.openSheet("versions") }
                    Separator()
                    Item("Quit\u2003\u2003Ctrl+Q", onClick = actions::quit)
                }
                Menu("Edit") {
                    Item("Undo\u2003\u2003Ctrl+Z", enabled = inModel) { menu.run("Undo") }
                    Item("Redo\u2003\u2003Ctrl+Shift+Z", enabled = inModel) { menu.run("Redo") }
                    Separator()
                    Item("Delete\u2003\u2003Delete", enabled = inModel) { menu.run("Delete") }
                    Separator()
                    Item("Select all\u2003\u2003Ctrl+A", enabled = inModel && app.state.sketch != null) { menu.run("Select all") }
                    Item("Copy\u2003\u2003Ctrl+C", enabled = inModel) { menu.run("Copy", "Copy step") }
                    Item("Paste\u2003\u2003Ctrl+V", enabled = inModel) { menu.run("Paste", "Paste step") }
                    Item("Duplicate\u2003\u2003Ctrl+D", enabled = inModel) { menu.run("Duplicate", "Duplicate step") }
                }
                Menu("View") {
                    Item("Fit the view\u2003\u2003Home", enabled = inModel) { menu.run("Fit the view") }
                    Menu("Standard views", enabled = inModel) {
                        for ((label, key) in listOf("Front" to "1", "Back" to "2", "Top" to "3", "Bottom" to "4", "Left" to "5", "Right" to "6", "Home" to "0"))
                            Item("$label\u2003\u2003$key") { menu.run("$label view") }
                    }
                    CheckboxItem("Full screen\u2003\u2003F11", checked = window.placement == WindowPlacement.Fullscreen, onCheckedChange = {
                        if (it) {
                            beforeFullscreen = window.placement
                            window.placement = WindowPlacement.Fullscreen
                        } else window.placement = beforeFullscreen
                    })
                    Separator()
                    CheckboxItem("Phone layout", checked = app.state.layout == LayoutMode.Phone) {
                        actions.setLayout(if (it) LayoutMode.Phone else LayoutMode.Automatic)
                    }
                    CheckboxItem("Large screen layout", checked = app.state.layout == LayoutMode.Large) {
                        actions.setLayout(if (it) LayoutMode.Large else LayoutMode.Automatic)
                    }
                    Separator()
                    Item("Keys\u2003\u2003?", enabled = inModel) { menu.openKeys() }
                }
                Menu("Help") {
                    Item("Manual\u2003\u2003F1") {
                        Help.reading = null
                        actions.showScreen(AppScreen.Help)
                    }
                    Item("Mouse and keyboard") {
                        Help.reading = Manual.sections.firstOrNull { it.title == "Mouse and keyboard" }
                        actions.showScreen(AppScreen.Help)
                    }
                }
            }
            // Coming back to the window picks up changes another device synced into the projects folder.
            androidx.compose.runtime.DisposableEffect(window) {
                val listener = object : java.awt.event.WindowAdapter() {
                    override fun windowGainedFocus(e: java.awt.event.WindowEvent?) = app.resumed()
                    override fun windowLostFocus(e: java.awt.event.WindowEvent?) { fullscreenKeyHeld = false }
                }
                this@Window.window.addWindowFocusListener(listener)
                onDispose { this@Window.window.removeWindowFocusListener(listener) }
            }
            Box(Modifier.fillMaxSize().then(dropFiles { name, bytes, sink -> app.opened(name, bytes, sink) })) {
                ModelScreen(
                    menu = menu,
                    viewport = { DesktopViewport(view, app::openMenu) { app.design.panel != null } },
                    logo = { painter?.let { Image(it, contentDescription = null, modifier = Modifier.size(34.dp)) } },
                    state = app.state,
                    design = app.design,
                    actions = app.actions,
                    startIcon = full,
                    pointer = true,
                )
                LaunchSplash(full)
            }
        }
    }
}
