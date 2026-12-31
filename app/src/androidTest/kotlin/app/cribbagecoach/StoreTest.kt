package app.cribbagecoach

import android.content.Context
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cribbagecoach.ai.Level
import app.cribbagecoach.review.GameRecord
import app.cribbagecoach.review.Practice
import app.cribbagecoach.rules.PerSeat
import app.cribbagecoach.session.Settings
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

/** Stores things away from where the app keeps its own. */
@RunWith(AndroidJUnit4::class)
class StoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val preferences = context.getSharedPreferences("store-test", Context.MODE_PRIVATE).apply { edit { clear() } }

    @get:Rule
    val folder = TemporaryFolder(context.cacheDir)

    private val store by lazy { Store(preferences, folder.root) }

    @Test
    fun onlyTheLatestGamesAreKept() {
        for (i in 1L..53L) store.keep(GameRecord(endedAt = i, PerSeat(121, 100), Level.EASY))
        assertEquals((53L downTo 4L).toList(), store.pastGames)
        assertEquals(PerSeat(121, 100), store.pastGame(53)?.scores)
        assertNull(store.pastGame(3))
    }

    @Test
    fun aGameIsKeptEvenIfTheClockWasSetBack() {
        for (i in 101L..150L) store.keep(GameRecord(endedAt = i, PerSeat(121, 100), Level.EASY))
        store.keep(GameRecord(endedAt = 1, PerSeat(121, 100), Level.EASY))
        assertEquals((150L downTo 102L) + 1L, store.pastGames)
    }

    @Test
    fun whatCannotBeReadCountsAsMissing() {
        preferences.edit { putString("settings", "{") }
        File(folder.root, "practice.json").writeText("""{"mistakes":""")
        File(folder.newFolder("games"), "5.json").writeText("[]")
        assertEquals(Settings(), store.settings)
        assertEquals(Practice(), store.practice)
        assertNull(store.pastGame(5))
    }
}
