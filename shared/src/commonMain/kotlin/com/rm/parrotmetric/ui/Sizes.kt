package com.rm.parrotmetric.ui

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Sizes of the controls: [touch] for fingers, [compact] where there's a mouse. */
class Sizes(
    val compact: Boolean,
    /** A number field in a panel. */
    val field: Dp,
    /** A switch row, a menu row. */
    val row: Dp,
    val button: Dp,
    /** The inside edge of a panel or sheet. */
    val padding: Dp,
    val gap: Dp,
    val corner: Dp,
    val panelCorner: Dp,
    val fieldText: TextUnit,
    val bodyText: TextUnit,
    val segment: Dp,
    /** A row in the parts list. */
    val listRow: Dp,
    /** A chip's corner and its vertical padding. */
    val chipCorner: Dp,
    val chipPad: Dp,
    /** A large tappable row or button in a sheet. */
    val tall: Dp,
) {
    /** An icon button's size: the default one for fingers. */
    fun iconButton(): androidx.compose.ui.Modifier = if (compact) androidx.compose.ui.Modifier.size(28.dp) else androidx.compose.ui.Modifier

    companion object {
        val touch = Sizes(false, 48.dp, 44.dp, 50.dp, 16.dp, 12.dp, 14.dp, 26.dp, 19.sp, 14.sp, 34.dp, 46.dp, 12.dp, 7.dp, 50.dp)
        val compact = Sizes(true, 32.dp, 28.dp, 32.dp, 10.dp, 8.dp, 8.dp, 12.dp, 15.sp, 13.sp, 26.dp, 30.dp, 8.dp, 3.dp, 32.dp)
    }
}

val LocalSizes = compositionLocalOf { Sizes.touch }

/** Whether the platform has a mouse (desktop and browser): hints then say click. Set once by the screen. */
object Words {
    var pointer = false
}

/** "Click" with a mouse and "Tap" without. */
fun tap(): String = if (Words.pointer) "Click" else "Tap"

fun tapLower(): String = if (Words.pointer) "click" else "tap"

/** A menu row, at the row height of the current sizes. */
@androidx.compose.runtime.Composable
fun MenuRow(
    text: @androidx.compose.runtime.Composable () -> Unit,
    onClick: () -> Unit,
    modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
    enabled: Boolean = true,
    leadingIcon: (@androidx.compose.runtime.Composable () -> Unit)? = null,
    trailingIcon: (@androidx.compose.runtime.Composable () -> Unit)? = null,
) {
    val s = LocalSizes.current
    if (!s.compact) {
        androidx.compose.material3.DropdownMenuItem(text, onClick, modifier, leadingIcon, trailingIcon, enabled)
        return
    }
    androidx.compose.material3.DropdownMenuItem(
        {
            androidx.compose.material3.ProvideTextStyle(androidx.compose.material3.LocalTextStyle.current.copy(fontSize = s.bodyText)) { text() }
        },
        onClick,
        modifier.height(s.row),
        leadingIcon,
        trailingIcon,
        enabled,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp),
    )
}
