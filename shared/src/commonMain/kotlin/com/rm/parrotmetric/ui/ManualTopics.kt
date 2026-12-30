package com.rm.parrotmetric.ui

import com.rm.parrotmetric.ui.design.DesignEditor
import com.rm.parrotmetric.ui.sketch.SketchTool

enum class ManualKind { Heading, Subheading, Para, Bullet, Step, Figure, Example }

internal val manualLink = Regex("""\[([^\]]+)\]\(([^)]+)\)""")

class ManualBlock(val kind: ManualKind, val text: String, val target: String = "") {
    val heading get() = kind == ManualKind.Heading || kind == ManualKind.Subheading
    internal val plain by lazy { text.replace(manualLink, "$1").replace("**", "").replace("`", "") }
}

class ManualSection(val file: String, val title: String, val summary: String, val blocks: List<ManualBlock>) {
    val tutorial = blocks.any { it.kind == ManualKind.Example }
    internal fun at(label: String = ""): Topic {
        if (label.isEmpty()) return Topic(this)
        val heading = blocks.indexOfFirst { it.heading && it.text.equals(label, true) }
        if (heading >= 0) return Topic(this, heading)
        val term = "**$label**"
        val first = blocks.indexOfFirst { it.text.startsWith(term, true) }
        return Topic(this, if (first >= 0) first else blocks.indexOfFirst { it.text.contains(term, true) })
    }
}

/** Block -1 is the chapter title. */
internal data class Topic(val section: ManualSection, val block: Int = -1) {
    val heading get() = (minOf(block, section.blocks.lastIndex) downTo 0).firstOrNull { section.blocks[it].heading }?.let { section.blocks[it].text }
}

internal fun chapter(number: Int) = Manual.sections.first { it.file.substringBefore('-').toInt() == number }

internal fun linkedTopic(link: String): Topic {
    val section = Manual.sections.first { it.file == link.substringBefore('#') }
    val slug = link.substringAfter('#', "")
    return if (slug.isEmpty()) Topic(section) else Topic(section, section.blocks.indexOfFirst { it.heading && it.target == slug })
}

internal fun toolTopic(id: String): Topic {
    val label = Tools.byId(id)?.label.orEmpty()
    return when (id.substringBefore('.')) {
        "sketch" -> chapter(3).at("Starting a sketch")
        "box", "cylinder", "torus", "cone", "sphere" -> chapter(4).at("Shapes")
        "extrude", "revolve", "sweep", "loft", "pipe", "frame", "coil", "gear", "sheetMetal" -> chapter(4).at(label)
        "web" -> chapter(5).at("Rib")
        "plane" -> chapter(6).at(label.ifEmpty { "Planes" })
        "axis" -> chapter(6).at("Axes")
        "point" -> chapter(6).at("Points")
        "canvas" -> chapter(6).at("Canvas")
        "open" -> chapter(7).at("Bringing one in")
        "planecut", "reduce", "remesh", "smooth", "hollow", "erase", "separate", "tosolid" -> chapter(7).at(label)
        "sculpt" -> chapter(8).at("Starting")
        "patch", "stitch", "thicken", "offsetsurface" -> chapter(9).at(label)
        "insert" -> chapter(10).at("Designs made of other designs")
        "partslist" -> chapter(10).at("Bill of materials")
        "joint" -> chapter(10).at("Joints")
        "measure", "section", "printcheck", "surfacecheck", "interference", "presentation", "clearance" -> chapter(11).at(label)
        "drawing" -> chapter(12).at()
        "parameters" -> chapter(13).at("Parameters")
        "versions" -> chapter(14).at("Versions")
        "export" -> chapter(14).at("Exporting")
        "parts" -> chapter(2).at("The parts list")
        else -> chapter(5).at(label)
    }
}

