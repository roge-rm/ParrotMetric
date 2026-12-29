package com.rm.parrotmetric.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rm.parrotmetric.design.moveRange
import com.rm.parrotmetric.design.canMove
import com.rm.parrotmetric.ui.LocalSizes
import com.rm.parrotmetric.ui.MenuRow
import com.rm.parrotmetric.ui.ModelActions
import com.rm.parrotmetric.ui.Palette
import com.rm.parrotmetric.ui.ToolGroup
import com.rm.parrotmetric.ui.Tools
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.withTimeoutOrNull

/** The step being dragged in the list, where it would land, and the roll-back marker's place while it's dragged. */
private class ListDrag {
    var step by mutableStateOf<Int?>(null)
    var target by mutableStateOf(0)
    var marker by mutableStateOf<Int?>(null)
    /** The last click, for a double click. */
    var lastId = -1
    var lastAt = 0L
}

/**
 * The history as a list for the large layout: a step per row with its icon,
 * name, off and error state. A click picks the step and a double click opens
 * it (a tap does both on touch), F2 and the menu rename it, a right-click or
 * the ⋮ button gives its menu, a drag moves it (after a long press on touch;
 * where its neighbours allow) and the orange marker drags to roll back.
 */
@Composable
fun HistoryList(design: DesignEditor, actions: ModelActions, modifier: Modifier = Modifier) {
    design.version
    design.built
    val sizes = LocalSizes.current
    val history = design.history()
    val marker = design.design.marker
    val drag = remember { ListDrag() }
    val rowPx = with(LocalDensity.current) { sizes.listRow.toPx() }
    Surface(color = Palette.surface, shape = RoundedCornerShape(sizes.panelCorner), modifier = modifier) {
        Column(Modifier.fillMaxWidth().padding(sizes.padding), verticalArrangement = Arrangement.spacedBy(sizes.gap)) {
            Text("History", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Palette.text)
            if (history.isEmpty()) Text("No steps yet", fontSize = 14.sp, color = Palette.muted)
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                history.forEachIndexed { index, entry ->
                    if (index == marker) MarkerRow(design, drag, marker, history.size, rowPx)
                    HistoryRow(design, actions, entry, index, history.size, drag, rowPx)
                }
                if (marker >= history.size && history.isNotEmpty()) MarkerRow(design, drag, marker, history.size, rowPx)
            }
        }
    }
}

@Composable
private fun MarkerRow(design: DesignEditor, drag: ListDrag, marker: Int, total: Int, rowPx: Float) {
    Box(
        Modifier.fillMaxWidth().height(14.dp).pointerInput(marker, total) {
            awaitPointerEventScope {
                while (true) {
                    val down = awaitPointerEvent(PointerEventPass.Initial)
                    if (down.type != PointerEventType.Press || down.buttons.isSecondaryPressed) continue
                    var moved = 0f
                    var dragging = false
                    while (true) {
                        val e = awaitPointerEvent()
                        val c = e.changes.first()
                        moved += c.position.y - c.previousPosition.y
                        if (abs(moved) > viewConfiguration.touchSlop / 2) dragging = true
                        if (dragging) {
                            drag.marker = (marker + (moved / rowPx).roundToInt()).coerceIn(0, total)
                            c.consume()
                        }
                        if (!c.pressed) break
                    }
                    val to = drag.marker
                    drag.marker = null
                    if (dragging && to != null) design.moveMarkerTo(to)
                    else if (marker < total) design.rollToEnd()
                }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Palette.orange))
    }
}

