package app.nachzug.core

import kotlinx.serialization.Serializable
import kotlin.math.exp
import kotlin.math.max

enum class Quality { BRILLIANT, GREAT, BEST, EXCELLENT, GOOD, BOOK, INACCURACY, MISTAKE, MISS, BLUNDER, FORCED }

/** An engine line from White's point of view. [mated] is set if there is checkmate on the board: true if White is mated. */
class Line(val cp: Int?, val mate: Int?, val pv: List<String>, mated: Boolean? = null) {
    val win: Double = when {
        mated != null -> if (mated) 0.0 else 100.0
        mate != null -> if (mate > 0) 100.0 else 0.0
        else -> 100 / (1 + exp(-Rules.WIN_SLOPE * cp!!.coerceIn(-1000, 1000)))
    }
}

@Serializable
data class LineStep(val san: String, val board: String, val from: Int, val to: Int)

@Serializable
data class MoveReview(
    val san: String,
    val from: Int,
    val to: Int,
    val white: Boolean,
    val number: Int,
    /** Board after the move, see [Position.board]. */
    val board: String,
    val quality: Quality,
    /** Winning chance lost, in percentage points. */
    val loss: Double,
    /** White's winning chance after the move. */
    val win: Double,
    val cp: Int?,
    /** Mate in N from White's point of view, 0 for checkmate on the board. */
    val mate: Int?,
    val best: List<LineStep>,
    val reply: List<String>,
    /** For sacrifices: offered piece and net value. */
    val offered: Char? = null,
    val offeredValue: Int = 0,
    /** Mate in N that the side to move had before. */
    val hadMate: Int? = null,
) {
    /** Mate in N that the move missed or delayed. */
    val missedMate: Int?
        get() = hadMate?.takeIf { n ->
            val kept = mate?.let { if (white) it else -it }?.takeIf { it > 0 }
            mate != 0 && best.isNotEmpty() && best.first().san != san && (kept == null || kept >= n)
        }

    /** Games from versions 1.0 and 1.1 only stored six plies. */
    val mateCutOff: Boolean get() = missedMate?.let { best.size < 2 * it - 1 } ?: false
}

@Serializable
data class Review(
    val startBoard: String,
    val opening: String?,
    val accuracyWhite: Double,
    val accuracyBlack: Double,
    val startWin: Double,
    val moves: List<MoveReview>,
)

/** Thresholds, identical to algorithm/thresholds.json. */
object Rules {
    const val WIN_SLOPE = 0.0019874203842
    const val MOVE_SCALE = 78.962
    const val MOVE_DECAY = 0.13101
    const val DECIDED = 13.0
    const val GREAT_GAP = 9.0
    const val GREAT_MAX_SECOND = 61.0
    const val GREAT_MAX_LOSS = 3.0
    const val BRILLIANT_MAX_LOSS = 2.0
    const val BRILLIANT_MIN_SACRIFICE = 2
    const val BRILLIANT_MAX_SECOND = 87.0
    const val MISS_MIN_GIFT = 10.0
    const val MISS_SHARE = 0.5
    const val MISS_MIN_AFTER = 40.0
}

private fun value(piece: Char?) = when (piece?.lowercaseChar()) { 'p' -> 1; 'n', 'b' -> 3; 'r' -> 5; 'q' -> 9; else -> 0 }

/** What the side to move gains by exchanging on [sq], least valuable attacker first. */
private fun exchange(p: Position, sq: Int): Int {
    if (p.board[sq] == '.') return 0
    val m = p.legalMoves.filter { it.to == sq }.minByOrNull { value(p.board[it.from]) } ?: return 0
    return max(0, value(p.board[sq]) - exchange(p.play(m), sq))
}

/** Offered material. A piece that was already hanging only counts if a rook or queen is left there voluntarily. */
private fun sacrifice(before: Position, m: Move): Pair<Char?, Int> {
    val after = before.play(m)
    val threatened = before.flipTurn()
    val got = value(before.captured(m))
    var best: Pair<Char?, Int> = null to 0
    for (sq in after.legalMoves.map { it.to }.distinct().filter { value(after.board[it]) >= 3 }) {
        val v = exchange(after, sq)
        if (sq != m.to && (before.inCheck || v < 5) && exchange(threatened, sq) >= v) continue
        if (v - got > best.second) best = after.board[sq].lowercaseChar() to v - got
    }
    return best
}

