package com.rm.parrotmetric.ui

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlin.test.Test
import kotlin.test.assertEquals

class NumberPadTest {
    private fun keys(start: TextFieldValue, keys: String) = keys.fold(start) { v, k -> padKey(v, k) }

    @Test
    fun theFirstKeyReplacesWhatsSelected() {
        val v = keys(TextFieldValue("10", TextRange(0, 2)), "25")
        assertEquals("25", v.text)
        assertEquals(TextRange(2), v.selection)
    }

    @Test
    fun keysTypeAtTheCursorAndSumsUseTheParsersSigns() {
        val v = keys(TextFieldValue("10", TextRange(2)), "×(3−1)÷2")
        assertEquals("10*(3-1)/2", v.text)
        assertEquals(com.rm.parrotmetric.sketch.Expression.evaluate(v.text, emptyMap()), 10.0)
    }

    @Test
    fun backspaceTakesTheSelectionOrTheOneBefore() {
        assertEquals("1", keys(TextFieldValue("12", TextRange(2)), "⌫").text)
        assertEquals("", keys(TextFieldValue("12", TextRange(0, 2)), "⌫").text)
        assertEquals("12", keys(TextFieldValue("12", TextRange(0)), "⌫").text)
    }

    @Test
    fun theFieldScrollsIntoTheRoomAboveThePad() {
        // Visible already: no scroll.
        assertEquals(0f, padScrollDelta(100f, 150f, 50f, 400f, 300f, 8f))
        // Under the pad (its top at 300): up to 8 above it.
        assertEquals(58f, padScrollDelta(250f, 350f, 50f, 600f, 300f, 8f))
        // Above the area: scroll back up.
        assertEquals(-30f, padScrollDelta(20f, 70f, 50f, 400f, 300f, 8f))
        // A field taller than the room shows its top.
        assertEquals(10f, padScrollDelta(60f, 500f, 50f, 400f, 300f, 8f))
    }

    @Test
    fun thePadDocksOnlyWhereTheWindowLeavesRoom() {
        val pad = 218 + 8
        // 360x640 portrait with a 48 nav bar (dp as pixels): room.
        assertEquals(true, padFits(640, pad + 48, PadMinAboveDp))
        // Fire HD 8 landscape.
        assertEquals(true, padFits(530, pad + 48, PadMinAboveDp))
        // A phone on its side: the pad floats beside the field.
        assertEquals(false, padFits(360, pad, PadMinAboveDp))
        assertEquals(false, padFits(412, pad + 24, PadMinAboveDp))
    }

    @Test
    fun doneGoesToTheFieldBelow() {
        // Registered out of order, as fields come and go: Width, Height, Depth down the panel.
        val places = listOf(0f to 300f, 0f to 100f, 0f to 200f)
        assertEquals(2, padNextIndex(places, 1))
        assertEquals(0, padNextIndex(places, 2))
    }

    @Test
    fun theLastFieldHasNoNext() {
        val places = listOf(0f to 100f, 0f to 200f)
        assertEquals(null, padNextIndex(places, 1))
        assertEquals(null, padNextIndex(listOf(0f to 0f), 0))
    }

    @Test
    fun fieldsSideBySideGoLeftToRight() {
        val places = listOf(200f to 50f, 0f to 50f, 0f to 120f)
        assertEquals(0, padNextIndex(places, 1))
        assertEquals(2, padNextIndex(places, 0))
    }
}
