package app.cribbagecoach.lessons

import app.cribbagecoach.ai.DiscardAnalyzer
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.HandScorer
import kotlin.random.Random

data class CountDrill(val hand: List<Card>, val starter: Card, val isCrib: Boolean)

data class DiscardDrill(val hand: List<Card>, val isDealer: Boolean)

/** Endless practice hands. */
class Drills(private val random: Random = Random.Default) {

    /** A hand to count, usually with something in it. One in five is a crib. */
    fun nextCount(): CountDrill {
        val isCrib = random.nextInt(5) == 0
        return if (random.nextInt(10) == 0) oneSuit(isCrib) else worthCounting(isCrib)
    }

    /** Six cards with one discard that is clearly best, and others that look tempting. */
    fun nextDiscard(): DiscardDrill {
        val isDealer = random.nextBoolean()
        return generateSequence { FullDeck.shuffled(random).take(6).sortedWith(Card.ByRank) }
            .map { hand -> DiscardDrill(hand, isDealer) }
            .first(::hasOneGoodAnswer)
    }

    /** A real deal rarely brings four cards of one suit, which is too seldom to practice flushes. */
    private fun oneSuit(isCrib: Boolean): CountDrill {
        val deck = FullDeck.shuffled(random)
        val hand = deck.filter { it.suit == deck.first().suit }.take(4)
        return CountDrill(hand.sortedWith(Card.ByRank), deck.last(), isCrib)
    }

    private fun worthCounting(isCrib: Boolean): CountDrill {
        val points = PointsWanted.random(random)
        return generateSequence { FullDeck.shuffled(random) }
            .map { deck -> CountDrill(deck.take(4).sortedWith(Card.ByRank), deck[4], isCrib) }
            .first { HandScorer.points(it.hand, it.starter, isCrib) in points }
    }

    private fun hasOneGoodAnswer(drill: DiscardDrill): Boolean {
        val options = DiscardAnalyzer.analyze(drill.hand, drill.isDealer)
        val best = options.first()
        return best.pointsNow >= 2 &&
            best.net - options[1].net in ClearButClose &&
            best.net - options[options.size / 2].net >= FAR_BEHIND
    }

    private companion object {
        /** Every entry is as likely as the next, so big hands turn up more often than in a real deal. */
        val PointsWanted = listOf(0..3, 4..6, 4..6, 4..6, 7..9, 7..9, 7..9, 10..14, 10..14, 15..29)

        /** How many points on average the best discard is ahead of the runner-up. */
        val ClearButClose = 0.5..2.0

        /** How many points on average the best discard is ahead of the middle of the field. */
        const val FAR_BEHIND = 3.0
    }
}
