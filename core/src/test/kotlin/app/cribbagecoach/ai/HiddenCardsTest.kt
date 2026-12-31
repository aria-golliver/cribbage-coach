package app.cribbagecoach.ai

import app.cribbagecoach.coach.randomPlayers
import app.cribbagecoach.coach.stepsFrom
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.GameEngine
import app.cribbagecoach.rules.Phase
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.viewFor
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

class HiddenCardsTest {

    /** All but the scores and the order of the hand, which do not matter to anyone who asks. */
    @Test
    fun `it knows what you saw each time that the computer laid a card`() {
        repeat(500) { seed ->
            val random = Random(seed)
            val engine = GameEngine(random)
            val players = randomPlayers(random)
            val deal = engine.newGame(Seat.entries.random(random), FullDeck.shuffled(random))
            val play = engine.stepsFrom(deal, players, players).map { it.state }
                .dropWhile { it.phase != Phase.PLAY }.takeWhile { it.phase == Phase.PLAY }

            val seen = mutableListOf<PlayerView>()
            for (state in play) {
                val view = state.viewFor(Seat.YOU)
                val (views, cards) = view.opponentTurns().unzip()
                assertEquals(seen.map { it.toCompare() }, views.map { it.toCompare() })
                assertEquals(view.laidBy(Seat.COMPUTER), cards)
                if (state.play?.turn == Seat.COMPUTER && !state.mustSayGo(Seat.COMPUTER)) seen += view
            }
        }
    }

    private fun PlayerView.toCompare() = copy(score = 0, opponentScore = 0, hand = FullDeck.filter { it in hand })
}
