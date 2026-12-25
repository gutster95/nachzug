package app.nachzug.core

import kotlin.math.abs

/** Squares count from a8 = 0 to h1 = 63. */
fun squareOf(name: String) = (8 - name[1].digitToInt()) * 8 + (name[0] - 'a')
fun squareName(sq: Int) = "${'a' + sq % 8}${8 - sq / 8}"

data class Move(val from: Int, val to: Int, val promo: Char? = null) {
    val uci get() = squareName(from) + squareName(to) + (promo ?: "")
}

private val KNIGHT = listOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)
private val DIAGONAL = listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)
private val STRAIGHT = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)

/** Immutable position. White pieces upper case, black lower case, empty squares '.'. */
class Position(
    val board: String,
    val white: Boolean,
    val castling: String = "",
    val ep: Int = -1,
    val half: Int = 0,
    val full: Int = 1,
) {
    private fun mine(c: Char) = c != '.' && c.isUpperCase() == white

    fun attacked(sq: Int, byWhite: Boolean): Boolean {
        val r = sq / 8; val f = sq % 8
        fun at(r: Int, f: Int) = if (r in 0..7 && f in 0..7) board[r * 8 + f] else '.'
        fun side(c: Char) = if (byWhite) c.uppercaseChar() else c
        val pr = if (byWhite) r + 1 else r - 1
        if (at(pr, f - 1) == side('p') || at(pr, f + 1) == side('p')) return true
        if (KNIGHT.any { (a, b) -> at(r + a, f + b) == side('n') }) return true
        for ((dirs, slider) in listOf(DIAGONAL to 'b', STRAIGHT to 'r')) for ((a, b) in dirs) {
            for (i in 1..7) {
                if (r + a * i !in 0..7 || f + b * i !in 0..7) break
                val c = at(r + a * i, f + b * i)
                if (c == '.') continue
                if (c == side(slider) || c == side('q') || (i == 1 && c == side('k'))) return true
                break
            }
        }
        return false
    }

    private fun kingSafe(ofWhite: Boolean): Boolean {
        val k = board.indexOf(if (ofWhite) 'K' else 'k')
        return k < 0 || !attacked(k, !ofWhite)
    }

    val inCheck get() = !kingSafe(white)

    private fun pseudo(): List<Move> {
        val out = ArrayList<Move>(48)
        for (sq in 0..63) {
            val c = board[sq]
            if (!mine(c)) continue
            val r = sq / 8; val f = sq % 8
            when (val t = c.lowercaseChar()) {
                'p' -> {
                    val d = if (white) -1 else 1
                    fun add(to: Int) {
                        if (to / 8 == 0 || to / 8 == 7) "qrbn".forEach { out += Move(sq, to, it) } else out += Move(sq, to)
                    }
                    if (r + d !in 0..7) continue
                    val one = (r + d) * 8 + f
                    if (board[one] == '.') {
                        add(one)
                        if (r == (if (white) 6 else 1) && board[one + d * 8] == '.') add(one + d * 8)
                    }
                    for (df in intArrayOf(-1, 1)) if (f + df in 0..7) {
                        val to = one + df
                        if ((board[to] != '.' && !mine(board[to])) || (to == ep && board[to] == '.')) add(to)
                    }
                }
                'n', 'k' -> {
                    for ((a, b) in if (t == 'n') KNIGHT else DIAGONAL + STRAIGHT)
                        if (r + a in 0..7 && f + b in 0..7 && !mine(board[(r + a) * 8 + f + b])) out += Move(sq, (r + a) * 8 + f + b)
                    if (t == 'k') {
                        val home = if (white) 60 else 4
                        if (sq == home && !attacked(home, !white)) {
                            val rook = if (white) 'R' else 'r'
                            if ((if (white) 'K' else 'k') in castling && board[home + 3] == rook && board[home + 1] == '.' && board[home + 2] == '.' && !attacked(home + 1, !white))
                                out += Move(home, home + 2)
                            if ((if (white) 'Q' else 'q') in castling && board[home - 4] == rook && (1..3).all { board[home - it] == '.' } && !attacked(home - 1, !white))
                                out += Move(home, home - 2)
                        }
                    }
                }
                else -> for ((a, b) in when (t) { 'b' -> DIAGONAL; 'r' -> STRAIGHT; else -> DIAGONAL + STRAIGHT }) {
                    for (i in 1..7) {
                        if (r + a * i !in 0..7 || f + b * i !in 0..7) break
                        val to = (r + a * i) * 8 + f + b * i
                        if (mine(board[to])) break
                        out += Move(sq, to)
                        if (board[to] != '.') break
                    }
                }
            }
        }
        return out
    }

    val legalMoves: List<Move> by lazy { pseudo().filter { play(it).kingSafe(white) } }

    fun isEnPassant(m: Move) = m.to == ep && board[m.from].lowercaseChar() == 'p' && board[m.to] == '.' && m.from % 8 != m.to % 8

    /** Captured piece (lower case) or null. */
    fun captured(m: Move): Char? = when {
        board[m.to] != '.' -> board[m.to].lowercaseChar()
        isEnPassant(m) -> 'p'
        else -> null
    }

    fun play(m: Move): Position {
        val b = board.toCharArray()
        val piece = b[m.from]
        val capture = b[m.to] != '.' || isEnPassant(m)
        val pawn = piece.lowercaseChar() == 'p'
        if (isEnPassant(m)) b[m.to + if (white) 8 else -8] = '.'
        b[m.from] = '.'
        b[m.to] = m.promo?.let { if (white) it.uppercaseChar() else it } ?: piece
        if (piece.lowercaseChar() == 'k' && abs(m.to - m.from) == 2) {
            val (rf, rt) = if (m.to > m.from) m.from + 3 to m.from + 1 else m.from - 4 to m.from - 1
            b[rt] = b[rf]; b[rf] = '.'
        }
        var rights = castling
        for ((sq, lost) in listOf(60 to "KQ", 4 to "kq", 63 to "K", 56 to "Q", 7 to "k", 0 to "q"))
            if (m.from == sq || m.to == sq) rights = rights.filterNot { it in lost }
        // En passant square only if an enemy pawn could really capture there
        var target = -1
        if (pawn && abs(m.to - m.from) == 16) {
            val enemy = if (white) 'p' else 'P'
            val f = m.to % 8
            if ((f > 0 && b[m.to - 1] == enemy) || (f < 7 && b[m.to + 1] == enemy)) target = (m.from + m.to) / 2
        }
        return Position(String(b), !white, rights, target, if (pawn || capture) 0 else half + 1, if (white) full else full + 1)
    }

    /** The same position with the other side to move. */
    fun flipTurn() = Position(board, !white, castling, -1, half, full)

    val isCheckmate get() = inCheck && legalMoves.isEmpty()
    val isStalemate get() = !inCheck && legalMoves.isEmpty()
    val insufficient: Boolean
        get() {
            val rest = board.filter { it != '.' && it.lowercaseChar() != 'k' }.lowercase()
            if (rest.isEmpty() || rest == "n" || rest == "b") return true
            return rest.all { it == 'b' } &&
                (0..63).filter { board[it].lowercaseChar() == 'b' }.map { (it / 8 + it % 8) % 2 }.distinct().size == 1
        }
    val isDraw get() = isStalemate || insufficient || (half >= 100 && !isCheckmate)

    val placement: String
        get() = board.chunked(8).joinToString("/") { row -> row.replace(Regex("\\.+")) { it.value.length.toString() } }

    /** Key for the opening book and for repetitions. */
    val key get() = "$placement ${if (white) "w" else "b"} ${castling.ifEmpty { "-" }}"
    val fen get() = "$key ${if (ep >= 0) squareName(ep) else "-"} $half $full"

    fun san(m: Move): String {
        val p = board[m.from].lowercaseChar()
        val after = play(m)
        val suffix = if (after.isCheckmate) "#" else if (after.inCheck) "+" else ""
        if (p == 'k' && abs(m.to - m.from) == 2) return (if (m.to > m.from) "O-O" else "O-O-O") + suffix
        val x = if (captured(m) != null) "x" else ""
        val to = squareName(m.to)
        if (p == 'p') return (if (x.isEmpty()) "" else "${'a' + m.from % 8}x") + to + (m.promo?.let { "=${it.uppercaseChar()}" } ?: "") + suffix
        val twins = legalMoves.filter { it.to == m.to && it.from != m.from && board[it.from] == board[m.from] }
        val from = squareName(m.from)
        val which = when {
            twins.isEmpty() -> ""
            twins.none { it.from % 8 == m.from % 8 } -> from.take(1)
            twins.none { it.from / 8 == m.from / 8 } -> from.drop(1)
            else -> from
        }
        return "${p.uppercaseChar()}$which$x$to$suffix"
    }

    fun parseSan(text: String): Move? {
        val s = text.trimEnd('+', '#', '!', '?').replace('0', 'O')
        if (s == "O-O" || s == "O-O-O") {
            val step = if (s == "O-O") 2 else -2
            return legalMoves.firstOrNull { board[it.from].lowercaseChar() == 'k' && it.to - it.from == step }
        }
        val g = SAN.matchEntire(s)?.groupValues ?: return null
        val piece = g[1].ifEmpty { "P" }[0].lowercaseChar()
        val promo = g[5].firstOrNull()?.lowercaseChar()
        return legalMoves.filter {
            board[it.from].lowercaseChar() == piece && it.to == squareOf(g[4]) && it.promo == promo &&
                (g[2].isEmpty() || it.from % 8 == g[2][0] - 'a') && (g[3].isEmpty() || it.from / 8 == 8 - g[3].toInt())
        }.singleOrNull()
    }

    fun parseUci(u: String): Move? = legalMoves.firstOrNull { it.uci == u }

    companion object {
        private val SAN = Regex("([KQRBN])?([a-h])?([1-8])?[x-]?([a-h][1-8])=?([QRBN])?")
        val START = fromFen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")

        fun fromFen(fen: String): Position {
            val p = fen.trim().split(Regex("\\s+"))
            val board = p[0].replace("/", "").replace(Regex("\\d")) { ".".repeat(it.value.toInt()) }
            require(board.length == 64 && 'K' in board && 'k' in board) { "Invalid position" }
            return Position(
                board, p.getOrElse(1) { "w" } == "w", p.getOrElse(2) { "-" }.replace("-", ""),
                p.getOrNull(3)?.takeIf { it != "-" }?.let(::squareOf) ?: -1,
                p.getOrNull(4)?.toIntOrNull() ?: 0, p.getOrNull(5)?.toIntOrNull() ?: 1,
            )
        }
    }
}
