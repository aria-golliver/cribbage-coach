package app.cribbagecoach

import android.content.SharedPreferences
import androidx.core.content.edit
import app.cribbagecoach.session.SavedGame
import app.cribbagecoach.session.Settings
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/** Keeps settings, lesson progress and the current game on the device. */
class Store(private val preferences: SharedPreferences) {
    private val json = Json { ignoreUnknownKeys = true }

    var settings: Settings
        get() = read("settings", Settings.serializer()) ?: Settings()
        set(value) = write("settings", Settings.serializer(), value)

    /** The game in progress, or null when there isn't one. */
    var game: SavedGame?
        get() = read("game", SavedGame.serializer())
        set(value) = write("game", SavedGame.serializer(), value)

    var finishedLessons: Set<String>
        get() = preferences.getStringSet("lessons", null).orEmpty().toSet()
        set(value) = preferences.edit { putStringSet("lessons", value) }

    private fun <T : Any> read(key: String, serializer: KSerializer<T>): T? {
        val text = preferences.getString(key, null) ?: return null
        // Something saved by an incompatible version is dropped rather than crashing the app.
        return runCatching { json.decodeFromString(serializer, text) }.getOrNull()
    }

    private fun <T : Any> write(key: String, serializer: KSerializer<T>, value: T?) =
        preferences.edit { putString(key, value?.let { json.encodeToString(serializer, it) }) }
}
