package app.cribbagecoach.ai

import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.GAME_POINTS
import app.cribbagecoach.rules.PlayedCard
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Rank
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.cardsOf
import kotlin.random.Random
import kotlin.system.measureNanoTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayAnalyzerTest {

    @Test
    fun `it rates every playable card, best first, and always the same way`() {
        SelfPlay.game(Level.STANDARD, Level.EASY, seed = 3) { view, _ ->
            if (view.hand.size > 4) return@game
            val options = PlayAnalyzer.analyze(view)
            assertEquals(view.playable.toSet(), options.map { it.card }.toSet())
            assertEquals(options.sortedByDescending { it.net }, options)
            assertTrue(options.all { it.net.isFinite() && it.replyPoints in 0.0..14.0 })
            assertEquals(options, PlayAnalyzer.analyze(view))
        }
    }

    @Test
    fun `it reports what a card pegs`() {
        val options = PlayAnalyzer.analyze(position(hand = "8H KD 2C", laid = "7C"))
        val option = options.first { it.card == Card.parse("8H") }
        assertEquals(15, option.count)
        assertEquals(2, option.pointsNow)
    }

    @Test
    fun `it leads low cards and pairs`() {
        assertEquals(setOf(Rank.FOUR), bestLeads("4H 9D JS QD"))
        assertEquals(setOf(Rank.THREE), bestLeads("3H 3D JS QD"))
        assertEquals(setOf(Rank.FOUR), bestLeads("4H 4D 8S 9D"))
        assertEquals(setOf(Rank.EIGHT), bestLeads("8H 8D 9S QD"))
    }

    @Test
    fun `a five is the worst lead next to ten-cards`() {
        for (low in listOf("AS", "2S", "3S", "4S")) for (tens in listOf("10H JD", "JH KD", "10H KD", "QH KD")) {
            assertEquals(Rank.FIVE, PlayAnalyzer.analyze(lead("$low 5C $tens")).last().card.rank, "$low 5C $tens")
        }
    }

    @Test
    fun `a low card is a better lead than a ten-card`() {
        for (low in listOf("2S", "3S", "4S")) for (tens in listOf("10H JD", "JH KD", "10H KD", "QH KD")) {
            val options = PlayAnalyzer.analyze(lead("$low 9C $tens"))
            val best = options.first { it.card.rank.value == 10 }
            assertTrue(options.first { it.card == Card.parse(low) }.net > best.net, "$low 9C $tens: $options")
        }
    }

    @Test
    fun `it leads low from most hands that mix low cards and ten-cards`() {
        val hands = keptHands(600).filter { hand ->
            hand.any { it.rank.order <= 4 } && hand.any { it.rank.value == 10 } && hand.distinctBy { it.rank }.size == 4
        }
        val low = hands.count { hand -> bestLeads(hand).first().order <= 4 }
        assertTrue(low > hands.size * 0.7, "$low of ${hands.size}")
    }

    @Test
    fun `it leads a five only with three of them`() {
        for (hand in keptHands(600).filter { hand -> hand.count { it.rank == Rank.FIVE } in 1..2 }) {
            assertFalse(Rank.FIVE in bestLeads(hand), "$hand")
        }
    }

    @Test
    fun `it takes the points when a card scores well`() {
        assertEquals(Rank.EIGHT, bestPlay(hand = "8H KD 2C 3D", laid = "7C"))
        assertEquals(Rank.FIVE, bestPlay(hand = "5H 6D 2S AD", laid = "JC"))
        assertEquals(Rank.SEVEN, bestPlay(hand = "4H 6D 7S", laid = "7H 7C"))
        assertEquals(Rank.ACE, bestPlay(hand = "AH 2D", laid = "KH QC JD"))
        assertEquals(Rank.SIX, bestPlay(hand = "3H 6H KD", laid = "4H 5D"))
    }

    @Test
    fun `it avoids leaving the count at five or twenty-one`() {
        assertEquals(Rank.ACE, worstPlay(hand = "AH 9D KD", laid = "4C"))
        assertEquals(Rank.SIX, worstPlay(hand = "6H AD KD", laid = "10H 5C"))
    }

    @Test
    fun `it holds low cards back for the go`() {
        assertEquals(Rank.KING, bestPlay(hand = "KH AD 2D", laid = "10H JC"))
    }

    @Test
    fun `a go shows what the opponent cannot hold`() {
        // The computer had no card for 26, so all it has left is sixes and up.
        val stuck = position(hand = "3H", laid = "KC JD 4H", opponentCards = 2).let { view ->
            view.copy(sequence = view.sequence + PlayedCard(Seat.YOU, Card.parse("2D")), opponentSaidGo = true)
        }
        assertEquals(0.0, PlayAnalyzer.analyze(stuck).single().replyPoints)

        // Only a 3 or a 4 could score on 8 and 3, and neither can be there.
        val next = position(hand = "3H", laid = "8C", opponentCards = 1)
        assertTrue(PlayAnalyzer.analyze(next).single().replyPoints > 0.0)
        val informed = next.copy(finished = listOf(stuck.sequence))
        assertEquals(0.0, PlayAnalyzer.analyze(informed).single().replyPoints)
    }

    @Test
    fun `a card that wins the game comes first`() {
        // Pairing the 7 risks six points in reply, but two are enough here.
        val view = position(hand = "7H AD 9C", laid = "7C").copy(score = GAME_POINTS - 2)
        val best = PlayAnalyzer.analyze(view).first()
        assertEquals(Card.parse("7H"), best.card)
        assertEquals(2.0, best.net)
    }

    @Test
    fun `the last card of the hand pegs one`() {
        val view = position(hand = "9H", laid = "KC", opponentCards = 0)
        assertEquals(1.0, PlayAnalyzer.analyze(view).single().net)
    }

    @Test
    fun `it answers quickly`() {
        val hardest = lead("AH 4D 10S JD")
        repeat(30) { PlayAnalyzer.analyze(hardest) }
        val fastest = (1..10).minOf { measureNanoTime { PlayAnalyzer.analyze(hardest) } } / 1_000_000
        assertTrue(fastest < 150, "Took $fastest ms")
    }

    /** What a non-dealer who discards well keeps from random deals. */
    private fun keptHands(deals: Int): List<List<Card>> = List(deals) { seed ->
        DiscardAnalyzer.analyze(FullDeck.shuffled(Random(seed)).take(6), isDealer = false).first().keep
    }

    private fun bestPlay(hand: String, laid: String): Rank =
        PlayAnalyzer.analyze(position(hand, laid)).first().card.rank

    private fun worstPlay(hand: String, laid: String): Rank =
        PlayAnalyzer.analyze(position(hand, laid)).last().card.rank

    /** The ranks tied for the best lead. */
    private fun bestLeads(hand: String): Set<Rank> = bestLeads(cardsOf(hand))

    private fun bestLeads(hand: List<Card>): Set<Rank> {
        val options = PlayAnalyzer.analyze(lead(hand))
        return options.filter { it.net == options.first().net }.mapTo(mutableSetOf()) { it.card.rank }
    }

    private fun lead(hand: String): PlayerView = lead(cardsOf(hand))

    private fun lead(hand: List<Card>): PlayerView = position(hand, laid = emptyList())

    /** The cards in [laid] alternate between the players, ending with the opponent's. */
    private fun position(hand: String, laid: String, opponentCards: Int? = null): PlayerView =
        position(cardsOf(hand), cardsOf(laid), opponentCards)

    private fun position(hand: List<Card>, laid: List<Card>, opponentCards: Int? = null): PlayerView {
        val sequence = laid.asReversed()
            .mapIndexed { i, card -> PlayedCard(if (i % 2 == 0) Seat.COMPUTER else Seat.YOU, card) }
            .asReversed()
        val others = cardsOf("9S 6S 2S 9H 6C 2C 9D").filter { it !in hand && it !in laid }
        return PlayerView(
            seat = Seat.YOU,
            isDealer = sequence.size % 2 == 1,
            score = 0,
            opponentScore = 0,
            hand = hand,
            tossed = others.take(2),
            starter = others[2],
            sequence = sequence,
            finished = emptyList(),
            opponentCards = opponentCards ?: (4 - sequence.count { it.seat == Seat.COMPUTER }),
            opponentSaidGo = false,
        )
    }
}
