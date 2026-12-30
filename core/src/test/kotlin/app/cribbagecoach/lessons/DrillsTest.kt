package app.cribbagecoach.lessons

import app.cribbagecoach.ai.DiscardAnalyzer
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.HandScorer
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DrillsTest {

    @Test
    fun `counting drills cover a good spread of hands`() {
        val drills = Drills(Random(3))
        val hands = List(2_000) { drills.nextCount() }
        hands.forEach {
            assertEquals(4, it.hand.size)
            assertEquals(5, (it.hand + it.starter).toSet().size)
            assertEquals(it.hand.sortedWith(Card.ByRank), it.hand)
        }

        val points = hands.map { HandScorer.points(it.hand, it.starter, it.isCrib) }
        fun share(range: IntRange) = points.count { it in range } / points.size.toDouble()
        assertTrue(share(4..29) in 0.8..0.95)
        assertTrue(share(0..3) in 0.05..0.2)
        assertTrue(share(10..29) in 0.2..0.4)
        assertTrue(points.toSet().size >= 15, "Only ${points.toSet().size} different scores")
        assertTrue(hands.count { it.isCrib } in 300..500)
    }

    @Test
    fun `counting drills give practice at flushes`() {
        val drills = Drills(Random(5))
        val oneSuit = List(2_000) { drills.nextCount() }.filter { it.hand.map(Card::suit).toSet().size == 1 }
        assertTrue(oneSuit.size in 150..260, "${oneSuit.size} hands are all one suit")
        val (longer, plain) = oneSuit.partition { it.starter.suit == it.hand.first().suit }
        assertTrue(longer.size in 20..80, "${longer.size} starters match")
        assertTrue(plain.any { it.isCrib } && longer.any { it.isCrib })
    }

    @Test
    fun `discard drills have a clear answer that is not handed over`() {
        val drills = Drills(Random(4))
        val hands = List(300) { drills.nextDiscard() }
        assertTrue(hands.count { it.isDealer } in 110..190)
        assertTrue(hands.toSet().size > 290)
        hands.forEach {
            assertEquals(6, it.hand.toSet().size)
            assertEquals(it.hand.sortedWith(Card.ByRank), it.hand)
            val net = DiscardAnalyzer.analyze(it.hand, it.isDealer).map { option -> option.net }
            assertTrue(net[0] - net[1] in 0.5..2.0, "$it")
            assertTrue(net[0] - net[7] >= 3.0, "$it")
        }
    }

    @Test
    fun `the same seed gives the same drills`() {
        fun some(seed: Int) = Drills(Random(seed)).run { List(5) { nextCount() to nextDiscard() } }
        assertEquals(some(9), some(9))
    }
}
