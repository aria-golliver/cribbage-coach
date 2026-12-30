package app.cribbagecoach.ai

import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.GameAction
import app.cribbagecoach.rules.GameEngine
import app.cribbagecoach.rules.GameState
import app.cribbagecoach.rules.PerSeat
import app.cribbagecoach.rules.Phase
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.viewFor
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

class PlayoutTest {
    private val engine = GameEngine(Random(1))

    /** Once neither player holds two different ranks there are no choices left, so both must agree. */
    @Test
    fun `it finishes a hand the way the rules do`() {
        repeat(5_000) { seed ->
            val random = Random(seed)
            var state = dealtHand(random)
            while (Seat.entries.any { state.hasChoice(it) } || state.mustSayGo(state.turn)) {
                state = playOne(state, random)
                if (state.phase != Phase.PLAY) return@repeat
            }

            val seat = state.turn
            val card = state.playable(seat).first()
            val playout = Playout(state.viewFor(seat))
            playout.run(countByRank(state.inHand(seat.other)), card.rank.order)

            val before = state.scores
            while (state.phase == Phase.PLAY) state = playOne(state, random)
            val gained = Seat.entries.associateWith { state.scores[it] - before[it] }
            assertEquals(gained.getValue(seat) - gained.getValue(seat.other), playout.net, "Seed $seed")
        }
    }

    private val GameState.turn: Seat get() = checkNotNull(play).turn

    private fun GameState.hasChoice(seat: Seat): Boolean = inHand(seat).distinctBy { it.rank }.size > 1

    private fun dealtHand(random: Random): GameState {
        var state = engine.newGame(Seat.COMPUTER, FullDeck.shuffled(random))
        for (seat in Seat.entries) {
            state = engine.apply(state, GameAction.Discard(seat, state.hands[seat].take(2))).state
        }
        return engine.apply(state, GameAction.CutStarter).state.copy(scores = PerSeat(0, 0))
    }

    private fun playOne(state: GameState, random: Random): GameState {
        val seat = state.turn
        val action = if (state.mustSayGo(seat)) {
            GameAction.SayGo(seat)
        } else {
            GameAction.PlayCard(seat, state.playable(seat).random(random))
        }
        return engine.apply(state, action).state
    }
}
