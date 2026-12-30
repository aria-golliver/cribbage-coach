package app.cribbagecoach.ai

import app.cribbagecoach.rules.GameAction
import app.cribbagecoach.rules.PegScorer
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Seat
import java.util.concurrent.atomic.AtomicInteger
import java.util.stream.IntStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ComputerPlayerTest {

    /** [SelfPlay] runs the real engine, which throws on any move the rules forbid. */
    @Test
    fun `both levels always make legal moves`() {
        val decisions = AtomicInteger()
        IntStream.range(0, 100).parallel().forEach { seed ->
            SelfPlay.game(Level.EASY, Level.EASY, seed) { view, action ->
                decisions.incrementAndGet()
                if (seed % 10 == 0) assertLegal(ComputerPlayer(Level.STANDARD), view)
                if (action is GameAction.PlayCard) assertTrue(action.card in view.playable)
            }
        }
        assertTrue(decisions.get() > 5_000, "Only $decisions decisions")
    }

    @Test
    fun `the same seed gives the same game`() {
        fun moves(): List<GameAction> = buildList {
            SelfPlay.game(Level.STANDARD, Level.EASY, seed = 11) { _, action -> add(action) }
        }
        assertEquals(moves(), moves())
    }

    @Test
    fun `the easy computer usually takes points when it can`() {
        var chances = 0
        var taken = 0
        for (seed in 0 until 40) SelfPlay.game(Level.EASY, Level.EASY, seed) { view, action ->
            if (action !is GameAction.PlayCard) return@game
            val laid = view.sequence.map { it.card }
            val scoring = view.playable.filter { PegScorer.score(laid + it).isNotEmpty() }
            if (scoring.isEmpty() || scoring.size == view.playable.size) return@game
            chances++
            if (action.card in scoring) taken++
        }
        assertTrue(taken.toDouble() / chances in 0.8..0.97, "$taken of $chances")
    }

    @Test
    fun `the standard computer beats the easy one about seven games in ten`() {
        val games = SelfPlay.games(Level.STANDARD, Level.EASY, 300)
        val rate = games.count { it.winner == Seat.YOU } / 300.0
        assertTrue(rate in 0.6..0.8, "Won $rate")
    }

    private fun assertLegal(player: ComputerPlayer, view: PlayerView) {
        if (view.hand.size == 6) {
            val toss = player.chooseDiscard(view)
            assertTrue(toss.toSet().size == 2 && view.hand.containsAll(toss))
        } else {
            assertTrue(player.choosePlay(view) in view.playable)
        }
    }
}
