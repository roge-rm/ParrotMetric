package com.rm.parrotmetric.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rm.parrotmetric.ui.design.Segmented
import com.rm.parrotmetric.ui.design.Toggle

/**
 * What the large layout's toolbar shows. [pins] are the tools with a button,
 * the first ones kept longest when the window is narrow. [folded] groups show
 * only their name. [fill] spreads the buttons over the window's width. Saved
 * in the settings.
 */
data class ToolbarLayout(
    val pins: List<String> = defaultPins,
    val folded: Set<ToolGroup> = emptySet(),
    val size: ToolbarSize = ToolbarSize.Automatic,
    val fill: Boolean = true,
) {
    /** Adds or removes a tool's button. A new one goes first and expands its group, so it always shows. */
    fun toggle(id: String) = if (id in pins) copy(pins = pins - id)
        else copy(pins = listOf(id) + pins, folded = folded - setOfNotNull(Tools.byId(id)?.group))

    fun fold(group: ToolGroup) = copy(folded = if (group in folded) folded - group else folded + group)

    /** The tools that get a button: as many of the pins, from the first, as [fits] says there's room for. */
    fun buttons(fits: (Set<ToolDef>) -> Boolean): Set<ToolDef> {
        val open = pins.mapNotNull(Tools::byId).filter { it.group !in folded }
        for (n in open.size downTo 1) open.take(n).toSet().let { if (fits(it)) return it }
        return emptySet()
    }

    companion object {
        val defaultPins = listOf(
            "extrude", "fillet", "measure", "revolve", "chamfer", "section", "hole", "shell", "presspull", "move", "combine", "split",
            "plane.offset", "box", "cylinder", "thread", "mirror", "pattern", "axis", "parameters", "drawing", "align",
            "sweep", "loft", "printcheck", "surfacecheck", "open", "insert", "point",
        )

        /** From the settings, where null means it was never changed. */
        fun parse(pins: String?, folded: String?, size: String? = null, fill: String? = null) = ToolbarLayout(
            pins?.split(',')?.filter { id -> Tools.byId(id)?.let { it.group != ToolGroup.Sketch } == true }?.distinct() ?: defaultPins,
            folded.orEmpty().split(',').mapNotNull { name -> ToolGroup.entries.firstOrNull { it.name == name } }.toSet(),
            ToolbarSize.entries.firstOrNull { it.name == size } ?: ToolbarSize.Automatic,
            fill?.toBooleanStrictOrNull() ?: true,
        )
    }
}

/** How big the toolbar is drawn. Automatic, with no [scale], is as big as the window has room for. */
enum class ToolbarSize(val scale: Float?) { Automatic(null), Small(1f), Medium(1.2f), Large(1.4f) }

/** The largest of 1, 1.02, 1.04... up to [most] that [fits], or 1 if none does. */
internal fun largestThatFits(most: Float, fits: (Float) -> Boolean): Float {
    for (i in ((most - 1f) * 50 + 0.01f).toInt() downTo 1) (1f + i * 0.02f).let { if (fits(it)) return it }
    return 1f
}

/** A group's tools under their cluster names, out of [from]. */
internal fun toolSections(group: ToolGroup, from: Collection<ToolDef> = Tools.all): List<Pair<String?, List<ToolDef>>> =
    Tools.all.filter { it.group == group && it in from }.groupBy { it.cluster }.toList()

/** Splits sections over up to [columns] columns of about the same height, a heading counting as one row. */
internal fun <T> toolColumns(sections: List<Pair<String?, List<T>>>, columns: Int): List<List<Pair<String?, List<T>>>> {
    fun rows(s: Pair<String?, List<T>>) = s.second.size + if (s.first != null) 1 else 0
    // The shortest columns everything fits in.
    var height = sections.maxOfOrNull(::rows) ?: return emptyList()
    while (true) {
        val out = mutableListOf(mutableListOf<Pair<String?, List<T>>>())
        for (s in sections) {
            if (out.last().isNotEmpty() && out.last().sumOf(::rows) + rows(s) > height) out.add(mutableListOf())
            out.last().add(s)
        }
        if (out.size <= columns.coerceAtLeast(1)) return out
        height++
    }
}

