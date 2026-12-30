package app.cribbagecoach.ai

import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.rules.Rank
import app.cribbagecoach.rules.Suit
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

class HandTotalsTest {

    @Test
    fun `it counts the same as the rules`() {
        for (cards in hands()) for (isCrib in listOf(true, false)) {
            val totals = HandTotals(cards, isCrib)
            for (starter in FullDeck - cards.toSet()) {
                assertEquals(HandScorer.points(cards, starter, isCrib), totals.with(starter), "$cards, $starter")
            }
        }
    }

    @Test
    fun `it adds up many starters at once`() {
        for (cards in hands()) for (isCrib in listOf(true, false)) {
            val totals = HandTotals(cards, isCrib)
            val starters = FullDeck - cards.toSet()
            val suits = IntArray(Suit.entries.size) { i -> starters.count { it.suit.ordinal == i } }
            assertEquals(starters.sumOf(totals::with), totals.over(countByRank(starters), suits), "$cards")
        }
    }

    /** Random hands, and as many again that are all one suit or full of jacks. */
    private fun hands(): Sequence<List<Card>> {
        val random = Random(1)
        val hearts = FullDeck.filter { it.suit == Suit.HEARTS }
        val highCards = FullDeck.filter { it.rank >= Rank.TEN }
        return generateSequence { listOf(FullDeck, hearts, FullDeck, highCards).map { it.shuffled(random).take(4) } }
            .flatten()
            .take(2_000)
    }
}
