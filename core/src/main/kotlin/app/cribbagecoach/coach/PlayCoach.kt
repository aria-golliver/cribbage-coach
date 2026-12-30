package app.cribbagecoach.coach

import app.cribbagecoach.ai.PlayAnalyzer
import app.cribbagecoach.ai.hiddenCards
import app.cribbagecoach.rules.COUNT_LIMIT
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.GAME_POINTS
import app.cribbagecoach.rules.PlayerView

/** Average points given up that still count as [Verdict.BEST] and [Verdict.FINE]. */
private const val TOO_CLOSE_TO_MATTER = 0.4
private const val SMALL_COST = 1.2

/**
 * The share of a card's cost that has to come from the computer's reply before the reply gets the
 * blame: less when more cards score on it, and more when only the averages say so.
 */
private const val BLAME_WITH_CARDS = 0.25
private const val BLAME_ON_AVERAGE = 0.5

/** A reply worth this much is a run or better. */
private const val SOME_REPLY = 3

/** Explains which of the playable cards in [view] to lay. */
internal class PlayCoach(private val view: PlayerView) : Study {
    private val outlooks = view.hiddenCards().let { hidden ->
        PlayAnalyzer.analyze(view).map { CardOutlook(view, it, hidden) }
    }
    private val best = outlooks.maxWith(compareBy({ it.winsGame }, { it.net }))
    private val hasChoice = outlooks.distinctBy { it.card.rank }.size > 1
    private val facts = PlayFacts(view, outlooks)

    override fun hint() = Advice("Play ${best.card}", explain(best), setOf(best.card))

    override fun feedback(cards: List<Card>): Feedback {
        val yours = outlooks.first { it.card == cards.single() }
        // Suits do not matter in the play, so any card of the best rank is just as good.
        val cost = if (yours.card.rank == best.card.rank) 0.0 else best.net - yours.net
        val missedWin = best.winsGame && !yours.winsGame
        return when {
            !hasChoice -> Feedback(Verdict.BEST, "Your only play", explain(yours), emptySet())
            missedWin || cost > SMALL_COST ->
                Feedback(Verdict.COSTLY, "A better play: ${best.card}", correction(yours, cost), setOf(best.card))
            cost > TOO_CLOSE_TO_MATTER ->
                Feedback(Verdict.FINE, "Slightly better: ${best.card}", correction(yours, cost), setOf(best.card))
            else -> Feedback(Verdict.BEST, praise(yours), explain(yours), emptySet())
        }
    }

    private fun praise(yours: CardOutlook): String =
        if (yours.pointsNow > 0) "Good play, ${points(yours.pointsNow)}" else "Good play"

    private fun explain(outlook: CardOutlook): String {
        val reasons = listOfNotNull(noChoice(), facts.scoring(outlook)) + when {
            outlook.winsGame -> listOf("That takes you to $GAME_POINTS and wins the game.")
            !hasChoice -> listOfNotNull(facts.followOn(outlook), facts.pairTrap(outlook))
            isRiskyButEven(outlook) -> listOf(facts.tenCardThreat(outlook), "Even so, ${evenWithBest(outlook)}")
            outlook.isAlone -> soloReasons(outlook)
            else -> listOfNotNull(facts.gameAtStake(outlook)) +
                if (view.sequence.isEmpty()) leadReasons(outlook) else answerReasons(outlook)
        }
        return brief(reasons.ifEmpty { listOf(overall(outlook)) })
    }

    private fun noChoice(): String? = when {
        hasChoice -> null
        view.hand.size == 1 -> "This is your last card, so there is nothing to choose."
        view.playable.size > 1 ->
            "You can only play ${view.playable.first().rank.one} here, and it does not matter which."
        else -> "This is the only card you can play without passing 31."
    }

    private fun soloReasons(outlook: CardOutlook): List<String> = listOfNotNull(
        facts.passedUp(outlook),
        facts.followOn(outlook),
        facts.thirtyOneBeatsGo(outlook),
    )

    private fun leadReasons(outlook: CardOutlook): List<String> = listOfNotNull(
        facts.safeLead(outlook),
        facts.pairTrap(outlook),
        facts.answerToTenCard(outlook),
        facts.fewThreats(outlook).takeIf { outlook.count > LOW_CARD },
        facts.savedFive(outlook),
        facts.answerToThreat(outlook),
        facts.savedLowCards(outlook),
    )

    private fun answerReasons(outlook: CardOutlook): List<String> {
        val threat = facts.risk(outlook, BIG_REPLY).takeIf { outlook.pointsNow > 0 } ?: facts.fewThreats(outlook)
        val risk = facts.risk(outlook, SOME_REPLY).takeIf { threat == null }
        val reasons = listOfNotNull(
            facts.passedUp(outlook),
            threat ?: risk,
            facts.avoidedCount(outlook),
            facts.highCount(outlook),
            facts.readyForGo(outlook),
            facts.answerToTenCard(outlook),
            facts.answerToThreat(outlook),
            facts.savedLowCards(outlook),
        )
        // A warning is no reason to play the card.
        return if (risk != null && reasons == listOf(risk)) reasons + overall(outlook) else reasons
    }

