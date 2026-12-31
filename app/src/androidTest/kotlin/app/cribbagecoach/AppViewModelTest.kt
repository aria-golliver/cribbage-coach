package app.cribbagecoach

import android.content.Context
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.GameEngine
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.session.SavedGame
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

/** Stores things away from where the app keeps its own. */
@RunWith(AndroidJUnit4::class)
class AppViewModelTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val preferences = context.getSharedPreferences("model-test", Context.MODE_PRIVATE).apply { edit { clear() } }

    @get:Rule
    val folder = TemporaryFolder(context.cacheDir)

    @Test
    fun aGameThatEndsUnseenIsThereToGoBackToUntilItHasBeenSeen() {
        val store = Store(preferences, folder.root)
        store.game = SavedGame(aboutToEnd())
        val model = onMain { AppViewModel(store) }
        val session = onMain {
            model.resumeGame()
            model.leaveTable()
            checkNotNull(model.session)
        }
        runBlocking { withTimeout(10_000) { session.table.first { it.game.winner != null } } }
        onMain {
            assertEquals(1, model.pastGames.size)
            assertTrue(model.hasGame)
            model.leaveTable()
            assertFalse(model.hasGame)
        }
    }

    @Test
    fun theClosingGameGoesOnWhereItWasLeftUntilItIsOver() {
        val store = Store(preferences, folder.root)
        val hand = GameEngine().newGame(Seat.YOU, FullDeck)
        store.closingGame = SavedGame(hand)
        val model = onMain { AppViewModel(store) }
        assertTrue(model.hasClosingGame)
        onMain { model.startClosingGame() }
        assertEquals(hand, model.levelGame?.saved?.game)

        store.closingGame = SavedGame(aboutToEnd())
        val session = onMain {
            model.startClosingGame()
            checkNotNull(model.levelGame).session
        }
        runBlocking { withTimeout(10_000) { session.table.first { it.isStored } } }
        onMain {
            assertEquals(1, model.pastGames.size)
            assertTrue(LevelGame.CLOSING in model.finishedLessons)
            assertFalse(AppViewModel(store).hasClosingGame)
        }
    }

    private fun <T : Any> onMain(work: () -> T): T {
        lateinit var result: T
        instrumentation.runOnMainSync { result = work() }
        return result
    }
}
