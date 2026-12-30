package com.rm.parrotmetric.ui

/** What a platform's own menu bar can reach in the model screen: its current shortcuts, and its sheets. */
class MenuBridge {
    var shortcuts: List<Shortcut> = emptyList()
    var openSheet: (String) -> Unit = {}
    var openManual: () -> Unit = {}
    var openKeyboardHelp: () -> Unit = {}
    var openKeys: () -> Unit = {}

    /** Runs the first enabled shortcut with one of these labels. False if there is none. */
    fun run(vararg labels: String): Boolean {
        val s = labels.firstNotNullOfOrNull { l -> shortcuts.firstOrNull { it.label == l && it.enabled } } ?: return false
        s.run()
        return true
    }

    fun can(vararg labels: String) = labels.any { l -> shortcuts.any { it.label == l && it.enabled } }
}
