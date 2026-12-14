package com.rm.parrotmetric.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.ScrollState
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.flow.first

/** Number fields show the pad in place of the system keyboard: a touch screen with no keyboard. */
val LocalNumberPad = compositionLocalOf { false }

/** The room a scrolling panel leaves for the pad: the pad's height in pixels while a field in it is using the pad, and how many fields are. */
class PadInset {
    var height by mutableIntStateOf(0)
    var users by mutableIntStateOf(0)
    var scroll: ScrollState? = null
    /** Where the column was left by the last field's scroll above the pad; null if none has scrolled it. */
    var settled: Int? = null
    /** The scrolling area's top and bottom in the window, pixels. */
    var viewTop by mutableIntStateOf(0)
    var viewBottom by mutableIntStateOf(0)

    /** A number field in the panel: where it is in the window, if laid out, and how to focus it. */
    class Field(val focus: FocusRequester, val at: () -> Offset?)

    val fields = mutableListOf<Field>()

    /** The field after [f] in the panel, top to bottom and left to right, or null after the last. */
    fun after(f: Field): Field? {
        val laid = fields.mapNotNull { g -> g.at()?.let { g to it } }
        val i = laid.indexOfFirst { it.first === f }
        if (i < 0) return null
        return padNextIndex(laid.map { it.second.x to it.second.y }, i)?.let { laid[it].first }
    }
}

/** Of fields at [places] (x, y), the one after [from] in reading order, top to bottom then left to right; null after the last. */
internal fun padNextIndex(places: List<Pair<Float, Float>>, from: Int): Int? {
    val order = places.indices.sortedWith(compareBy({ places[it].second }, { places[it].first }))
    val at = order.indexOf(from)
    return order.getOrNull(at + 1)
}

/**
 * Provided by a screen whose scrolling panels sit at the bottom: while a field there uses the
 * docked pad, [held] is the pad's height in pixels and the screen lifts the panels by it, so
 * they end above the pad instead of under it.
 */
class PadLift {
    var users by mutableIntStateOf(0)
    var height by mutableIntStateOf(0)
    var held by mutableIntStateOf(0)
}

val LocalPadLift = compositionLocalOf<PadLift?> { null }

/** The lift stays a moment after a field gives up the pad, as the next field takes it straight over. */
@Composable
fun rememberPadLift(): PadLift {
    val lift = remember { PadLift() }
    LaunchedEffect(lift.users, lift.height) {
        if (lift.users > 0) lift.held = lift.height else { delay(250); lift.held = 0 }
    }
    return lift
}

/** The pad's height, as laid out, in dp. */
internal const val PadHeightDp = 218

/** Room above the docked pad a lifted panel needs: top bar, its buttons, and a field or two. */
internal const val PadMinAboveDp = 240

/** Whether the docked pad ([padTotal] pixels from the window's bottom edge up) leaves [minAbove] pixels of a [windowHeight] window above it. */
internal fun padFits(windowHeight: Int, padTotal: Int, minAbove: Int) = windowHeight <= 0 || windowHeight - padTotal >= minAbove

/**
 * How far to scroll down (negative: up) so a field spanning [fieldTop] to [fieldBottom] shows in the
 * scrolling area [viewTop] to [viewBottom], above the pad whose top is [padTop] (all window pixels).
 * The field's top wins when it can't all fit.
 */
internal fun padScrollDelta(fieldTop: Float, fieldBottom: Float, viewTop: Float, viewBottom: Float, padTop: Float, margin: Float): Float {
    val bottom = minOf(viewBottom, padTop) - margin
    var d = 0f
    if (fieldBottom > bottom) d = fieldBottom - bottom
    if (fieldTop - d < viewTop) d = fieldTop - viewTop
    return d
}

/** Set by [PadColumn]: a field under it docks the pad at the bottom of the window and scrolls itself above it. */
val LocalPadInset = compositionLocalOf<PadInset?> { null }

/**
 * A scrolling column for a panel with number fields. While the pad is up it adds the pad's height
 * at the end, so the last field can scroll above the pad.
 */
