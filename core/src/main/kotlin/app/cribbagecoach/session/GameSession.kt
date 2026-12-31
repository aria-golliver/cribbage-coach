package app.cribbagecoach.session

import app.cribbagecoach.ai.ComputerPlayer
import app.cribbagecoach.coach.Coach
import app.cribbagecoach.coach.Feedback
import app.cribbagecoach.coach.Guide
import app.cribbagecoach.coach.Study
import app.cribbagecoach.coach.Verdict
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.GameAction
import app.cribbagecoach.rules.GameEngine
import app.cribbagecoach.rules.GameEvent
import app.cribbagecoach.rules.GameState
import app.cribbagecoach.rules.Phase
import app.cribbagecoach.rules.PlayedCard
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.viewFor
import app.cribbagecoach.session.Narrator.WAIT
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
    /** How the coach thinks a choice through. */
    private val study: suspend (PlayerView) -> Study = Coach::study,
    /** Called with the game whenever there is something new in it to store. */
    onMove: (SavedGame) -> Unit = {},
) {
    private val engine = GameEngine(random)
    private val record = Record(saved, scope, onMove)
    private val guided = saved.guided
    private var seenNotes = saved.seenNotes
    private var work: Job? = null
    private val isBusy: Boolean get() = work?.isActive == true

    /** The position. A costly move is on the table but not in here until the player lets it stand. */
    private var game: GameState = saved.game

    private val _table = MutableStateFlow(
        TableState(game = game, guided = guided, scene = sceneOf(game), laid = laidIn(game), action = WAIT),
    )
    val table: StateFlow<TableState> = _table.asStateFlow()

    /** The choice the player is facing, or the last one they made. */
    private var openChoice: OpenChoice? = null

    /** The table as it was before the player made that choice. */
    private var before: TableState = _table.value

    /** Takes effect from the next decision, except that the coach falls silent as soon as it is turned off. */
    var settings: Settings = settings
        set(value) {
            field = value
            if (!coaching) _table.update { it.copy(hint = null, feedback = null) }
            when {
                isBusy || _table.value.note != null -> Unit
                !_table.value.canTakeBack -> offerChoices()
                !coaching -> letItStand()
            }
        }

    init {
        // If the game was closed after a costly move, the player still has to choose again.
        saved.choices.lastOrNull()?.takeIf { it.takenBack }?.let { open(it.view).correct(it.feedback) }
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
        if (table.canTakeBack) return letItStand()
        when (game.phase) {
            Phase.CUT_FOR_DEAL -> perform(if (game.dealSettled) GameAction.Deal else GameAction.CutForDeal)
            Phase.DISCARD -> choose(GameAction.Discard(Seat.YOU, table.selected))
            Phase.CUT_STARTER -> perform(GameAction.CutStarter)
            Phase.PLAY ->
                if (game.mustSayGo(Seat.YOU)) perform(GameAction.SayGo(Seat.YOU))
                else choose(GameAction.PlayCard(Seat.YOU, table.selected.single()))
            Phase.SHOW -> when {
                game.nextCount == null -> perform(GameAction.Deal)
                isYoursToCount -> askForCount()
                else -> perform(GameAction.Count)
            }
            Phase.GAME_OVER -> Unit
        }
    }

    /** Puts everything back as it was before a costly move, so that the player can choose again. */
    fun takeBack() {
        if (!_table.value.canTakeBack) return
        // Without the flash and the news, or an earlier move would seem to happen once more.
        _table.value = before.copy(selected = emptyList(), flash = null, news = emptyList())
        offerChoices()
    }

    /** The player is ready to work out their own count. Until now, the one before was still up. */
    private fun askForCount() {
        _table.update { it.copy(asksForCount = true) }
        work = scope.launch { delay(SECOND_TAP) }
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
        _table.update { it.copy(canAskForHint = false) }
        work = scope.launch {
            openChoice?.askForHint()
            offerChoices()
            delay(SECOND_TAP)
        }
    }

    fun dismissNote() {
        val note = _table.value.note ?: return
        seenNotes = seenNotes + note.id
        record.noteSeen(note.id)
        _table.update { it.copy(note = null) }
        work = scope.launch { carryOn() }
    }

    private fun select(cards: List<Card>) {
        _table.update { it.copy(selected = cards, action = Narrator.mainButton(game, cards)) }
    }

    /** Does something the player had no choice about. */
    private fun perform(action: GameAction, ownCount: OwnCount? = null) {
        work = scope.launch {
            clearWords(ownCount)
            move(action)
            carryOn()
        }
    }

    /** Tosses or plays the selected cards. If the coach finds that costly, the table waits for the player to decide. */
    private fun choose(action: GameAction) {
        val choice = checkNotNull(openChoice)
        val made = choice.choose(_table.value.selected)
        before = _table.value
        work = scope.launch {
            clearWords()
            val after = show(action)
            val comment = commentOn(made)
            if (comment?.verdict == Verdict.COSTLY) {
                choice.correct(comment)
                record.choseForNow(made)
                _table.update { it.copy(feedback = comment, action = CARRY_ON, canTakeBack = true) }
            } else {
                game = after
                record.chose(made, after)
                _table.update { it.copy(feedback = comment) }
                clearFinishedCount()
                carryOn()
            }
        }
    }

    /** What the coach has to say about a choice, if anything. */
    private suspend fun commentOn(made: MadeChoice): Feedback? {
        // Someone who did as the coach said has already been told why.
        if (!coaching || made.followsAdvice) return null
        val comment = made.feedback.await()
        if (comment.verdict == Verdict.COSTLY) delay(SECOND_TAP)
        // The coach may have been turned off in the meantime.
        return comment.takeIf { coaching }
    }

    /** Goes on from a costly move. There was time enough to look at it, so a finished count is cleared at once. */
    private fun letItStand() {
        game = _table.value.game
        record.letStand(game)
        _table.update {
            it.copy(scene = sceneOf(game), laid = laidIn(game), action = WAIT, feedback = null, canTakeBack = false)
        }
        work = scope.launch { carryOn() }
    }

    /** Wipes what was said about the last move. Only the player's [ownCount] is new, if they just made one. */
    private fun clearWords(ownCount: OwnCount? = null) {
        _table.update { it.copy(log = emptyList(), hint = null, feedback = null, ownCount = ownCount) }
    }

    /** Makes a move and shows it, leaving a finished count on the table for a moment. */
    private suspend fun move(action: GameAction) {
        game = show(action)
        record.moved(game)
        clearFinishedCount()
    }

    /** Puts a move on the table, and returns the position it leads to. */
    private fun show(action: GameAction): GameState {
        val step = engine.apply(game, action)
        val news = Narrator.describe(step.events)
        val played = step.events.filterIsInstance<GameEvent.CardPlayed>().map { PlayedCard(it.seat, it.card) }
        val inPlay = action is GameAction.PlayCard || action is GameAction.SayGo
        _table.update {
            it.copy(
                game = step.state,
                scene = if (inPlay) Scene.PLAY else sceneOf(step.state),
                laid = if (inPlay) it.laid + played else emptyList(),
                selected = emptyList(),
                action = WAIT,
                canChoose = false,
                asksForCount = false,
                canAskForHint = false,
                log = (it.log + news).takeLast(LOG_LINES),
                news = news,
                flash = flashFor(step.events, it.flash) ?: it.flash,
            )
        }
        return step.state
    }

    private suspend fun clearFinishedCount() {
        if (_table.value.laid == laidIn(game)) return
        delay(pace.linger)
        _table.update { it.copy(scene = sceneOf(game), laid = laidIn(game)) }
    }

    /** Lets the computer play until the player has something to do or to read. */
    private suspend fun carryOn() {
        // The cut, the hands and the final score are there to be looked at.
        if (game.dealCut != null || game.phase == Phase.SHOW || game.winner != null) delay(SECOND_TAP)
        while (true) {
            if (showNote()) return
            val move = computerMove() ?: break
            delay(pace.think)
            move(move)
        }
        if (game.phase == Phase.GAME_OVER) {
            record.catchUp()
            _table.update { it.copy(isStored = true) }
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
        val choice = if (choosing) open(game.viewFor(Seat.YOU)) else null
        _table.update {
            it.copy(
                canChoose = choosing,
                canAskForHint = coaching && choice != null && choice.advice == null,
                hint = choice?.hint.takeIf { coaching },
                feedback = choice?.correction.takeIf { coaching } ?: it.feedback,
                asksForCount = isYoursToCount && (game.counted == 0 || it.asksForCount),
                action = Narrator.mainButton(game, it.selected),
            )
        }
    }

    /** Puts the player before the choice in [view]. If they were facing it already, the coach does not start over. */
    private fun open(view: PlayerView): OpenChoice =
        openChoice?.takeIf { it.view == view } ?: OpenChoice(view, scope, thinking, study).also { openChoice = it }

    private val coaching: Boolean get() = guided || settings.coach

    private val isYoursToCount: Boolean
        get() = settings.countOwnHands && game.nextCount?.let(game::shownHand)?.owner == Seat.YOU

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
        val CARRY_ON = TableAction("Carry on")

        /**
         * How long a button does nothing when it takes the place of one that was just pressed. Without this pause, a
         * double tap would skip what the first tap has brought up, or answer a question before it can be read.
         */
        val SECOND_TAP = 400.milliseconds

        fun sceneOf(game: GameState): Scene = when (game.phase) {
            Phase.CUT_FOR_DEAL -> Scene.CUT_FOR_DEAL
            Phase.DISCARD -> Scene.DISCARD
            Phase.CUT_STARTER -> Scene.CUT_STARTER
            Phase.PLAY -> Scene.PLAY
            Phase.SHOW -> Scene.SHOW
            Phase.GAME_OVER -> Scene.GAME_OVER
        }

        fun laidIn(game: GameState): List<PlayedCard> =
            if (game.phase == Phase.PLAY) game.play?.sequence.orEmpty() else emptyList()
    }
}
