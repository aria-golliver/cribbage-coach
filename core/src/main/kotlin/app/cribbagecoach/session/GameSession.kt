package app.cribbagecoach.session

import app.cribbagecoach.ai.ComputerPlayer
import app.cribbagecoach.coach.Coach
import app.cribbagecoach.coach.Feedback
import app.cribbagecoach.coach.Guide
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.GameAction
import app.cribbagecoach.rules.GameEngine
import app.cribbagecoach.rules.GameEvent
import app.cribbagecoach.rules.GameState
import app.cribbagecoach.rules.Phase
import app.cribbagecoach.rules.PlayedCard
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.ShowTurn
import app.cribbagecoach.rules.ShownHand
import app.cribbagecoach.rules.viewFor
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How long the table waits so the player can follow what is going on. */
data class Pace(
    /** Before each move the computer makes. */
    val think: Duration,
    /** Before clearing cards away when a count ends. */
    val linger: Duration,
) {
    companion object {
        val Normal = Pace(think = 900.milliseconds, linger = 1500.milliseconds)
        val Relaxed = Pace(think = 1400.milliseconds, linger = 2200.milliseconds)
    }
}

/**
 * Runs one game between the player and the computer: takes the player's taps, makes the computer's
 * moves at a pace that can be followed, and keeps [table] up to date.
 *
 * Call it from a single thread, the one [scope] runs on. The slower thinking happens on [thinking].
 */
