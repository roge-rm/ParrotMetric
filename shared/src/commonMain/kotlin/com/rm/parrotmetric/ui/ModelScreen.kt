package com.rm.parrotmetric.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.foundation.clickable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import com.rm.parrotmetric.sketch.SketchPlane
import com.rm.parrotmetric.ui.sketch.SketchTool
import com.rm.parrotmetric.ui.drawing.DrawingState
import com.rm.parrotmetric.ui.drawing.DrawingTool
import com.rm.parrotmetric.ui.design.DesignEditor
import com.rm.parrotmetric.ui.design.FeaturePanel
import com.rm.parrotmetric.ui.design.HistoryEntry
import com.rm.parrotmetric.ui.design.Segmented
import com.rm.parrotmetric.ui.sketch.CameraState
import com.rm.parrotmetric.ui.sketch.PlaneProjection
import com.rm.parrotmetric.ui.sketch.SketchBottom
import com.rm.parrotmetric.ui.sketch.SketchEditor
import com.rm.parrotmetric.ui.sketch.SketchOverlay
import com.rm.parrotmetric.ui.sketch.SketchStatus
import com.rm.parrotmetric.ui.sketch.SketchTopBar
import com.rm.parrotmetric.ui.sketch.SketchToolbar
import kotlinx.coroutines.delay

/** What the model screen shows besides the design itself. */
data class ModelState(
    val title: String = "Untitled",
    val selectedFaces: Int = 0,
    val selectedEdges: Int = 0,
    val selectedAreas: Int = 0,
    val selectedPlanes: Int = 0,
    val selectedCorners: Int = 0,
    val yaw: Float = 0f,
    val pitch: Float = 0f,
    /** The camera as last drawn, for lining the sketch overlay up with the view. */
    val camera: CameraState? = null,
    /** The sketch being edited, if any. */
    val sketch: SketchEditor? = null,
    /** The sculpting session, if any. */
    val sculpt: com.rm.parrotmetric.ui.sculpt.SculptEditor? = null,
    /** Where the right-click menu is open, in pixels on the view, or null. */
    val menu: Offset? = null,
    val layout: LayoutMode = LayoutMode.Automatic,
    val screen: AppScreen = AppScreen.Start,
    /** The autosaved design, for Continue: its title and number of steps. */
    val lastDesign: Pair<String, Int>? = null,
    val detail: DisplayDetail = DisplayDetail.Automatic,
    /** Show navigation help during the first minute of this launch. Saved in Settings. */
    val navigationHints: Boolean = true,
    val mouseStyle: MouseStyle = MouseStyle.RightOrbits,
    /** The mouse wheel zooms towards the pointer, not the centre. */
    val wheelAtPointer: Boolean = true,
    /** The launch-time window, independent of screen changes and the saved preference. */
    val navigationHintActive: Boolean = true,
    /** What Automatic picks on this device, once it's been measured. */
    val autoDetail: DisplayDetail? = null,
    val canQuit: Boolean = false,
    /** Ctrl+Q quits; the desktop app only. */
    val quitKey: Boolean = false,
    /** The projects folder's name, if one is chosen, and the designs in it. */
    val folderName: String? = null,
    val projects: List<com.rm.parrotmetric.app.ProjectFile> = emptyList(),
    /** Whether this platform can have a projects folder. */
    val canChooseFolder: Boolean = false,
    /** Whether this platform can use a WebDAV server as the projects folder, and the last one used. */
    val canUseServer: Boolean = false,
    val server: com.rm.parrotmetric.app.DavLogin? = null,
    /** While a server is being tried, and why it couldn't be used. */
    val connecting: Boolean = false,
    val serverProblem: String? = null,
    /** Apps an export can be handed to, such as slicers. */
    val handOffs: List<String> = emptyList(),
    /** The design's name while asking whether to save its file before another design takes its place. */
    val savePrompt: String? = null,
) {
    /** Anything picked in the view. */
    val hasPick get() = selectedFaces + selectedEdges + selectedAreas + selectedPlanes + selectedCorners > 0
}

/** Which screen layout: by the window's width, or always the phone one or the large-screen one. */
enum class LayoutMode(val label: String) {
    Automatic("Automatic layout"),
    Phone("Phone layout"),
    Large("Large screen layout"),
}

/** What the model screen asks the platform to do. */
interface ModelActions {
    fun newDesign()
    fun openExample(file: String) {}
    fun save()
    fun saveAs()
    fun openFile()
    /** Asks for a mesh or solid file and brings it into the design. */
    fun importFile() = openFile()
    fun export(request: com.rm.parrotmetric.ui.design.ExportRequest)
    fun presentation(light: Int, background: Int, edges: Boolean) {}
    fun savePicture(transparent: Boolean) {}
    /** Asks where to save a file named [name], then writes what [bytes] makes, off the main thread. */
    fun saveFile(name: String, bytes: () -> ByteArray) {}
    /** Asks for a file and calls back with its name and contents (null if unreadable), without opening it as a design. */
    fun readFile(then: (name: String, bytes: ByteArray?) -> Unit) {}
    /** Today, year-month-day, for a drawing's title block. */
    fun today(): String = com.rm.parrotmetric.ui.drawing.DrawingState.today()
    /** Hands the bodies to an app such as a slicer, one of [ModelState.handOffs]. */
    fun handOff(to: String, request: com.rm.parrotmetric.ui.design.ExportRequest) {}
    fun clearSelection()
    /** Selects a body's faces in the view, in place of the selection or with [add] added to it. */
    fun focusGap(a: String, b: String, gap: Double) {}
    fun selectBody(label: String, add: Boolean) {}
    /** Adds the edges running on smoothly from each picked edge. */
    fun chainSelection() {}
    fun fit()
    /** Fits an open sketch in view if any of it has gone past the edges. */
    fun keepSketchInView() {}
    /** The part of the view not under panels, so the model is centred and fitted there: pixels covered at each edge. */
    fun setCovered(left: Float, top: Float, right: Float, bottom: Float) {}
    fun viewFrom(yaw: Float, pitch: Float)
    fun pan(dx: Float, dy: Float)
    fun orbit(dx: Float, dy: Float) {}
    /** Starts sculpting: -1 the picked body, 0 a ball, 1 a block. */
    fun startSculpt(shape: Int) {}
    /** Ends sculpting, keeping what was done or not. */
    fun finishSculpt(keep: Boolean) {}
    fun zoom(factor: Float)
    /** Zooms towards the point under (x, y), pixels on the view, which stays put. */
    fun zoomAt(factor: Float, x: Float, y: Float)
    /** Starts a sketch on a plane, or on the selected flat face when plane is null. */
    fun startSketch(plane: SketchPlane?)
    /** Starts a sketch on a construction plane, by its feature's id. */
    fun startSketchOnPlane(id: Int) {}
    fun finishSketch()
    /** The answer to [ModelState.savePrompt]: 0 Save, 1 Don't save, 2 Cancel. */
    fun answerSavePrompt(choice: Int) {}
    /** Opens a step of the history to change it. */
    fun openHistory(id: Int)
    fun closeMenu()
    fun setLayout(mode: LayoutMode)
    /** Opens the autosaved design. */
    fun continueLast()
    fun showScreen(screen: AppScreen)
    /** Back from settings to the screen before. */
    fun closeSettings()
    fun setDetail(detail: DisplayDetail)
    fun setNavigationHints(enabled: Boolean) {}
    fun setMouseStyle(style: MouseStyle) {}
    fun setWheelAtPointer(enabled: Boolean) {}
    /** Asks for a picture to lay on a plane. */
    fun insertCanvas()
    /** Builds another design into this one: from the projects folder by name, or with null one picked from the files. */
    fun insertDesign(name: String?) {}
    /** Brings inserted designs up to date from their files. */
    fun updateLinks() {}
    /** Gives the design a new name, and its file in the projects folder with it. */
    fun rename(title: String) {}
    /** The camera as it is, to keep as a named view (see Design.NamedView); null where there's no view. */
    fun currentView(): List<Double>? = null
    /** Moves the camera smoothly to a kept view. */
    fun goToView(camera: List<Double>) {}
    fun quit()
    /** Opens a design from the projects folder. */
    fun openProject(name: String) {}
    fun chooseFolder() {}
    fun forgetFolder() {}
    /** Uses a folder on a WebDAV server as the projects folder, if it can be reached. */
    fun useServer(url: String, user: String, password: String) {}
}

