package com.rm.parrotmetric.ui

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable

/** A few words on hover (or a long press) over [content], with its [key] if it has one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Tip(text: String, key: String? = null, above: Boolean = false, content: @Composable () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(if (above) TooltipAnchorPosition.Above else TooltipAnchorPosition.Below),
        tooltip = { PlainTooltip { Text(if (key == null) text else "$text   $key") } },
        state = rememberTooltipState(),
        content = content,
    )
}
