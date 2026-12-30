package app.cribbagecoach.rules

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

class PegScorerTest {

    /** Checks what each card pegs as [cards] are laid one after another. */
    private fun assertPegs(cards: String, vararg expected: Int) {
        val sequence = cardsOf(cards)
        val actual = sequence.indices.map { last -> PegScorer.score(sequence.take(last + 1)).sumOf { it.points } }
        assertEquals(expected.toList(), actual, cards)
    }

    private fun lastPegs(cards: String): Map<PegKind, Int> =
        PegScorer.score(cardsOf(cards)).associate { it.kind to it.points }

    @Test
    fun `random sequences peg what the rules say`() {
        val random = Random(31)
        repeat(100_000) {
            val low = random.nextInt(1, 14)
            val spread = random.nextInt(2, 13)
            val pool = FullDeck.filter { it.rank.order in low..low + spread }.shuffled(random).take(8)
            val sequence = mutableListOf<Card>()
            for (card in pool) {
                if (sequence.sumOf { it.rank.value } + card.rank.value > COUNT_LIMIT) continue
                sequence += card
                val items = PegScorer.score(sequence)
                assertEquals(ReferenceScoring.pegging(sequence), items.associate { it.kind to it.points }, "$sequence")
                items.forEach { assertEarned(it, sequence) }
            }
        }
    }

    /** Fifteen and 31 use every card on the table; pairs and runs use only the latest ones. */
    private fun assertEarned(item: PegItem, sequence: List<Card>) {
        val size = when (item.kind) {
            PegKind.FIFTEEN, PegKind.THIRTY_ONE -> sequence.size
            PegKind.PAIR -> 2
            PegKind.PAIR_ROYAL -> 3
            PegKind.DOUBLE_PAIR_ROYAL -> 4
            else -> item.points
        }
        assertEquals(sequence.takeLast(size), item.cards, "$item in $sequence")
    }

    @Test
    fun `nothing is pegged for the first card`() {
        FullDeck.forEach { assertEquals(emptyList(), PegScorer.score(listOf(it))) }
    }

    @Test
    fun `runs count in any order`() {
        assertPegs("4H 6D 5S", 0, 0, 5)
        assertPegs("3H 5D 4S 6C", 0, 0, 3, 4)
        assertPegs("2H AD 3S 5C 4H 7D 6S", 0, 0, 3, 0, 7, 0, 7)
        assertPegs("JH KD QS", 0, 0, 3)
    }

    @Test
    fun `a repeated card breaks a run until it can be made again`() {
        assertPegs("4H 5D 5S 6C", 0, 0, 2, 0)
        assertPegs("4H 5D 5S 6C 4D", 0, 0, 2, 0, 3)
        assertPegs("4H 5D 6S 4C", 0, 0, 5, 3)
        assertPegs("2H 3D 4S 2C 3H", 0, 0, 3, 3, 3)
        assertPegs("4H 5D 6S 6C 5H 4D", 0, 0, 5, 2, 0, 3)
    }

    @Test
    fun `a card in between breaks a run`() {
        assertPegs("3H 4D 9S 5C", 0, 0, 0, 0)
        assertPegs("6H 7D AS 8C", 0, 0, 0, 0)
    }

    @Test
    fun `the ace is always low`() {
        assertPegs("QH KD AS", 0, 0, 0)
        assertPegs("3H AD 2S", 0, 0, 3)
    }

    @Test
    fun `matching cards in a row peg two, six and twelve`() {
        assertPegs("6H 6D 6S 6C", 0, 2, 6, 12)
        assertPegs("6H 6D 7S 6C", 0, 2, 0, 0)
        assertPegs("10H KD", 0, 0)
    }

    @Test
    fun `one card can score in two ways`() {
        assertEquals(mapOf(PegKind.FIFTEEN to 2, PegKind.RUN to 3), lastPegs("4H 5D 6S"))
        assertEquals(mapOf(PegKind.FIFTEEN to 2, PegKind.RUN to 5), lastPegs("AH 2D 3S 5C 4D"))
        assertEquals(mapOf(PegKind.FIFTEEN to 2, PegKind.PAIR_ROYAL to 6), lastPegs("5H 5D 5S"))
        assertEquals(mapOf(PegKind.THIRTY_ONE to 2, PegKind.PAIR to 2), lastPegs("10H 5D 6S 5C 5H"))
        assertEquals(mapOf(PegKind.THIRTY_ONE to 2, PegKind.PAIR_ROYAL to 6), lastPegs("KH 7D 7S 7C"))
        assertEquals(mapOf(PegKind.THIRTY_ONE to 2, PegKind.RUN to 3), lastPegs("KH 7D 8S 6C"))
    }
}