@Composable
private fun HistoryRow(design: DesignEditor, actions: ModelActions, entry: HistoryEntry, index: Int, total: Int, drag: ListDrag, rowPx: Float) {
    val sizes = LocalSizes.current
    var menu by remember(entry.id) { mutableStateOf(false) }
    val group = when (entry.kind) {
        HistoryEntry.Kind.Sketch -> ToolGroup.Sketch
        HistoryEntry.Kind.Modify -> ToolGroup.Modify
        HistoryEntry.Kind.Construct -> ToolGroup.Construct
        else -> ToolGroup.Create
    }
    val selected = design.selectedStep == entry.id
    val dragging = drag.step == entry.id
    val menuPx = with(LocalDensity.current) { 34.dp.toPx() }
    Box {
        Row(
            Modifier.fillMaxWidth().height(sizes.listRow)
                .alpha(if (entry.active && !entry.off) 1f else 0.45f)
                .clip(RoundedCornerShape(sizes.chipCorner))
                .background(if (dragging || selected) Palette.raised else Palette.surface)
                .drawBehind {
                    // Where a dragged step would land: a line above this row, or below it when it moves down.
                    val from = drag.step?.let { design.design.indexOf(it) }
                    if (from != null && drag.target == index && from != index) {
                        val y = if (drag.target < from) 0f else size.height
                        drawLine(Palette.mint, Offset(0f, y), Offset(size.width, y), strokeWidth = 3f)
                    }
                    // Where the dragged marker would sit: above this row, or below the last one.
                    val m = drag.marker
                    if (m != null && m != design.design.marker) {
                        if (m == index) drawLine(Palette.orange, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 3f)
                        if (m == total && index == total - 1) drawLine(Palette.orange, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 3f)
                    }
                }
                .pointerInput(entry.id, index) {
                    awaitPointerEventScope {
                        while (true) {
                            val down = awaitPointerEvent(PointerEventPass.Initial)
                            if (down.type != PointerEventType.Press) continue
                            if (down.buttons.isSecondaryPressed) {
                                down.changes.forEach { it.consume() }
                                design.pickStep(entry.id)
                                menu = true
                                continue
                            }
                            val first = down.changes.first()
                            // The ⋮ button at the right has its own click.
                            if (first.position.x > size.width - menuPx) continue
                            val touch = first.type == PointerType.Touch
                            val range = design.design.moveRange(entry.id)
                            // On touch a row drags only after a long press, so a swipe scrolls the list.
                            var dragReady = !touch && range != null
                            if (touch) {
                                var slid = 0f
                                var up = false
                                val held = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                    var result: Boolean? = null
                                    while (result == null) {
                                        val c = awaitPointerEvent().changes.first()
                                        slid += abs(c.position.y - c.previousPosition.y)
                                        if (!c.pressed) { up = true; result = true }
                                        else if (slid > viewConfiguration.touchSlop) result = false
                                    }
                                    result
                                }
                                if (held == false) {
                                    // A scroll: let the list have it.
                                    while (awaitPointerEvent().changes.first().pressed) { }
                                    continue
                                }
                                if (held == null) dragReady = range != null
                                if (up) {
                                    design.pickStep(entry.id)
                                    (entry.error ?: entry.warning)?.let { design.message = it }
                                    actions.openHistory(entry.id)
                                    continue
                                }
                            }
                            var moved = 0f
                            var dragged = false
                            var at = first.uptimeMillis
                            while (true) {
                                val e = awaitPointerEvent()
                                val c = e.changes.first()
                                moved += c.position.y - c.previousPosition.y
                                at = c.uptimeMillis
                                if (dragReady && abs(moved) > viewConfiguration.touchSlop / 2) dragged = true
                                if (dragged && range != null) {
                                    drag.step = entry.id
                                    drag.target = (index + (moved / rowPx).roundToInt()).coerceIn(range.first, range.last)
                                    c.consume()
                                }
                                if (!c.pressed) break
                            }
                            val to = drag.target
                            drag.step = null
                            if (dragged) {
                                if (to != index) design.moveStepToPlaceOf(entry.id, to)
                            } else if (drag.lastId == entry.id && at - drag.lastAt < 400) {
                                drag.lastId = -1
                                design.pickStep(entry.id)
                                (entry.error ?: entry.warning)?.let { design.message = it }
                                actions.openHistory(entry.id)
                            } else {
                                drag.lastId = entry.id
                                drag.lastAt = at
                                design.pickStep(entry.id)
                                (entry.error ?: entry.warning)?.let { design.message = it }
                            }
                        }
                    }
                }
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val tint = when {
                entry.error != null -> Palette.orange
                entry.warning != null -> Palette.construct
                else -> group.colour
            }
            Icon(entry.tool?.let { Tools.byId(it) }?.icon ?: group.icon, entry.name, Modifier.size(15.dp), tint = tint)
            Spacer(Modifier.width(8.dp))
            Text(
                entry.name, Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (entry.error != null) Palette.orange else Palette.text,
                textDecoration = if (entry.off) TextDecoration.LineThrough else null,
            )
            Box(
                Modifier.width(26.dp).fillMaxHeight().clickable { design.pickStep(entry.id); menu = true },
                contentAlignment = Alignment.Center,
            ) { Text("\u22EE", fontSize = 16.sp, color = Palette.muted) }
        }
        DropdownMenu(menu, onDismissRequest = { menu = false }, containerColor = Palette.raised) {
            MenuRow({ Text("Edit") }, onClick = { menu = false; actions.openHistory(entry.id) })
            MenuRow({ Text("Rename…") }, onClick = { menu = false; design.renamingStep = entry.id })
            // On touch a drag needs a long press, so the menu moves a step too.
            if (!sizes.compact) {
                MenuRow({ Text("Move up") }, onClick = { menu = false; design.moveStepToPlaceOf(entry.id, index - 1) }, enabled = index > 0 && design.design.canMove(entry.id, index - 1))
                MenuRow({ Text("Move down") }, onClick = { menu = false; design.moveStepToPlaceOf(entry.id, index + 1) }, enabled = index < total - 1 && design.design.canMove(entry.id, index + 1))
            }
            MenuRow({ Text("Duplicate") }, onClick = { menu = false; design.duplicateStep(entry.id) })
            MenuRow({ Text("Copy") }, onClick = { menu = false; design.copyStep(entry.id) })
            MenuRow({ Text("Paste") }, onClick = { menu = false; design.pasteStep() }, enabled = design.canPasteStep)
            androidx.compose.material3.HorizontalDivider(color = Palette.line)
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

/** Asks for a step's new name when [DesignEditor.renamingStep] is set. */
@Composable
fun StepRenameDialog(design: DesignEditor) {
    val id = design.renamingStep ?: return
    val f = design.design.feature(id)
    if (f == null) { design.renamingStep = null; return }
    NameDialog("Rename", f.name, { design.renamingStep = null }) {
        design.renamingStep = null
        design.renameStep(id, it)
    }
}