@Composable
fun PadColumn(
    modifier: Modifier, arrangement: Arrangement.Vertical, contentPadding: androidx.compose.ui.unit.Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val inset = remember { PadInset() }
    val state = rememberScrollState()
    inset.scroll = state
    // Under a [LocalPadLift] the screen lifts the panel instead, so no room is added.
    val lifted = LocalPadLift.current != null
    // The room stays a moment after a field gives up the pad, as the next field takes it straight over.
    var room by remember { mutableStateOf(false) }
    // Where the column was scrolled before the pad came up, so it goes back there however the pad closes.
    var before by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(inset.users) {
        if (inset.users > 0) {
            room = true
            if (before == null) before = state.value
        } else {
            delay(250)
            room = false
            // Only if nobody has scrolled the column since the field put itself above the pad.
            val back = before
            if (back != null && inset.settled == state.value && !state.isScrollInProgress) state.animateScrollTo(back.coerceAtMost(state.maxValue))
            before = null
            inset.settled = null
        }
    }
    CompositionLocalProvider(LocalPadInset provides inset) {
        Column(
            modifier.onGloballyPositioned {
                val top = it.positionInRoot().y.toInt()
                inset.viewTop = top
                inset.viewBottom = top + it.size.height
            }.verticalScroll(state).padding(contentPadding),
            arrangement,
        ) {
            content()
            if (!lifted && room && inset.height > 0) Spacer(Modifier.height(with(LocalDensity.current) { inset.height.toDp() }))
        }
    }
}

/** Whether the system's on-screen keyboard is up, where the platform says. */
val LocalImeShowing = compositionLocalOf { false }

/** What a pad key does to a field's text: types at the selection, replacing it, or with ⌫ takes away. */
fun padKey(v: TextFieldValue, key: Char): TextFieldValue {
    val s = v.selection.min
    val e = v.selection.max
    if (key == '⌫') {
        if (s != e) return TextFieldValue(v.text.removeRange(s, e), TextRange(s))
        if (s == 0) return v
        return TextFieldValue(v.text.removeRange(s - 1, s), TextRange(s - 1))
    }
    val typed = when (key) {
        '×' -> "*"
        '÷' -> "/"
        '−' -> "-"
        else -> key.toString()
    }
    return TextFieldValue(v.text.replaceRange(s, e, typed), TextRange(s + typed.length))
}

