package app.cribbagecoach.coach

import app.cribbagecoach.ai.Odds
import app.cribbagecoach.ai.WinAnalyzer
import app.cribbagecoach.ai.laidBy
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.rules.PlayerView

/** Chooses and explains a card near the end of a game, given the one that is [usual] because it is best on average. */
internal class PlayEndgame(
    private val view: PlayerView,
    outlooks: List<CardOutlook>,
    private val facts: PlayFacts,
    private val usual: CardOutlook,
) {
    private val chances = WinAnalyzer.plays(view)
    val best: CardOutlook = bestOf(outlooks, usual) { it.odds.win }
    private val situation = Situation(
        view, best.odds, chances.values,
        hand = HandScorer.points(view.hand + view.laidBy(view.seat), view.starter),
    )

    private val CardOutlook.odds: Odds get() = chances.getValue(card.rank)

    /** How many games [yours] gives up, as a share of all games. */
    fun cost(yours: CardOutlook): Double = best.odds.win - yours.odds.win

    /** Why [outlook] is a good card to play, given the [usualReasons] for it. */
    fun explain(outlook: CardOutlook, usualReasons: List<String>): List<String> {
        val scoring = facts.scoring(outlook)
        return when {
            outlook.winsGame -> usualReasons
            best != usual && outlook.card.rank == best.card.rank -> overUsual()
            usual.net - outlook.net > TOO_CLOSE_TO_MATTER ->
                listOfNotNull(situation.opening, scoring, nextToBest("${best.card}", best.net - outlook.net))
            situation.opening == null -> usualReasons
            else -> {
                val toScore = wayToScore(outlook).takeIf { situation.isForPegging && !situation.isSettled }
                (listOfNotNull(situation.opening, scoring, toScore) + usualReasons).distinct()
            }
        }
    }

    /** What speaks for a card when your own points matter more than anything the computer does. */
    private fun wayToScore(outlook: CardOutlook): String? = listOf(
        facts::followOn, facts::pairTrap, facts::answerToTenCard, facts::readyForGo,
        facts::highCount, facts::answerToThreat, facts::savedLowCards,
    ).firstNotNullOfOrNull { it(outlook) }

    private fun overUsual(): List<String> {
        val crux = situation.cruxAgainst(usual.odds)
        val comparison = PlayComparison(facts, best, usual)
        val reason = comparison.gameAtStake() ?: facts.scoring(best) ?: facts.trap(best)
            ?: comparison.benefit(isToScore = crux?.isYours == true) ?: comparison.wasted()
        val inGames = gamesGained("${best.card}", "${usual.card}", cost(usual))
        return when {
            situation.isSettled -> listOfNotNull(situation.inWords(), reason)
            crux != null -> {
                val contrast = crux.contrast("${best.card}", best.odds, "${usual.card}", usual.odds)
                listOfNotNull(situation.inWords(crux), reason, contrast)
            }
            reason != null -> listOfNotNull(situation.opening, reason, inGames)
            else -> situation.nextHand("${best.card}", usual.odds, than = " than ${usual.card} would")
                ?: listOf(situation.inWords(), NO_SIMPLE_RULE, inGames)
        }
    }

    /** Why [yours] is not as good as the best card. Null when the usual reasons serve. */
    fun correct(yours: CardOutlook): List<String>? {
        val crux = situation.cruxAgainst(yours.odds)
        val comparison = PlayComparison(facts, best, yours)
        val gameAtStake = comparison.gameAtStake()
        return when {
            situation.isSettled -> listOf(situation.inWords())
            gameAtStake != null -> listOf(situation.inWords(), gameAtStake)
            best.net - yours.net > TOO_CLOSE_TO_MATTER && situation.opening == null -> null
            crux != null -> {
                val reason = if (crux.isYours) comparison.reasonToScore() else comparison.problem()
                listOf(situation.inWords(crux), reason ?: crux.preference("${best.card}", "${yours.card}"))
            }
            else -> listOfNotNull(situation.opening) + comparison.reasons().take(1).ifEmpty {
                situation.nextHand("${best.card}", yours.odds) ?: listOf(NO_SIMPLE_RULE)
            }
        }
    }
}
