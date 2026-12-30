package app.cribbagecoach.rules

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HandScorerTest {

    private fun assertPoints(expected: Int, hand: String, starter: String, isCrib: Boolean = false) {
        val message = "$hand with $starter${if (isCrib) " in the crib" else ""}"
        assertEquals(expected, HandScorer.score(cardsOf(hand), Card.parse(starter), isCrib).total, message)
        assertEquals(expected, HandScorer.points(cardsOf(hand), Card.parse(starter), isCrib), message)
    }

    private fun itemsOf(hand: String, starter: String): Map<ShowKind, List<Int>> =
        HandScorer.score(cardsOf(hand), Card.parse(starter)).items.groupBy({ it.kind }, { it.points })

    /** Random cards, often from a few ranks or one suit so that big hands and flushes turn up. */
    private fun randomFive(random: Random): List<Card> {
        val pool = when (random.nextInt(4)) {
            0 -> FullDeck.filter { it.suit == Suit.HEARTS } + Card(Rank.JACK, Suit.CLUBS)
            1 -> random.nextInt(1, 10).let { low -> FullDeck.filter { it.rank.order in low..low + 4 } }
            else -> FullDeck
        }
        return pool.shuffled(random).take(5)
    }

    /** The reference counts pairs two cards at a time; the scorer lists each rank once. */
    private fun byRank(pairs: List<ReferenceScoring.Combination>) =
        pairs.groupBy { it.cards.first().rank }.values.map { same ->
            ReferenceScoring.Combination(ShowKind.PAIR, same.sumOf { it.points }, same.flatMap { it.cards }.toSet())
        }

    @Test
    fun `breakdown and quick total match the rules on random hands and cribs`() {
        val random = Random(29)
        repeat(100_000) {
            val cards = randomFive(random)
            val hand = cards.take(4)
            val starter = cards[4].takeIf { random.nextInt(8) > 0 }
            val isCrib = random.nextBoolean()
            val message = "$hand with $starter, crib: $isCrib"

            val (pairs, others) = ReferenceScoring.show(hand, starter, isCrib).partition { it.kind == ShowKind.PAIR }
            val expected = others + byRank(pairs)
            val score = HandScorer.score(hand, starter, isCrib)

            assertTrue(score.items.all { it.cards.distinct().size == it.cards.size }, message)
            val actual = score.items.map { ReferenceScoring.Combination(it.kind, it.points, it.cards.toSet()) }
            assertEquals(expected.size, actual.size, message)
            assertEquals(expected.toSet(), actual.toSet(), message)
            assertEquals(expected.sumOf { it.points }, score.total, message)
            assertEquals(score.total, HandScorer.points(hand, starter, isCrib), message)
        }
    }

    @Test
    fun `items come in the order players count aloud`() {
        val random = Random(15)
        repeat(10_000) {
            val cards = randomFive(random)
            val kinds = HandScorer.score(cards.take(4), cards[4]).items.map { it.kind }
            assertEquals(kinds.sorted(), kinds, "$cards")
        }
    }

    @Test
    fun `the order of the cards does not change the score`() {
        val random = Random(7)
        repeat(2_000) {
            val cards = randomFive(random)
            val expected = HandScorer.points(cards.take(4), cards[4])
            assertEquals(expected, HandScorer.points(cards.take(4).shuffled(random), cards[4]), "$cards")
        }
    }

    @Test
    fun `the perfect hand is 29`() {
        assertPoints(29, "5H 5D 5S JC", "5C")
        assertEquals(
            mapOf(ShowKind.FIFTEEN to List(8) { 2 }, ShowKind.PAIR to listOf(12), ShowKind.NOBS to listOf(1)),
            itemsOf("5H 5D 5S JC", "5C"),
        )
    }

    @Test
    fun `four of a kind is twelve plus its fifteens`() {
        assertPoints(28, "5H 5D 5S 5C", "KC")
        assertPoints(24, "3H 3D 3S 3C", "9C")
        assertPoints(24, "7H 7D 7S 7C", "AC")
        assertPoints(20, "3H 3D 3S 3C", "6C")
        assertPoints(12, "KH KD KS KC", "9C")
    }

    @Test
    fun `runs multiply when a rank is doubled`() {
        assertPoints(10, "9H 10D JS QC", "QD")
        assertPoints(8, "10D JS QC QD", "2H")
        assertPoints(16, "JH JD QS QC", "KS")
        assertPoints(24, "4H 4D 5S 5C", "6D")
        assertPoints(24, "7H 7D 8S 8C", "9D")
        assertPoints(21, "4H 5D 6S 6C", "6D")
        assertPoints(15, "JH QD KS KC", "KD")
        assertEquals(
            mapOf(ShowKind.PAIR to listOf(2, 2), ShowKind.RUN to listOf(3, 3, 3, 3)),
            itemsOf("JH JD QS QC", "KS"),
        )
        assertEquals(
            mapOf(ShowKind.PAIR to listOf(2), ShowKind.RUN to listOf(4, 4)),
            itemsOf("9H 10D JS QC", "QD"),
        )
    }

    @Test
    fun `a run of five counts once`() {
        assertPoints(7, "AH 2D 3S 4C", "5D")
        assertPoints(5, "9H 10D JS QC", "KD")
        assertEquals(mapOf(ShowKind.RUN to listOf(5)), itemsOf("9H 10D JS QC", "KD"))
    }

    @Test
    fun `the ace is always low`() {
        assertPoints(0, "QH KD AS 7C", "9D")
        assertPoints(7, "QH KD AS 2C", "3D")
    }

    @Test
    fun `a flush in the hand needs four cards and can be five`() {
        assertPoints(4, "2H 4H 6H 8H", "10C")
        assertPoints(5, "2H 4H 6H 8H", "10H")
        assertPoints(0, "2H 4H 6H 8C", "10H")
    }

    @Test
    fun `a flush in the crib needs all five cards`() {
        assertPoints(0, "2H 4H 6H 8H", "10C", isCrib = true)
        assertPoints(5, "2H 4H 6H 8H", "10H", isCrib = true)
    }

    @Test
    fun `nobs is a jack in the hand that matches the starter's suit`() {
        assertPoints(1, "2H 4H 6C JD", "8D")
        assertPoints(1, "2H 4H 6C JD", "8D", isCrib = true)
        assertPoints(0, "2H 4H 6C JD", "8C")
        assertEquals(
            listOf(ShowItem(ShowKind.NOBS, 1, cardsOf("JD"))),
            HandScorer.score(cardsOf("2H 4H 6C JD"), Card.parse("8D")).items,
        )
    }

    @Test
    fun `a jack as the starter is worth nothing in the hand`() {
        assertPoints(0, "2D 4H 6C 8S", "JD")
    }

    @Test
    fun `without a starter the hand counts only its own four cards`() {
        assertEquals(12, HandScorer.score(cardsOf("4H 5D 6S 6C"), starter = null).total)
        assertEquals(12, HandScorer.points(cardsOf("4H 5D 6S 6C"), starter = null))
        assertEquals(4, HandScorer.points(cardsOf("2H 4H 6H JH"), starter = null))
        assertEquals(0, HandScorer.points(cardsOf("2H 4H 6H JH"), starter = null, isCrib = true))
    }
}
