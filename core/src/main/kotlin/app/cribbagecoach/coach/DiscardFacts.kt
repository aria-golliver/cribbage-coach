package app.cribbagecoach.coach

import app.cribbagecoach.ai.DiscardOption
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Rank
import app.cribbagecoach.rules.ShowKind

/** Hands holding this much already do not need the starter to look good. */
private const val STRONG_HAND = 8

/** Things worth telling a learner about a toss, whether or not it is the best one. */
internal class DiscardFacts(private val view: PlayerView, private val options: List<DiscardOption>) {
    private val starters = (FullDeck - view.hand.toSet()).groupBy { it.rank }

    /** What the four cards kept are worth already. */
    fun held(youKeep: String, option: DiscardOption): String {
        val items = HandScorer.score(option.keep, starter = null).items
        val only = items.singleOrNull()
        return when {
            options.all { it.pointsNow == 0 } -> "Nothing in these six cards scores yet."
            items.isEmpty() -> "$youKeep ${option.keep.named()}, which score nothing yet."
            only?.kind == ShowKind.FIFTEEN -> "$youKeep 2 points: ${only.cards.named()} make 15."
            else -> "$youKeep ${points(option.pointsNow)}: ${items.inWords()}."
        }
    }

    fun cribReason(option: DiscardOption): String {
        val pair = CribPair(option.toss)
        return when {
            view.isDealer -> "The crib is yours, so ${pair.inYourCrib()}."
            !pair.isHelpful -> "${pair.inComputersCrib()}."
            isWorthTheRisk(option) -> "${pair.inComputersCrib()}, but your hand gains more than that."
            else -> "${pair.inComputersCrib()}, but the cost is small."
        }.capitalized()
    }

    /** Whether no discard that gives the computer less comes out ahead of this one. */
    private fun isWorthTheRisk(option: DiscardOption): Boolean =
        options.none { !CribPair(it.toss).isHelpful && it.net > option.net }

    /** What becomes of the best hand once the starter is cut. */
    fun outlook(best: DiscardOption): String = tempting(best) ?: prospect(best)

    /** Why not to keep the four cards that hold the most points before the starter is cut. */
    private fun tempting(best: DiscardOption): String? {
        val showy = options.maxBy { it.pointsNow }
        val extra = showy.pointsNow - best.pointsNow
        if (extra <= 0) return null
        val drawback = when {
            best.averageHand >= showy.averageHand -> "the starter helps this hand more"
            view.isDealer -> "your crib would lose more than your hand gains"
            else -> "that helps the computer's crib more than your hand"
        }
        return "Tossing ${showy.toss.named()} keeps ${points(extra)} more for now, but $drawback."
    }

    /** What the cards kept could still do, in the show or in the play. */
    fun prospect(option: DiscardOption): String {
        val lowest = option.keep.minBy { it.rank }
        if (option.pointsNow >= STRONG_HAND && lowest.rank.value <= LOW_CARD) {
            return "Small cards like $lowest will also be easy to play later."
        }
        val totals = starters.mapValues { (_, cards) -> cards.map { HandScorer.points(option.keep, it) } }
        val most = totals.values.maxOf { it.min() }
        val ranks = totals.filterValues { it.min() == most }
        val worth = if (ranks.values.all { it.max() == most }) points(most) else "at least ${points(most)}"
        return "If the starter is ${oneOf(ranks.keys)}, this hand is worth $worth."
    }

    /** For after a [choice] that is as good as the [best] one, or close enough. */
    fun nextTo(best: DiscardOption, choice: DiscardOption): String =
        nextToBest("Tossing ${best.toss.named()}", best.net - choice.net)
}

/** Two cards on their way to a crib, and what they could do together there. */
internal class CribPair(toss: List<Card>) {
    private val low = toss.minWith(Card.ByRank)
    private val high = toss.maxWith(Card.ByRank)
    private val both = toss.named()
    private val gap = high.rank.order - low.rank.order
    private val sum = low.rank.value + high.rank.value
    private val hasFive = low.rank == Rank.FIVE || high.rank == Rank.FIVE

    val isHelpful: Boolean = gap <= 2 || sum == 15 || sum == 5 || hasFive

    fun inYourCrib(): String = when {
        gap == 0 -> "the pair of ${low.rank.many} still counts for you there"
        sum == 15 && hasFive -> "$both make 15 for you there, and $ANY_TEN_CARD adds another"
        sum == 15 -> "the 15 that $both make still counts for you"
        hasFive -> "a 5 does well there: $ANY_TEN_CARD makes 15 with it"
        sum == 5 -> "$both do well there: they add to 5, and $ANY_TEN_CARD makes that 15"
        gap <= 2 -> "$both could grow into a run there"
        else -> "$both can still pick up points for you there"
    }

    fun inComputersCrib(): String = when {
        gap == 0 -> "the pair of ${low.rank.many} is worth 2 points in the computer's crib"
        sum == 15 && hasFive -> "$both make 15 in the computer's crib, and $ANY_TEN_CARD adds another"
        sum == 15 -> "$both make 15, worth 2 points in the computer's crib"
        hasFive -> "a 5 helps the computer's crib, because $ANY_TEN_CARD makes 15 with it"
        sum == 5 -> "$both add to 5, so $ANY_TEN_CARD in the computer's crib makes 15"
        gap <= 2 -> "$both could start a run in the computer's crib"
        gap <= 4 -> "$both give the computer's crib little to work with"
        else -> "$both do nothing for each other in the computer's crib"
    }
}
