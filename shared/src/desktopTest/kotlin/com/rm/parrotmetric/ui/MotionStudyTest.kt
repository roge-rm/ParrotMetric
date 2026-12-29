package com.rm.parrotmetric.ui

import com.rm.parrotmetric.ui.design.MotionSvg
import com.rm.parrotmetric.ui.design.studyPositions
import com.rm.parrotmetric.sketch.ProfileCurve
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import javax.xml.parsers.DocumentBuilderFactory

class MotionStudyTest {
    @Test fun travelIncludesLimitsInBothDirections() {
        val expected = listOf(-2.0, 1.0, 4.0)
        assertEquals(expected, studyPositions(-2.0, 4.0, 2, false))
        assertEquals(expected.reversed(), studyPositions(-2.0, 4.0, 2, true))
    }

    @Test fun animationUsesOneViewBoxAndTimedFrames() {
        val svg = MotionSvg()
        for (x in listOf(-10.0, 0.0, 10.0)) {
            assertTrue(svg.add(listOf(ProfileCurve(ProfileCurve.Kind.Circle, 1, x, 0.0, r = 2.0))))
        }
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(svg.finish(true).byteInputStream())
        assertEquals("-13 -3 26 6", doc.documentElement.getAttribute("viewBox"))
        val frames = doc.getElementsByTagName("animate")
        assertEquals(3, frames.length)
        assertEquals("240ms", frames.item(1).attributes.getNamedItem("dur").nodeValue)
        assertEquals("indefinite", frames.item(1).attributes.getNamedItem("repeatCount").nodeValue)
        assertTrue(svg.finish(false).contains("repeatCount='1'"))
    }
}
