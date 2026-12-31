package app.cribbagecoach

import android.content.Context
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.cribbagecoach.ai.Level
import app.cribbagecoach.coach.Choice
import app.cribbagecoach.coach.Feedback
import app.cribbagecoach.coach.Guide
import app.cribbagecoach.lessons.Drills
import app.cribbagecoach.lessons.Endgame
import app.cribbagecoach.lessons.LastHand
import app.cribbagecoach.lessons.Lessons
import app.cribbagecoach.lessons.Track
import app.cribbagecoach.review.GameRecord
import app.cribbagecoach.review.OwnMistakes
import app.cribbagecoach.review.Practice
import app.cribbagecoach.review.Question
import app.cribbagecoach.review.Round
import app.cribbagecoach.rules.GameEngine
import app.cribbagecoach.rules.Phase
import app.cribbagecoach.session.GameSession
import app.cribbagecoach.session.SavedGame
import app.cribbagecoach.session.Settings
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext

/** Holds what outlives a screen: settings, progress, and whatever is being played. */
class AppViewModel(private val store: Store) : ViewModel() {

    var settings by mutableStateOf(store.settings)
        private set

    var finishedLessons by mutableStateOf(store.finishedLessons)
        private set

    /** The furthest step the player has seen of each lesson that is not finished, by the lesson's id. */
    var stepsReached by mutableStateOf(store.stepsReached)
        private set

    /** Someone is new until they have started a game, whatever lessons they have done. */
    val isNewPlayer: Boolean get() = !hasGame && pastGames.isEmpty()

    /** Whether the lessons have taught the player all the rules. */
    val knowsTheRules: Boolean
        get() = Lessons.all.filter { it.track == Track.RULES }.all { it.id in finishedLessons }

    /** Whether there is a game to go back to: an unfinished one, or one that ended while the player was not looking. */
    var hasGame by mutableStateOf(store.game != null)
        private set

    /** When each of the games that were kept ended, latest first. */
    var pastGames by mutableStateOf(store.pastGames)
        private set

    /** Which of those the player has just finished, if any. */
    var lastGame: Long? by mutableStateOf(null)
        private set

    var practice by mutableStateOf(store.practice)
        private set

    /** Days since 1970, as of when the app was last opened. */
    private var today by mutableLongStateOf(LocalDate.now().toEpochDay())

    private val ownTable = Table()
    private val levelTable = Table()

    /** The player's own game. */
    var session: GameSession? by mutableStateOf(null)
        private set

    /** What is being played of the endgame level. It leaves the player's own game alone. */
    var levelGame: LevelGame? by mutableStateOf(null)
        private set

    fun change(settings: Settings) {
        this.settings = settings
        store.settings = settings
        session?.settings = settings
    }

    fun finishLesson(id: String) {
        finishedLessons = finishedLessons + id
        store.finishedLessons = finishedLessons
        update(stepsReached - id)
    }

    fun reachStep(id: String, step: Int) {
        if (step > (stepsReached[id] ?: 0)) update(stepsReached + (id to step))
    }

    private fun update(stepsReached: Map<String, Int>) {
        this.stepsReached = stepsReached
        store.stepsReached = stepsReached
    }

    /** The app can stay open for days, so this is for each time the player comes back to it. */
    fun checkTheDate() {
        today = LocalDate.now().toEpochDay()
    }

    /** Goes back to the saved game. */
    fun resumeGame() {
        if (session == null) store.game?.let(::start)
    }

    /** The player has seen the table as it is now. The computer may still have something to do, even end the game. */
    fun leaveTable() {
        session?.let { hasGame = it.table.value.game.winner == null }
    }

    fun newGame() = replaceGame(SavedGame(GameEngine().newGame()))

    /** A game with a chosen first hand and every stage explained. */
    fun guidedGame() = replaceGame(SavedGame(GameEngine().newGame(Guide.firstDealer, Guide.firstDeck), guided = true))

    /** Even a game that is given up has something to learn from. */
    private fun replaceGame(game: SavedGame) {
        store.game?.let { learnFrom(it.choices) }
        start(game)
    }

    private fun start(game: SavedGame) {
        save(game)
        session = ownTable.open(game, settings, onMove = ::save)
    }

    private fun save(game: SavedGame) {
        val isOver = game.game.phase == Phase.GAME_OVER
        // Kept first, so that the app closing halfway can never lose the game altogether.
        if (isOver) keep(game)
        store.game = game.takeUnless { isOver }
        if (!isOver) hasGame = true
    }

