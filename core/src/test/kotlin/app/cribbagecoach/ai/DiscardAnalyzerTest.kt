package app.cribbagecoach.ai

import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.Rank
import app.cribbagecoach.rules.cardsOf
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DiscardAnalyzerTest {

    @Test
    fun `there are fifteen ways to discard, best first`() {
        repeat(200) { seed ->
            val hand = FullDeck.shuffled(Random(seed)).take(6)
            for (isDealer in listOf(true, false)) {
                val options = DiscardAnalyzer.analyze(hand, isDealer)
                assertEquals(15, options.map { it.toss.toSet() }.distinct().size)
                assertTrue(options.all { (it.keep + it.toss).toSet() == hand.toSet() && it.toss.size == 2 })
                assertEquals(options.sortedByDescending { it.net }, options)
            }
        }
    }

    @Test
    fun `the quick way finds the same toss`() {
        repeat(5_000) { seed ->
            val hand = FullDeck.shuffled(Random(seed)).take(6)
            for (isDealer in listOf(true, false)) {
                assertEquals(tossed(hand, isDealer), DiscardAnalyzer.bestToss(hand, isDealer), "$hand")
            }
        }
    }

    @Test
    fun `the averages describe the hand`() {
        val best = DiscardAnalyzer.analyze(cardsOf("5H 5D 5S JC 2D 9H"), isDealer = false).first()
        assertEquals(cardsOf("5H 5D 5S JC"), best.keep)
        assertEquals(14, best.pointsNow)
        assertEquals(14, best.worstHand)
        assertEquals(29, DiscardAnalyzer.analyze(cardsOf("5H 5D 5S JC 2D 9H"), isDealer = true).first().bestHand)
        assertEquals(best.averageHand - best.averageCrib, best.net)
    }

    @Test
    fun `clear-cut hands are split the way everyone splits them`() {
        // Cards that work together stay, and cards that do nothing go, whoever has the crib.
        for (isDealer in listOf(true, false)) {
            assertToss("4H 5D 6S 6C 10D KH", isDealer, "10D KH")
            assertToss("7H 7D 8S 8C 2D KH", isDealer, "2D KH")
            assertToss("5H 10D JS QC 2D 8H", isDealer, "2D 8H")
        }
    }

    @Test
    fun `a pair of fives goes to your own crib but never to the other one`() {
        val hand = cardsOf("5H 5D 7S 8C 9D 9H")
        assertEquals(setOf(Rank.FIVE), tossed(hand, isDealer = true).mapTo(mutableSetOf()) { it.rank })
        repeat(2_000) { seed ->
            val dealt = FullDeck.shuffled(Random(seed)).take(6)
            assertTrue(tossed(dealt, isDealer = false).count { it.rank == Rank.FIVE } < 2, "$dealt")
        }
    }

    private fun tossed(hand: List<Card>, isDealer: Boolean): List<Card> =
        DiscardAnalyzer.analyze(hand, isDealer).first().toss

    private fun assertToss(hand: String, isDealer: Boolean, expected: String) =
        assertEquals(cardsOf(expected).toSet(), tossed(cardsOf(hand), isDealer).toSet(), "$hand, dealer: $isDealer")
}
