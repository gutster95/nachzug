package app.nachzug

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.nachzug.core.Game
import app.nachzug.core.Pgn
import app.nachzug.core.PgnException
import app.nachzug.core.Reviewer
import app.nachzug.core.t
import app.nachzug.data.Analyzer
import app.nachzug.data.GameStore
import app.nachzug.data.SavedGame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

sealed interface Screen {
    data object Home : Screen
    /** [wins]: White's winning chance for every position evaluated so far. */
    data class Loading(val game: SavedGame, val parsed: Game, val boards: List<String>, val wins: List<Double>) : Screen
    data class Summary(val game: SavedGame) : Screen
    /** [index] -1 is the starting position, [line] the step within the best line. */
    data class Review(val game: SavedGame, val index: Int, val line: Int? = null) : Screen
}

class AppModel(app: Application) : AndroidViewModel(app) {
    // The German storage names are kept so that updates still find existing games and settings
    private val store = GameStore(File(app.filesDir, "partien"))
    private val book = viewModelScope.async(Dispatchers.IO) {
        app.assets.open("openings.tsv").bufferedReader().useLines { lines ->
            lines.associate { it.substringBefore('\t') to it.substringAfter('\t') }
        }
    }
    private val settings = app.getSharedPreferences("einstellungen", Context.MODE_PRIVATE)
    private var job: Job? = null
    private var mateJob: Job? = null

    val games = mutableStateListOf<SavedGame>()
    var screen by mutableStateOf<Screen>(Screen.Home)
        private set
    var message by mutableStateOf<String?>(null)
    var flipped by mutableStateOf(false)
        private set
    /** The mating line is currently playing by itself. */
    var playing by mutableStateOf(false)
        private set
    /** User name from the PGN headers, used to recognise the user's side in every game. */
    var user by mutableStateOf(settings.getString("benutzername", "").orEmpty())
        private set

    fun rename(name: String) {
        user = name
        settings.edit().putString("benutzername", name.trim()).apply()
    }