/** Whether a key turns on keyboard mode: one from a real keyboard, but not Back or the volume keys, which come from the phone itself. */
internal fun switchesToKeyboard(key: Key, hardware: Boolean) =
    hardware && key != Key.Back && key != Key.VolumeUp && key != Key.VolumeDown && key != Key.VolumeMute

/**
 * The model fills the screen. Along the top: the file menu, the name, undo
 * and redo; the orientation cube below on the right. Along the bottom: the
 * history bar and the tool groups, whose tools open in a sheet above them,
 * or the open feature's panel.
 */
@Composable
fun ModelScreen(
    viewport: @Composable () -> Unit,
    logo: @Composable () -> Unit,
    state: ModelState,
    design: DesignEditor,
    actions: ModelActions,
    /** True where the 3D view is drawn behind the screen (the browser), so the screen leaves it showing. */
    seeThrough: Boolean = false,
    /** The app's icon for the start screen. */
    startIcon: androidx.compose.ui.graphics.painter.Painter? = null,
    /** A keyboard is attached (always so on desktop and in the browser): tools show their keys. */
    hasKeyboard: Boolean = true,
    /** A mouse (desktop and the browser): smaller controls, "click" in hints, the large layout by width alone. */
    pointer: Boolean = false,
    /** The platform's back gesture, where there is one: enabled, then what it does. */
    backHandler: @Composable (Boolean, () -> Unit) -> Unit = { _, _ -> },
    /** Filled with what the platform's menu bar needs, if it has one. */
    menu: MenuBridge? = null,
    /** Whether a key event came from a real keyboard, where the platform can tell an on-screen keyboard's apart. */
    hardwareKey: (androidx.compose.ui.input.key.KeyEvent) -> Boolean = { true },
) {
    var openGroup by remember { mutableStateOf<ToolGroup?>(null) }
    // A sheet over the bottom: the parts list or export.
    var sheet by remember { mutableStateOf<String?>(null) }
    var finder by remember { mutableStateOf(false) }
    var keyList by remember { mutableStateOf(false) }
    // Any key pressed shows the keys, as on a phone with a keyboard plugged in later.
    var keyboard by remember { mutableStateOf(hasKeyboard) }
    val focus = remember { FocusRequester() }
    val chain = remember { FieldChain() }
    // A digit that started a field: the desktop sends it again as typed text, which the field mustn't get twice.
    var started by remember { mutableStateOf<Char?>(null) }
    // A number typed in a sketch when nothing takes one: the Enter after it isn't meant to finish the sketch.
    var strayNumber by remember { mutableStateOf(false) }
    // The screen itself has the keys, not a field in it.
    var screenFocused by remember { mutableStateOf(false) }
    val sketch = state.sketch
    val sculpt = state.sculpt
    val reader = remember { ManualReader() }
    val drawing = if (state.screen == AppScreen.Drawing || state.screen == AppScreen.Help) remember(design) { DrawingState(design) } else null
    fun currentTopic(): Topic? = when {
        state.screen == AppScreen.Settings -> chapter(16).at()
        state.screen == AppScreen.Drawing && drawing != null -> chapter(12).at(when {
            drawing.repairing != null -> "Repairing a dimension"
            drawing.sheetOpen -> "The sheet"
            drawing.tool == DrawingTool.Dimension -> "Dimensions"
            drawing.tool == DrawingTool.Note -> "Notes"
            else -> "Views"
        })
        state.screen != AppScreen.Model -> null
        sculpt != null -> chapter(8).at(if (sculpt.cageBounds != null) "Control cage" else sculpt.brush.label)
        sketch?.editing != null -> chapter(3).at("Dimensions")
        sketch != null -> when (sketch.waiting) {
            is SketchEditor.Waiting.Constrain -> chapter(3).at("Constraints")
            is SketchEditor.Waiting.Repair -> chapter(3).at("Repairing a projected edge")
            is SketchEditor.Waiting.Mirror -> chapter(3).at("Mirror")
            is SketchEditor.Waiting.Corner -> chapter(3).at("Round corner")
            null -> sketchTopic(sketch.tool)
        }
        else -> design.panel?.manualTopic() ?: sheet?.let(::toolTopic)
    }
    fun manual(topic: Topic?) {
        reader.start(topic)
        actions.showScreen(AppScreen.Help)
    }
    val toolHelp = { manual(currentTopic()) }
    val context = ToolContext(state, design, actions) { sheet = it }
    val shortcuts = when {
        state.screen != AppScreen.Model -> emptyList()
        sculpt != null -> sculptShortcuts(sculpt, actions) { keyList = true }
        sketch != null -> sketchShortcuts(sketch, actions, { finder = true }, { keyList = true })
        else -> modelShortcuts(context, { finder = true }, { keyList = true }, design.panel != null, toolHelp)
    }
    if (menu != null) androidx.compose.runtime.SideEffect {
        menu.shortcuts = shortcuts
        menu.openSheet = { sheet = it }
        menu.openKeys = { keyList = true }
        menu.openManual = toolHelp
        menu.openKeyboardHelp = { manual(chapter(15).at()) }
    }
    fun closeSheet() {
        when (sheet) {
            "measure" -> design.stopMeasuring()
            "section" -> design.stopSection()
            "printcheck", "surfacecheck" -> design.stopPrintCheck()
        }
        sheet = null
    }
    // Esc, Backspace or Back: closes or cancels the nearest thing. False if there was nothing.
    fun escape(): Boolean {
        when {
            finder -> finder = false
            keyList -> keyList = false
            state.screen == AppScreen.Help -> if (!reader.back()) actions.closeSettings()
            state.screen == AppScreen.Settings -> actions.closeSettings()
            state.screen != AppScreen.Model -> return false
            sketch != null -> when {
                sketch.editing != null -> sketch.cancelDimension()
                // The size offered for what was just drawn goes, and so does the line being drawn.
                sketch.placed != null -> { sketch.dropPlaced(); if (sketch.pending.isNotEmpty()) sketch.endDrawing() }
                sketch.textEdit != null -> sketch.cancelText()
                sketch.dropTyped() -> {}
                sketch.pending.isNotEmpty() -> sketch.endDrawing()
                sketch.waiting != null -> sketch.cancelWaiting()
                sketch.selection.isNotEmpty() -> sketch.clearSelection()
                sketch.tool != SketchTool.Select -> sketch.selectTool(SketchTool.Select)
                else -> return false
            }
            state.menu != null -> actions.closeMenu()
            design.panel != null -> { focus.requestFocus(); design.cancelPanel() }
            sheet != null -> closeSheet()
            openGroup != null -> openGroup = null
            state.selectedFaces + state.selectedEdges + state.selectedAreas + state.selectedPlanes + state.selectedCorners > 0 -> actions.clearSelection()
            else -> return false
        }
        return true
    }
    // Back, past what Esc closes: out of the drawing or the sketch, then to the start screen.
    backHandler(state.screen != AppScreen.Start) {
        if (state.screen == AppScreen.Drawing) actions.showScreen(AppScreen.Model)
        else if (!escape()) {
            if (sculpt != null) actions.finishSculpt(true)
            else if (sketch != null) actions.finishSketch() else actions.showScreen(AppScreen.Start)
        }
    }
    // The Chain button only waits while edges are selected, on this screen and design.
    // Keys come here when no field is focused, so the screen's own focus has to come back after fields and dialogs close.
    LaunchedEffect(state.screen, sketch, design.panel, sketch?.editing, sketch?.textEdit, finder, keyList, sheet) {
        if (!finder && sketch?.editing == null && sketch?.textEdit == null && !chain.focused) focus.requestFocus()
    }
    val keys = Modifier
        .onPreviewKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown && e.type != KeyEventType.KeyUp) {
                val again = started != null && typedChar(e) == started
                started = null
                return@onPreviewKeyEvent again
            }
            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            started = null
            if (switchesToKeyboard(e.key, hardwareKey(e))) keyboard = true
            val name = keyName(e) ?: return@onPreviewKeyEvent false
            if (name == "Esc") return@onPreviewKeyEvent escape()
            if (name == "F1" && !finder && !keyList) {
                if (state.screen != AppScreen.Help) toolHelp()
                return@onPreviewKeyEvent true
            }
            if (name == "Ctrl+Q" && state.quitKey) {
                actions.quit()
                return@onPreviewKeyEvent true
            }
            if (state.screen == AppScreen.Start && !finder && !keyList) {
                when (name) {
                    "Ctrl+N" -> { actions.newDesign(); return@onPreviewKeyEvent true }
                    "Ctrl+O" -> { actions.openFile(); return@onPreviewKeyEvent true }
                }
            }
            if (finder || keyList || state.screen != AppScreen.Model) return@onPreviewKeyEvent false
            when {
                name == "Ctrl+Enter" && sketch != null -> { actions.finishSketch(); true }
                name == "Ctrl+Enter" && design.panel != null -> { focus.requestFocus(); design.confirmPanel(); true }
                name == "Enter" && sketch != null -> when {
                    sketch.editing != null || sketch.textEdit != null -> false
                    // In a size field, Enter sets the sizes.
                    sketch.placed != null && !screenFocused -> false
                    sketch.applyTyped() -> true
                    sketch.pending.isNotEmpty() -> { sketch.endDrawing(); true }
                    strayNumber -> { strayNumber = false; true }
                    // Something else has the keys, such as a menu.
                    !screenFocused -> false
                    // Nothing is being drawn: Ctrl+Enter finishes the sketch, Enter doesn't.
                    else -> true
                }
                name == "Enter" && design.panel != null -> {
                    // Typed into a field: Enter applies it and the panel stays. Otherwise Enter is Done.
                    val typed = chain.focusedField()?.takeIf { it.pending() }
                    if (typed != null) typed.apply()
                    else {
                        focus.requestFocus()
                        design.confirmPanel()
                    }
                    true
                }
                name == "Tab" || name == "Shift+Tab" -> {
                    val back = name.startsWith("Shift")
                    sketch?.typedNext(back) == true || (chain.any && chain.next(back))
                }
                // The size just drawn has the keys until it's touched, but a tool's or constraint's key still works unless a parameter name starts with it.
                sketch != null && sketch.placed != null && sketch.placedUntouched && sketch.placedFocused &&
                    name.removePrefix("Shift+").let { it.length == 1 && it[0].isLetter() && !sketch.startsName(it[0]) } &&
                    shortcuts.any { name in it.keys && it.enabled } -> {
                    started = typedChar(e)
                    focus.requestFocus()
                    shortcuts.press(name)
                }
                // A field keeps its own undo, copy, paste and select all.
                name in fieldKeys && (Typing.active || chain.focused) -> false
                name.startsWith("Ctrl+") -> shortcuts.press(name)
                else -> false
            }
        }
        .onKeyEvent { e ->
            // Only keys no field took; a field on the desktop lets key presses through, keeping the typed text.
            if (e.type != KeyEventType.KeyDown || !screenFocused || Typing.active || finder || keyList || state.screen != AppScreen.Model) return@onKeyEvent false
            val name = keyName(e)
            val c = typedChar(e)
            // A sheet with fields is open: what's typed goes into it, not to the tools.
            if (sketch != null && (sketch.editing != null || sketch.textEdit != null || sketch.transform != null)) {
                if (c != null && c != ' ') {
                    sketch.fieldKey?.invoke(c) ?: chain.startFirst(c)
                    return@onKeyEvent true
                }
            }
            if (sketch != null && sketch.editing == null && sketch.textEdit == null) {
                if (c != null && sketch.typeKey(c)) return@onKeyEvent true
                if (c != null && startsNumber(c)) {
                    strayNumber = true
                    return@onKeyEvent true
                }
                if (name == "Backspace") return@onKeyEvent when {
                    sketch.typedBackspace() -> true
                    sketch.selection.isNotEmpty() && sketch.tool == SketchTool.Select -> { sketch.deleteSelection(); true }
                    else -> escape()
                }
            }
            // A digit, or the first letter of a parameter's name, starts the panel's first size.
            val startsSize = c != null && (startsNumber(c) || design.design.parameters.any { it.name.startsWith(c) })
            if (sketch == null && design.panel != null && startsSize && chain.startFirst(c!!)) {
                started = c
                return@onKeyEvent true
            }
            if (name == "Backspace") return@onKeyEvent escape()
            name != null && shortcuts.press(name)
        }
        .onFocusChanged { screenFocused = it.isFocused }
        .focusRequester(focus)
        .focusable()
    // Moving between pages drops the button that had focus, so keys come back here.
    LaunchedEffect(state.screen, reader.page) {
        if (state.screen == AppScreen.Help && reader.page.view != ManualView.Search) focus.requestFocus()
    }
    // When a sketch's size or dimension fields close, the keys go back to the sketch.
    val sketchFields = sketch != null && (sketch.editing != null || sketch.placed != null || sketch.textEdit != null)
    LaunchedEffect(sketchFields) { if (sketch != null && !sketchFields) focus.requestFocus() }
    LaunchedEffect(sketch?.resized) { if ((sketch?.resized ?: 0) > 0) actions.keepSketchInView() }
    // A press on the model takes keys back from any field.
    val refocus = Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                if (e.type == PointerEventType.Press) {
                    focus.requestFocus()
                    strayNumber = false
                }
            }
        }
    }
    Words.pointer = pointer
    MouseSettings.style = state.mouseStyle
    MouseSettings.wheelAtPointer = state.wheelAtPointer
    androidx.compose.runtime.CompositionLocalProvider(LocalToolHelp provides toolHelp, LocalSizes provides if (pointer) Sizes.compact else Sizes.touch) {
    MaterialTheme(colorScheme = Palette.scheme) {
        // The view stays put while the controls over it change, so it keeps its GL context.
        BoxWithConstraints((if (seeThrough) Modifier.fillMaxSize() else Modifier.fillMaxSize().background(Palette.ground)).then(keys)) {
            val screenHeight = maxHeight
            val expanded = when (state.layout) {
                // Wide but short, like a small tablet on its side, gets the phone layout: the toolbar would take half the height.
                LayoutMode.Automatic -> maxWidth >= 840.dp && (pointer || maxHeight >= 640.dp)
                LayoutMode.Phone -> false
                LayoutMode.Large -> true
            }
            // With a mouse on the large layout the sketch gets a toolbar along the top and the parts and history stay up.
            val bigSketch = expanded && pointer
            val countInBar = maxWidth >= 560.dp && maxWidth > maxHeight
            Box(Modifier.fillMaxSize().then(refocus)) { viewport() }
            state.savePrompt?.let { SavePrompt(it, actions::answerSavePrompt) }
            if (state.screen == AppScreen.Start) {
                StartScreen(startIcon, state, actions)
                return@BoxWithConstraints
            }
            // A press anywhere on these takes keys back, so Esc still works after a button goes away.
            if (state.screen == AppScreen.Settings) {
                Box(Modifier.fillMaxSize().then(refocus)) { SettingsScreen(state, actions, actions::closeSettings) }
                return@BoxWithConstraints
            }
            if (state.screen == AppScreen.Help) {
                HelpScreen(reader, actions::closeSettings) { file ->
                    if (design.panel != null) actions.showScreen(AppScreen.Model) else actions.closeSettings()
                    closeSheet()
                    openGroup = null
                    design.leavePanel { actions.openExample(file) }
                }
                return@BoxWithConstraints
            }
            if (state.screen == AppScreen.Drawing) {
                com.rm.parrotmetric.ui.drawing.DrawingScreen(design, state.title, actions, checkNotNull(drawing))
                return@BoxWithConstraints
            }
            // The open panel's drag handle, over the view and under the panels.
            if (sketch == null && sculpt == null && design.panel != null) state.camera?.let {
                com.rm.parrotmetric.ui.design.DragHandleLayer(design, it, touch = !pointer) {
                    focus.requestFocus()
                    strayNumber = false
                }
            }
            androidx.compose.runtime.CompositionLocalProvider(LocalFieldChain provides chain, LocalKeyboard provides keyboard, LocalNumberPad provides !keyboard) {
            state.menu?.let { at -> SelectionMenu(at, context, actions::closeMenu) }
            if (sculpt != null) {
                Box(Modifier.fillMaxSize().then(refocus)) { com.rm.parrotmetric.ui.sculpt.SculptOverlay(sculpt, actions, state.camera) }
                Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                    com.rm.parrotmetric.ui.sculpt.SculptTopBar(sculpt, actions::fit, actions::finishSculpt)
                    Box(Modifier.weight(1f).fillMaxWidth().openArea(actions)) {
                        Box(Modifier.align(Alignment.TopCenter).padding(top = 6.dp)) { Message(design) }
                    }
                    com.rm.parrotmetric.ui.sculpt.SculptBottom(sculpt, expanded)
                }
            } else if (sketch != null) {
                var freeArea by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
                state.camera?.let {
                    Box(Modifier.fillMaxSize().then(refocus)) {
                        SketchOverlay(sketch, PlaneProjection(it, sketch.plane), actions::pan, actions::zoom, actions::zoomAt, dimensionPopup = bigSketch, freeArea = freeArea)
                    }
                }
                Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                    SketchTopBar(sketch, actions::fit, actions::finishSketch, countInBar)
                    if (bigSketch) {
                        SketchToolbar(sketch)
                        // Parts on the left and history along the bottom stay in view; history only shows here.
                        Row(Modifier.weight(1f).fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.width(300.dp)) { com.rm.parrotmetric.ui.design.PartsSheet(design, docked = true, onSelect = actions::selectBody) {} }
                            Box(Modifier.weight(1f).fillMaxHeight().onGloballyPositioned { freeArea = it.boundsInRoot() }.steadyOpenArea(actions, sketch)) {
                                SketchStatus(sketch, Modifier.align(Alignment.TopCenter), countInBar)
                            }
                        }
                        Box(Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp).alpha(0.7f)) {
                            HistoryBar(design, actions, rows = true)
                            // Opening a step would leave the sketch, so the list is for looking at.
                            Box(Modifier.matchParentSize().pointerInput(Unit) {
                                awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
                            })
                        }
                    } else Box(Modifier.weight(1f).fillMaxWidth().steadyOpenArea(actions, sketch)) {
                        SketchStatus(sketch, Modifier.align(Alignment.TopCenter).padding(top = 6.dp), countInBar)
                    }
                    SketchBottom(sketch, expanded, toolbar = bigSketch)
                }
            } else if (expanded) {
                ExpandedModel(logo, state, design, actions, sheet) { sheet = it }
            } else Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                // No Sketch button here to drop down: its planes are in the Sketch sheet.
                if (design.sketchMenu) LaunchedEffect(Unit) {
                    design.sketchMenu = false
                    openGroup = ToolGroup.Sketch
                }
                TopBar(logo, state, design, actions, sheet == "presentation", onParts = { sheet = if (sheet == "parts") null else "parts" }, onExport = { sheet = "export" }, onVersions = { sheet = "versions" })
                Box(Modifier.weight(1f).fillMaxWidth().openArea(actions)) {
                    NavigationHint(state, Modifier.align(Alignment.BottomCenter).padding(8.dp))
                    Column(
                        Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(color = Palette.surface.copy(alpha = 0.72f), shape = RoundedCornerShape(18.dp)) {
                            OrientationCube(state.yaw, state.pitch, actions::viewFrom, size = 72.dp)
                        }
                        Surface(color = Palette.surface.copy(alpha = 0.72f), shape = RoundedCornerShape(14.dp)) {
                            Tip("Fit the view", fitKey) { IconButton(onClick = actions::fit, Modifier.focusProperties { canFocus = false }) { Icon(Icons.fit, "Fit the model in view", tint = Palette.text) } }
                        }
                        ViewsButton(design, actions)
                    }
                    Column(Modifier.align(Alignment.TopCenter).padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SelectionChip(state, actions)
                        IsolatedChip(design)
                        Message(design)
                    }
                }
                // A number pad docked at the bottom lifts what's here above it, so the field being typed in stays in view.
                val padLift = com.rm.parrotmetric.ui.rememberPadLift()
                androidx.compose.runtime.CompositionLocalProvider(com.rm.parrotmetric.ui.LocalPadLift provides padLift) {
                Column(Modifier.imePadding().padding(start = 10.dp, end = 10.dp, bottom = 10.dp).padding(bottom = with(LocalDensity.current) { padLift.held.toDp() }), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (design.panel != null) {
                        // Kept to under a third of the screen, so the model stays in view above it.
                        FeaturePanel(design, actions = actions, maxHeight = (screenHeight * 0.3f).coerceIn(160.dp, 400.dp))
                    } else if (sheet == "parts") {
                        com.rm.parrotmetric.ui.design.PartsSheet(design, onSelect = actions::selectBody) { sheet = null }
                    } else if (sheet == "measure") {
                        com.rm.parrotmetric.ui.design.MeasureSheet(design) { design.stopMeasuring(); sheet = null }
                    } else if (sheet == "section") {
                        com.rm.parrotmetric.ui.design.SectionSheet(design) { design.stopSection(); sheet = null }
                    } else if (sheet == "presentation") {
                        com.rm.parrotmetric.ui.design.PresentationSheet(actions) { sheet = null }
                    } else if (sheet == "surfacecheck") {
                        com.rm.parrotmetric.ui.design.SurfaceCheckSheet(design) { design.stopPrintCheck(); sheet = null }
                    } else if (sheet == "printcheck") {
                        com.rm.parrotmetric.ui.design.PrintCheckSheet(design) { design.stopPrintCheck(); sheet = null }
                    } else if (sheet == "interference" || sheet == "clearance") {
                        com.rm.parrotmetric.ui.design.InterferenceSheet(design, actions, sheet == "clearance") { sheet = null }
                    } else if (sheet == "insert") {
                        com.rm.parrotmetric.ui.design.InsertSheet(state.projects.map { it.name }, actions::insertDesign, actions::updateLinks) { sheet = null }
                    } else if (sheet == "partslist") {
                        com.rm.parrotmetric.ui.design.PartsListSheet(design) { sheet = null }
                    } else if (sheet == "versions") {
                        com.rm.parrotmetric.ui.design.VersionsSheet(design, state.title, actions::today) { sheet = null }
                    } else if (sheet == "parameters") {
                        com.rm.parrotmetric.ui.design.ParametersSheet(design, actions) { sheet = null }
                    } else if (sheet == "export") {
                        com.rm.parrotmetric.ui.design.ExportSheet(design, { sheet = null }, state.handOffs, { to, r -> actions.handOff(to, r); sheet = null }) { actions.export(it); sheet = null }
                    } else {
                        AnimatedVisibility(
                            visible = openGroup != null,
                            enter = expandVertically(tween(220)) + fadeIn(tween(220)),
                            exit = shrinkVertically(tween(180)) + fadeOut(tween(180)),
                        ) {
                            openGroup?.let { ToolSheet(it, state, design, actions, onSheet = { name -> sheet = name }) { openGroup = null } }
                        }
                        if (openGroup == null) HistoryBar(design, actions, rows = false)
                        GroupBar(openGroup) { openGroup = if (openGroup == it) null else it }
                    }
                }
                }
            }
            com.rm.parrotmetric.ui.design.StepRenameDialog(design)
            if (finder) ToolFinder(shortcuts) { finder = false }
            if (keyList) KeyList(shortcuts) { keyList = false }
            design.leaving?.let { go ->
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { design.leaving = null },
                    title = { Text("Drop the open step?") },
                    text = { Text("It isn't ready to keep yet.") },
                    confirmButton = { TextButton(onClick = { design.leaving = null; design.cancelPanel(); go() }) { Text("Drop it", color = Palette.orange) } },
                    dismissButton = { TextButton(onClick = { design.leaving = null }) { Text("Keep editing", color = Palette.mint) } },
                    containerColor = Palette.raised,
                )
            }
            }
        }
    }
    }
}

