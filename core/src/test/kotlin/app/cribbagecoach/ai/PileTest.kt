package app.cribbagecoach.ai

import app.cribbagecoach.rules.COUNT_LIMIT
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.PegScorer
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PileTest {

    @Test
    fun `it scores the same as the rules`() {
        val random = Random(1)
        val pile = Pile()
        repeat(20_000) {
            // A few ranks at a time, so that pairs and runs come up often.
            val lowest = random.nextInt(1, 10)
            val cards = FullDeck.filter { it.rank.order in lowest..lowest + 4 }.shuffled(random)
            val laid = mutableListOf<Card>()
            pile.clear()
            for (card in cards) {
                if (!pile.fits(card.rank.order)) break
                laid += card
                assertEquals(PegScorer.score(laid).sumOf { it.points }, pile.pointsFor(card.rank.order), "$laid")
                pile.lay(card.rank.order)
                assertEquals(laid.sumOf { it.rank.value }, pile.count)
            }
            assertTrue(pile.count <= COUNT_LIMIT)
        }
    }
}
