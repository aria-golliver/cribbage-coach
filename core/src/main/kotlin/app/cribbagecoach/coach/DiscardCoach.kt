package app.cribbagecoach.coach

import app.cribbagecoach.ai.DiscardAnalyzer
import app.cribbagecoach.ai.DiscardOption
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Rank
import app.cribbagecoach.rules.ShowKind

/** Average points given up that still count as [Verdict.BEST] and [Verdict.FINE]. */
private const val TOO_CLOSE_TO_MATTER = 0.4
private const val SMALL_COST = 1.5

/** Hands holding this much already do not need the starter to look good. */
private const val STRONG_HAND = 8

/** A difference in one part of a discard that is worth a sentence of its own. */
private const val WORTH_SAYING = 0.4

/** Explains which two of the six cards in [view] should go to the crib. */
internal class DiscardCoach(private val view: PlayerView) : Study {
    private val options = DiscardAnalyzer.analyze(view.hand, view.isDealer)
    private val best = options.first()
    private val starters = (FullDeck - view.hand.toSet()).groupBy { it.rank }

    override fun hint() = Advice(
        title = "Toss ${best.toss.named()}",
        text = brief(listOf(held("You keep", best), cribReason(best), tempting() ?: prospect(best))),
        cards = best.toss.toSet(),
    )

    override fun feedback(cards: List<Card>): Feedback {
        val yours = options.first { it.toss.toSet() == cards.toSet() }
        val better = best.toss.toSet()
        val cost = best.net - yours.net
        return when {
            cost <= TOO_CLOSE_TO_MATTER -> Feedback(Verdict.BEST, "Good toss", praise(yours), emptySet())
            cost <= SMALL_COST ->
                Feedback(Verdict.FINE, "Slightly better: ${best.toss.named()}", correction(yours, cost), better)
            else ->
                Feedback(Verdict.COSTLY, "A better toss: ${best.toss.named()}", correction(yours, cost), better)
        }
    }

    private fun praise(yours: DiscardOption): String {
        val last = if (yours == best) prospect(yours) else "Tossing ${best.toss.named()} would do about as well."
        return brief(listOf(held("You kept", yours), cribReason(yours), last))
    }

    /** What the four cards kept are worth already. */
    private fun held(youKeep: String, option: DiscardOption): String {
        val items = HandScorer.score(option.keep, starter = null).items
        val only = items.singleOrNull()
        return when {
            options.all { it.pointsNow == 0 } -> "Nothing in these six cards scores yet."
            items.isEmpty() -> "$youKeep ${option.keep.named()}, which score nothing yet."
            only?.kind == ShowKind.FIFTEEN -> "$youKeep 2 points: ${only.cards.named()} make 15."
            else -> "$youKeep ${points(option.pointsNow)}: ${items.inWords()}."
        }
    }

    private fun cribReason(option: DiscardOption): String {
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

    /** Why not to keep the four cards that hold the most points before the starter is cut. */
    private fun tempting(): String? {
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
    private fun prospect(option: DiscardOption): String {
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

    private fun correction(yours: DiscardOption, cost: Double): String {
        val handLoss = best.averageHand - yours.averageHand
        val cribLoss = cost - handLoss
        val hand = handProblem(yours)
        val crib = cribProblem(yours)
        val size = when {
            cost <= SMALL_COST -> "The difference is only ${roughly(cost)} on average."
            else -> "Your toss costs ${roughly(cost)} on average."
        }
        val reasons = when {
            handLoss < -WORTH_SAYING -> listOf("You kept a stronger hand, but $crib")
            cribLoss < -WORTH_SAYING && view.isDealer -> listOf("Your crib does better your way, but $hand")
            cribLoss < -WORTH_SAYING -> listOf("You gave the computer's crib less to work with, but $hand")
            cribLoss <= WORTH_SAYING && handLoss > cribLoss -> listOfNotNull(hand, belonging(yours))
            handLoss <= WORTH_SAYING -> listOf(crib)
            handLoss > cribLoss -> listOf(hand, crib)
            else -> listOf(crib, hand)
        }
        return brief(reasons.map { "${it.capitalized()}." }, closing = size)
    }

    private fun handProblem(yours: DiscardOption): String {
        val toss = "tossing ${best.toss.named()}"
        return when {
            yours.pointsNow == 0 && best.pointsNow > 0 -> "$toss keeps ${points(best.pointsNow)} in your hand"
            best.pointsNow > yours.pointsNow -> "$toss keeps ${points(best.pointsNow)} instead of ${yours.pointsNow}"
            else -> "$toss keeps a hand that gets more help from the starter"
        }
    }

    /** The most valuable thing a tossed card was doing for the hand. */
    private fun belonging(yours: DiscardOption): String? {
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

    private fun cribProblem(yours: DiscardOption): String {
        val given = CribPair(yours.toss)
        val better = CribPair(best.toss)
        return when {
            view.isDealer && better.isHelpful -> "the crib is yours, so ${better.inYourCrib()}"
            view.isDealer -> "the crib is yours, and ${best.toss.named()} do more for it"
            given.isHelpful -> given.inComputersCrib()
            else -> "${yours.toss.named()} help the computer's crib more than ${best.toss.named()} would"
        }
    }
}

/** Two cards on their way to a crib, and what they could do together there. */
private class CribPair(toss: List<Card>) {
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