private val headText = 12.sp
private const val ROWS = 2
private const val MOST_STRETCH = 2f

/** Sizes of the toolbar's parts: everything times [scale], and the widths of the buttons and gaps also times [stretch]. */
private class BarSizes(touch: Boolean, val scale: Float = 1f, stretch: Float = 1f) {
    val button = (if (touch) 44.dp else 34.dp) * scale * stretch
    val row = (if (touch) 40.dp else 32.dp) * scale
    val head = (if (touch) 34.dp else 24.dp) * scale
    val handle = (if (touch) 34.dp else 22.dp) * scale
    val gap = 8.dp * scale * stretch
    /** Either side of the line between two groups. */
    val apart = 7.dp * scale * stretch
    val height = row * ROWS + head

    /** How wide a group is with these buttons, [name] being its name's width at scale 1. */
    fun width(group: ToolGroup, name: Dp, shown: Set<ToolDef>): Dp {
        val label = (name + 30.dp) * scale + if (group == ToolGroup.Sketch) 0.dp else handle
        val sections = toolSections(group, shown)
        val columns = sections.sumOf { (it.second.size + ROWS - 1) / ROWS }
        return maxOf(label, button * columns + gap * (sections.size - 1).coerceAtLeast(0))
    }

    /** The whole toolbar's width. */
    fun width(names: Map<ToolGroup, Dp>, shown: Set<ToolDef>): Dp =
        names.entries.fold((apart * 2 + 1.dp) * (names.size - 1)) { sum, (group, name) -> sum + width(group, name, shown) }
}

private val LocalBar = compositionLocalOf { BarSizes(touch = false) }

/**
 * The large layout's toolbar: the groups side by side, each a block with its
 * name over two rows of buttons, where tools that belong together share a
 * column. The name opens a menu of all the group's tools, and the handle folds
 * the block down to its icon and name. Width left over spreads the buttons
 * out, if the layout says to. When the window is too narrow, the last pins lose their buttons.
 */
@Composable
internal fun Toolbar(context: ToolContext) {
    val layout = context.state.toolbar
    val touch = !LocalSizes.current.compact
    val measurer = rememberTextMeasurer()
    val style = LocalTextStyle.current.copy(fontSize = headText, fontWeight = FontWeight.SemiBold)
    val density = LocalDensity.current
    val names = remember(density, style) {
        ToolGroup.entries.associateWith { with(density) { measurer.measure(it.label, style, maxLines = 1).size.width.toDp() } }
    }
    val windowHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
    Surface(color = Palette.surface, shape = RoundedCornerShape(16.dp), modifier = Modifier.padding(horizontal = 10.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp)) {
            // A little is kept back, as each part's width is rounded to a pixel.
            val room = maxWidth - 10.dp
            val (sizes, shown) = remember(layout, room, windowHeight, names, touch) {
                // Automatic goes by every pin, folded or not, so folding doesn't change the height. It takes up to a sixth of the window's.
                val scale = layout.size.scale ?: largestThatFits(ToolbarSize.Large.scale!!) { scale ->
                    BarSizes(touch, scale).let { it.height <= windowHeight / 6 && it.width(names, layout.pins.mapNotNull(Tools::byId).toSet()) <= room }
                }
                val shown = BarSizes(touch, scale).let { bar -> layout.buttons { bar.width(names, it) <= room } }
                val stretch = if (layout.fill) largestThatFits(MOST_STRETCH) { BarSizes(touch, scale, it).width(names, shown) <= room } else 1f
                BarSizes(touch, scale, stretch) to shown
            }
            CompositionLocalProvider(LocalBar provides sizes) {
                // In a window too narrow even for the names, the row scrolls.
                Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                    for (group in ToolGroup.entries) {
                        if (group != ToolGroup.Sketch) Box(Modifier.padding(horizontal = sizes.apart).size(1.dp, sizes.height - 16.dp).background(Palette.line))
                        Box(Modifier.width(sizes.width(group, names.getValue(group), shown))) {
                            if (group == ToolGroup.Sketch) SketchBlock(context) else GroupBlock(group, toolSections(group, shown), context)
                        }
                    }
                }
            }
        }
    }
}