/** Asks whether to save the design's file before another design takes its place: 0 Save, 1 Don't save, 2 Cancel. */
@Composable
private fun SavePrompt(title: String, answer: (Int) -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { answer(2) },
        title = { Text("Save the changes to $title?") },
        confirmButton = { TextButton(onClick = { answer(0) }) { Text("Save", color = Palette.mint) } },
        dismissButton = {
            Row {
                TextButton(onClick = { answer(1) }) { Text("Don't save", color = Palette.orange) }
                TextButton(onClick = { answer(2) }) { Text("Cancel", color = Palette.mint) }
            }
        },
        containerColor = Palette.raised,
    )
}

/** Keep mouse navigation discoverable even without a middle mouse button. */
@Composable
private fun NavigationHint(state: ModelState, modifier: Modifier = Modifier) {
    if (LocalKeyboard.current && state.navigationHints && state.navigationHintActive) {
        Text(
            "${state.mouseStyle.hint} · Scroll: zoom · $fitKey: fit",
            modifier.clip(RoundedCornerShape(8.dp)).background(Palette.surface.copy(alpha = 0.85f))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            fontSize = 12.sp,
            color = Palette.muted,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

/** Tells the view which part of it isn't under panels, so the model is centred and fitted there. */
private fun Modifier.openArea(actions: ModelActions) = onGloballyPositioned { c ->
    val root = c.findRootCoordinates().size
    val b = c.boundsInRoot()
    actions.setCovered(b.left, b.top, root.width - b.right, root.height - b.bottom)
}

/**
 * As [openArea], but taken once for each [key] and again only when the window changes size,
 * so rows coming and going under a sketch don't slide the drawing about.
 */
@Composable
private fun Modifier.steadyOpenArea(actions: ModelActions, key: Any): Modifier {
    var at by remember(key) { mutableStateOf<androidx.compose.ui.unit.IntSize?>(null) }
    return onGloballyPositioned { c ->
        val root = c.findRootCoordinates().size
        if (root == at) return@onGloballyPositioned
        at = root
        val b = c.boundsInRoot()
        actions.setCovered(b.left, b.top, root.width - b.right, root.height - b.bottom)
    }
}

/** Keys a text field handles itself when it has focus. */
private val fieldKeys = setOf("Ctrl+Z", "Ctrl+Shift+Z", "Ctrl+Y", "Ctrl+A", "Ctrl+C", "Ctrl+V", "Ctrl+X")

/** True when tools should show their keys. */
val LocalKeyboard = androidx.compose.runtime.compositionLocalOf { false }

@Composable
private fun TopBar(logo: @Composable () -> Unit, state: ModelState, design: DesignEditor, actions: ModelActions, presenting: Boolean, onParts: () -> Unit, onExport: () -> Unit, onVersions: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val help = LocalToolHelp.current
    design.version
    val bodies = design.built?.bodies?.size ?: 0
    val bar = if (presenting) Modifier.background(Palette.ground) else Modifier
    Row(bar.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box {
            Tip("Menu") { IconButton(onClick = { menu = true }) { logo() } }
            DropdownMenu(menu, onDismissRequest = { menu = false }, containerColor = Palette.raised) {
                MenuRow({ Text("New") }, onClick = { menu = false; actions.newDesign() }, leadingIcon = { Icon(Icons.newFile, null, tint = Palette.mint) })
                MenuRow({ Text("Open…") }, onClick = { menu = false; actions.openFile() }, leadingIcon = { Icon(Icons.open, null, tint = Palette.mint) })
                MenuRow({ Text("Save") }, onClick = { menu = false; actions.save() }, leadingIcon = { Icon(Icons.save, null, tint = Palette.mint) })
                MenuRow({ Text("Save as…") }, onClick = { menu = false; actions.saveAs() }, leadingIcon = { Icon(Icons.save, null, tint = Palette.mint) })
                MenuRow({ Text("Export…") }, onClick = { menu = false; onExport() }, leadingIcon = { Icon(Icons.export, null, tint = Palette.mint) })
                MenuRow({ Text("Versions…") }, onClick = { menu = false; onVersions() }, leadingIcon = { Icon(Icons.versions, null, tint = Palette.mint) })
                androidx.compose.material3.HorizontalDivider(color = Palette.line)
                MenuRow({ Text("Settings…") }, onClick = { menu = false; actions.showScreen(AppScreen.Settings) }, leadingIcon = { Icon(Icons.parameters, null, tint = Palette.mint) })
                MenuRow({ Text("Help") }, onClick = { menu = false; help() }, leadingIcon = { Icon(Icons.help, null, tint = Palette.mint) })
                MenuRow({ Text("Main menu") }, onClick = { menu = false; actions.showScreen(AppScreen.Start) }, leadingIcon = { Icon(Icons.close, null, tint = Palette.mint) })
            }
        }
        Column(Modifier.weight(1f).padding(start = 2.dp)) {
            var renaming by remember { mutableStateOf(false) }
            Text(
                state.title, Modifier.clickable { renaming = true }, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Palette.text, maxLines = 1,
            )
            if (renaming) com.rm.parrotmetric.ui.design.NameDialog("Rename", state.title, { renaming = false }) { renaming = false; actions.rename(it) }
            val triangles = design.triangles
            Text(
                when {
                    design.busy -> "Working…"
                    bodies == 0 -> "Nothing yet"
                    else -> (if (bodies == 1) "1 body" else "$bodies bodies") + if (triangles > 0) ", $triangles triangles" else ""
                },
                fontSize = 12.sp,
                color = Palette.muted,
                maxLines = 1,
            )
        }
        val keepKeys = Modifier.focusProperties { canFocus = false }
        Tip("Parts list") { IconButton(onClick = onParts, keepKeys) { Icon(Icons.parts, "Parts list", tint = Palette.text) } }
        Tip("Undo", "Ctrl+Z") { IconButton(onClick = design::undo, keepKeys, enabled = design.canUndo) { Icon(Icons.undo, "Undo", tint = if (design.canUndo) Palette.text else Palette.faint) } }
        Tip("Redo", "Ctrl+Shift+Z") { IconButton(onClick = design::redo, keepKeys, enabled = design.canRedo) { Icon(Icons.redo, "Redo", tint = if (design.canRedo) Palette.text else Palette.faint) } }
    }
}

@Composable
private fun Message(design: DesignEditor) {
    val message = design.message
    AnimatedVisibility(message != null, enter = fadeIn(tween(150)), exit = fadeOut(tween(300))) {
        Surface(color = Color(0xFF3A2C24), contentColor = Color(0xFFFFB48C), shape = RoundedCornerShape(15.dp)) {
            Text(message.orEmpty(), Modifier.padding(horizontal = 12.dp, vertical = 6.dp), fontSize = 13.sp)
        }
    }
    LaunchedEffect(message) {
        if (message != null) {
            delay(3000)
            design.message = null
        }
    }
}

/** While bodies are isolated: how many, and a button to show them all again. */
@Composable
private fun IsolatedChip(design: DesignEditor) {
    design.version
    val count = design.design.isolated.size
    AnimatedVisibility(count > 0, enter = fadeIn(tween(150)), exit = fadeOut(tween(150))) {
        Surface(color = Palette.raised, contentColor = Palette.text, shape = RoundedCornerShape(18.dp)) {
            Row(Modifier.height(36.dp).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (count == 1) "1 body isolated" else "$count bodies isolated", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = design::showAll) { Text("Show all", color = Palette.mint, fontSize = 13.sp) }
            }
        }
    }
}

@Composable
private fun SelectionChip(state: ModelState, actions: ModelActions) {
    val parts = buildList {
        if (state.selectedFaces > 0) add(if (state.selectedFaces == 1) "1 face" else "${state.selectedFaces} faces")
        if (state.selectedEdges > 0) add(if (state.selectedEdges == 1) "1 edge" else "${state.selectedEdges} edges")
        if (state.selectedAreas > 0) add(if (state.selectedAreas == 1) "1 area" else "${state.selectedAreas} areas")
        if (state.selectedPlanes > 0) add(if (state.selectedPlanes == 1) "1 plane" else "${state.selectedPlanes} planes")
        if (state.selectedCorners > 0) add(if (state.selectedCorners == 1) "1 corner" else "${state.selectedCorners} corners")
    }
    AnimatedVisibility(parts.isNotEmpty(), enter = fadeIn(tween(150)), exit = fadeOut(tween(150))) {
        Surface(color = Color(0xFF3A2C24), contentColor = Color(0xFFFFB48C), shape = RoundedCornerShape(18.dp)) {
            Row(Modifier.height(36.dp).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(parts.joinToString(", "), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                // Touch only: the same as a long press on each picked edge.
                if (!LocalSizes.current.compact && state.selectedEdges > 0) TextButton(onClick = actions::chainSelection) {
                    Text("Chain", color = Color(0xFFFFB48C), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Tip("Clear the selection", "Esc") {
                    IconButton(onClick = actions::clearSelection, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.close, "Clear the selection", Modifier.size(14.dp))
                    }
                }
            }
        }
    }
}

/**
 * The history: each step as a chip with its name when they all fit across;
 * when they don't, just their icons, the name in a tooltip and at the top of
 * the menu. With [rows] they wrap onto up to three rows before the bar
 * scrolls; on a phone they stay in one row that scrolls.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun HistoryBar(design: DesignEditor, actions: ModelActions, rows: Boolean) {
    design.version
    design.built
    val history = design.history()
    val marker = design.design.marker
    val scroll = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val room = maxWidth.value - 8
        // On touch each chip also has the ⋮ button.
        val touch = !LocalSizes.current.compact
        val named = history.sumOf { 48.0 + (if (touch) 12 else 0) + it.name.length * 7.5 } + 24
        val icon = if (touch) 62.0 else 42.0
        val perRow = ((room - 24) / icon).toInt().coerceAtLeast(1)
        val showNames = named <= room
        val wrap = rows && !showNames && history.size <= perRow * 3
        // New steps come in at the end, so keep the end in view as the history grows.
        LaunchedEffect(history.size, wrap) { if (!wrap) scroll.animateScrollTo(scroll.maxValue) }
        val chips: @Composable () -> Unit = {
            history.forEachIndexed { index, entry ->
                if (index == marker) Marker(design, history.size)
                HistoryChip(design, actions, entry, index, showNames)
            }
            if (marker >= history.size && history.isNotEmpty()) Marker(design, history.size)
        }
        if (wrap) androidx.compose.foundation.layout.FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) { chips() }
        else Row(
            Modifier.fillMaxWidth().sideways(scroll).padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { chips() }
    }
}

/** One step: its icon, and its name when [showName]; a tap opens it, a long press or right-click its menu. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryChip(design: DesignEditor, actions: ModelActions, entry: HistoryEntry, index: Int, showName: Boolean) {
    var menu by remember(entry.id) { mutableStateOf(false) }
    // On touch the menu has a button too, as a long press isn't easy to find.
    val dots = !LocalSizes.current.compact
    val group = when (entry.kind) {
        HistoryEntry.Kind.Sketch -> ToolGroup.Sketch
        HistoryEntry.Kind.Modify -> ToolGroup.Modify
        HistoryEntry.Kind.Construct -> ToolGroup.Construct
        else -> ToolGroup.Create
    }
    val chip: @Composable () -> Unit = {
        Row(
            Modifier.alpha(if (entry.active && !entry.off) 1f else 0.4f)
                .clip(RoundedCornerShape(18.dp))
                .background(Palette.surface)
                .then(
                    when {
                        entry.error != null -> Modifier.border(1.5.dp, Palette.orange, RoundedCornerShape(18.dp))
                        entry.warning != null -> Modifier.border(1.5.dp, Palette.construct, RoundedCornerShape(18.dp))
                        else -> Modifier
                    },
                )
                // A right-click opens the menu too, as a long press does.
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                            if (e.type == androidx.compose.ui.input.pointer.PointerEventType.Press && e.buttons.isSecondaryPressed) {
                                e.changes.forEach { it.consume() }
                                menu = true
                            }
                        }
                    }
                }
                .combinedClickable(
                    onClick = { (entry.error ?: entry.warning)?.let { design.message = it }; actions.openHistory(entry.id) },
                    onLongClick = { menu = true },
                )
                .height(36.dp)
                .then(if (showName) Modifier.padding(start = 9.dp, end = if (dots) 0.dp else 12.dp) else Modifier.width(if (dots) 56.dp else 36.dp)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (showName) Arrangement.Start else Arrangement.Center,
        ) {
            Icon(entry.tool?.let { Tools.byId(it) }?.icon ?: group.icon, entry.name, Modifier.size(if (showName) 15.dp else 17.dp), tint = if (entry.error != null) Palette.orange else group.colour)
            if (showName) {
                Spacer(Modifier.width(6.dp))
                Text(
                    entry.name, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Palette.text, maxLines = 1,
                    textDecoration = if (entry.off) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                )
            }
            if (dots) Box(Modifier.width(24.dp).fillMaxHeight().clickable { menu = true }, contentAlignment = Alignment.Center) {
                Text("\u22EE", fontSize = 16.sp, color = Palette.muted)
            }
        }
    }
    Box {
        if (showName) chip() else com.rm.parrotmetric.ui.sketch.Named(entry.name) { chip() }
        DropdownMenu(menu, onDismissRequest = { menu = false }, containerColor = Palette.raised) {
            if (!showName) Text(entry.name, Modifier.padding(horizontal = 16.dp, vertical = 6.dp), fontSize = 13.sp, color = Palette.muted, fontWeight = FontWeight.SemiBold)
            MenuRow({ Text("Edit") }, onClick = { menu = false; actions.openHistory(entry.id) })
            MenuRow({ Text("Rename…") }, onClick = { menu = false; design.renamingStep = entry.id })
            if (entry.kind == HistoryEntry.Kind.Sketch) MenuRow(
                { Text("Move to picked face") }, onClick = { menu = false; design.moveSketch(entry.id) }, enabled = design.hasPickedPlane(),
            )
            if (entry.kind == HistoryEntry.Kind.Sketch) MenuRow(
                { Text("Save as DXF…") },
                onClick = { menu = false; design.sketchDxf(entry.id)?.let { text -> actions.saveFile("${entry.name}.dxf") { text.encodeToByteArray() } } },
            )
            if (design.design.feature(entry.id) is com.rm.parrotmetric.design.SheetMetalFeature) MenuRow(
                { Text("Save flat pattern as DXF…") },
                onClick = {
                    menu = false
                    design.flatDxf(entry.id)?.let { text -> actions.saveFile("${entry.name}.dxf") { text.encodeToByteArray() } }
                },
            )
            MenuRow({ Text(if (entry.active) "Roll back to here" else "Roll forward to here") }, onClick = { menu = false; design.rollToStep(entry.id) })
            MenuRow({ Text(if (entry.off) "Turn on" else "Turn off") }, onClick = { menu = false; design.leavePanel { design.setOff(entry.id, !entry.off) } })
            MenuRow({ Text("Delete") }, onClick = { menu = false; design.leavePanel { design.delete(entry.id) } })
        }
    }
}

/** The rollback marker: after the last feature built. Tapping it when it's rolled back rolls it forward to the end. */
@Composable
private fun Marker(design: DesignEditor, total: Int) {
    Box(
        Modifier.width(18.dp).height(40.dp).clip(RoundedCornerShape(6.dp))
            .combinedClickableCompat { if (design.design.marker < total) design.rollToEnd() },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.width(6.dp).height(38.dp).clip(RoundedCornerShape(3.dp)).background(Palette.orange))
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onClick: () -> Unit) = this.combinedClickable(onClick = onClick)

@Composable
private fun GroupBar(open: ToolGroup?, onGroup: (ToolGroup) -> Unit) {
    Surface(color = Palette.surface, shape = RoundedCornerShape(26.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp)) {
            for (g in ToolGroup.entries) {
                val active = g == open
                Surface(
                    onClick = { onGroup(g) },
                    modifier = Modifier.weight(1f).height(64.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = if (active) g.colour.copy(alpha = 0.16f) else Color.Transparent,
                    contentColor = if (active) g.colour else Palette.text,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(g.icon, null, Modifier.size(24.dp), tint = g.colour)
                        Spacer(Modifier.height(4.dp))
                        Text(g.label, fontSize = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** A tool in a group's sheet. A null action means it isn't built yet and shows greyed out. */
@Composable
private fun ToolSheet(group: ToolGroup, state: ModelState, design: DesignEditor, actions: ModelActions, onSheet: (String) -> Unit, close: () -> Unit) {
    var meshTools by remember(group) { mutableStateOf(false) }
    val context = ToolContext(state, design, actions, onSheet)
    // Sketch on the picked face only shows while one is picked; the planes are listed after it.
    val tools = Tools.inGroup(group, meshTools).filter { it.id != "sketch.selected" || context.oneFace } +
        if (group == ToolGroup.Sketch) Tools.planes(design) else emptyList()
    Surface(color = Palette.surface, shape = RoundedCornerShape(26.dp)) {
        // Four across on a phone; more on a wide screen, so a tablet on its side keeps the model in view.
        BoxWithConstraints {
        val across = (maxWidth / 128.dp).toInt().coerceAtLeast(4)
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(group.label, Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Palette.text)
                if (group == ToolGroup.Modify) Box(Modifier.width(170.dp)) { Segmented(listOf("Solid", "Mesh"), if (meshTools) 1 else 0) { meshTools = it == 1 } }
            }
            for (row in tools.chunked(across)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (t in row) {
                        val enabled = t.enabled(context)
                        Surface(
                            onClick = { Tools.run(t, context); close() },
                            enabled = enabled,
                            modifier = Modifier.weight(1f).height(72.dp),
                            shape = RoundedCornerShape(18.dp),
                            color = Palette.raised,
                            contentColor = if (enabled) Palette.text else Palette.faint,
                        ) {
                            Box {
                                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Icon(t.icon, null, Modifier.size(24.dp), tint = if (enabled) group.colour else Palette.faint)
                                    Spacer(Modifier.height(5.dp))
                                    // A long name goes onto a second line.
                                    Text(
                                        t.label, Modifier.padding(horizontal = 4.dp), fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 2,
                                        lineHeight = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    )
                                }
                                if (LocalKeyboard.current) t.key?.let { KeyBadge(it, Modifier.align(Alignment.TopEnd).padding(5.dp)) }
                            }
                        }
                    }
                    repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        }
    }
}

enum class ToolGroup(val label: String, val icon: ImageVector, val colour: Color) {
    Sketch("Sketch", Icons.sketch, Palette.sketch),
    Create("Create", Icons.create, Palette.create),
    Modify("Modify", Icons.modify, Palette.modify),
    Construct("Construct", Icons.construct, Palette.construct),
    Inspect("Inspect", Icons.inspect, Palette.inspect),
}

/**
 * The right-click menu: the last tool again, the tools that suit what's
 * selected, the step that made the picked face or edge, and a few things to
 * do with the selection. With nothing picked: sketch on a plane, fit and show all.
 */
@Composable
private fun SelectionMenu(at: Offset, context: ToolContext, close: () -> Unit) {
    val design = context.design
    val state = context.state
    val repeat = design.lastTool?.let { Tools.byId(it) }?.takeIf { it.enabled(context) }
    val suggested = Tools.all.filter { it.suggest(state) && it.enabled(context) && it != repeat }
    val px = with(LocalDensity.current) { DpOffset(at.x.toDp(), at.y.toDp()) }
    val picked = state.selectedFaces + state.selectedEdges + state.selectedAreas + state.selectedPlanes + state.selectedCorners > 0
    val step = remember(at) { design.pickedStep()?.let { id -> design.history().firstOrNull { it.id == id } } }
    Box(Modifier.offset(px.x, px.y)) {
        // Groups, with a divider between each: repeat, tools for the selection, its step, show and hide, view.
        // Like the history menus, what leaves the open panel (Repeat, a tool, Edit, Sketch on) keeps it first or asks about it.
        val groups = buildList<List<Pair<String, () -> Unit>>> {
            add(listOfNotNull(repeat?.let { "Repeat ${it.label}" to { Tools.run(it, context) } }))
            add(suggested.map { t -> t.label to { Tools.run(t, context) } })
            if (step != null) add(listOf(
                "Edit ${step.name}" to { context.actions.openHistory(step.id) },
                (if (step.off) "Turn on ${step.name}" else "Turn off ${step.name}") to { design.leavePanel { design.setOff(step.id, !step.off) } },
                "Rename ${step.name}…" to { design.renamingStep = step.id },
                "Delete ${step.name}" to { design.leavePanel { design.delete(step.id) } },
            ))
            if (!picked) add(listOf(
                "Sketch on Top" to { design.leavePanel { context.actions.startSketch(SketchPlane.Top) } },
                "Sketch on Front" to { design.leavePanel { context.actions.startSketch(SketchPlane.Front) } },
                "Sketch on Right" to { design.leavePanel { context.actions.startSketch(SketchPlane.Right) } },
            ))
            add(buildList {
                if (state.selectedFaces > 0) add("Hide" to { design.hideSelectedBodies() })
                if (state.selectedFaces > 0) add("Isolate" to { design.isolateSelectedBodies() })
                if (design.anyHidden) add("Show all" to { design.showEverything() })
            })
            add(buildList {
                add("Fit the view" to { context.actions.fit() })
                if (picked) add("Clear selection" to { context.actions.clearSelection() })
            })
        }.filter { it.isNotEmpty() }
        DropdownMenu(true, onDismissRequest = close, containerColor = Palette.raised) {
            groups.forEachIndexed { i, items ->
                if (i > 0) androidx.compose.material3.HorizontalDivider(color = Palette.line)
                for ((label, action) in items) MenuRow({ Text(label) }, onClick = { close(); action() })
            }
        }
    }
}

/**
 * The large-screen layout: every tool in a toolbar along the top, the parts
 * list docked on the left, feature panels and sheets docked on the right,
 * and the history along the bottom, all over the model.
 */
@Composable
private fun ExpandedModel(
    logo: @Composable () -> Unit, state: ModelState, design: DesignEditor, actions: ModelActions,
    sheet: String?, setSheet: (String?) -> Unit,
) {
    var partsOpen by remember { mutableStateOf(true) }
    val context = ToolContext(state, design, actions) { setSheet(it) }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(logo, state, design, actions, sheet == "presentation", onParts = { partsOpen = !partsOpen }, onExport = { setSheet("export") }, onVersions = { setSheet("versions") })
        Toolbar(context)
        Row(Modifier.weight(1f).fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // Parts above and the history below, each taking at most half the height.
            Column(Modifier.width(300.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (partsOpen) Box(Modifier.weight(1f, fill = false)) { com.rm.parrotmetric.ui.design.PartsSheet(design, docked = true, onSelect = actions::selectBody) { partsOpen = false } }
                Box(Modifier.weight(1f, fill = false)) { com.rm.parrotmetric.ui.design.HistoryList(design, actions) }
            }
            Box(Modifier.weight(1f).fillMaxHeight().openArea(actions)) {
                NavigationHint(state, Modifier.align(Alignment.BottomCenter).padding(8.dp))
                Column(
                    Modifier.align(Alignment.TopEnd),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(color = Palette.surface.copy(alpha = 0.72f), shape = RoundedCornerShape(18.dp)) {
                        OrientationCube(state.yaw, state.pitch, actions::viewFrom, size = 72.dp)
                    }
                    Surface(color = Palette.surface.copy(alpha = 0.72f), shape = RoundedCornerShape(14.dp)) {
                        Tip("Fit the view", fitKey) { IconButton(onClick = actions::fit, Modifier.focusProperties { canFocus = false }) { Icon(Icons.fit, "Fit the model in view", tint = Palette.text) } }
                    }
                    ViewsButton(design, actions)
                }
                Column(Modifier.align(Alignment.TopCenter), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SelectionChip(state, actions)
                    IsolatedChip(design)
                    Message(design)
                }
            }
            val docked = design.panel != null || sheet in setOf("measure", "section", "presentation", "printcheck", "surfacecheck", "interference", "clearance", "parameters", "export", "insert", "partslist", "versions")
            if (docked) Box(Modifier.width(380.dp)) {
                when {
                    design.panel != null -> FeaturePanel(design, actions = actions, docked = true)
                    sheet == "measure" -> com.rm.parrotmetric.ui.design.MeasureSheet(design) { design.stopMeasuring(); setSheet(null) }
                    sheet == "section" -> com.rm.parrotmetric.ui.design.SectionSheet(design) { design.stopSection(); setSheet(null) }
                    sheet == "printcheck" -> com.rm.parrotmetric.ui.design.PrintCheckSheet(design) { design.stopPrintCheck(); setSheet(null) }
                    sheet == "presentation" -> com.rm.parrotmetric.ui.design.PresentationSheet(actions) { setSheet(null) }
                    sheet == "surfacecheck" -> com.rm.parrotmetric.ui.design.SurfaceCheckSheet(design) { design.stopPrintCheck(); setSheet(null) }
                    sheet == "interference" || sheet == "clearance" -> com.rm.parrotmetric.ui.design.InterferenceSheet(design, actions, sheet == "clearance") { setSheet(null) }
                    sheet == "parameters" -> com.rm.parrotmetric.ui.design.ParametersSheet(design, actions) { setSheet(null) }
                    sheet == "insert" -> com.rm.parrotmetric.ui.design.InsertSheet(state.projects.map { it.name }, actions::insertDesign, actions::updateLinks) { setSheet(null) }
                    sheet == "partslist" -> com.rm.parrotmetric.ui.design.PartsListSheet(design) { setSheet(null) }
                    sheet == "versions" -> com.rm.parrotmetric.ui.design.VersionsSheet(design, state.title, actions::today) { setSheet(null) }
                    sheet == "export" -> com.rm.parrotmetric.ui.design.ExportSheet(design, { setSheet(null) }, state.handOffs, { to, r -> actions.handOff(to, r); setSheet(null) }) { actions.export(it); setSheet(null) }
                }
            }
        }
    }
}

/** Every tool at once, in sections by group that wrap onto more rows when the window is narrow, for the large-screen layout. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Toolbar(context: ToolContext) {
    Surface(color = Palette.surface, shape = RoundedCornerShape(22.dp), modifier = Modifier.padding(horizontal = 10.dp)) {
        androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ToolGroup.entries.forEachIndexed { i, group ->
                Column(Modifier.padding(end = 10.dp)) {
                    Text(group.label, Modifier.padding(start = 8.dp, bottom = 2.dp), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = group.colour)
                    Row {
                        // Clustered tools share a button where the first of them is.
                        // The common tools get their own buttons here; phones keep them in menus.
                        val tools = Tools.all.filter { it.group == group && !(group == ToolGroup.Sketch) }
                        if (group == ToolGroup.Sketch) SketchButton(context)
                        fun clusterOf(t: ToolDef) = if (t.id in Tools.ownButton) null else t.cluster
                        for ((i, t) in tools.withIndex()) {
                            val cluster = clusterOf(t)
                            if (cluster == null) ToolbarButton(t, context)
                            else if (tools.indexOfFirst { clusterOf(it) == cluster } == i) {
                                ToolbarMenu(cluster, tools.filter { clusterOf(it) == cluster }, context)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The one Sketch button. With a flat face or a plane picked it starts a sketch on it;
 * otherwise it drops down Top, Front, Right and the design's construction planes. N does the same.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun SketchButton(context: ToolContext) {
    val design = context.design
    val t = Tools.byId("sketch.selected") ?: return
    val planes = Tools.all.filter { it.cluster == "Sketch on a plane" } + Tools.planes(design)
    Box {
        androidx.compose.material3.TooltipBox(
            positionProvider = androidx.compose.material3.TooltipDefaults.rememberTooltipPositionProvider(
                androidx.compose.material3.TooltipAnchorPosition.Below,
            ),
            tooltip = { PlainTooltip { Text(t.label + "   N") } },
            state = androidx.compose.material3.rememberTooltipState(),
        ) {
            Surface(onClick = { Tools.run(t, context) }, modifier = Modifier.size(48.dp, 40.dp), shape = RoundedCornerShape(12.dp), color = Color.Transparent) {
                Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(t.icon, t.label, Modifier.size(22.dp), tint = t.group.colour)
                    if (!context.oneFace) Icon(Icons.more, null, Modifier.size(12.dp), tint = Palette.muted)
                }
            }
        }
        DropdownMenu(design.sketchMenu && !context.oneFace, onDismissRequest = { design.sketchMenu = false }, containerColor = Palette.raised) {
            for (p in planes) MenuRow(
                { Text(p.label) },
                onClick = { design.sketchMenu = false; Tools.run(p, context) },
                leadingIcon = { Icon(p.icon, null, tint = p.group.colour) },
            )
        }
    }
}

/** Several tools on one button: a menu of them, by name. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ToolbarMenu(label: String, tools: List<ToolDef>, context: ToolContext) {
    var open by remember { mutableStateOf(false) }
    Box {
        androidx.compose.material3.TooltipBox(
            positionProvider = androidx.compose.material3.TooltipDefaults.rememberTooltipPositionProvider(
                androidx.compose.material3.TooltipAnchorPosition.Below,
            ),
            tooltip = { PlainTooltip { Text(label) } },
            state = androidx.compose.material3.rememberTooltipState(),
        ) {
            Surface(onClick = { open = true }, modifier = Modifier.size(48.dp, 40.dp), shape = RoundedCornerShape(12.dp), color = Color.Transparent) {
                Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(tools[0].icon, label, Modifier.size(22.dp), tint = tools[0].group.colour)
                    Icon(Icons.more, null, Modifier.size(12.dp), tint = Palette.muted)
                }
            }
        }
        DropdownMenu(open, onDismissRequest = { open = false }, containerColor = Palette.raised) {
            for (t in tools) {
                val enabled = t.enabled(context)
                MenuRow(
                    { Text(t.label) },
                    onClick = { open = false; Tools.run(t, context) },
                    enabled = enabled,
                    leadingIcon = { Icon(t.icon, null, tint = if (enabled) t.group.colour else Palette.faint) },
                    trailingIcon = t.key?.let { k -> { KeyBadge(k) } },
                )
            }
        }
    }
}

/** A tool as an icon, its name in a tooltip on hover or a long press. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ToolbarButton(t: ToolDef, context: ToolContext) {
    val enabled = t.enabled(context)
    androidx.compose.material3.TooltipBox(
        positionProvider = androidx.compose.material3.TooltipDefaults.rememberTooltipPositionProvider(
            androidx.compose.material3.TooltipAnchorPosition.Below,
        ),
        tooltip = { PlainTooltip { Text(t.label + (t.key?.let { "   $it" } ?: "")) } },
        state = androidx.compose.material3.rememberTooltipState(),
    ) {
        Surface(
            onClick = { Tools.run(t, context) },
            enabled = enabled,
            modifier = Modifier.size(40.dp, 40.dp),
            shape = RoundedCornerShape(12.dp),
            color = Color.Transparent,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(t.icon, t.label, Modifier.size(22.dp), tint = if (enabled) t.group.colour else Palette.faint)
            }
        }
    }
}

/** Named views: keep the view as it is, or go back to one. */
@Composable
private fun ViewsButton(design: DesignEditor, actions: ModelActions) {
    var menu by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    design.viewsChanged
    Surface(color = Palette.surface.copy(alpha = 0.72f), shape = RoundedCornerShape(14.dp)) {
        Box {
            Tip("Named views") { IconButton(onClick = { menu = true }, Modifier.focusProperties { canFocus = false }) { Icon(Icons.camera, "Named views", tint = Palette.text) } }
            DropdownMenu(menu, onDismissRequest = { menu = false }, containerColor = Palette.raised) {
                for (v in design.design.views) MenuRow(
                    { Text(v.name) },
                    onClick = { menu = false; actions.goToView(v.camera) },
                    trailingIcon = { IconButton(onClick = { design.deleteView(v) }) { Icon(Icons.delete, "Delete ${v.name}", tint = Palette.muted) } },
                )
                MenuRow({ Text("Keep this view…") }, onClick = { menu = false; naming = true })
            }
        }
    }
    if (naming) com.rm.parrotmetric.ui.design.NameDialog("Keep this view", "View ${design.design.views.size + 1}", { naming = false }) { name ->
        naming = false
        actions.currentView()?.let { design.keepView(name, it) }
    }
}