/**
 * A one-line field for a number, sum or expression. With [LocalNumberPad], focusing it shows a
 * number pad beside it instead of the system keyboard; its abc key brings the keyboard back for
 * names and units. ✓ moves to the next field when [next] or when a later field shares its
 * [PadColumn], else does [onDone]. [modifier] places
 * it; [fieldModifier] goes on the text field itself, for focus.
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
fun NumberField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier,
    fieldModifier: Modifier,
    textStyle: TextStyle,
    next: Boolean = false,
    onDone: () -> Unit,
) {
    val pad = LocalNumberPad.current
    var focused by remember { mutableStateOf(false) }
    // The system keyboard asked for with abc, until the field loses focus.
    var letters by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val current = androidx.compose.runtime.rememberUpdatedState(value)
    val own = remember { FocusRequester() }
    // The keyboard abc brought up, put away with Back: the pad again, with input started afresh so the pad holds it.
    val imeShowing = LocalImeShowing.current
    var imeWasUp by remember { mutableStateOf(false) }
    LaunchedEffect(letters, imeShowing) {
        when {
            !letters -> imeWasUp = false
            imeShowing -> imeWasUp = true
            imeWasUp -> {
                letters = false
                focusManager.clearFocus()
                own.requestFocus()
            }
        }
    }
    val inset = LocalPadInset.current
    val showPad = pad && focused && !letters
    val lift = LocalPadLift.current
    val density = LocalDensity.current
    val edge = WindowInsets.safeDrawing.getBottom(density) + with(density) { 8.dp.roundToPx() }
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var windowHeight by remember { mutableIntStateOf(0) }
    // In a scrolling panel the pad docks at the bottom, if the window leaves room above it; else it floats beside the field.
    val docked = inset != null && padFits(windowHeight, with(density) { PadHeightDp.dp.roundToPx() } + edge, with(density) { PadMinAboveDp.dp.roundToPx() })
    // Scroll so the field is above the pad.
    if (inset != null) LaunchedEffect(showPad, docked, inset.height, inset.viewTop, inset.viewBottom) {
        val state = inset.scroll
        if (showPad && docked && inset.height > 0 && state != null) {
            withFrameNanos { }
            val c = coords?.takeIf { it.isAttached } ?: return@LaunchedEffect
            val top = c.positionInRoot().y
            val d = padScrollDelta(
                top, top + c.size.height, inset.viewTop.toFloat(), inset.viewBottom.toFloat(),
                (windowHeight - inset.height).toFloat(), with(density) { 8.dp.toPx() },
            )
            if (d != 0f) state.animateScrollBy(d)
            inset.settled = state.value
        }
    }
    // Known to the panel, so ✓ can go on to the next field in it.
    val place = remember { PadInset.Field(own) { coords?.takeIf { it.isAttached }?.positionInRoot() } }
    if (inset != null) DisposableEffect(inset) {
        inset.fields += place
        onDispose { inset.fields -= place }
    }
    Box(modifier.onGloballyPositioned { coords = it; windowHeight = it.findRootCoordinates().size.height }) {
        // The system keyboard waits until abc is pressed.
        InterceptPlatformTextInput({ request, nextHandler ->
            if (pad) snapshotFlow { letters }.first { it }
            nextHandler.startInputMethod(request)
        }) {
            BasicTextField(
                value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth().then(fieldModifier).focusRequester(own).onFocusChanged {
                    focused = it.isFocused
                    if (!it.isFocused) letters = false
                },
                textStyle = textStyle,
                cursorBrush = SolidColor(Palette.mint),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false, imeAction = if (next) ImeAction.Next else ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { onDone() }),
            )
        }
        if (showPad) {
            if (docked) DisposableEffect(inset) {
                inset!!.users++
                if (inset.height == 0) inset.height = with(density) { PadHeightDp.dp.roundToPx() } + edge
                lift?.let { if (it.users++ == 0 || it.height == 0) it.height = with(density) { PadHeightDp.dp.roundToPx() } }
                onDispose {
                    inset.users--
                    lift?.let { it.users-- }
                }
            }
            // A bare box to anchor the popup, so its bounds give where the root sits on the screen.
            var anchor by remember { mutableStateOf<LayoutCoordinates?>(null) }
            Box(Modifier.onGloballyPositioned { anchor = it }) {
            Popup(popupPositionProvider = if (docked) AtBottom(edge) { anchor } else BesideField, properties = PopupProperties(focusable = false)) {
                Pad(
                    modifier = if (docked) Modifier.onSizeChanged { inset!!.height = it.height + edge; lift?.height = it.height } else Modifier,
                    onKey = { onValueChange(padKey(current.value, it)) },
                    onLetters = { letters = true },
                    onDone = {
                        val after = if (next) null else inset?.after(place)
                        if (next) focusManager.moveFocus(FocusDirection.Next)
                        else if (after != null) after.focus.requestFocus()
                        else {
                            onDone()
                            focusManager.clearFocus()
                        }
                    },
                )
            }
            }
        }
    }
}

/** Below the field, or above it where there isn't room, kept on the screen. */
private object BesideField : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val gap = 12
        val x = (anchorBounds.right - popupContentSize.width).coerceIn(0, maxOf(0, windowSize.width - popupContentSize.width))
        val below = anchorBounds.bottom + gap
        val y = if (below + popupContentSize.height <= windowSize.height) below else maxOf(0, anchorBounds.top - gap - popupContentSize.height)
        return IntOffset(x, y)
    }
}

/**
 * The bottom right corner of the window, [edge] pixels up from the root's bottom. On Android
 * [windowSize] leaves out the system bars while the position is on the screen, so the bottom is
 * taken from the root's place on the screen, found from the [anchor]'s bounds.
 */
private class AtBottom(val edge: Int, val anchor: () -> LayoutCoordinates?) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val a = anchor()?.takeIf { it.isAttached }
        val bottom = if (a != null) anchorBounds.top - a.positionInRoot().y.toInt() + a.findRootCoordinates().size.height else windowSize.height
        return IntOffset(maxOf(0, windowSize.width - popupContentSize.width - edge), maxOf(0, bottom - popupContentSize.height - edge))
    }
}

private val rows = listOf("789÷⌫", "456×(", "123−)", "0.a+✓")

@Composable
private fun Pad(modifier: Modifier, onKey: (Char) -> Unit, onLetters: () -> Unit, onDone: () -> Unit) {
    Surface(modifier, color = Palette.surface, shape = RoundedCornerShape(20.dp), shadowElevation = 8.dp) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (row in rows) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (k in row) {
                    val digit = k.isDigit() || k == '.'
                    val colour = when {
                        k == '✓' -> Palette.mint
                        digit -> Palette.raised
                        else -> Palette.ground
                    }
                    Surface(
                        onClick = {
                            when (k) {
                                '✓' -> onDone()
                                'a' -> onLetters()
                                else -> onKey(k)
                            }
                        },
                        modifier = Modifier.size(52.dp, 46.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = colour,
                        contentColor = if (k == '✓') Palette.ink else Palette.text,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                if (k == 'a') "abc" else k.toString(),
                                fontSize = if (k == 'a') 14.sp else 20.sp,
                                fontWeight = if (k == '✓') FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}
