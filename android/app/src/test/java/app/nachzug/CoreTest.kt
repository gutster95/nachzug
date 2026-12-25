package app.nachzug

import app.nachzug.core.*
import app.nachzug.data.Outcome
import app.nachzug.data.SavedGame
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.Locale

class CoreTest {
    @Before fun useGerman() = Locale.setDefault(Locale.GERMANY)

    @Test fun english() {
        Locale.setDefault(Locale.US)
        assertEquals("Qxd7", Coach.notation("Qxd7"))
        assertEquals("Blunder", Coach.name(Quality.BLUNDER))
        assertEquals("Italian Game", Coach.opening("Italienische Partie|Italian Game"))
        assertTrue("no chess game" in assertThrows(PgnException::class.java) { Pgn.parse("Hello world") }.message!!)
        Locale.setDefault(Locale.GERMANY)
        assertEquals("Dxd7", Coach.notation("Qxd7"))
        assertEquals("Italienische Partie", Coach.opening("Italienische Partie|Italian Game"))
        assertEquals("Wiener Partie", Coach.opening("Wiener Partie"))
    }

    private fun res(n: String) = javaClass.getResource("/$n")!!.readText()

    private fun perft(p: Position, d: Int): Long = if (d == 1) p.legalMoves.size.toLong() else p.legalMoves.sumOf { perft(p.play(it), d - 1) }

    @Test fun perft() {
        assertEquals(197281, perft(Position.START, 4))
        assertEquals(97862, perft(Position.fromFen("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1"), 3))
        assertEquals(43238, perft(Position.fromFen("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1"), 4))
        assertEquals(9467, perft(Position.fromFen("r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1"), 3))
        assertEquals(62379, perft(Position.fromFen("rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8"), 3))
    }

    private fun evals(name: String) = Json.parseToJsonElement(res("$name.evals.json")).jsonArray.map { p ->
        p.jsonArray.map { l ->
            val o = l.jsonObject
            val mate = o["mate"]?.jsonPrimitive?.int
            Line(o["cp"]?.jsonPrimitive?.int, mate, o["pv"]!!.jsonArray.map { it.jsonPrimitive.content },
                if (mate == 0) o["win"]!!.jsonPrimitive.double == 0.0 else null)
        }
    }

    @Test fun missedMateReachesCheckmate() {
        assumeTrue(javaClass.getResource("/private.pgn") != null)
        val game = Pgn.parse(res("private.pgn"))
        val evals = evals("private")
        val moves = Reviewer.review(game, evals, emptyMap()).moves
        val m = moves[36]
        assertEquals("Nxf6", m.san)
        assertEquals(5, m.missedMate)
        assertEquals(9, m.best.size)
        assertTrue(m.best.last().san.endsWith("#"))
        assertFalse(m.mateCutOff)
        // Whoever plays the mate has missed nothing
        assertNull(moves.last().missedMate)
        for (x in moves) if (x.missedMate != null) assertTrue(x.best.last().san.endsWith("#"))

        // An old game with only six plies gets completed
        val old = m.copy(best = m.best.take(6))
        assertTrue(old.mateCutOff)
        val before = game.moves.take(36).fold(game.start) { p, x -> p.play(x) }
        assertEquals(m, Reviewer.completeMate(old, before, evals[36].first()))
        assertNull(Reviewer.completeMate(old, before, Line(300, null, evals[36].first().pv)))
    }

