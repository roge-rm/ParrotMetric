package com.rm.parrotmetric.design

/**
 * What the history lets you reorder. A step can't move above a step it uses
 * (its sketch, plane, axis or a face it names) or below a step that uses it.
 * Steps that work on bodies keep their order among themselves, as bodies are
 * labelled by the order they're made in; sketches and construction steps move
 * freely within that.
 */
private val faceId = Regex("F(\\d+)")

/** The ids of the steps this one names directly. Some may not exist (or come later); [Design.uses] filters. */
fun Feature.references(): Set<Int> {
    val out = mutableSetOf<Int>()
    fun name(s: String?) { if (s != null) faceId.findAll(s).forEach { m -> m.groupValues[1].toIntOrNull()?.let { out += it } } }
    fun names(l: List<String>) = l.forEach(::name)
    fun plane(p: PlaneRef?) {
        when (p) {
            is PlaneRef.Construction -> out += p.featureId
            is PlaneRef.OnFace -> name(p.face)
            else -> {}
        }
    }
    fun point(r: PointRef?) {
        when (r) {
            is PointRef.Construction -> out += r.featureId
            is PointRef.Corner -> name(r.name)
            is PointRef.CentreOf -> name(r.edge)
            null -> {}
        }
    }
    fun path(p: PathRef?) {
        when (p) {
            is PathRef.Sketch -> out += p.sketchId
            is PathRef.Edges -> names(p.names)
            null -> {}
        }
    }
    when (this) {
        is SketchFeature -> plane(plane)
        is ExtrudeFeature -> { if (face == null) out += sketchId; plane(upTo); name(face) }
        is RevolveFeature -> out += sketchId
        is PrimitiveFeature -> plane(plane)
        is FilletFeature -> names(edges)
        is ChamferFeature -> names(edges)
        is ShellFeature -> names(faces)
        is DraftFeature -> { names(faces); name(neutral) }
        is OffsetFaceFeature -> names(faces)
        is ReplaceFaceFeature -> { names(faces); name(target) }
        is DeleteFaceFeature -> names(faces)
        is OffsetSurfaceFeature -> names(faces)
        is RibFeature -> out += sketchId
        is EmbossFeature -> { out += sketchId; name(face) }
        is PatchFeature -> { sketchId?.let { out += it }; names(edges) }
        is HoleFeature -> out += sketchId
        is BossFeature -> out += sketchId
        is SnapFitFeature -> out += sketchId
        is LipFeature -> name(face)
        is JointFeature -> { name(edge); name(face); axisFeature?.let { out += it }; linkedTo?.let { out += it } }
        is MirrorFeature -> { plane(plane); out += features }
        is PatternFeature -> { axisFeature?.let { out += it }; path(path); out += features }
        is SplitFeature -> plane(plane)
        is AlignFeature -> { name(face); plane(target) }
        is SweepFeature -> { out += sketchId; path(path) }
        is PipeFeature -> path(path)
        is CoilFeature -> plane(plane)
        is GearFeature -> { plane(plane); meshWith?.let { out += it } }
        is ThreadFeature -> name(face)
        is LoftFeature -> { sections.forEach { out += it.sketchId }; path(guide) }
        is FastenerFeature -> { name(hole); plane(plane) }
        is CanvasFeature -> plane(plane)
        is PlaneFeature -> { plane(base); plane(other); points.forEach(::point); names(edges); name(face) }
        is PointFeature -> { point(ref); planes.forEach(::plane) }
        is AxisFeature -> { name(edge); name(face); points.forEach(::point) }
        else -> {}
    }
    out -= id
    return out
}

/** Steps that build or change bodies, as opposed to sketches and construction steps. */
fun Feature.touchesBodies(): Boolean = this !is SketchFeature && this !is PlaneFeature && this !is PointFeature && this !is AxisFeature && this !is CanvasFeature

/** The steps in the history that [id] uses directly. */
fun Design.uses(id: Int): Set<Int> {
    val f = feature(id) ?: return emptySet()
    return f.references().filter { feature(it) != null }.toSet()
}

/** The steps in the history that use [id] directly. */
fun Design.usedBy(id: Int): Set<Int> = features.filter { id in it.references() }.map { it.id }.toSet()

/**
 * The places step [id] can move to (indexes in the history), including where
 * it is now, or null if it isn't there. It stays on its side of the roll-back
 * marker, and its neighbours it can't pass stop it.
 */
fun Design.moveRange(id: Int): IntRange? {
    val i = indexOf(id)
    if (i < 0) return null
    val f = features[i]
    val uses = uses(id)
    val usedBy = usedBy(id)
    val locked = f.touchesBodies()
    fun blocks(k: Int, above: Boolean): Boolean {
        val g = features[k]
        return (if (above) g.id in uses else g.id in usedBy) || (locked && g.touchesBodies())
    }
    val low = if (i < marker) 0 else marker
    val high = if (i < marker) marker - 1 else features.size - 1
    var lo = i
    while (lo > low && !blocks(lo - 1, above = true)) lo--
    var hi = i
    while (hi < high && !blocks(hi + 1, above = false)) hi++
    return lo..hi
}

fun Design.canMove(id: Int, to: Int): Boolean = moveRange(id)?.let { to in it } == true

/** Moves step [id] to place [to] if that's allowed. False if not. */
fun Design.moveStep(id: Int, to: Int): Boolean {
    if (!canMove(id, to)) return false
    moveTo(id, to)
    return true
}
