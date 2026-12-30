package app.cribbagecoach.ai

import app.cribbagecoach.rules.COUNT_LIMIT
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.rules.PegItem
import app.cribbagecoach.rules.PegScorer
import app.cribbagecoach.rules.PlayedCard
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Rank
import app.cribbagecoach.rules.Suit

/** One card that could be played now, and how it tends to turn out. */
data class PlayOption(
    val card: Card,
    /** The count once [card] is down. */
    val count: Int,
    /** What [card] pegs straight away, leaving out any point for a go or last card. */
    val scores: List<PegItem>,
    /** What the opponent's next card pegs on average, again without a go or last card. */
    val replyPoints: Double,
    /** Points pegged by this player minus the opponent's, averaged over the rest of the play. */
    val net: Double,
) {
    val pointsNow: Int get() = scores.sumOf { it.points }
}

/**
 * Weighs up each card that could be played, without looking at the opponent's hand. It goes
 * through every hand the opponent might hold, plays each one out, and averages the results.
 */
object PlayAnalyzer {

    /** Every playable card in [view], best first. The same view always gives the same answer. */
    fun analyze(view: PlayerView): List<PlayOption> {
        val averages = view.playable.map { it.rank }.distinct().associateWith { Average() }
        val playout = Playout(view)
        forEachOpponentHand(view) { hand, weight ->
            for ((rank, average) in averages) {
                playout.run(hand, rank.order)
                average.add(playout, weight)
            }
        }
        val laid = view.sequence.map { it.card }
        return view.playable
            .map { card ->
                val average = averages.getValue(card.rank)
                PlayOption(
                    card = card,
                    count = view.count + card.rank.value,
                    scores = PegScorer.score(laid + card),
                    replyPoints = average.replyPoints,
                    net = average.net,
                )
            }
            .sortedByDescending { it.net }
    }

    private class Average {
        private var weights = 0.0
        private var replySum = 0.0
        private var netSum = 0.0
        val replyPoints: Double get() = replySum / weights
        val net: Double get() = netSum / weights

        fun add(playout: Playout, weight: Double) {
            weights += weight
            replySum += weight * playout.replyPoints
            netSum += weight * playout.net
        }
    }

    /**
     * Visits every set of ranks the opponent could be holding, counted by [Rank.order], with a
     * weight for how likely it is. There are never more than 1,820.
     */
    private fun forEachOpponentHand(view: PlayerView, visit: (hand: IntArray, weight: Double) -> Unit) {
        val available = countByRank(view.unseen)
        val passedUp = roomPassedUp(view)
        for (order in 1 until ORDERS) if (ValueOf[order] <= passedUp) available[order] = 0

        val shown = view.playedByOpponent()
        val hand = IntArray(ORDERS)
        fun fill(order: Int, cardsLeft: Int, waysToDeal: Double) {
            if (cardsLeft == 0) return visit(hand, waysToDeal * chanceOfKeeping(shown, hand))
            if (order == ORDERS) return
            var ways = waysToDeal
            for (n in 0..minOf(cardsLeft, available[order])) {
                hand[order] = n
                fill(order + 1, cardsLeft - n, ways)
                ways = ways * (available[order] - n) / (n + 1)
            }
            hand[order] = 0
        }
        fill(1, view.opponentCards, waysToDeal = 1.0)
    }

    /**
     * How likely a player is to have kept these four cards rather than throw some to the crib, on
     * a scale of its own. People keep hands that score, and this curve fits what [DiscardAnalyzer]
     * keeps from random deals. Fives score so easily that the curve alone expects too many.
     */
    private fun chanceOfKeeping(shown: List<Rank>, held: IntArray): Double {
        val ranks = shown + Rank.entries.flatMap { rank -> List(held[rank.order]) { rank } }
        // Suits are unknown, so deal them out in turn to keep flushes from counting.
        val cards = ranks.mapIndexed { i, rank -> Card(rank, Suit.entries[i % Suit.entries.size]) }
        val points = HandScorer.points(cards, starter = null)
        var chance = 1 + 0.7 * points * points
        repeat(ranks.count { it == Rank.FIVE }) { chance *= 0.65 }
        return chance
    }

    /**
     * The most room under 31 that the opponent has had to leave unused this hand. Every card they
     * still hold is worth more than that, or they would have had to play it.
     */
    private fun roomPassedUp(view: PlayerView): Int {
        val stuck = if (view.opponentSaidGo) view.finished + listOf(view.sequence) else view.finished
        return stuck.maxOfOrNull { COUNT_LIMIT - countWhenStuck(it, view) } ?: 0
    }

    /** The count when the opponent could play no more: after their last card and the one laid on it. */
    private fun countWhenStuck(sequence: List<PlayedCard>, view: PlayerView): Int {
        val lastTheirs = sequence.indexOfLast { it.seat != view.seat }
        return sequence.take(lastTheirs + 2).sumOf { it.card.rank.value }
    }

    private fun PlayerView.playedByOpponent(): List<Rank> =
        (finished.flatten() + sequence).filter { it.seat != seat }.map { it.card.rank }
}