class GameSession(
    saved: SavedGame,
    settings: Settings,
    private val scope: CoroutineScope,
    private val random: Random = Random.Default,
    private val thinking: CoroutineContext = EmptyCoroutineContext,
    private val pace: Pace = if (saved.guided) Pace.Relaxed else Pace.Normal,
    /** Called with the game to store after every move. */
    private val onMove: (SavedGame) -> Unit = {},
) {
    private val engine = GameEngine(random)
    private var game: GameState = saved.game
    private val guided = saved.guided
    private var seenNotes = saved.seenNotes
    private var work: Job? = null
    private val isBusy: Boolean get() = work?.isActive == true

    private val _table = MutableStateFlow(
        TableState(
            game = game,
            guided = guided,
            scene = sceneOf(game),
            laid = if (game.phase == Phase.PLAY) game.play?.sequence.orEmpty() else emptyList(),
        ),
    )
    val table: StateFlow<TableState> = _table.asStateFlow()

    /** Takes effect from the next decision, except that the coach falls silent as soon as it is turned off. */
    var settings: Settings = settings
        set(value) {
            field = value
            if (!coaching) _table.update { it.copy(hint = null, feedback = null) }
            if (!isBusy && _table.value.note == null) offerChoices()
        }

    init {
        work = scope.launch { carryOn() }
    }

    /** Selects or deselects a card. Tapping a selected card again in the play lays it. */
    fun tap(card: Card) {
        val table = _table.value
        if (isBusy || !table.canChoose) return
        val selected = table.selected
        when (table.scene) {
            Scene.DISCARD -> select(if (card in selected) selected - card else selected.takeLast(1) + card)
            Scene.PLAY -> when (card) {
                in selected -> act()
                in game.playable(Seat.YOU) -> select(listOf(card))
            }
            else -> Unit
        }
    }

    /** Presses the main button. */
    fun act() {
        val table = _table.value
        if (isBusy || table.note != null || !table.action.enabled) return
        val view = game.viewFor(Seat.YOU)
        when (game.phase) {
            Phase.CUT_FOR_DEAL -> perform(if (game.dealSettled) GameAction.Deal else GameAction.CutForDeal)
            Phase.DISCARD -> perform(GameAction.Discard(Seat.YOU, table.selected)) {
                Coach.discardFeedback(view, table.selected)
            }
            Phase.CUT_STARTER -> perform(GameAction.CutStarter)
            Phase.PLAY -> if (game.mustSayGo(Seat.YOU)) {
                perform(GameAction.SayGo(Seat.YOU))
            } else {
                val card = table.selected.single()
                perform(GameAction.PlayCard(Seat.YOU, card)) { Coach.playFeedback(view, card) }
            }
            Phase.SHOW -> perform(if (game.nextCount == null) GameAction.Deal else GameAction.Count)
            Phase.GAME_OVER -> Unit
        }
    }

    /** Counts the player's own hand after they have worked it out for themselves. */
    fun submitCount(guess: Int) {
        val turn = game.nextCount
        if (isBusy || turn == null || !_table.value.asksForCount) return
        val ownCount = OwnCount(turn, guess, game.shownHand(turn).score.total)
        perform(GameAction.Count, ownCount)
    }

    fun askForHint() {
        if (isBusy || !_table.value.canAskForHint) return
        val view = game.viewFor(Seat.YOU)
        work = scope.launch {
            val hint = withContext(thinking) {
                if (game.phase == Phase.DISCARD) Coach.discardHint(view) else Coach.playHint(view)
            }
            _table.update { it.copy(hint = hint, canAskForHint = false) }
        }
    }

    fun dismissNote() {
        val note = _table.value.note ?: return
        seenNotes = seenNotes + note.id
        onMove(SavedGame(game, guided, seenNotes))
        _table.update { it.copy(note = null) }
        work = scope.launch { carryOn() }
    }

    private fun select(cards: List<Card>) {
        _table.update { it.copy(selected = cards, action = actionFor(cards)) }
    }

    private fun perform(action: GameAction, ownCount: OwnCount? = null, comment: (() -> Feedback)? = null) {
        // Someone who took the hint has already been told why.
        val tookHint = _table.value.hint?.cards == _table.value.selected.toSet()
        work = scope.launch {
            _table.update { it.copy(log = emptyList(), hint = null, feedback = null, ownCount = ownCount) }
            move(action)
            if (comment != null && coaching && !tookHint) {
                val feedback = withContext(thinking) { comment() }
                _table.update { it.copy(feedback = feedback) }
            }
            carryOn()
        }
    }

    /** Makes a move and shows it, leaving a finished count on the table for a moment. */
    private suspend fun move(action: GameAction) {
        val step = engine.apply(game, action)
        val laidBefore = _table.value.laid
        game = step.state
        onMove(SavedGame(game, guided, seenNotes))

        val played = step.events.filterIsInstance<GameEvent.CardPlayed>().map { PlayedCard(it.seat, it.card) }
        val laid = laidBefore + played
        val inPlay = action is GameAction.PlayCard || action is GameAction.SayGo
        val cleared = inPlay && (game.phase != Phase.PLAY || game.play?.sequence != laid)
        _table.update {
            it.copy(
                game = game,
                scene = if (inPlay) Scene.PLAY else sceneOf(game),
                laid = if (inPlay) laid else emptyList(),
                selected = emptyList(),
                action = WAIT,
                canChoose = false,
                asksForCount = false,
                canAskForHint = false,
                log = (it.log + Narrator.describe(step.events)).takeLast(LOG_LINES),
                flash = flashFor(step.events, it.flash) ?: it.flash,
            )
        }
        if (cleared) {
            delay(pace.linger)
            _table.update { it.copy(scene = sceneOf(game), laid = emptyList()) }
        }
    }

    /** Lets the computer play until the player has something to do or to read. */
    private suspend fun carryOn() {
        while (true) {
            if (showNote()) return
            val move = computerMove() ?: break
            delay(pace.think)
            move(move)
        }
        offerChoices()
    }

    private fun showNote(): Boolean {
        val note = if (guided) Guide.noteFor(game) else null
        if (note == null || note.id in seenNotes) return false
        _table.update { it.copy(note = note, canChoose = false, canAskForHint = false, action = WAIT) }
        return true
    }

    private suspend fun computerMove(): GameAction? {
        val computer = ComputerPlayer(settings.level, random)
        val view = game.viewFor(Seat.COMPUTER)
        return when (game.phase) {
            Phase.DISCARD -> if (game.hasTossed(Seat.YOU)) {
                GameAction.Discard(Seat.COMPUTER, withContext(thinking) { computer.chooseDiscard(view) })
            } else {
                null
            }
            Phase.CUT_STARTER -> if (game.nonDealer == Seat.COMPUTER) GameAction.CutStarter else null
            Phase.PLAY -> when {
                game.play?.turn != Seat.COMPUTER -> null
                game.mustSayGo(Seat.COMPUTER) -> GameAction.SayGo(Seat.COMPUTER)
                else -> GameAction.PlayCard(Seat.COMPUTER, withContext(thinking) { computer.choosePlay(view) })
            }
            else -> null
        }
    }

    /** Hands control to the player. */
    private fun offerChoices() {
        val choosing = game.phase == Phase.DISCARD || (game.phase == Phase.PLAY && !game.mustSayGo(Seat.YOU))
        val turn = game.nextCount
        _table.update {
            it.copy(
                canChoose = choosing,
                canAskForHint = choosing && coaching && it.hint == null,
                asksForCount = settings.countOwnHands && turn != null && ownerOf(turn) == Seat.YOU,
                action = actionFor(it.selected),
            )
        }
    }

    private val coaching: Boolean get() = guided || settings.coach

    private fun ownerOf(turn: ShowTurn): Seat = if (turn == ShowTurn.NON_DEALER_HAND) game.nonDealer else game.dealer

    private fun actionFor(selected: List<Card>): TableAction = when (game.phase) {
        Phase.CUT_FOR_DEAL -> when {
            game.dealCut == null -> TableAction("Cut for deal")
            game.dealSettled -> TableAction("Deal the cards")
            else -> TableAction("Cut again")
        }
        Phase.DISCARD -> when {
            selected.size < 2 -> TableAction("Choose two for the crib", enabled = false)
            game.dealer == Seat.YOU -> TableAction("Toss to your crib")
            else -> TableAction("Toss to the computer's crib")
        }
        Phase.CUT_STARTER -> TableAction("Cut the starter")
        Phase.PLAY -> when {
            game.mustSayGo(Seat.YOU) -> TableAction("Say \"go\"")
            selected.isEmpty() -> TableAction("Choose a card to play", enabled = false)
            else -> {
                val card = selected.single()
                TableAction("Play $card to make ${(game.play?.count ?: 0) + card.rank.value}")
            }
        }
        Phase.SHOW -> when (val turn = game.nextCount) {
            null -> TableAction("Deal the next hand")
            else -> TableAction("Count ${game.shownHand(turn).describe()}")
        }
        Phase.GAME_OVER -> TableAction("Play again")
    }

    private fun flashFor(events: List<GameEvent>, last: ScoreFlash?): ScoreFlash? {
        val scored = events.mapNotNull { event ->
            when (event) {
                is GameEvent.Pegged -> event.seat to event.points
                is GameEvent.HandCounted -> event.hand.owner to event.hand.score.total
                else -> null
            }
        }.filter { it.second > 0 }
        if (scored.isEmpty()) return null
        // Everything one action scores goes to the same player.
        return ScoreFlash((last?.id ?: 0) + 1, scored.first().first, scored.sumOf { it.second })
    }

    private companion object {
        const val LOG_LINES = 4
        val WAIT = TableAction("One moment", enabled = false)

        fun sceneOf(game: GameState): Scene = when (game.phase) {
            Phase.CUT_FOR_DEAL -> Scene.CUT_FOR_DEAL
            Phase.DISCARD -> Scene.DISCARD
            Phase.CUT_STARTER -> Scene.CUT_STARTER
            Phase.PLAY -> Scene.PLAY
            Phase.SHOW -> Scene.SHOW
            Phase.GAME_OVER -> Scene.GAME_OVER
        }
    }
}

/** "your hand", "the computer's crib" and so on. */
fun ShownHand.describe(): String {
    val whose = if (owner == Seat.YOU) "your" else "the computer's"
    return "$whose ${if (isCrib) "crib" else "hand"}"
}
