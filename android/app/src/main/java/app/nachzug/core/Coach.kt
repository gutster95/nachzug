package app.nachzug.core

import kotlin.math.abs
import kotlin.math.roundToInt

/** All texts about a move. */
object Coach {
    private val LETTERS = mapOf('Q' to 'D', 'R' to 'T', 'B' to 'L', 'N' to 'S')

    /** Move in the language of the app: Qxd7 becomes Dxd7 in German. */
    fun notation(san: String) = if (german) san.map { LETTERS[it] ?: it }.joinToString("") else san

    /** The opening book stores "German|English". Games from older versions only have the German name. */
    fun opening(names: String) = if (german) names.substringBefore('|') else names.substringAfter('|')

    fun name(q: Quality) = when (q) {
        Quality.BRILLIANT -> t("Brillant", "Brilliant")
        Quality.GREAT -> t("Großartig", "Great")
        Quality.BEST -> t("Bester Zug", "Best move")
        Quality.EXCELLENT -> t("Ausgezeichnet", "Excellent")
        Quality.GOOD -> t("Gut", "Good")
        Quality.BOOK -> t("Theorie", "Book")
        Quality.FORCED -> t("Erzwungen", "Forced")
        Quality.INACCURACY -> t("Ungenauigkeit", "Inaccuracy")
        Quality.MISTAKE -> t("Fehler", "Mistake")
        Quality.MISS -> t("Verpasst", "Miss")
        Quality.BLUNDER -> t("Patzer", "Blunder")
    }

    fun title(m: MoveReview) = notation(m.san) + " " + when (m.quality) {
        Quality.BRILLIANT -> t("ist brillant", "is brilliant")
        Quality.GREAT -> t("ist großartig", "is great")
        Quality.BEST -> t("ist der beste Zug", "is the best move")
        Quality.EXCELLENT -> t("ist ausgezeichnet", "is excellent")
        Quality.GOOD -> t("ist gut", "is good")
        Quality.BOOK -> t("ist Theorie", "is a book move")
        Quality.FORCED -> t("ist erzwungen", "is forced")
        Quality.INACCURACY -> t("ist ungenau", "is inaccurate")
        Quality.MISTAKE -> t("ist ein Fehler", "is a mistake")
        Quality.MISS -> t("verpasst eine Chance", "misses a chance")
        Quality.BLUNDER -> t("ist ein Patzer", "is a blunder")
    }

    fun eval(m: MoveReview) = when {
        m.mate == 0 -> if (m.white) "1–0" else "0–1"
        m.mate != null -> "M${abs(m.mate)}"
        else -> (if (m.cp!! < 0) "−" else "+") + String.format(numbers, "%.1f", abs(m.cp) / 100.0)
    }

    fun text(m: MoveReview, opening: String?): String {
        val best = m.best.firstOrNull()?.let { notation(it.san) }
        val mateFor = m.mate?.takeIf { it != 0 && (it > 0) == m.white }?.let(::abs)
        val mateAgainst = m.mate?.takeIf { it != 0 && (it > 0) != m.white }?.let(::abs)
        return when (m.quality) {
            Quality.BOOK -> t("Bekannter Eröffnungszug", "Known opening move") + (opening?.let { ": ${opening(it)}." } ?: ".")
            Quality.BRILLIANT -> t("Opfert ${offer(m)}, und genau das ist ", "Sacrifices ${offer(m)}, and that is ") + (if (m.loss == 0.0) t("der stärkste Weg.", "the strongest path.") else t("ein starker Weg.", "a strong path.")) +
                (mateFor?.let { t(" Matt in $it.", " Mate in $it.") } ?: "")
            Quality.GREAT -> t("Der einzige starke Zug. Jede Alternative gibt viel vom Vorteil her.", "The only strong move. Every alternative gives away much of the advantage.")
            Quality.BEST -> if (m.mate == 0) t("Schachmatt. Die Partie ist entschieden.", "Checkmate. The game is over.")
                else t("Genau der Zug, den Stockfish spielt.", "Exactly the move Stockfish plays.") + (if (m.reply.isEmpty()) "" else m.reply.joinToString(" ", transform = ::notation).let { t(" Erwartet: $it.", " Expected: $it.") })
            Quality.FORCED -> t("Der einzige legale Zug.", "The only legal move.")
            Quality.EXCELLENT -> if (best == null) t("Praktisch gleichwertig.", "Practically as good.") else t("Fast so gut wie $best.", "Almost as good as $best.")
            Quality.MISS -> if (m.hadMate != null && best != null) t("$best führte zum Matt in ${m.hadMate}.", "$best led to mate in ${m.hadMate}.")
                else t("Der Gegner hatte einen Fehler gemacht. $best hätte ihn bestraft.", "The opponent made a mistake. $best would have punished it.")
            else -> t("Besser war $best. Der Zug kostet ${m.loss.roundToInt()} % Gewinnchance.", "$best was better. This move costs ${m.loss.roundToInt()}% winning chance.") +
                (mateAgainst?.let { t(" Jetzt droht Matt in $it.", " Mate in $it is now threatened.") } ?: "")
        }
    }

    private fun offer(m: MoveReview) = when (m.offered) {
        'r' -> if (m.offeredValue == 2) t("die Qualität", "the exchange") else t("den Turm", "the rook")
        'q' -> t("die Dame", "the queen")
        'b' -> t("den Läufer", "the bishop")
        'n' -> t("den Springer", "the knight")
        else -> t("Material", "material")
    }
}
