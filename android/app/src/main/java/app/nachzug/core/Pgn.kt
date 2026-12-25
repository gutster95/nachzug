package app.nachzug.core

/** Error whose text is shown in the app as is. */
class PgnException(message: String) : Exception(message)

class Game(val headers: Map<String, String>, val start: Position, val moves: List<Move>)

object Pgn {
    private val HEADER = Regex("""\[\s*(\w+)\s+"((?:[^"\\]|\\.)*)"\s*]""")
    private val STANDARD = setOf("", "chess", "standard", "from position", "rated", "casual", "normal")

    /** Reads the first game in the text. */
    fun parse(input: String): Game {
        val text = input.replace("\uFEFF", "").replace('\u00A0', ' ').trim()
        val headers = LinkedHashMap<String, String>()
        var body = text
        val first = HEADER.find(text)
        if (first != null) {
            var pos = first.range.first
            while (true) {
                val h = HEADER.find(text, pos) ?: break
                if (text.substring(pos, h.range.first).isNotBlank()) break
                headers[h.groupValues[1]] = h.groupValues[2].replace("\\\"", "\"").replace("\\\\", "\\")
                pos = h.range.last + 1
            }
            body = text.substring(pos)
        }
        if (headers["Variant"].orEmpty().lowercase() !in STANDARD)
            throw headers["Variant"].let { PgnException(t("Die Schachvariante „$it“ wird nicht unterstützt.", "The chess variant “$it” is not supported.")) }

        val start = headers["FEN"]?.let {
            runCatching { Position.fromFen(it) }.getOrElse { throw PgnException(t("Die Startstellung der Partie ist ungültig.", "The starting position of this game is invalid.")) }
        } ?: Position.START
        val moves = ArrayList<Move>()
        var p = start
        for (token in tokens(body)) {
            val m = p.parseSan(token)
            if (m == null) {
                if (moves.isEmpty() && first == null) throw noGame(text)
                throw "${p.full}${if (p.white) "." else "…"}".let { PgnException(t("Zug $it „$token“ ist nicht lesbar oder nicht erlaubt.", "Move $it “$token” is unreadable or illegal.")) }
            }
            moves += m
            p = p.play(m)
        }
        if (moves.isEmpty()) throw noGame(text)
        return Game(headers, start, moves)
    }

    private fun noGame(text: String) = PgnException(
        if (Regex("https?://", RegexOption.IGNORE_CASE).containsMatchIn(text))
            t("Das ist nur ein Link, die Züge fehlen. Exportiere die Partie als PGN und versuche es noch einmal.", "That is only a link, the moves are missing. Export the game as PGN and try again.")
        else t("Darin steckt keine Schachpartie. Exportiere die Partie als PGN und versuche es noch einmal.", "There is no chess game in there. Export the game as PGN and try again.")
    )

    /** Move text up to the result, without comments, variations, move numbers and annotation glyphs. */
    private fun tokens(body: String): List<String> {
        val clean = StringBuilder()
        var depth = 0
        var i = 0
        while (i < body.length) {
            when (val c = body[i]) {
                '{' -> { i = body.indexOf('}', i).let { if (it < 0) body.length else it }; clean.append(' ') }
                ';' -> { i = body.indexOf('\n', i).let { if (it < 0) body.length else it }; clean.append(' ') }
                '(' -> depth++
                ')' -> if (depth > 0) depth--
                '[' -> if (depth == 0) break // next game
                else -> if (depth == 0) clean.append(c)
            }
            i++
        }
        val out = ArrayList<String>()
        for (raw in clean.split(Regex("\\s+"))) {
            if (raw in setOf("1-0", "0-1", "1/2-1/2", "*")) break
            val t = raw.replace(Regex("^\\d+\\.+"), "").replace(Regex("\\$\\d+"), "")
            if (t.isEmpty() || t.all { it.isDigit() || it in ".!?" }) continue
            out += t
        }
        return out
    }
}
