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

    /** Notes a change just made to [key]: [undo] puts the old value back, [redo] the new one again. */
    fun record(of: Any, key: String, undo: () -> Unit, redo: () -> Unit) {
        if (owner !== of) {
            edits.clear()
            applied = 0
            owner = of
        }
        while (edits.size > applied) edits.removeAt(edits.lastIndex)
        val top = edits.lastOrNull() as? Edit
        val t = now()
        if (top != null && top.key == key && t - last < burstMillis) top.redo = redo
        else {
            edits.add(Edit(key, undo, redo))
            applied = edits.size
        }
        last = t
    }

    fun undo(of: Any?): Boolean {
        if (!canUndo(of)) return false
        applied--
        (edits[applied] as Edit).undo()
        last = Long.MIN_VALUE / 2
        return true
    }

    fun redo(of: Any?): Boolean {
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