    init {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { store.all() }
            games += saved.filter { s -> games.none { it.id == s.id } }
        }
    }

    fun importText(text: String?) {
        job?.cancel()
        mateJob?.cancel()
        job = viewModelScope.launch {
            val parsed = try {
                withContext(Dispatchers.Default) { Pgn.parse(text.orEmpty()) }
            } catch (e: PgnException) {
                message = e.message
                screen = if (screen is Screen.Loading) Screen.Home else screen
                return@launch
            }
            val h = parsed.headers
            fun header(key: String) = h[key]?.trim()?.takeIf { it.isNotEmpty() && it != "?" }
            val moves = parsed.start.key + parsed.moves.joinToString(" ", prefix = " ") { it.uci }
            val white = header("White") ?: t("Weiß", "White")
            val black = header("Black") ?: t("Schwarz", "Black")
            val date = (header("Date") ?: header("UTCDate")).orEmpty()
            val known = games.firstOrNull { it.moves == moves && it.white == white && it.black == black && it.date == date }
            val game = known ?: SavedGame(
                pgn = text!!, white = white, black = black, date = date, moves = moves,
                result = when (h["Result"]) { "1-0" -> "1–0"; "0-1" -> "0–1"; "1/2-1/2" -> "½–½"; else -> "" },
            )
            if (known == null) {
                games.add(0, game)
                withContext(Dispatchers.IO) { store.save(game) }
            }
            if (game.review != null) show(game) else analyse(game, parsed)
        }
    }

    fun importUri(uri: Uri) {
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                try {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                        val bytes = input.readNBytesCompat(2_000_000)
                        // Older PGN files are often Latin-1
                        val utf8 = bytes.toString(Charsets.UTF_8)
                        if ('�' in utf8) bytes.toString(Charsets.ISO_8859_1) else utf8
                    }
                } catch (e: IOException) { null } catch (e: SecurityException) { null }
            }
            if (text == null) message = t("Die Datei lässt sich nicht öffnen.", "The file cannot be opened.") else importText(text)
        }
    }

    fun importExample() = importText(getApplication<Application>().assets.open("example.pgn").bufferedReader().readText())

    fun open(game: SavedGame) { if (game.review != null) show(game) else importText(game.pgn) }

    fun delete(game: SavedGame) {
        mateJob?.cancel()
        games.removeAll { it.id == game.id }
        viewModelScope.launch(Dispatchers.IO) { store.delete(game) }
    }

    private fun show(game: SavedGame) {
        flipped = ownColorIsBlack(game)
        screen = Screen.Summary(game)
        mateJob?.cancel()
        if (game.review!!.moves.any { it.mateCutOff }) mateJob = viewModelScope.launch { completeMates(game) }
    }

    /** Completes mating lines that older versions cut off, in the background. Ratings stay unchanged. */
    private suspend fun completeMates(game: SavedGame) {
        try {
            val review = game.review!!
            val parsed = withContext(Dispatchers.Default) { Pgn.parse(game.pgn) }
            var p = parsed.start
            val moves = review.moves.mapIndexed { i, m ->
                val before = p
                p = p.play(parsed.moves[i])
                if (m.mateCutOff) Reviewer.completeMate(m, before, Analyzer.best(before)) ?: m else m
            }
            if (moves == review.moves) return
            val done = game.copy(review = review.copy(moves = moves))
            withContext(Dispatchers.IO) { store.save(done) }
            games.indexOfFirst { it.id == done.id }.let { if (it >= 0) games[it] = done }
            when (val s = screen) {
                is Screen.Summary -> if (s.game.id == done.id) screen = Screen.Summary(done)
                is Screen.Review -> if (s.game.id == done.id) screen = s.copy(game = done)
                else -> {}
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The shorter line stays, the game is still fully usable
        }
    }

    /** Without a matching user name, whoever appears more often in the saved games counts as the user. */
    private fun ownColorIsBlack(game: SavedGame): Boolean {
        game.playedWhite(user)?.let { return !it }
        fun count(name: String) = games.count { it.white == name || it.black == name }
        return count(game.black) > count(game.white)
    }

    private suspend fun analyse(game: SavedGame, parsed: Game) {
        val boards = parsed.moves.runningFold(parsed.start) { p, m -> p.play(m) }.map { it.board }
        screen = Screen.Loading(game, parsed, boards, emptyList())
        try {
            val evals = Analyzer.evaluate(parsed) { _, line ->
                viewModelScope.launch {
                    (screen as? Screen.Loading)?.takeIf { it.game.id == game.id }?.let { screen = it.copy(wins = it.wins + line.win) }
                }
            }
            val done = withContext(Dispatchers.Default) { game.copy(review = Reviewer.review(parsed, evals, book.await())) }
            withContext(Dispatchers.IO) { store.save(done) }
            games.indexOfFirst { it.id == done.id }.let { if (it >= 0) games[it] = done }
            show(done)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            screen = Screen.Home
            message = t("Die Analyse ist fehlgeschlagen: ${e.message}. Tippe die Partie an, um es noch einmal zu versuchen.", "The analysis failed: ${e.message}. Tap the game to try again.")
        }
    }

    // Navigation

    fun back() {
        screen = when (val s = screen) {
            is Screen.Loading -> { job?.cancel(); Screen.Home }
            is Screen.Review -> if (s.line != null) s.copy(line = null) else Screen.Summary(s.game)
            else -> Screen.Home
        }
    }

    fun go(game: SavedGame, index: Int) { screen = Screen.Review(game, index.coerceIn(-1, game.review!!.moves.lastIndex)) }
    fun flip() { flipped = !flipped }

    /** Manual navigation stops the automatic playback. */
    fun step(delta: Int) {
        playing = false
        move(delta)
    }

    fun playNext() {
        val s = screen as? Screen.Review ?: return
        val last = s.line == null || s.line >= s.game.review!!.moves[s.index].best.lastIndex
        if (last) playing = false else move(1)
    }

    private fun move(delta: Int) {
        val s = screen as? Screen.Review ?: return
        val moves = s.game.review!!.moves
        screen = when {
            s.line == null -> s.copy(index = (s.index + delta).coerceIn(-1, moves.lastIndex))
            s.line + delta < 0 -> s.copy(line = null)
            else -> s.copy(line = (s.line + delta).coerceAtMost(moves[s.index].best.lastIndex))
        }
    }

    /** A missed mate plays by itself, other lines are stepped through by hand. */
    fun showBest(on: Boolean) {
        val s = screen as? Screen.Review ?: return
        playing = on && s.game.review!!.moves[s.index].missedMate != null
        screen = s.copy(line = if (on) 0 else null)
    }
}

private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (out.size() < limit) {
        val n = read(buffer)
        if (n < 0) break
        out.write(buffer, 0, n)
    }
    return out.toByteArray()
}
