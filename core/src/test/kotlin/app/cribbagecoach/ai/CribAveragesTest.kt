package app.cribbagecoach.ai

import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.rules.Rank
import app.cribbagecoach.rules.Rank.EIGHT
import app.cribbagecoach.rules.Rank.FIVE
import app.cribbagecoach.rules.Rank.KING
import app.cribbagecoach.rules.Rank.SEVEN
import app.cribbagecoach.rules.Rank.TEN
import app.cribbagecoach.rules.Rank.THREE
import app.cribbagecoach.rules.Rank.TWO
import app.cribbagecoach.rules.Suit
import java.util.stream.IntStream
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CribAveragesTest {

    @Test
    fun `the order of the two ranks does not matter`() {
        for (a in Rank.entries) for (b in Rank.entries) for (own in listOf(true, false)) {
            assertEquals(CribAverages.of(a, b, own), CribAverages.of(b, a, own))
        }
    }

    @Test
    fun `every average is in a believable range`() {
        for ((a, b) in RankPairs) for (own in listOf(true, false)) {
            assertTrue(CribAverages.of(a, b, own) in 2.5..9.5, "$a $b $own")
        }
    }

    @Test
    fun `a pair is worth more in the other crib, where the dealer adds good cards`() {
        for ((a, b) in RankPairs) {
            assertTrue(CribAverages.of(a, b, ownCrib = false) > CribAverages.of(a, b, ownCrib = true), "$a $b")
        }
    }

    @Test
    fun `nothing beats throwing a pair of fives to your own crib`() {
        assertEquals(FIVE to FIVE, RankPairs.maxBy { (a, b) -> CribAverages.of(a, b, ownCrib = true) })
    }

    /** [CribSimulation] weighs up every pair in each deal. Setting one pair aside first is slower but simpler. */
    @Test
    fun `dealing for one pair at a time gives the same averages`() {
        val pairs = listOf(EIGHT to SEVEN, THREE to TWO, FIVE to FIVE, KING to TEN)
        for ((a, b) in pairs) for (own in listOf(true, false)) {
            assertEquals(dealtAverage(a, b, own), CribAverages.of(a, b, own), absoluteTolerance = 0.15, "$a $b $own")
        }
    }

    /** A small run of the simulation behind the table, to catch the two drifting apart. */
    @Test
    fun `the tables match a fresh simulation`() {
        val simulated = CribSimulation.run(CribTables.embedded(), deals = 40_000, seed = 7)
        for ((a, b) in RankPairs) for (own in listOf(true, false)) {
            assertEquals(simulated.of(a, b, own), CribAverages.of(a, b, own), absoluteTolerance = 0.15, "$a $b $own")
        }
    }

    private fun dealtAverage(a: Rank, b: Rank, ownCrib: Boolean): Double {
        val thrown = listOf(Card(a, Suit.HEARTS), Card(b, Suit.SPADES))
        val deck = FullDeck - thrown.toSet()
        return IntStream.range(0, 10_000).parallel().map { seed ->
            val shuffled = deck.shuffled(Random(seed))
            val others = DiscardAnalyzer.analyze(shuffled.take(6), isDealer = !ownCrib).first().toss
            HandScorer.points(thrown + others, starter = shuffled[6], isCrib = true)
        }.average().orElseThrow()
    }
}