/** A group: its buttons under its name, or its icon in their place when there are none to show. */
@Composable
private fun GroupBlock(group: ToolGroup, sections: List<Pair<String?, List<ToolDef>>>, context: ToolContext) {
    val sizes = LocalBar.current
    val layout = context.state.toolbar
    val folded = group in layout.folded
    var menu by remember { mutableStateOf(false) }
    // Only a group with buttons to show or hide has anything to fold.
    val handle = @Composable {
        if (sections.isNotEmpty() || folded && layout.pins.any { Tools.byId(it)?.group == group }) {
            FoldHandle(group, folded) { context.actions.setToolbar(layout.fold(group)) }
        }
    }
    Box {
        if (sections.isEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
            IconHead(group, menu, arrow = true, Modifier.weight(1f)) { menu = true }
            handle()
        } else Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(onClick = { menu = true }, modifier = Modifier.height(sizes.head).keepsKeys(), shape = RoundedCornerShape(8.dp), color = headColour(group, menu)) {
                    HeadText(group, arrow = true)
                }
                Spacer(Modifier.weight(1f))
                handle()
            }
            Row(horizontalArrangement = Arrangement.spacedBy(sizes.gap)) {
                for ((_, tools) in sections) Row {
                    for (column in tools.chunked(ROWS)) Column(Modifier.height(sizes.row * ROWS)) {
                        for (t in column) ToolbarButton(t, context, sizes.button, sizes.row)
                    }
                }
            }
        }
        GroupMenu(group, menu, context) { menu = false }
    }
}

/** Leaves the focus on the screen when clicked, so its keys go on working when the toolbar changes. */
private fun Modifier.keepsKeys() = focusProperties { canFocus = false }

private fun headColour(group: ToolGroup, open: Boolean) = if (open) group.colour.copy(alpha = 0.16f) else Color.Transparent

@Composable
private fun HeadText(group: ToolGroup, arrow: Boolean) {
    Row(Modifier.padding(horizontal = 6.dp * LocalBar.current.scale), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(group.label, fontSize = headText * LocalBar.current.scale, fontWeight = FontWeight.SemiBold, color = group.colour, maxLines = 1)
        if (arrow) Icon(Icons.more, null, Modifier.size(12.dp * LocalBar.current.scale), tint = Palette.muted)
    }
}

/** A group as one tall button: its icon over its name. */
@Composable
private fun IconHead(group: ToolGroup, open: Boolean, arrow: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = modifier.height(LocalBar.current.height).keepsKeys(), shape = RoundedCornerShape(10.dp), color = headColour(group, open)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
            Icon(group.icon, null, Modifier.size(26.dp * LocalBar.current.scale), tint = group.colour)
            HeadText(group, arrow)
        }
    }
}

@Composable
private fun FoldHandle(group: ToolGroup, folded: Boolean, onClick: () -> Unit) {
    val sizes = LocalBar.current
    val label = if (folded) "Expand ${group.label}" else "Collapse ${group.label}"
    Tip(label) {
        Surface(
            onClick = onClick, modifier = Modifier.size(sizes.handle, if (folded) sizes.height else sizes.head).keepsKeys(),
            shape = RoundedCornerShape(8.dp), color = Color.Transparent,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.back, label, Modifier.size(13.dp * sizes.scale).rotate(if (folded) 180f else 0f), tint = Palette.muted)
            }
        }
    }
}

/**
 * The Sketch button. With a flat face or a plane picked it starts a sketch on it;
 * otherwise it drops down Top, Front, Right and the design's construction planes. N does the same.
 */
@Composable
private fun SketchBlock(context: ToolContext) {
    val design = context.design
    val t = Tools.byId("sketch.selected") ?: return
    val open = design.sketchMenu && !context.oneFace
    Box {
        Tip(t.label, t.key) { IconHead(ToolGroup.Sketch, open, arrow = !context.oneFace) { Tools.run(t, context) } }
        DropdownMenu(open, onDismissRequest = { design.sketchMenu = false }, containerColor = Palette.raised) {
            for (p in Tools.all.filter { it.cluster == "Sketch on a plane" } + Tools.planes(design)) MenuRow(
                { Text(p.label) },
                onClick = { design.sketchMenu = false; Tools.run(p, context) },
                leadingIcon = { Icon(p.icon, null, tint = p.group.colour) },
            )
        }
    }
}

