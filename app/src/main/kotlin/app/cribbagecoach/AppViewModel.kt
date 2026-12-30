package app.cribbagecoach

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.cribbagecoach.coach.Guide
import app.cribbagecoach.rules.GameEngine
import app.cribbagecoach.rules.Phase
import app.cribbagecoach.session.GameSession
import app.cribbagecoach.session.Pace
import app.cribbagecoach.session.SavedGame
import app.cribbagecoach.session.Settings
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.job

/** Holds what outlives a screen: settings, lesson progress and the game being played. */
class AppViewModel(
    private val store: Store,
    private val thinking: CoroutineContext = Dispatchers.Default,
    private val pace: Pace? = null,
) : ViewModel() {

    var settings by mutableStateOf(store.settings)
        private set

    var finishedLessons by mutableStateOf(store.finishedLessons)
        private set

    /** Whether there is an unfinished game to go back to. */
    var hasGame by mutableStateOf(store.game != null)
        private set

    var session: GameSession? by mutableStateOf(null)
        private set

    private var sessionScope: CoroutineScope? = null

    fun change(settings: Settings) {
        this.settings = settings
        store.settings = settings
        session?.settings = settings
    }

    fun finishLesson(id: String) {
        finishedLessons = finishedLessons + id
        store.finishedLessons = finishedLessons
    }

    /** Goes back to the saved game, or starts a new one if there is nothing to go back to. */
    fun resumeGame() {
        if (session == null) start(store.game ?: SavedGame(GameEngine().newGame()))
    }

    fun newGame() = start(SavedGame(GameEngine().newGame()))

    /** A game with a chosen first hand and every stage explained. */
    fun guidedGame() = start(SavedGame(GameEngine().newGame(Guide.firstDealer, Guide.firstDeck), guided = true))

    private fun start(game: SavedGame) {
        sessionScope?.cancel()
        val scope = CoroutineScope(viewModelScope.coroutineContext + Job(viewModelScope.coroutineContext.job))
        sessionScope = scope
        save(game)
        session = GameSession(
            saved = game,
            settings = settings,
            scope = scope,
            thinking = thinking,
            pace = pace ?: if (game.guided) Pace.Relaxed else Pace.Normal,
            onMove = ::save,
        )
    }

    private fun save(game: SavedGame) {
        val unfinished = game.takeIf { it.game.phase != Phase.GAME_OVER }
        store.game = unfinished
        hasGame = unfinished != null
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                AppViewModel(Store(app.getSharedPreferences("cribbage", Context.MODE_PRIVATE)))
            }
        }
    }
}
