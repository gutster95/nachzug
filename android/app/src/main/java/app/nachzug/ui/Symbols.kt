package app.nachzug.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nachzug.core.Coach
import app.nachzug.core.Quality

private fun path(d: String) = PathParser().parsePathString(d).toPath()

private val crown = path("M5.2 7.6l3.500 3.200L12 5.800l3.300 5 3.500-3.200-1.300 9.600H6.500z")
private val checks = path("M4.400 12.600l3.200 3.300 6-7M11.600 15.200l.9.700 6.500-7")
private val openBook = path("M11.3 7.7C9.6 6.6 7.6 6.3 5.2 6.5v9.9c2.400-.2 4.400.1 6.100 1.200zM12.700 7.700c1.700-1.100 3.700-1.400 6.100-1.200v9.900c-2.400-.2-4.400.1-6.100 1.200z")
private val check = path("M6.8 12.6l3.5 3.5 7-7.7")
private val arrow = path("M6.5 12h10.500M13 7.800l4.200 4.200-4.200 4.200")
private val question = path("M-2.900 8.600a2.900 2.900 0 1 1 4.600 2.400c-1.100.8-1.700 1.400-1.700 2.800")

/** Draws the rating symbol on a 24-unit grid. */
fun DrawScope.symbol(q: Quality) = scale(size.minDimension / 24f, Offset.Zero) {
    val w = Color.White
    fun line(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun exclaim(x: Float) {
        drawRoundRect(w, Offset(x - 1.6f, 5.2f), Size(3.2f, 8.6f), CornerRadius(1.3f))
        drawCircle(w, 1.8f, Offset(x, 17.2f))
    }
    fun ask(x: Float) {
        drawContext.transform.translate(x, 0f)
        drawPath(question, w, style = line(2.5f))
        drawContext.transform.translate(-x, 0f)
        drawCircle(w, 1.7f, Offset(x, 17.6f))
    }
    drawRoundRect(q.color, Offset.Zero, Size(24f, 24f), CornerRadius(6.7f))
    when (q) {
        Quality.BRILLIANT -> { exclaim(8.7f); exclaim(15.3f) }
        Quality.GREAT -> exclaim(12f)
        Quality.BLUNDER -> { ask(7.9f); ask(16.1f) }
        Quality.MISTAKE -> ask(12f)
        Quality.INACCURACY -> { ask(8.6f); exclaim(16.2f) }
        Quality.BEST -> drawPath(crown, w)
        Quality.EXCELLENT -> drawPath(checks, w, style = line(2.4f))
        Quality.GOOD -> drawPath(check, w, style = line(2.8f))
        Quality.MISS -> { drawCircle(w, 5.6f, Offset(12f, 12f), style = line(2.4f)); drawCircle(w, 1.9f, Offset(12f, 12f)) }
        Quality.FORCED -> drawPath(arrow, w, style = line(2.8f))
        Quality.BOOK -> drawPath(openBook, w)
    }
}

@Composable
fun Badge(q: Quality, size: Dp, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size).semantics { contentDescription = Coach.name(q) }) { symbol(q) }

enum class Glyph(d: String) {
    BACK("M15 5l-7 7 7 7"),
    FIRST("M18 5l-7 7 7 7M7 5v14"),
    NEXT("M9 5l7 7-7 7"),
    LAST("M6 5l7 7-7 7M17 5v14"),
    FLIP("M7 4v14M3.5 14.5L7 18l3.5-3.5M17 20V6M13.5 9.5L17 6l3.5 3.5");

    val path = path(d)
}

@Composable
fun Icon(glyph: Glyph, color: Color, modifier: Modifier = Modifier) = Canvas(modifier.size(24.dp)) {
    scale(size.minDimension / 24f, Offset.Zero) {
        drawPath(glyph.path, color, style = Stroke(2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
