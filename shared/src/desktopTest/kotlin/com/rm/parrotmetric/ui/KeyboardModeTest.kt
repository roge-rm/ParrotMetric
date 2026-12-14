package com.rm.parrotmetric.ui

import androidx.compose.ui.input.key.Key
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KeyboardModeTest {
    @Test
    fun aRealKeyboardTurnsKeyboardModeOn() {
        assertTrue(switchesToKeyboard(Key.A, hardware = true))
        assertTrue(switchesToKeyboard(Key.Tab, hardware = true))
    }

    @Test
    fun anOnScreenKeyboardDoesNot() {
        assertFalse(switchesToKeyboard(Key.A, hardware = false))
        assertFalse(switchesToKeyboard(Key.One, hardware = false))
    }

    @Test
    fun thePhonesOwnKeysDoNot() {
        assertFalse(switchesToKeyboard(Key.Back, hardware = true))
        assertFalse(switchesToKeyboard(Key.VolumeUp, hardware = true))
        assertFalse(switchesToKeyboard(Key.VolumeDown, hardware = true))
    }
}
