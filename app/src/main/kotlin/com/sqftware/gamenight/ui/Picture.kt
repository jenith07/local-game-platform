package com.sqftware.gamenight.ui

import android.graphics.Color.parseColor
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/** The symbols of [svg], by what they are called. */
internal fun picturesIn(svg: String): Map<String, Picture> {
    val symbols = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(svg.byteInputStream()).documentElement.all("symbol")

    return symbols.associate { it.getAttribute("id") to Picture(it) }
}

/** What a path of a symbol is painted with. */
internal class Paints(val fill: Brush?, val stroke: Brush?, val width: Float)

/** A symbol of an SVG made of them. */
internal class Picture(private val symbol: Element) {
    private val drawings = mutableMapOf<Any, ImageVector>()

    /** Of one that is a single path. */
    val path: Path get() = PathParser().parsePathString(symbol.all("path").single().getAttribute("d")).toPath()

    /** With [ink] for whatever it leaves the color of open. */
    fun drawnIn(ink: Color): ImageVector =
        drawnIn(ink) { Paints(it.paint("fill", ink), it.paint("stroke", ink), it.getAttribute("stroke-width").ifEmpty { symbol.getAttribute("stroke-width") }.toFloat()) }

    /** In a [material] that gives each path its [paints]. */
    fun drawnIn(material: Any, paints: (Element) -> Paints): ImageVector = drawings.getOrPut(material) {
        val (width, height) = symbol.getAttribute("viewBox").split(' ').takeLast(2).map(String::toFloat)
        val drawing = ImageVector.Builder(defaultWidth = width.dp, defaultHeight = height.dp, viewportWidth = width, viewportHeight = height)

        for (path in symbol.all("path")) {
            val painted = paints(path)

            drawing.addPath(
                addPathNodes(path.getAttribute("d")),
                fill = painted.fill,
                stroke = painted.stroke,
                strokeLineWidth = painted.width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }

        drawing.build()
    }
}

@Composable
internal fun Picture(picture: Picture, modifier: Modifier = Modifier, ink: Color = Color.Black) {
    Image(rememberVectorPainter(picture.drawnIn(ink)), contentDescription = null, modifier, contentScale = ContentScale.FillBounds)
}

private fun Element.all(tag: String) = getElementsByTagName(tag).let { found -> List(found.length) { found.item(it) as Element } }

private fun Element.paint(attribute: String, ink: Color) = when (val paint = getAttribute(attribute)) {
    "", "none" -> null
    "currentColor" -> SolidColor(ink)
    else -> SolidColor(Color(parseColor(paint)))
}
