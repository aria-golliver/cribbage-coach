package app.cribbagecoach.coach

import app.cribbagecoach.ai.PlayAnalyzer
import app.cribbagecoach.ai.WinTable
import app.cribbagecoach.ai.hiddenCards
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.GAME_POINTS
import app.cribbagecoach.rules.PlayerView

/** The most average points given up that still count as [Verdict.FINE]. */
private const val SMALL_COST = 1.2

/** What passing up a win costs when the game cannot be lost any more. It is still the wrong card. */
private const val LEAST_COST = 0.0001

/** A reply worth this much is a run or better. */
private const val SOME_REPLY = 3

/** Explains which of the playable cards in [view] to lay. */
internal class PlayCoach(private val view: PlayerView) : Study {
    private val outlooks = view.hiddenCards().let { hidden ->
        PlayAnalyzer.analyze(view).map { CardOutlook(view, it, hidden) }
    }
    private val facts = PlayFacts(view, outlooks)
    private val hasChoice = outlooks.distinctBy { it.card.rank }.size > 1
    private val usual = outlooks.maxWith(compareBy({ it.winsGame }, { it.net }))
    private val endgame = if (view.isLate && hasChoice) PlayEndgame(view, outlooks, facts, usual) else null
    private val best = endgame?.best ?: usual

    override fun hint() = Advice("Play ${best.card}", explain(best), setOf(best.card))

    override fun feedback(cards: List<Card>): Feedback {
        val yours = outlooks.first { it.card == cards.single() }
        val better = setOf(best.card)
        val cost = endgame?.cost(yours)?.coerceAtLeast(LEAST_COST) ?: WinTable.worth(best.net - yours.net, view)
        return when (val verdict = verdict(yours)) {
            Verdict.BEST -> {
                val title = if (hasChoice) praise(yours) else "That was your only play"
                Feedback(verdict, title, explain(yours), emptySet())
            }
            Verdict.FINE -> Feedback(verdict, "${best.card} was slightly better", correction(yours, cost), better, cost)
            Verdict.COSTLY -> Feedback(verdict, "A better play: ${best.card}", correction(yours, cost), better, cost)
        }
    }

    private fun verdict(yours: CardOutlook): Verdict = when {
        // Suits do not matter in the play, so any card of the best rank is just as good.
        yours.card.rank == best.card.rank -> Verdict.BEST
        best.winsGame && !yours.winsGame -> Verdict.COSTLY
        endgame != null -> verdictOnGames(endgame.cost(yours))
        else -> verdictOn(best.net - yours.net, TOO_CLOSE_TO_MATTER, SMALL_COST)
    }

    private fun praise(yours: CardOutlook): String =
        if (yours.pointsNow > 0) "Good play, ${points(yours.pointsNow)}" else "Good play"

    private fun explain(outlook: CardOutlook): String {
        val usualReasons = usualReasons(outlook)
        return brief(endgame?.explain(outlook, usualReasons) ?: usualReasons)
    }

    private fun usualReasons(outlook: CardOutlook): List<String> {
        val reasons = listOfNotNull(noChoice(), facts.scoring(outlook)) + when {
            outlook.winsGame -> listOf("That takes you to $GAME_POINTS and wins the game.")
            !hasChoice -> listOfNotNull(facts.followOn(outlook), facts.pairTrap(outlook))
            isRiskyButEven(outlook) -> listOf(facts.tenCardThreat(outlook), "Even so, ${evenWithBest(outlook)}")
            outlook.isAlone -> soloReasons(outlook)
            else -> openReasons(outlook)
        }
        return reasons.ifEmpty { listOf(overall(outlook)) }
    }

    private fun noChoice(): String? = when {
        hasChoice -> null
        view.hand.size == 1 -> "With one card left there is nothing to choose."
        view.playable.size > 1 ->
            "Only your ${view.playable.first().rank.many} fit under 31, and one is as good as another."
        else -> "None of your other cards fit under 31."
    }

    private fun soloReasons(outlook: CardOutlook): List<String> = listOfNotNull(
        facts.passedUp(outlook),
        facts.followOn(outlook),
        facts.thirtyOneBeatsGo(outlook),
    )

    /** For when the computer can answer. */
    private fun openReasons(outlook: CardOutlook): List<String> {
        val reasons = if (view.sequence.isEmpty()) leadReasons(outlook) else answerReasons(outlook)
        val isOnlyWarned = reasons.isEmpty() && outlook.pointsNow == 0 && outlook.fatalReplies.isNotEmpty()
        return listOfNotNull(facts.gameAtStake(outlook)) + if (isOnlyWarned) listOf(overall(outlook)) else reasons
    }

    /** The cards that score, unless a warning that they could win the game has just named them all. */
    private fun fewThreats(outlook: CardOutlook): String? {
        val areNamed = outlook.fatalReplies.isNotEmpty() && outlook.fatalReplies == outlook.threats.keys
        return if (areNamed) facts.fewestThreats(outlook) else facts.fewThreats(outlook)
    }

    private fun leadReasons(outlook: CardOutlook): List<String> = listOfNotNull(
        facts.safeLead(outlook),
        facts.pairTrap(outlook),
        facts.answerToTenCard(outlook),
        fewThreats(outlook).takeIf { outlook.count > LOW_CARD },
        facts.savedFive(outlook),
        facts.answerToThreat(outlook),
        facts.savedLowCards(outlook),
    )

    private fun answerReasons(outlook: CardOutlook): List<String> {
        val threat = facts.risk(outlook, BIG_REPLY).takeIf { outlook.pointsNow > 0 } ?: fewThreats(outlook)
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
        outlook.invitesTenCard && outlook.pointsNow == 0 && outlook.fatalReplies.isEmpty() &&
            outlook.card.rank != best.card.rank && !best.invitesTenCard

    /** For when the averages allow a card and none of the usual reasons apply. */
    private fun overall(outlook: CardOutlook): String = when {
        outlooks.all { verdict(it) == Verdict.BEST } ->
            "There is little to choose between ${outlook.card} and your other cards."
        outlook.card.rank == best.card.rank -> "Over the rest of the play, ${outlook.card} comes out ahead on average."
        else -> evenWithBest(outlook)
    }

    private fun evenWithBest(outlook: CardOutlook): String =
        "${outlook.card} comes out about even with ${best.card} here."

    private fun correction(yours: CardOutlook, cost: Double): String {
        if (best.winsGame) return "${facts.scoring(best)} That wins the game."
        val reasons = endgame?.correct(yours) ?: PlayComparison(facts, best, yours).reasons().take(2)
        val size = "${yours.card} comes out ${roughly(best.net - yours.net)} worse on average."
        return when {
            endgame != null ->
                brief(reasons.ifEmpty { listOf(NO_SIMPLE_RULE) }, closing = gamesLost("${yours.card}", cost))
            reasons.isNotEmpty() -> brief(reasons, closing = size)
            yours.pointsNow > best.pointsNow ->
                "You scored ${points(yours.pointsNow)}, but over the rest of the play $size"
            else -> "There is no simple rule for this one, but over the rest of the play $size"
        }
    }
}
