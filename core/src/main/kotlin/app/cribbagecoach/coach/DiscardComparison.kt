package app.cribbagecoach.coach

import app.cribbagecoach.ai.DiscardOption
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.rules.ShowKind

/** A difference in average points that is worth a sentence of its own. */
internal const val WORTH_SAYING = 0.4

/** What speaks for the [best] toss against [yours], when it is worth more on average. */
internal class DiscardComparison(
    private val isDealer: Boolean,
    private val best: DiscardOption,
    private val yours: DiscardOption,
) {
    private val handLoss = best.averageHand - yours.averageHand

    /** The most telling ones first. */
    fun reasons(): List<String> {
        val cribLoss = best.net - yours.net - handLoss
        val hand = handProblem()
        val crib = cribProblem()
        val reasons = when {
            handLoss < -WORTH_SAYING -> listOf("You kept a stronger hand, but $crib")
            cribLoss < -WORTH_SAYING && isDealer -> listOf("Your crib does better your way, but $hand")
            cribLoss < -WORTH_SAYING -> listOf("You gave the computer's crib less to work with, but $hand")
            cribLoss <= WORTH_SAYING && handLoss > cribLoss -> listOfNotNull(hand, belonging())
            handLoss <= WORTH_SAYING -> listOf(crib)
            handLoss > cribLoss -> listOf(hand, crib)
            else -> listOf(crib, hand)
        }
        return reasons.map { "${it.capitalized()}." }
    }

    /** Why the hand is better with the other toss, or null if it is not. */
    fun betterHand(): String? = "${handProblem().capitalized()}.".takeIf { handLoss > WORTH_SAYING }

    private fun handProblem(): String {
        val toss = "tossing ${best.toss.named()}"
        return when {
            yours.pointsNow == 0 && best.pointsNow > 0 -> "$toss keeps ${points(best.pointsNow)} in your hand"
            best.pointsNow > yours.pointsNow -> "$toss keeps ${points(best.pointsNow)} instead of ${yours.pointsNow}"
            else -> "$toss keeps a hand that gets more help from the starter"
        }
    }

    /** The most valuable thing a tossed card was doing for the hand. */
    private fun belonging(): String? {
        val item = HandScorer.score(best.keep, starter = null).items
            .filter { item -> item.cards.any { it in yours.toss } }
            .maxByOrNull { it.points }
            ?: return null
        val card = item.cards.first { it in yours.toss }
        val others = (item.cards - card).named()
        return when (item.kind) {
            ShowKind.FIFTEEN -> "the $card you tossed makes 15 with $others"
            ShowKind.PAIR -> "the $card you tossed pairs $others"
            ShowKind.RUN -> "the $card you tossed makes a run with $others"
            ShowKind.FLUSH -> "the $card you tossed is one of four ${card.suit.longName}, which make a flush"
            ShowKind.NOBS -> null
        }
    }

    private fun cribProblem(): String {
        val given = CribPair(yours.toss)
        val better = CribPair(best.toss)
        return when {
            isDealer && better.isHelpful -> "the crib is yours, so ${better.inYourCrib()}"
            isDealer -> "the crib is yours, and ${best.toss.named()} do more for it"
            given.isHelpful -> given.inComputersCrib()
            else -> "${yours.toss.named()} help the computer's crib more than ${best.toss.named()} would"
        }
    }
}