object Reviewer {
    /** @param evals lines (best first) for the starting position and after every move. */
    fun review(game: Game, evals: List<List<Line>>, book: Map<String, String>): Review {
        var opening: String? = null
        var inBook = game.start.key == Position.START.key
        var previousLoss = 0.0
        var before = game.start
        val moves = game.moves.mapIndexed { i, m ->
            val after = before.play(m)
            fun pov(win: Double) = if (before.white) win else 100 - win
            val bestLine = evals[i].first()
            val afterLine = evals[i + 1].first()
            val winBefore = pov(bestLine.win)
            val winAfter = pov(afterLine.win)
            val second = evals[i].getOrNull(1)?.let { pov(it.win) } ?: 0.0
            val top = bestLine.pv.firstOrNull() == m.uci
            val drop = max(0.0, winBefore - winAfter)
            val loss = if (top) 0.0 else drop
            val (piece, offer) = sacrifice(before, m)
            val mate = bestLine.mate?.let { if (before.white) it else -it }?.takeIf { it > 0 }

            inBook = inBook && loss <= 5 && after.key in book
            if (inBook) book[after.key]?.ifEmpty { null }?.let { opening = it }

            val quality = when {
                inBook -> Quality.BOOK
                before.legalMoves.size == 1 -> Quality.FORCED
                after.isCheckmate -> Quality.BEST
                drop <= Rules.BRILLIANT_MAX_LOSS && offer >= Rules.BRILLIANT_MIN_SACRIFICE && winAfter >= 50 && second <= Rules.BRILLIANT_MAX_SECOND -> Quality.BRILLIANT
                top && !before.inCheck && drop <= Rules.GREAT_MAX_LOSS && winBefore - second >= Rules.GREAT_GAP && second <= Rules.GREAT_MAX_SECOND &&
                    (before.captured(m) == null || exchange(before, m.to) < 2) -> Quality.GREAT
                loss == 0.0 -> Quality.BEST
                loss <= 2 -> Quality.EXCELLENT
                loss <= 5 -> Quality.GOOD
                winBefore <= Rules.DECIDED || winAfter >= 100 - Rules.DECIDED -> Quality.GOOD
                winAfter >= Rules.MISS_MIN_AFTER && (mate != null || (previousLoss >= Rules.MISS_MIN_GIFT && loss >= previousLoss * Rules.MISS_SHARE)) -> Quality.MISS
                loss <= 10 -> Quality.INACCURACY
                loss <= 20 -> Quality.MISTAKE
                else -> Quality.BLUNDER
            }
            previousLoss = loss
            MoveReview(
                before.san(m), m.from, m.to, before.white, before.full, after.board, quality, loss, afterLine.win,
                afterLine.cp, afterLine.mate, steps(before, bestLine.pv, if (mate != null) maxOf(6, 2 * mate - 1) else 6), steps(after, afterLine.pv, 3).map { it.san },
                piece, offer, mate,
            ).also { before = after }
        }
        val wins = evals.map { it.first().win }
        return Review(game.start.board, opening, accuracy(wins, moves, true), accuracy(wins, moves, false), wins.first(), moves)
    }

    /** Replaces the best line with [line] if that one reaches checkmate, otherwise null. */
    fun completeMate(move: MoveReview, before: Position, line: Line): MoveReview? {
        val n = line.mate?.let { if (before.white) it else -it }?.takeIf { it > 0 } ?: return null
        val best = steps(before, line.pv, 2 * n - 1)
        return if (best.lastOrNull()?.san?.endsWith('#') == true) move.copy(best = best, hadMate = n) else null
    }

    private fun steps(from: Position, pv: List<String>, count: Int): List<LineStep> {
        var p = from
        return pv.take(count).mapNotNull { u ->
            val m = p.parseUci(u) ?: return@mapNotNull null
            val san = p.san(m)
            p = p.play(m)
            LineStep(san, p.board, m.from, m.to)
        }
    }

    /** Harmonic mean of the move accuracies: a few big mistakes weigh heavily. */
    private fun accuracy(wins: List<Double>, moves: List<MoveReview>, white: Boolean): Double {
        val parts = moves.indices.filter { moves[it].white == white }.map { i ->
            val lost = max(0.0, if (white) wins[i] - wins[i + 1] else wins[i + 1] - wins[i])
            Rules.MOVE_SCALE * exp(-Rules.MOVE_DECAY * lost) + 100 - Rules.MOVE_SCALE
        }
        return if (parts.isEmpty()) 100.0 else parts.size / parts.sumOf { 1 / it }
    }
}