/** All of a group's tools by name, with a pin on each for its toolbar button. */
@Composable
private fun GroupMenu(group: ToolGroup, open: Boolean, context: ToolContext, close: () -> Unit) {
    val compact = LocalSizes.current.compact
    val layout = context.state.toolbar
    val window = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    DropdownMenu(open, onDismissRequest = close, containerColor = Palette.raised) {
        val sections = remember(group) { toolSections(group) }
        val rows = sections.sumOf { it.second.size + 1 }
        val width = if (compact) 220.dp else 248.dp
        val fit = ((window - 40.dp) / (width + 6.dp)).toInt()
        val wanted = (rows + 9) / (if (compact) 12 else 10)
        val columns = remember(group, fit, wanted) { toolColumns(sections, minOf(wanted, fit)) }
        Row(Modifier.padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (column in columns) Column(Modifier.width(width)) {
                for ((name, tools) in column) {
                    if (name != null) Text(
                        name, Modifier.padding(start = 8.dp, top = 10.dp, bottom = 4.dp),
                        fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Palette.muted, maxLines = 1,
                    )
                    for (t in tools) ToolRow(t, context, t.id in layout.pins, { context.actions.setToolbar(layout.toggle(t.id)) }) {
                        close()
                        Tools.run(t, context)
                    }
                }
            }
        }
        if (layout != ToolbarLayout(size = layout.size, fill = layout.fill)) {
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = Palette.line)
            MenuRow({ Text("Reset the toolbar") }, onClick = { close(); context.actions.setToolbar(ToolbarLayout(size = layout.size, fill = layout.fill)) })
        }
    }
}

/** Picks the toolbar's size and whether it fills the width, for Settings. */
@Composable
internal fun ToolbarSizes(layout: ToolbarLayout, actions: ModelActions) {
    Segmented(ToolbarSize.entries.map { it.name }, layout.size.ordinal) { actions.setToolbar(layout.copy(size = ToolbarSize.entries[it])) }
    Toggle("Fill the width", layout.fill) { actions.setToolbar(layout.copy(fill = it)) }
}

@Composable
private fun ToolRow(t: ToolDef, context: ToolContext, pinned: Boolean, onPin: () -> Unit, onRun: () -> Unit) {
    val s = LocalSizes.current
    val enabled = t.enabled(context)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(onClick = onRun, enabled = enabled, modifier = Modifier.weight(1f).height(s.row), shape = RoundedCornerShape(8.dp), color = Color.Transparent) {
            Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(t.icon, null, Modifier.size(20.dp), tint = if (enabled) t.group.colour else Palette.faint)
                Text(
                    t.label, Modifier.weight(1f), fontSize = s.bodyText, color = if (enabled) Palette.text else Palette.faint,
                    maxLines = 2, lineHeight = 14.sp,
                )
                if (LocalKeyboard.current) t.key?.let { KeyBadge(it) }
            }
        }
        val label = if (pinned) "Remove from the toolbar" else "Add to the toolbar"
        Tip(label) {
            Surface(onClick = onPin, modifier = Modifier.size(s.row), shape = RoundedCornerShape(8.dp), color = Color.Transparent) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(if (pinned) Icons.pinned else Icons.pin, "$label: ${t.label}", Modifier.size(16.dp), tint = if (pinned) t.group.colour else Palette.faint)
                }
            }
        }
    }
}

/** A tool as an icon, its name in a tooltip on hover or a long press. */
@Composable
private fun ToolbarButton(t: ToolDef, context: ToolContext, width: Dp, height: Dp) {
    val enabled = t.enabled(context)
    Tip(t.label, t.key) {
        Surface(
            onClick = { Tools.run(t, context) }, enabled = enabled, modifier = Modifier.size(width, height).keepsKeys(),
            shape = RoundedCornerShape(10.dp), color = Color.Transparent,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(t.icon, t.label, Modifier.size(22.dp * LocalBar.current.scale), tint = if (enabled) t.group.colour else Palette.faint)
            }
        }
    }
}