    /** A play that breaks the usual advice about 5 and 21 but costs next to nothing with these cards. */
    private fun isRiskyButEven(outlook: CardOutlook): Boolean =
        outlook.invitesTenCard && outlook.pointsNow == 0 && outlook.card.rank != best.card.rank && !best.invitesTenCard

    /** For when the averages allow a card and none of the usual reasons apply. */
    private fun overall(outlook: CardOutlook): String = when {
        outlooks.all { best.net - it.net <= TOO_CLOSE_TO_MATTER } ->
            "There is little to choose between your cards here."
        outlook.card.rank == best.card.rank -> "Over the rest of the play, ${outlook.card} comes out ahead on average."
        else -> evenWithBest(outlook)
    }

    private fun evenWithBest(outlook: CardOutlook): String =
        "${outlook.card} comes out about even with ${best.card} here."

    private fun correction(yours: CardOutlook, cost: Double): String {
        if (best.winsGame) return "${facts.scoring(best)} That wins the game."
        val wasted = facts.wastedLowCard(yours).takeIf { best.card.rank.value > LOW_CARD }
        val reasons = listOfNotNull(gain(yours), problem(yours, cost), benefit(yours, cost), wasted, toSave(yours))
            .distinct()
            .take(2)
        val size = "${best.card} comes out ${roughly(cost)} better on average."
        return when {
            reasons.isNotEmpty() -> brief(reasons, closing = size)
            yours.pointsNow > best.pointsNow ->
                "You scored ${points(yours.pointsNow)}, but over the rest of the play $size"
            else -> "There is no simple rule for this one, but over the rest of the play $size"
        }
    }

    /** What the best card pegs that this one did not. */
    private fun gain(yours: CardOutlook): String? {
        val scoring = facts.scoring(best).takeIf { best.pointsNow > yours.pointsNow } ?: return null
        return if (yours.pointsNow == 0) scoring
        else "You scored ${points(yours.pointsNow)}, but there was more: $scoring"
    }

    /** What the computer can do with this card that it could not do with the best one. */
    private fun problem(yours: CardOutlook, cost: Double): String? = when {
        yours.fatalReplies.isNotEmpty() && best.fatalReplies.isEmpty() -> facts.gameAtStake(yours)
        yours.invitesTenCard && !best.invitesTenCard -> facts.tenCardThreat(yours)
        yours.pointsNow > best.pointsNow && yours.threats.isNotEmpty() -> {
            val (rank, worth) = yours.threats.maxBy { it.value }
            "You scored ${points(yours.pointsNow)}, but now ${rank.one} gives the computer $worth " +
                "(${yours.pegsFor(rank).asReason()})."
        }
        !isMoreExposed(yours, cost) -> averageReply(yours, cost)
        yours.threats.size <= 3 -> "The computer can score on ${yours.card} with ${facts.scorers(yours)}."
        else -> safety(yours)
    }

    /** Whether clearly more cards score on this one, and that accounts for a good part of the [cost]. */
    private fun isMoreExposed(yours: CardOutlook, cost: Double): Boolean =
        yours.danger > best.danger + 1 && yours.replyPoints - best.replyPoints >= cost * BLAME_WITH_CARDS

    /** For when the computer has shown that it is likely to hold the few cards that score. */
    private fun averageReply(yours: CardOutlook, cost: Double): String? =
        "On average, the computer's next card scores more on ${yours.card} than on ${best.card}."
            .takeIf { yours.replyPoints - best.replyPoints >= cost * BLAME_ON_AVERAGE }

    /** How much safer the best card was. */
    private fun safety(yours: CardOutlook): String? =
        if (best.danger == 0) facts.fewThreats(best)
        else "Of the cards the computer could have, ${yours.danger} score on ${yours.card} " +
            "and only ${best.danger} on ${best.card}."

    /** Something other than points now that speaks for the best card and not for this one. */
    private fun benefit(yours: CardOutlook, cost: Double): String? {
        fun edge(fact: (CardOutlook) -> String?) = fact(best).takeIf { fact(yours) == null }
        return listOfNotNull(
            edge(facts::safeLead),
            facts.followOn(best).takeIf { compareValues(best.followUp, yours.followUp) > 0 },
            edge(facts::pairTrap),
            edge(facts::answerToTenCard),
            facts.readyForGo(best).takeIf { yours.finisher == null },
            facts.highCount(best).takeIf { isHarderToAnswer(yours) },
            safety(yours).takeIf { isMoreExposed(yours, cost) },
            edge(facts::answerToThreat),
        ).firstOrNull()?.let {
            if (best.card.toString() in it) it else "After ${best.card}, ${it.replaceFirstChar(Char::lowercase)}"
        }
    }

    /** Whether the best card leaves the computer less room, and not just for ten-cards that did not fit anyway. */
    private fun isHarderToAnswer(yours: CardOutlook): Boolean =
        best.count > yours.count && (best.count + 5 >= COUNT_LIMIT || yours.count + 10 <= COUNT_LIMIT)

    /** When either card ends the count for the same points, all that differs is the card left over. */
    private fun toSave(yours: CardOutlook): String? =
        "${yours.card} is the better card to save for the next count."
            .takeIf { best.earnsGo && yours.earnsGo && best.pointsNow == yours.pointsNow }
}
