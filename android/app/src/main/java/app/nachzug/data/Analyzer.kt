package app.nachzug.data

import app.nachzug.core.Game
import app.nachzug.core.Line
import app.nachzug.core.Position
import app.nachzug.core.t
import fr.axl_lvy.stockfish_multiplatform.Score
import fr.axl_lvy.stockfish_multiplatform.StockfishEngine
import fr.axl_lvy.stockfish_multiplatform.getStockfish
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val DEPTH = 16
private const val MAX_MILLIS = 4000L

object Analyzer {
    /** There is only one engine, so only one task at a time. */
    private val busy = Mutex()

    private suspend fun <T> withEngine(block: suspend (StockfishEngine) -> T): T = withContext(Dispatchers.Default) {
        busy.withLock {
            val engine = getStockfish()
            engine.postMessage("ucinewgame")
            // At a fixed depth more threads only cost time, and the calibration is based on one
            engine.setOption("Threads", "1")
            engine.setOption("Hash", "64")
            engine.setOption("MultiPV", "2")
            block(engine)
        }
    }

    /** Best line of a single position that still has legal moves. */
    suspend fun best(p: Position): Line = withEngine { engine -> withContext(NonCancellable) { search(engine, p) }.first() }

    /** Evaluates the starting position and every position after it. [onLine] reports each finished position. */
    suspend fun evaluate(game: Game, onLine: (Int, Line) -> Unit): List<List<Line>> = withEngine { engine ->
        val seen = HashMap<String, Int>()
        var p = game.start
        val out = ArrayList<List<Line>>()
        for (i in 0..game.moves.size) {
            currentCoroutineContext().ensureActive()
            if (i > 0) p = p.play(game.moves[i - 1])
            val times = seen.merge(p.key, 1, Int::plus)!!
            // Always read a started search to its end, otherwise the next one would receive its answer
            val lines = withContext(NonCancellable) { over(p, times) ?: search(engine, p) }
            out += lines
            onLine(i, lines.first())
        }
        out
    }

    private fun over(p: Position, times: Int): List<Line>? = when {
        p.isCheckmate -> listOf(Line(null, 0, emptyList(), mated = p.white))
        p.isDraw || times >= 3 -> listOf(Line(0, null, emptyList()))
        else -> null
    }

    private suspend fun search(engine: StockfishEngine, p: Position): List<Line> {
        engine.setPosition(p.fen)
        val sign = if (p.white) 1 else -1
        val info = engine.search(depth = DEPTH, moveTime = MAX_MILLIS).info
            .filter { it.bound == null && it.score != null && it.pv.isNotEmpty() }
        return listOf(1, 2).mapNotNull { n -> info.lastOrNull { (it.multiPV ?: 1) == n } }.map {
            when (val s = it.score!!) {
                is Score.Cp -> Line(sign * s.centipawns, null, it.pv)
                is Score.Mate -> Line(null, sign * s.moves, it.pv)
            }
        }.ifEmpty { error(t("Stockfish hat keine Bewertung geliefert", "Stockfish returned no evaluation")) }
    }
}
