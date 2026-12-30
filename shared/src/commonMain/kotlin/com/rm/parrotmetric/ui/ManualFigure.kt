package com.rm.parrotmetric.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal class ManualFigure(val width: Float, val height: Float, val elements: List<FigureElement>)
internal sealed interface FigureElement
internal class FigurePath(d: String, val fill: Long?, val stroke: Long?, val width: Float) : FigureElement {
    val path = PathParser().parsePathString(d).toPath()
}
internal class FigureLabel(
    val text: String, val x: Float, val y: Float, val size: Float, val anchor: Float, val colour: Long,
) : FigureElement

/** The SVG viewBox sets the scale for the labels as well as the drawing. */
@Composable
internal fun Illustration(block: ManualBlock) {
    val figure = remember(block.target) { Manual.figure(block.target) }
    val measurer = rememberTextMeasurer()
    Canvas(Modifier.widthIn(max = 600.dp).fillMaxWidth().aspectRatio(figure.width / figure.height).clip(RoundedCornerShape(12.dp))) {
        val factor = size.width / figure.width
        for (element in figure.elements) when (element) {
            is FigurePath -> scale(factor, Offset.Zero) {
                element.fill?.let { drawPath(element.path, Color(it)) }
                element.stroke?.let { drawPath(element.path, Color(it), style = Stroke(element.width)) }
            }
            is FigureLabel -> {
                val style = TextStyle(color = Color(element.colour), fontSize = (element.size * factor).toSp())
                val label = measurer.measure(element.text, style, softWrap = false)
                drawText(label, topLeft = Offset(
                    element.x * factor - label.size.width * element.anchor,
                    element.y * factor - label.firstBaseline,
                ))
            }
        }
    }
    Text(block.text, color = Palette.muted, fontSize = 14.sp, lineHeight = 20.sp)
}
