package app.cribbagecoach.session

import app.cribbagecoach.coach.Advice
import app.cribbagecoach.coach.Choice
import app.cribbagecoach.coach.Feedback
import app.cribbagecoach.coach.Guide
import app.cribbagecoach.coach.Study
import app.cribbagecoach.coach.Verdict
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.GameAction
import app.cribbagecoach.rules.GameEngine
import app.cribbagecoach.rules.GameState
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.cardsOf
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.serialization.json.Json

/** Stands in for the coach where a test has to know what it will say. It always suggests the lowest cards. */
internal class LowCardCoach(
    private val view: PlayerView,
    private val judge: (isLowest: Boolean) -> Verdict = { if (it) Verdict.BEST else Verdict.COSTLY },
) : Study {
    private val lowest = if (view.starter == null) view.hand.take(2) else view.playable.take(1)

    override fun hint() = Advice("Lowest first", "That is $lowest.", lowest.toSet())

    override fun feedback(cards: List<Card>): Feedback {
        val verdict = judge(cards.map { it.rank }.toSet() == lowest.map { it.rank }.toSet())
        val better = if (verdict == Verdict.BEST) emptySet() else lowest.toSet()
        return Feedback(verdict, "You chose $cards", "The lowest of ${view.hand} is $lowest.", better)
    }
}

/** A game in the app, which can be closed at any moment and opened again from what it stored last. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class Sitting(
    private val test: TestScope,
    start: SavedGame,
    settings: Settings = Settings(),
    private val random: Random = Random(1),
    private val dispatcher: CoroutineDispatcher = StandardTestDispatcher(test.testScheduler),
    private val thinking: CoroutineContext = EmptyCoroutineContext,
    private val study: suspend (PlayerView) -> Study = { LowCardCoach(it) },
) {
    /** What the game started from, and everything it has stored since. */
    val saves = mutableListOf(start)
    val choices: List<Choice> get() = saves.last().choices

    /** Closes the game as soon as it has stored anything. */
    var closesAfterSaving = false

    var settings: Settings = settings
        set(value) {
            field = value
            session.settings = value
        }

    private var scope = CoroutineScope(dispatcher + Job())
    var session: GameSession = open()
        private set
    val table: TableState get() = session.table.value
    val isOpen: Boolean get() = scope.isActive

    private fun open(): GameSession {
        val session = GameSession(
            saved = Json.decodeFromString<SavedGame>(Json.encodeToString(saves.last())),
            settings = settings,
            scope = scope,
            random = random,
            thinking = thinking,
            study = study,
            onMove = { saves += it; if (closesAfterSaving) close() },
        )
        test.runCurrent()
        return session
    }

    fun close() = scope.cancel()

    fun reopen() {
        close()
        scope = CoroutineScope(dispatcher + Job())
        session = open()
    }

    /** Lets the game go on until it waits for the player. */
    fun settle() = test.advanceUntilIdle()

    /** Selects [cards] and presses the main button. */
    fun choose(cards: List<Card>) {
        cards.forEach(session::tap)
        session.act()
    }

    fun choose(cards: String) = choose(cardsOf(cards))
}

internal val NewGame = SavedGame(GameEngine().newGame())

internal val GuidedGame = SavedGame(GameEngine().newGame(Guide.firstDealer, Guide.firstDeck), guided = true)

internal fun GameState.after(vararg actions: GameAction): GameState =
    actions.fold(this) { state, action -> GameEngine().apply(state, action).state }

/** Stages of one hand that the computer dealt, each with a choice to make. You hold 2S 3H 5D 10C and two kings. */
internal object Hand {
    val toss: GameState =
        GameEngine().newGame(Seat.COMPUTER, stackedDeck("2S 3H 5D 10C KH KS", "7C 8H 8S 9D JC QC", starter = "6C"))

    val lead: GameState = toss.after(
        GameAction.Discard(Seat.YOU, cardsOf("KH KS")),
        GameAction.Discard(Seat.COMPUTER, cardsOf("8H 8S")),
        GameAction.CutStarter,
    )

    /** The count is 21, so the ten makes 31 for two points. */
    val twentyOne: GameState = lead.after(
        GameAction.PlayCard(Seat.YOU, Card.parse("2S")),
        GameAction.PlayCard(Seat.COMPUTER, Card.parse("9D")),
        GameAction.PlayCard(Seat.YOU, Card.parse("3H")),
        GameAction.PlayCard(Seat.COMPUTER, Card.parse("7C")),
    )

    private fun stackedDeck(yours: String, theirs: String, starter: String): List<Card> {
        val top = cardsOf(yours).zip(cardsOf(theirs)).flatMap { it.toList() } + Card.parse(starter)
        return top + (FullDeck - top.toSet())
    }
}
