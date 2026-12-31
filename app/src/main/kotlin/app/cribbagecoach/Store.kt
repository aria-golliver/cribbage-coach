package app.cribbagecoach

import android.content.SharedPreferences
import android.util.AtomicFile
import androidx.core.content.edit
import androidx.core.util.readText
import androidx.core.util.writeText
import app.cribbagecoach.review.GameRecord
import app.cribbagecoach.review.Practice
import app.cribbagecoach.session.SavedGame
import app.cribbagecoach.session.Settings
import java.io.File
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Keeps settings, progress and games on the device. What can grow has files of its own in [folder], because a change
 * to one preference rewrites them all.
 */
class Store(private val preferences: SharedPreferences, private val folder: File) {
    private val json = Json { ignoreUnknownKeys = true }

    var settings: Settings
        get() = decode(preferences.getString("settings", null), Settings.serializer()) ?: Settings()
        set(value) = preferences.edit { putString("settings", json.encodeToString(Settings.serializer(), value)) }

    /** The game in progress, or null when there isn't one. */
    var game: SavedGame?
        get() = readGame("game")
        set(value) = writeGame("game", value)

    /** The same for the game that closes the endgame level. */
    var closingGame: SavedGame?
        get() = readGame("closing")
        set(value) = writeGame("closing", value)

    private fun readGame(key: String) = decode(preferences.getString(key, null), SavedGame.serializer())
    private fun writeGame(key: String, game: SavedGame?) =
        preferences.edit { putString(key, game?.let { json.encodeToString(SavedGame.serializer(), it) }) }

    var finishedLessons: Set<String>
        get() = preferences.getStringSet("lessons", null).orEmpty().toSet()
        set(value) = preferences.edit { putStringSet("lessons", value) }

    /** The furthest step the player has seen of each lesson that is not finished, by the lesson's id. */
    var stepsReached: Map<String, Int>
        get() = decode(preferences.getString("steps", null), stepsSerializer).orEmpty()
        set(value) = preferences.edit { putString("steps", json.encodeToString(stepsSerializer, value)) }
    private val stepsSerializer = MapSerializer(String.serializer(), Int.serializer())

    var practice: Practice
        get() = read(File(folder, "practice.json"), Practice.serializer()) ?: Practice()
        set(value) = write(File(folder, "practice.json"), Practice.serializer(), value)

    /** When each of the games that were kept ended, latest first. */
    val pastGames: List<Long>
        get() = games.list().orEmpty().mapNotNull { it.removeSuffix(".json").toLongOrNull() }.sortedDescending()

    fun pastGame(endedAt: Long): GameRecord? = read(fileOf(endedAt), GameRecord.serializer())

    /** Keeps a finished game, and lets go of the oldest one once there are too many. */
    fun keep(game: GameRecord) {
        write(fileOf(game.endedAt), GameRecord.serializer(), game)
        // If the clock was set back, this game can look like the oldest.
        for (old in pastGames.sortedByDescending { it == game.endedAt }.drop(GAMES_KEPT)) fileOf(old).delete()
    }

    private val games = File(folder, "games")
    private fun fileOf(endedAt: Long) = File(games, "$endedAt.json")

    private fun <T : Any> read(file: File, serializer: KSerializer<T>): T? =
        decode(runCatching { AtomicFile(file).readText() }.getOrNull(), serializer)

    /** Without room on the device the change is lost, which is better than the game coming to a stop. */
    private fun <T : Any> write(file: File, serializer: KSerializer<T>, value: T) {
        val text = json.encodeToString(serializer, value)
        runCatching { AtomicFile(file).writeText(text) }
    }

    /** Something saved by an incompatible version is dropped rather than crashing the app. */
    private fun <T : Any> decode(text: String?, serializer: KSerializer<T>): T? =
        text?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }

    private companion object {
        /** Just under a megabyte. */
        const val GAMES_KEPT = 50
    }
}
