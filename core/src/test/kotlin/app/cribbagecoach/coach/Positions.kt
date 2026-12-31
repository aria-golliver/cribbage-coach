package app.cribbagecoach.coach

import app.cribbagecoach.ai.ComputerPlayer
import app.cribbagecoach.ai.Level
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.GAME_POINTS
import app.cribbagecoach.rules.GameAction
import app.cribbagecoach.rules.GameEngine
import app.cribbagecoach.rules.GameState
import app.cribbagecoach.rules.PerSeat
import app.cribbagecoach.rules.Phase
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.Step
import app.cribbagecoach.rules.cardsOf
import app.cribbagecoach.rules.viewFor
import java.util.stream.IntStream
import kotlin.random.Random

/** Games between two players who discard and play as the caller decides, one state at a time. */
class Players(
    val discard: (PlayerView) -> List<Card>,
    val play: (PlayerView) -> Card,
)

fun randomPlayers(random: Random) = Players(
    discard = { it.hand.shuffled(random).take(2) },
    play = { it.playable.random(random) },
)

fun computerPlayers(random: Random, level: Level = Level.STANDARD): Players {
    val computer = ComputerPlayer(level, random)
    return Players(computer::chooseDiscard, computer::choosePlay)
}

/** What the coach suggests to whoever faces [view]. */
fun hintFor(view: PlayerView): Advice = Coach.study(view).hint()

/** What the coach makes of [cards], the two tossed or the one played. */
fun feedbackOn(view: PlayerView, cards: List<Card>): Feedback = Coach.study(view).feedback(cards)

fun feedbackOn(view: PlayerView, card: Card): Feedback = feedbackOn(view, listOf(card))

/** Someone who does whatever the coach suggests. */
val HintFollower = Players(
    discard = { hintFor(it).cards.toList() },
    play = { hintFor(it).cards.single() },
)

/** Every step from [start] until the game is won. The first is [start] itself, with no events. */
fun GameEngine.stepsFrom(start: GameState, you: Players, computer: Players): Sequence<Step> =
    generateSequence(Step(start, emptyList())) { (state) ->
        if (state.phase == Phase.GAME_OVER) null else apply(state, nextAction(state, you, computer))
    }

private fun nextAction(state: GameState, you: Players, computer: Players): GameAction {
    fun playersAt(seat: Seat) = if (seat == Seat.YOU) you else computer
    return when (state.phase) {
        Phase.CUT_FOR_DEAL -> if (state.dealSettled) GameAction.Deal else GameAction.CutForDeal
        Phase.DISCARD -> {
            val seat = if (state.hasTossed(Seat.YOU)) Seat.COMPUTER else Seat.YOU
            GameAction.Discard(seat, playersAt(seat).discard(state.viewFor(seat)))
        }
        Phase.CUT_STARTER -> GameAction.CutStarter
        Phase.PLAY -> {
            val seat = state.play!!.turn
            if (state.mustSayGo(seat)) GameAction.SayGo(seat)
            else GameAction.PlayCard(seat, playersAt(seat).play(state.viewFor(seat)))
        }
        Phase.SHOW -> if (state.nextCount == null) GameAction.Deal else GameAction.Count
        Phase.GAME_OVER -> error("The game is over")
    }
}

/** What your seat sees at each of its turns to discard, over many random hands. */
fun discardPositions(count: Int, random: Random): Sequence<PlayerView> = generateSequence {
    val dealer = Seat.entries.random(random)
    GameEngine(random).newGame(dealer, FullDeck.shuffled(random)).viewFor(Seat.YOU)
}.take(count)

/** The table each time your seat has a card to lay, over many randomly played games. */
fun playStates(count: Int, random: Random): Sequence<GameState> {
    val engine = GameEngine(random)
    val players = randomPlayers(random)
    return generateSequence { engine.newGame() }
        .flatMap { engine.stepsFrom(it, players, players) }
        .map { it.state }
        .filter { it.phase == Phase.PLAY && it.play?.turn == Seat.YOU && !it.mustSayGo(Seat.YOU) }
        .take(count)
}

/** What your seat sees in each of [playStates]. */
fun playPositions(count: Int, random: Random): Sequence<PlayerView> =
    playStates(count, random).map { it.viewFor(Seat.YOU) }

/** Your turn to discard from [hand] at these scores. */
fun tossAt(you: Int, computer: Int, hand: String, isDealer: Boolean = false): PlayerView =
    tossAt(you, computer, cardsOf(hand), isDealer)

fun tossAt(you: Int, computer: Int, hand: List<Card>, isDealer: Boolean = false) = PlayerView(
    seat = Seat.YOU,
    isDealer = isDealer,
    score = you,
    opponentScore = computer,
    hand = hand,
    tossed = emptyList(),
    starter = null,
    sequence = emptyList(),
    finished = emptyList(),
    opponentCards = 6,
    opponentSaidGo = false,
)

/**
 * What your seat sees at each of its choices in the last hands of [games] games. They start with one
 * player on at least 100 points, and [players] play both sides.
 */
fun lateChoices(games: Int, seed: Int, players: (Random) -> Players): List<PlayerView> =
    IntStream.range(seed, seed + games).parallel().mapToObj { gameSeed ->
        val random = Random(gameSeed)
        val engine = GameEngine(random)
        val scores = listOf(random.nextInt(100, GAME_POINTS), random.nextInt(80, GAME_POINTS)).shuffled(random)
        val deal = engine.newGame(Seat.entries.random(random), FullDeck.shuffled(random))
            .copy(scores = PerSeat(scores[0], scores[1]))
        val both = players(random)
        val choices = engine.stepsFrom(deal, both, both).map { it.state }.filter { it.isYourChoice() }
        choices.map { it.viewFor(Seat.YOU) }.toList()
    }.toList().flatten()

private fun GameState.isYourChoice(): Boolean = when (phase) {
    Phase.DISCARD -> !hasTossed(Seat.YOU)
    Phase.PLAY -> play?.turn == Seat.YOU && !mustSayGo(Seat.YOU)
    else -> false
}
