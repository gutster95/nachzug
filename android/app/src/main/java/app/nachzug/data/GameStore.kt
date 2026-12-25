package app.nachzug.data

import app.nachzug.core.Review
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
data class SavedGame(
    val id: String = UUID.randomUUID().toString(),
    val added: Long = System.currentTimeMillis(),
    val pgn: String,
    val white: String,
    val black: String,
    val result: String,
    val date: String,
    /** Move sequence, to recognise the same game again. */
    val moves: String,
    val review: Review? = null,
) {
    /** Whether [user] played White, null without a name or if they did not play. */
    fun playedWhite(user: String): Boolean? = user.trim().let { name ->
        when {
            name.isEmpty() -> null
            white.trim().equals(name, ignoreCase = true) -> true
            black.trim().equals(name, ignoreCase = true) -> false
            else -> null
        }
    }

    fun outcome(user: String): Outcome? {
        val own = playedWhite(user) ?: return null
        return when (result) {
            "1–0" -> if (own) Outcome.WON else Outcome.LOST
            "0–1" -> if (own) Outcome.LOST else Outcome.WON
            "½–½" -> Outcome.DRAW
            else -> null
        }
    }
}

enum class Outcome { WON, LOST, DRAW }

/** One JSON file per game. */
class GameStore(private val dir: File) {
    private val json = Json { ignoreUnknownKeys = true }

    fun all(): List<SavedGame> {
        dir.mkdirs()
        return dir.listFiles { f -> f.extension == "json" }.orEmpty()
            .mapNotNull { f -> runCatching { json.decodeFromString<SavedGame>(f.readText()) }.getOrNull() }
            .sortedByDescending { it.added }
    }

    fun save(game: SavedGame) {
        dir.mkdirs()
        val tmp = File(dir, "${game.id}.tmp")
        tmp.writeText(json.encodeToString(SavedGame.serializer(), game))
        tmp.renameTo(File(dir, "${game.id}.json"))
    }

    fun delete(game: SavedGame) { File(dir, "${game.id}.json").delete() }
}
