package app.cribbagecoach.coach

import app.cribbagecoach.ai.Odds
import app.cribbagecoach.ai.WinAnalyzer
import app.cribbagecoach.rules.PlayerView

/**
 * Chooses and explains a card near the end of a game, given the one that is [usual] because it is
 * best on average. An explanation is null when the usual reasons serve.
 */
internal class PlayEndgame(
    private val view: PlayerView,
    private val outlooks: List<CardOutlook>,
    private val facts: PlayFacts,
    private val usual: CardOutlook,
) {
    private val chances = WinAnalyzer.plays(view)
    private val ranking = Ranking(outlooks, usual, { it.net }, { it.odds })
    val best: CardOutlook = ranking.best

    private val CardOutlook.odds: Odds get() = chances.getValue(card.rank)

    fun cost(yours: CardOutlook): Double = ranking.cost(yours)

    /** Why [outlook] is a good card to play. */
    fun explain(outlook: CardOutlook): List<String>? {
        val race = ranking.temptation?.let { raceReasons(outlook, it) }
        val settled = settled(view, outlook.odds.win, chances.values.map { it.win }, "whatever you play")
        val points = best.net - outlook.net
        val reasons = when {
            outlook.winsGame -> return null
            race != null -> race
            ranking.isUsual(outlook) -> return null
            settled != null -> listOf(settled)
            points > TOO_CLOSE_TO_MATTER -> listOf(hardlyMoreGames("${best.card}", points))
            else -> asGood(outlook)?.let(::listOf) ?: overUsual()
        }
        return listOfNotNull(facts.scoring(outlook)) + reasons
    }

    private fun raceReasons(outlook: CardOutlook, rival: CardOutlook): List<String>? {
        if (outlook.card.rank == rival.card.rank || !ranking.isChange && !outlook.odds.endsNow) return null
        val race = race(outlook, rival) ?: return null
        val contrast = race.contrast("${outlook.card}", "${rival.card}")
        val last = asGood(outlook) ?: reasonFor(outlook, race.crux)
        return if (ranking.isChange) listOfNotNull(race.situation(), contrast, last)
        else listOf(race.situation(), last ?: contrast)
    }

    private fun asGood(outlook: CardOutlook): String? = when {
        outlook.card.rank == best.card.rank -> null
        outlooks.all { verdictOnGames(cost(it)) == Verdict.BEST } -> "There is little to choose between your cards here."
        else -> "${best.card} would do about as well."
    }

    private fun overUsual(): List<String> {
        val reason = facts.trap(best) ?: PlayComparison(facts, best, usual).benefit()
        val inGames = gamesGained("${best.card}", "${usual.card}", cost(usual))
        return reason?.let { listOf(it, inGames) }
            ?: forTheNextHand(view, "${best.card}", best.odds, usual.odds, than = " than ${usual.card} would")
            ?: listOf(NO_SIMPLE_RULE, inGames)
    }

    /** Why [yours] is not as good as the best card. */
    fun correct(yours: CardOutlook): List<String>? {
        val race = race(best, yours)
        val comparison = PlayComparison(facts, best, yours)
        val isWorthMore = best.net - yours.net > TOO_CLOSE_TO_MATTER
        val isFatal = yours.fatalReplies.isNotEmpty() && best.fatalReplies.isEmpty()
        return when {
            isWorthMore && (race == null || !best.odds.endsNow) -> null
            race == null -> comparison.reasons().take(1).ifEmpty {
                forTheNextHand(view, "${best.card}", best.odds, yours.odds) ?: listOf(NO_SIMPLE_RULE)
            }
            isFatal && !race.crux.isYours -> listOfNotNull(facts.gameAtStake(yours), facts.nothingFatal(best))
            else -> {
                val reason = if (race.crux.isYours) comparison.reasonToScore() else comparison.problem()
                listOf(race.situation(), reason ?: race.advantage("${best.card}"))
            }
        }
    }

    private fun race(choice: CardOutlook, rival: CardOutlook): Race? =
        raceBetween(view, choice.odds, rival.odds, hasEnough = !view.isDealer && view.handTotal() >= view.need)

    /** What a card does for the side of the race that matters. */
    private fun reasonFor(outlook: CardOutlook, crux: Crux): String? {
        val toScore = listOf(
            facts::followOn, facts::highCount, facts::readyForGo, facts::pairTrap,
            facts::answerToTenCard, facts::answerToThreat, facts::savedLowCards,
        )
        val toHoldBack = listOf(
            facts::nothingFatal, facts::trap, facts::safeLead, facts::fewThreats, facts::avoidedCount, facts::highCount,
        )
        return (if (crux.isYours) toScore else toHoldBack).firstNotNullOfOrNull { it(outlook) }
    }
}
