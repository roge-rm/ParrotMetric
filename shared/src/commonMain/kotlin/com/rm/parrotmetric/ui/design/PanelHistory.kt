package com.rm.parrotmetric.ui.design

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.setValue
import kotlin.time.TimeSource

private val started = TimeSource.Monotonic.markNow()

/**
 * Undo and redo for the values changed in the open panel. Edits belong to one panel's
 * [owner]; another owner starts afresh. Edits to the same field less than [burstMillis]
 * apart are one step, so a typed number and its preview undo together.
 */
class PanelHistory(private val burstMillis: Long = 1000, private val now: () -> Long = { started.elapsedNow().inWholeMilliseconds }) {
    private class Edit(val key: String, val undo: () -> Unit, var redo: () -> Unit)

    private val edits = mutableStateListOf<Any>()
    private var applied by mutableIntStateOf(0)
    // State, so Undo's enabled look follows the first edit of a new panel too.
    private var owner: Any? by mutableStateOf(null, referentialEqualityPolicy())
    private var last = 0L

    fun canUndo(of: Any?) = of != null && owner === of && applied > 0
    fun canRedo(of: Any?) = of != null && owner === of && applied < edits.size

    /** A drag under way, ended (and so recorded) before an undo or redo. */
    internal var drag: PanelDrag? = null

    /**
     * Notes a change just made to [key]: [undo] puts the old value back, [redo] the new one again.
     * With [merge] false it's a step of its own even in a burst on the same key.
     */
    fun record(of: Any, key: String, undo: () -> Unit, redo: () -> Unit, merge: Boolean = true) {
        if (owner !== of) {
            edits.clear()
            applied = 0
            owner = of
        }
        while (edits.size > applied) edits.removeAt(edits.lastIndex)
        val top = edits.lastOrNull() as? Edit
        val t = now()
        if (merge && top != null && top.key == key && t - last < burstMillis) top.redo = redo
        else {
            edits.add(Edit(key, undo, redo))
            applied = edits.size
        }
        last = t
    }

    fun undo(of: Any?): Boolean {
        drag?.end()
        if (!canUndo(of)) return false
        applied--
        (edits[applied] as Edit).undo()
        last = Long.MIN_VALUE / 2
        return true
    }

    fun redo(of: Any?): Boolean {
        drag?.end()
        if (!canRedo(of)) return false
        (edits[applied] as Edit).redo()
        applied++
        last = Long.MIN_VALUE / 2
        return true
    }
}

/**
 * Runs [change] and notes it under [key] for [of]: undo [restore]s what [snapshot] gave before it and
 * redo what it gave after, each followed by [after]. Nothing is noted when the snapshot didn't change.
 */
fun PanelHistory.recordChange(of: Any, key: String, snapshot: () -> Any?, restore: (Any?) -> Unit, after: () -> Unit, change: () -> Unit) {
    val was = snapshot()
    change()
    val now = snapshot()
    if (was == now) return
    record(of, key, { restore(was); after() }, { restore(now); after() })
}

/** As [recordChange], for a draft's [props] and its typed [exprs], which undo puts back together. */
fun PanelHistory.recordSettings(
    of: Any, key: String, props: List<kotlin.reflect.KMutableProperty0<*>>, exprs: MutableMap<String, String>,
    after: () -> Unit, change: () -> Unit,
) {
    @Suppress("UNCHECKED_CAST")
    val all = props as List<kotlin.reflect.KMutableProperty0<Any?>>
    recordChange(
        of, key,
        snapshot = { all.map { it.get() } to exprs.toMap() },
        restore = { s ->
            val (values, typed) = s as Pair<*, *>
            all.forEachIndexed { i, p -> p.set((values as List<*>)[i]) }
            exprs.clear()
            @Suppress("UNCHECKED_CAST")
            exprs.putAll(typed as Map<String, String>)
        },
        after = after,
        change = change,
    )
}

/**
 * Runs [tap], a pick in the view, and if it changed the draft's [picks] notes it as a step of its own,
 * so undo takes back just that tap and later setting changes see the picks as they were.
 */
fun PanelHistory.recordPicks(of: Any, picks: List<kotlin.reflect.KMutableProperty0<*>>, after: () -> Unit, tap: () -> Unit) {
    if (picks.isEmpty()) { tap(); return }
    @Suppress("UNCHECKED_CAST")
    val all = picks as List<kotlin.reflect.KMutableProperty0<Any?>>
    val was = all.map { it.get() }
    tap()
    val now = all.map { it.get() }
    if (was == now) return
    fun put(values: List<Any?>) = all.forEachIndexed { i, p -> p.set(values[i]) }
    record(of, "picks", { put(was); after() }, { put(now); after() }, merge = false)
}

/**
 * One undo step for a drag that changes a value many times in [of]: [start] on each move, [end] when
 * it's let go. [snapshot] gives the value, [restore] puts one back and [after] shows it.
 * An undo or redo during the drag ends it first, so the drag is a step before it.
 */
class PanelDrag(
    private val history: PanelHistory, private val of: Any, private val key: String,
    private val snapshot: () -> Any?, private val restore: (Any?) -> Unit, private val after: () -> Unit,
) {
    private var was: Any? = null
    private var dragging = false

    /** Notes the value before the first move of a drag; later moves change nothing here. */
    fun start() {
        if (dragging) return
        was = snapshot()
        dragging = true
        history.drag = this
    }

    /** Ends the drag without a step, as when its panel has gone. */
    fun cancel() {
        dragging = false
        was = null
        if (history.drag === this) history.drag = null
    }

    /** Ends the drag: one step if the value changed since [start]. */
    fun end() {
        if (!dragging) return
        dragging = false
        if (history.drag === this) history.drag = null
        val from = was
        val to = snapshot()
        was = null
        if (from == to) return
        history.record(of, key, { restore(from); after() }, { restore(to); after() })
    }
}
