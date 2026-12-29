package com.rm.parrotmetric.app

import com.rm.parrotmetric.io.DesignFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SaveAsTest {
    @Test
    fun titleFollowsSaveAsAndQuitWaitsForAnAnswer() {
        var saved = ""
        var autosave = ""
        var closed = false
        val sink = object : FileSink {
            override val name = "Corner bracket.pmet"
            override suspend fun write(bytes: ByteArray): Boolean {
                saved = bytes.decodeToString()
                return true
            }
        }
        val files = object : PlatformFiles {
            override fun create(suggested: String, then: (FileSink) -> Unit) = then(sink)
            override fun open(then: (String, ByteArray?) -> Unit) = Unit
            override fun readSettings() = "speed=60"
            override suspend fun writeSettings(text: String) = Unit
            override fun readAutosave() = null
            override suspend fun writeAutosave(text: String) { autosave = text }
        }
        val core = java.lang.reflect.Proxy.newProxyInstance(NativeCore::class.java.classLoader, arrayOf(NativeCore::class.java)) { _, method, _ ->
            if (method.name == "shownTriangles") 0 else null
        } as NativeCore
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            val app = AppController(core, files, scope, {}, quit = { closed = true })
            app.actions.newDesign()
            app.actions.saveAs()
            assertEquals("Corner bracket", app.state.title)
            assertEquals(app.state.title, DesignFile.summary(saved)?.first)
            assertEquals(app.state.title, DesignFile.summary(autosave)?.first)
            app.actions.rename("Revised")
            app.requestQuit()
            assertEquals("Revised", app.state.savePrompt)
            assertFalse(closed)
            app.actions.answerSavePrompt(2)
            assertFalse(closed)
            app.actions.quit()
            app.actions.answerSavePrompt(0)
            assertTrue(closed)
            assertEquals("Revised", DesignFile.summary(saved)?.first)
        } finally {
            scope.cancel()
        }
    }
}