    /** Kotlin and the reference in algorithm/analyze.cjs must rate moves identically. */
    @Test fun sameRatingsAsReference() {
        val book = File("src/main/assets/openings.tsv").readLines().associate { it.substringBefore('\t') to it.substringAfter('\t') }
        // The game “private” only exists locally
        for (name in listOf("opera", "byrne-fischer", "blunders", "miss", "private").filter { javaClass.getResource("/$it.pgn") != null }) {
            val game = Pgn.parse(res("$name.pgn"))
            val expected = Json.parseToJsonElement(res("$name.json")).jsonObject
            val evals = evals(name)
            val r = Reviewer.review(game, evals, book)
            expected["moves"]!!.jsonArray.forEachIndexed { i, e ->
                val m = r.moves[i]
                assertEquals("$name $i", e.jsonObject["san"]!!.jsonPrimitive.content, m.san)
                assertEquals("$name $i ${m.san}", e.jsonObject["q"]!!.jsonPrimitive.content, m.quality.name.lowercase())
                assertEquals(e.jsonObject["best"]!!.jsonArray.take(6).map { it.jsonPrimitive.content }, m.best.take(6).map { it.san })
                assertFalse("null" in Coach.text(m, r.opening))
            }
            val acc = expected["acc"]!!.jsonObject
            assertEquals(acc["w"]!!.jsonPrimitive.double, r.accuracyWhite, 0.06)
            assertEquals(acc["b"]!!.jsonPrimitive.double, r.accuracyBlack, 0.06)
        }
    }

    @Test fun pgnWithCommentsAndVariations() {
        val g = Pgn.parse("""
            [Event "Live Chess"]
            [Site "Internet"]
            [White "one"]
            [Black "two"]
            [Result "1-0"]
            [CurrentPosition "r1bqkb1r/pppp1Qpp/2n2n2/4p3/2B1P3/8/PPPP1PPP/RNB1K1NR b KQkq - 0 4"]
            [ECOUrl "https://example.org/openings/Bishops-Opening"]

            1. e4 {[%clk 0:09:58.1]} 1... e5 {[%clk 0:09:57]} 2. Bc4 $1 {Text (with brackets)} (2. Nf3 Nc6 (2... d6) 3. Bb5) 2... Nc6 3.Qh5 Nf6?? 4.Qxf7# 1-0

            [Event "Next"]
            1. d4 *
        """.trimIndent())
        assertEquals(7, g.moves.size)
        assertEquals("one", g.headers["White"])
        assertEquals("two", g.headers["Black"])
    }

    @Test fun missingHeadersAndSpecialMoves() {
        assertEquals(5, Pgn.parse("1.e4 e5 2.Nf3 Nc6 3.Bb5").moves.size)
        val g = Pgn.parse("1. e4 a6 2. e5 d5 3. exd6 b5 4. dxc7 b4 5. cxb8=N b3 6. Nf3 bxa2 7. Be2 axb1=Q 8. O-O")
        assertEquals(15, g.moves.size)
    }

    @Test fun ownSide() {
        fun game(white: String, black: String, result: String) = SavedGame(pgn = "", white = white, black = black, result = result, date = "", moves = "")
        val black = game("Example", "player1", "0–1")
        assertEquals(false, black.playedWhite(" Player1 "))
        assertEquals(Outcome.WON, black.outcome("Player1"))
        assertEquals(Outcome.LOST, black.outcome("Example"))
        assertEquals(Outcome.WON, game("player1", "x", "1–0").outcome("player1"))
        assertEquals(Outcome.LOST, game("player1", "x", "0–1").outcome("player1"))
        assertEquals(Outcome.DRAW, game("x", "player1", "½–½").outcome("player1"))
        assertNull(game("player1", "x", "").outcome("player1"))
        assertNull(black.outcome(""))
        assertNull(black.outcome("somebody"))
    }

    @Test fun readableErrors() {
        fun msg(s: String) = assertThrows(PgnException::class.java) { Pgn.parse(s) }.message!!
        assertTrue("Link" in msg("Look at my game: https://example.org/game/live/123"))
        assertTrue("keine Schachpartie" in msg("Hello world"))
        assertTrue("keine Schachpartie" in msg(""))
        assertTrue("Zug 2." in msg("1. e4 e5 2. Ke4"))
        assertTrue("Chess960" in msg("[Variant \"Chess960\"]\n\n1. e4"))
    }
}