    private fun keep(game: SavedGame) {
        val record = GameRecord(System.currentTimeMillis(), game.game.scores, game.choices)
        store.keep(record)
        pastGames = store.pastGames
        lastGame = record.endedAt
        learnFrom(game.choices)
    }

    suspend fun readPastGame(endedAt: Long): GameRecord? = withContext(Dispatchers.IO) { store.pastGame(endedAt) }

    suspend fun readPastGames(): List<GameRecord> =
        withContext(Dispatchers.IO) { store.pastGames.mapNotNull(store::pastGame) }

    fun startLastHand(hand: LastHand) = startLevel(hand.id, SavedGame(hand.start)) {
        if (hand.isOver(it.game) && hand.isDone(it.game, it.choices)) finishLesson(hand.id)
    }

    /** Whether there is a closing game to go back to. */
    val hasClosingGame: Boolean get() = levelGame != null || store.closingGame != null

    /** Goes on with the closing game if it has begun. Once it is over, it is kept with the player's other games. */
    fun startClosingGame() {
        // It can end while the player is not looking, and then the end is still there to be seen.
        if (levelGame?.let { it.id == LevelGame.CLOSING && !it.isPutAway } == true) return
        // Stored right away, because Android can close the app before the first move.
        val game = store.closingGame ?: SavedGame(Endgame.closingGame()).also { store.closingGame = it }
        startLevel(LevelGame.CLOSING, game) {
            val isOver = it.game.phase == Phase.GAME_OVER
            if (isOver) {
                keep(it)
                finishLesson(LevelGame.CLOSING)
            }
            store.closingGame = it.takeUnless { isOver }
        }
    }

    /** Always against the same computer and with the coach, whatever the settings say. */
    private fun startLevel(id: String, game: SavedGame, onMove: (SavedGame) -> Unit) {
        val saved = mutableStateOf(game)
        val session = levelTable.open(saved.value, settings.copy(level = Level.STANDARD, coach = true)) {
            saved.value = it
            onMove(it)
        }
        levelGame = LevelGame(id, session, saved)
    }

    /** Today's five, or null while they have not been put together. */
    val five: Round? get() = practice.fiveOn(today)

    /** Puts today's five together if that has not been done. Finding new positions takes a moment. */
    suspend fun startFive() {
        val five = withContext(Dispatchers.Default) { practice.startFive(today, Drills()).five }
        // A game can end in the meantime, and its mistakes should not get lost.
        update(practice.copy(five = five))
    }

    fun answerInFive(question: Question, feedback: Feedback) =
        update(practice.answeredInFive(question, feedback, today))

    val ownMistakes: OwnMistakes get() = practice.ownMistakes(today)

    fun startOwnMistakes() = update(practice.startOwn(today))

    fun startMistakesOf(game: GameRecord) = update(practice.startOwn(today, game.mistakes))

    fun answerInOwn(question: Question, feedback: Feedback) = update(practice.answeredInOwn(question, feedback, today))

    private fun learnFrom(choices: List<Choice>) = update(practice.afterGame(choices, today))

    private fun update(practice: Practice) {
        this.practice = practice
        store.practice = practice
    }

    /** Room for one game. Opening another one ends whatever was still going on in the last. */
    private inner class Table {
        private var work: CoroutineScope? = null

        fun open(game: SavedGame, settings: Settings, onMove: (SavedGame) -> Unit): GameSession {
            work?.cancel()
            val scope = CoroutineScope(viewModelScope.coroutineContext + Job(viewModelScope.coroutineContext.job))
            work = scope
            return GameSession(game, settings, scope, thinking = Dispatchers.Default, onMove = onMove)
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                AppViewModel(Store(app.getSharedPreferences("cribbage", Context.MODE_PRIVATE), app.filesDir))
            }
        }
    }
}

/** One of the last hands of the endgame level, or its closing game. */
class LevelGame(val id: String, val session: GameSession, saved: State<SavedGame>) {
    /** The game as of the last move. */
    val saved: SavedGame by saved

    /** Whether the player has seen how it ended, and is done with the table. */
    var isPutAway by mutableStateOf(false)

    /** The toss that was not taken back, or null if there has not been one. */
    val toss: Choice? get() = saved.choices.find { it.view.isToss && !it.takenBack }

    companion object {
        /** Progress is saved under this name, so it must never change. */
        const val CLOSING = "endgame-closing"
    }
}
