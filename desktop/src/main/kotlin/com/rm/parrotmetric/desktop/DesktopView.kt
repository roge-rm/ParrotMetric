package com.rm.parrotmetric.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.rm.parrotmetric.Core
import com.rm.parrotmetric.DesktopGl
import com.rm.parrotmetric.ui.SelectionBox
import com.rm.parrotmetric.ui.ViewControls
import com.rm.parrotmetric.ui.viewGestures
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities

/**
 * The 3D view on desktop. The core draws on its own GL thread into an
 * offscreen framebuffer, and each frame is read back and shown as an image.
 * It draws only when something changes or the view is moving.
 *
 * [onCamera] and [onSelection] are called on the main thread, like on Android.
 */
class DesktopView(
    private val onCamera: (FloatArray) -> Unit,
    private val onSelection: (IntArray) -> Unit,
) {
    private val thread = Executors.newSingleThreadScheduledExecutor { Thread(it, "ParrotMetric GL").apply { isDaemon = true } }

    /** The last frame drawn. */
    var frame by mutableStateOf<ImageBitmap?>(null)
        private set
    /** Why there's no 3D view, if GL wouldn't start. */
    var problem by mutableStateOf<String?>(null)
        private set

    // GL thread only.
    private var started = false
    private var failed = false
    private var size = IntSize.Zero
    private var pixels = ByteArray(0)
    private var lastCamera = FloatArray(0)

    @Volatile private var wanted = IntSize.Zero
    // Where the mouse is for the hover pick, and whether the view was still moving at the last frame.
    @Volatile private var hoverX = -1f
    @Volatile private var hoverY = -1f
    @Volatile private var moving = false
    private val hoverQueued = AtomicBoolean(false)
    @Volatile var density = 1f
    private val drawQueued = AtomicBoolean(false)

    /** Runs on the GL thread, then draws. Dropped if GL didn't start. */
    fun gl(work: () -> Unit) {
        thread.execute { if (ready()) work() }
        requestDraw()
    }

    fun resize(to: IntSize) {
        wanted = to
        requestDraw()
    }

    fun requestDraw() {
        if (drawQueued.compareAndSet(false, true)) thread.execute(::drawNow)
    }

    /** A tap: selects or unselects what's under it; a double tap also fits the view. */
    fun tap(x: Float, y: Float, double: Boolean) = gl {
        val counts = Core.tap(x, y)
        SwingUtilities.invokeLater { onSelection(counts) }
        if (double) Core.fit()
    }

    /**
     * Lights what's under the mouse, or nothing with x below 0. The pick draws
     * the whole view again, so moves are gathered and picked at most once a
     * frame, and not while the view is moving.
     */
    fun hover(x: Float, y: Float) {
        hoverX = x
        hoverY = y
        if (hoverQueued.compareAndSet(false, true)) thread.schedule(::hoverNow, 16, TimeUnit.MILLISECONDS)
    }

    private fun hoverNow() {
        hoverQueued.set(false)
        if (!ready() || size.width <= 0) return
        val x = hoverX
        if (moving && x >= 0) return
        if (Core.hover(x, hoverY)) requestDraw()
    }

    /** A right-click: picks what's under it unless it's already picked, then [then] opens the menu on the main thread. */
    fun menuAt(x: Float, y: Float, then: () -> Unit) = gl {
        val counts = Core.menuPick(x, y)
        SwingUtilities.invokeLater {
            onSelection(counts)
            then()
        }
    }

    /** A selection change on the GL thread, reported on the main one. */
    fun select(change: () -> IntArray) = gl {
        val counts = change()
        SwingUtilities.invokeLater { onSelection(counts) }
    }

    private fun ready(): Boolean {
        if (!started && !failed) {
            val why = DesktopGl.start()
            if (why != null) {
                failed = true
                SwingUtilities.invokeLater { problem = why }
            } else {
                started = true
                Core.setDensity(density)
                Core.surfaceCreated()
            }
        }
        return started
    }

    private fun drawNow() {
        drawQueued.set(false)
        if (!ready()) return
        val s = wanted
        if (s.width <= 0 || s.height <= 0) return
        if (s != size) {
            size = s
            DesktopGl.resize(s.width, s.height)
            Core.surfaceChanged(s.width, s.height)
            pixels = ByteArray(s.width * s.height * 4)
        }
        val moving = Core.drawFrame()
        this.moving = moving
        DesktopGl.read(pixels)
        val image = Image.makeRaster(ImageInfo(s.width, s.height, ColorType.RGBA_8888, ColorAlphaType.PREMUL), pixels, s.width * 4)
            .toComposeImageBitmap()
        val camera = Core.cameraState()
        val changed = !camera.contentEquals(lastCamera)
        lastCamera = camera
        SwingUtilities.invokeLater {
            frame = image
            if (changed) onCamera(camera)
        }
        if (moving) thread.schedule({ requestDraw() }, 15, TimeUnit.MILLISECONDS)
    }
}

/**
 * Shows [view], with the shared gestures (see viewGestures). [onMenu] opens
 * the right-click menu at a point. While [collecting] says a tool is taking
 * picks, a plain click adds to them in place of starting again.
 */
@Composable
fun DesktopViewport(view: DesktopView, onMenu: (Float, Float) -> Unit, collecting: () -> Boolean = { false }) {
    val density = LocalDensity.current.density
    SideEffect { view.density = density }
    var box by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val controls = remember(view) {
        object : ViewControls {
            override fun orbit(dx: Float, dy: Float) = view.gl { Core.orbit(dx, dy) }
            override fun pan(dx: Float, dy: Float) = view.gl { Core.pan(dx, dy) }
            override fun zoom(factor: Float) = view.gl { Core.zoom(factor) }
            override fun zoomAt(factor: Float, x: Float, y: Float) = view.gl { Core.zoomAt(factor, x, y) }
            override fun fit() = view.gl { Core.fit() }
            override fun tap(x: Float, y: Float, double: Boolean) = view.tap(x, y, double)
            override fun click(x: Float, y: Float, add: Boolean) = view.select { Core.click(x, y, add || collecting()) }
            override fun clickChain(x: Float, y: Float, add: Boolean) = view.select { Core.clickChain(x, y, add || collecting()) }
            override fun box(rect: androidx.compose.ui.geometry.Rect, crossing: Boolean, add: Boolean) =
                view.select { Core.selectBox(rect.left, rect.top, rect.right, rect.bottom, crossing, add) }
            // While a tool is taking picks, the menu opens on them as they are.
            override fun menu(x: Float, y: Float) = if (collecting()) onMenu(x, y) else view.menuAt(x, y) { onMenu(x, y) }
            override fun pitch() = Core.cameraState()[1]
            override fun hover(x: Float, y: Float) = view.hover(x, y)
        }
    }
    Box(Modifier.fillMaxSize().onSizeChanged { view.resize(it) }.viewGestures(controls) { box = it }) {
        view.frame?.let { image -> Canvas(Modifier.fillMaxSize()) { drawImage(image) } }
        SelectionBox(box)
        view.problem?.let {
            Text("No 3D view: $it", Modifier.align(Alignment.Center).padding(24.dp), color = Color(0xFFE8DCC8))
        }
    }
}
