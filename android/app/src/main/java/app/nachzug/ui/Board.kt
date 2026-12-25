package app.nachzug.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import app.nachzug.R
import app.nachzug.core.Quality
import app.nachzug.core.t
import kotlin.math.hypot
import kotlin.math.roundToInt

private val PIECES = mapOf(
    'K' to R.drawable.w_k, 'Q' to R.drawable.w_q, 'R' to R.drawable.w_r, 'B' to R.drawable.w_b, 'N' to R.drawable.w_n, 'P' to R.drawable.w_p,
    'k' to R.drawable.b_k, 'q' to R.drawable.b_q, 'r' to R.drawable.b_r, 'b' to R.drawable.b_b, 'n' to R.drawable.b_n, 'p' to R.drawable.b_p,
)

/**
 * @param from,to last move, highlighted in the colour of [quality]
 * @param showBadge show the rating symbol at the corner of the square
 * @param arrow arrow showing the better move
 */
@Composable
fun Board(
    board: String,
    side: Dp,
    from: Int? = null,
    to: Int? = null,
    quality: Quality = Quality.BEST,
    showBadge: Boolean = false,
    arrow: Pair<Int, Int>? = null,
    flipped: Boolean = false,
    animate: Boolean = false,
) {
    val cell = side / 8
    fun view(sq: Int) = if (flipped) 63 - sq else sq
    val measurer = rememberTextMeasurer()
    // For every new position the moved piece starts on its origin square
    val slide = remember(board, from, to) { Animatable(if (animate) 1f else 0f) }
    LaunchedEffect(slide) { slide.animateTo(0f, tween(190)) }

    Box(Modifier.size(side).clipToBounds().semantics { contentDescription = t("Schachbrett", "Chessboard") }) {
        Canvas(Modifier.fillMaxSize()) {
            val c = size.width / 8
            for (v in 0..63) {
                val r = v / 8; val f = v % 8
                val sq = view(v)
                val dark = (r + f) % 2 == 1
                val at = Offset(f * c, r * c)
                // Slightly larger so that no gaps show between squares
                drawRect(if (dark) DarkSquare else LightSquare, at, Size(c + 1, c + 1))
                if (sq == from || sq == to) drawRect(quality.color.copy(alpha = .55f), at, Size(c, c))
            }
            for (i in 0..7) {
                fun style(dark: Boolean) = TextStyle(fontFamily = AppFont, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = if (dark) LightSquare else Color(0xFF566F8E))
                val pad = c * .06f
                drawText(measurer.measure("${if (flipped) i + 1 else 8 - i}", style(i % 2 == 1)), topLeft = Offset(pad, i * c + pad * .3f))
                val file = measurer.measure("${if (flipped) 'h' - i else 'a' + i}", style(i % 2 == 0))
                drawText(file, topLeft = Offset((i + 1) * c - file.size.width - pad, size.height - file.size.height - pad * .3f))
            }
        }
        for (sq in 0..63) {
            val res = PIECES[board[sq]] ?: continue
            if (sq != to) Piece(res, view(sq), cell) { IntOffset.Zero }
        }
        if (to != null && from != null) PIECES[board[to]]?.let { res ->
            Piece(res, view(to), cell) {
                val px = cell.toPx() * slide.value
                val a = view(from); val b = view(to)
                IntOffset(((a % 8 - b % 8) * px).roundToInt(), ((a / 8 - b / 8) * px).roundToInt())
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            val c = size.width / 8
            if (arrow != null) {
                fun center(sq: Int) = view(sq).let { Offset(it % 8 + .5f, it / 8 + .5f) }
                val a = center(arrow.first); val b = center(arrow.second)
                val d = b - a
                val u = d / hypot(d.x, d.y)
                val n = Offset(-u.y, u.x)
                val neck = b - u * .38f
                scale(c, Offset.Zero) {
                    val green = Color(0xFF2F9E62).copy(alpha = .88f)
                    val tail = a + u * .3f
                    drawPath(Path().apply {
                        val p = listOf(tail + n * .095f, neck + n * .095f, neck + n * .26f, b, neck - n * .26f, neck - n * .095f, tail - n * .095f)
                        moveTo(p[0].x, p[0].y); p.drop(1).forEach { lineTo(it.x, it.y) }; close()
                    }, green)
                }
            }
            if (showBadge && to != null) {
                val v = view(to)
                val s = c * .52f
                val x = ((v % 8 + 1) * c - s * .73f).coerceAtMost(size.width - s)
                val y = (v / 8 * c - s * .27f).coerceAtLeast(0f)
                drawContext.transform.translate(x, y)
                drawRoundRect(Color.Black.copy(alpha = .3f), Offset(0f, c * .03f), Size(s, s), CornerRadius(s * .28f))
                scale(s / size.minDimension, Offset.Zero) { symbol(quality) }
                drawContext.transform.translate(-x, -y)
            }
        }
    }
}

@Composable
private fun Piece(res: Int, view: Int, cell: Dp, shift: androidx.compose.ui.unit.Density.() -> IntOffset) = Image(
    painterResource(res), null,
    Modifier.offset(cell * (view % 8), cell * (view / 8)).offset(shift).size(cell).padding(cell * .03f),
)

/** White's winning chance over the game. [wins] starts with the starting position. */
@Composable
fun Graph(wins: List<Double>, qualities: List<Quality>, total: Int, current: Int?, modifier: Modifier) = Canvas(modifier.semantics { contentDescription = t("Verlauf der Gewinnchance von Weiß", "White's winning chances over the game") }) {
    drawRect(Color(0xFF465160))
    fun x(i: Int) = i * size.width / total
    fun y(w: Double) = size.height * (1 - w.toFloat() / 100)
    if (wins.isNotEmpty()) drawPath(Path().apply {
        moveTo(0f, size.height)
        wins.forEachIndexed { i, w -> lineTo(x(i), y(w)) }
        lineTo(x(wins.lastIndex), size.height); close()
    }, WhiteSide)
    drawLine(Color(0xFF8590A0), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.5f,
        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(9f, 9f)))
    if (current != null && current >= 0) drawLine(Go, Offset(x(current + 1), 0f), Offset(x(current + 1), size.height), 2.5f * density)
    val r = (if (size.height > 60 * density) 4.5f else 3.2f) * density
    qualities.forEachIndexed { i, q ->
        if (q in listOf(Quality.BRILLIANT, Quality.GREAT, Quality.MISTAKE, Quality.MISS, Quality.BLUNDER))
            drawCircle(q.color, r, Offset(x(i + 1).coerceIn(r, size.width - r), y(wins[i + 1]).coerceIn(r, size.height - r)))
    }
}