// The tool can still be waiting for a pick, before it has a feature in the history.
internal fun DesignEditor.FeatureDraft.manualTopic(): Topic = when (this) {
    is DesignEditor.ExtrudeDraft -> toolTopic("extrude")
    is DesignEditor.RevolveDraft -> toolTopic("revolve")
    is DesignEditor.SweepDraft -> toolTopic("sweep")
    is DesignEditor.LoftDraft -> toolTopic("loft")
    is DesignEditor.PipeDraft -> toolTopic(if (frame) "frame" else "pipe")
    is DesignEditor.CoilDraft -> toolTopic("coil")
    is DesignEditor.GearDraft -> toolTopic("gear")
    is DesignEditor.SheetMetalDraft -> toolTopic("sheetMetal")
    is DesignEditor.PrimitiveDraft -> chapter(4).at("Shapes")
    is DesignEditor.EdgeDraft -> toolTopic(if (chamfer) "chamfer" else "fillet")
    is DesignEditor.FaceDraft -> (if (tool == DesignEditor.FaceTool.OffsetSurface) chapter(9) else chapter(5)).at(tool.title)
    is DesignEditor.HoleDraft -> toolTopic("hole")
    is DesignEditor.BossDraft -> toolTopic("boss")
    is DesignEditor.SnapFitDraft -> toolTopic("snapfit")
    is DesignEditor.ThreadDraft -> toolTopic("thread")
    is DesignEditor.FastenerDraft -> toolTopic("fastener")
    is DesignEditor.LipDraft -> toolTopic("lip")
    is DesignEditor.RibDraft -> toolTopic("rib")
    is DesignEditor.EmbossDraft -> toolTopic("emboss")
    is DesignEditor.MirrorDraft -> toolTopic("mirror")
    is DesignEditor.PatternDraft -> toolTopic("pattern")
    is DesignEditor.CombineDraft -> toolTopic("combine")
    is DesignEditor.SplitDraft -> toolTopic(if (keep == 0 || byBody) "split" else "planecut")
    is DesignEditor.MoveDraft -> toolTopic(if (scaling) "scale" else "move")
    is DesignEditor.AlignDraft -> toolTopic("align")
    is DesignEditor.PlaneDraft -> chapter(6).at(com.rm.parrotmetric.ui.design.planeTitle(kind))
    is DesignEditor.AxisDraft -> toolTopic("axis")
    is DesignEditor.PointDraft -> toolTopic("point")
    is DesignEditor.CanvasDraft -> toolTopic("canvas")
    is DesignEditor.ImportDraft -> toolTopic("open")
    is DesignEditor.ConvertDraft -> toolTopic("tosolid")
    is DesignEditor.MeshEditDraft -> chapter(7).at(kind.name)
    is DesignEditor.EraseDraft -> toolTopic("erase")
    is DesignEditor.SeparateDraft -> toolTopic("separate")
    is DesignEditor.PatchDraft -> toolTopic("patch")
    is DesignEditor.StitchDraft -> toolTopic("stitch")
    is DesignEditor.ThickenDraft -> toolTopic("thicken")
    is DesignEditor.JointDraft -> toolTopic("joint")
    is DesignEditor.LinkDraft -> toolTopic("insert")
    else -> chapter(2).at("Tool panels")
}

internal fun sketchTopic(tool: SketchTool) = chapter(3).at(when (tool) {
    SketchTool.Select -> "Drawing"
    SketchTool.Dimension -> "Dimensions"
    else -> tool.name
})

internal data class ManualEntry(val title: String, val topic: Topic, val aliases: String = "")

internal val readingOrder by lazy { Manual.sections.sortedBy { !it.tutorial } }

internal val topicIndex by lazy {
    buildList {
        for (tool in Tools.all) add(ManualEntry(tool.label, toolTopic(tool.id), tool.aliases))
        for (tool in SketchTool.entries) add(ManualEntry(tool.name, sketchTopic(tool)))
        for (section in Manual.sections) {
            add(ManualEntry(section.title, Topic(section)))
            for ((i, block) in section.blocks.withIndex()) {
                val label = when {
                    block.heading -> block.text
                    section != chapter(15) && block.kind == ManualKind.Bullet && block.text.startsWith("**") -> block.text.drop(2).substringBefore("**")
                    else -> continue
                }
                add(ManualEntry(label, Topic(section, i)))
            }
        }
    }.distinctBy { it.title.lowercase() to it.topic }.sortedBy { it.title.lowercase() }
}

internal fun searchTerms(query: String) = query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }.distinct()

/** Rank exact tool names and headings first, with one result per passage. */
internal fun searchManual(terms: List<String>): List<ManualEntry> {
    if (terms.isEmpty()) return emptyList()
    val hits = mutableListOf<Pair<Int, ManualEntry>>()
    fun collect(entry: ManualEntry, prose: Boolean = false) {
        val text = entry.title.lowercase()
        val context = entry.topic.section.title + " " + entry.topic.heading.orEmpty() + " " + entry.aliases
        if (terms.none { it in text || it in entry.aliases }) return
        if (!terms.all { it in text || context.contains(it, true) }) return
        val rank = when {
            text == terms.joinToString(" ") -> 0
            !prose -> 1
            terms.all { it in text } -> 2
            else -> 3
        }
        hits.add(rank to entry)
    }
    topicIndex.forEach { collect(it) }
    for (section in Manual.sections) {
        collect(ManualEntry(section.summary, Topic(section)), true)
        section.blocks.forEachIndexed { i, block ->
            if (!block.heading) collect(ManualEntry(block.plain, Topic(section, i)), true)
        }
    }
    return hits.sortedBy { it.first }.map { it.second }.distinctBy { it.topic }
}
