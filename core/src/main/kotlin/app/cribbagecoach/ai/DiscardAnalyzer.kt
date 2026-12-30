package app.cribbagecoach.ai

import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.HandScorer

/** One way to split six cards into a hand and two for the crib. */
data class DiscardOption(
    val keep: List<Card>,
    val toss: List<Card>,
    /** What [keep] is worth before the starter is cut. */
    val pointsNow: Int,
    /** The average of [keep] over all 46 starters that could be cut. */
    val averageHand: Double,
    val worstHand: Int,
    val bestHand: Int,
    /** What a crib with [toss] in it is worth on average, to whoever owns it. */
    val averageCrib: Double,
    /** [averageHand] plus the crib when it is yours, or minus the crib when it is not. */
    val net: Double,
)

/** Works out what every possible discard is worth on average. */
object DiscardAnalyzer {

    /** All fifteen ways to discard from the six cards in [hand], best first. */
    fun analyze(hand: List<Card>, isDealer: Boolean): List<DiscardOption> {
        require(hand.size == 6) { "Expected six cards, not ${hand.size}" }
        val starters = FullDeck - hand.toSet()
        return hand.indices
            .flatMap { i -> (i + 1 until hand.size).map { j -> listOf(hand[i], hand[j]) } }
            .map { toss -> evaluate(hand - toss.toSet(), toss, starters, isDealer) }
            .sortedByDescending { it.net }
    }

    private fun evaluate(
        keep: List<Card>,
        toss: List<Card>,
        starters: List<Card>,
        isDealer: Boolean,
    ): DiscardOption {
        val hands = starters.map { HandScorer.points(keep, it) }
        val averageHand = hands.average()
        val averageCrib = CribAverages.of(toss[0].rank, toss[1].rank, ownCrib = isDealer)
        return DiscardOption(
            keep = keep,
            toss = toss,
            pointsNow = HandScorer.points(keep, starter = null),
            averageHand = averageHand,
            worstHand = hands.min(),
            bestHand = hands.max(),
            averageCrib = averageCrib,
            net = if (isDealer) averageHand + averageCrib else averageHand - averageCrib,
        )
    }
}
