package app.cribbagecoach.ai

import app.cribbagecoach.rules.GameAction
import app.cribbagecoach.rules.GameEngine
import app.cribbagecoach.rules.GameEvent
import app.cribbagecoach.rules.GameState
import app.cribbagecoach.rules.PerSeat
import app.cribbagecoach.rules.Phase
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.viewFor
import java.util.stream.IntStream
import kotlin.random.Random

/**
 * What one player scored in the hands that were played to the end. Pegging includes the two points
 * for a jack as the starter.
 */
class Earnings {
    var hands = 0
    var pegging = 0
    var hand = 0
    var crib = 0

    operator fun plusAssign(other: Earnings) {
        hands += other.hands
        pegging += other.pegging
        hand += other.hand
        crib += other.crib
    }

    override fun toString(): String =
        listOf("pegging" to pegging, "hand" to hand, "crib" to crib, "total" to pegging + hand + crib)
            .joinToString { (name, points) -> "$name %.2f".format(points.toDouble() / hands) }
}

class GameResult(val winner: Seat, val asDealer: PerSeat<Earnings>, val asNonDealer: PerSeat<Earnings>)

/** Whole games between two computer players, run through the real [GameEngine]. */
object SelfPlay {

    /** Plays games 0 until [count], each from its own seed, so the results never vary. */
    fun games(you: Level, computer: Level, count: Int): List<GameResult> =
        IntStream.range(0, count).parallel().mapToObj { game(you, computer, seed = it) }.toList()

    /** Plays one game, showing [onDecision] what a player saw before every discard and play. */
    fun game(
        you: Level,
        computer: Level,
        seed: Int,
        onDecision: (PlayerView, GameAction) -> Unit = { _, _ -> },
    ): GameResult {
        val random = Random(seed)
        val engine = GameEngine(random)
        val players = PerSeat(ComputerPlayer(you, random), ComputerPlayer(computer, random))
        val asDealer = PerSeat(Earnings(), Earnings())
        val asNonDealer = PerSeat(Earnings(), Earnings())
        var hand = PerSeat(Earnings(), Earnings())
        var state = engine.newGame()

        while (state.winner == null) {
            val action = nextAction(state, players, onDecision)
            val step = engine.apply(state, action)
            state = step.state
            if (action == GameAction.Deal) hand = PerSeat(Earnings(), Earnings())
            for (event in step.events) hand.record(event)
            if (state.phase == Phase.SHOW && state.nextCount == null) {
                for (seat in Seat.entries) {
                    hand[seat].hands = 1
                    (if (state.dealer == seat) asDealer else asNonDealer)[seat] += hand[seat]
                }
            }
        }
        return GameResult(checkNotNull(state.winner), asDealer, asNonDealer)
    }

    private fun nextAction(
        state: GameState,
        players: PerSeat<ComputerPlayer>,
        onDecision: (PlayerView, GameAction) -> Unit,
    ): GameAction = when (state.phase) {
        Phase.CUT_FOR_DEAL -> if (state.dealSettled) GameAction.Deal else GameAction.CutForDeal
        Phase.DISCARD -> {
            val seat = Seat.entries.first { !state.hasTossed(it) }
            val view = state.viewFor(seat)
            GameAction.Discard(seat, players[seat].chooseDiscard(view)).also { onDecision(view, it) }
        }
        Phase.CUT_STARTER -> GameAction.CutStarter
        Phase.PLAY -> {
            val seat = checkNotNull(state.play).turn
            val view = state.viewFor(seat)
            if (state.mustSayGo(seat)) {
                GameAction.SayGo(seat)
            } else {
                GameAction.PlayCard(seat, players[seat].choosePlay(view)).also { onDecision(view, it) }
            }
        }
        Phase.SHOW -> if (state.nextCount == null) GameAction.Deal else GameAction.Count
        Phase.GAME_OVER -> error("The game is over")
    }

    private fun PerSeat<Earnings>.record(event: GameEvent) {
        when (event) {
            is GameEvent.Pegged -> this[event.seat].pegging += event.points
            is GameEvent.HandCounted -> {
                val earnings = this[event.hand.owner]
                val points = event.hand.score.total
                if (event.hand.isCrib) earnings.crib += points else earnings.hand += points
            }
            else -> Unit
        }
    }
}
