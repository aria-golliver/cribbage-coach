package app.cribbagecoach.coach

import app.cribbagecoach.ai.DiscardOption
import app.cribbagecoach.ai.Odds
import app.cribbagecoach.ai.WinAnalyzer
import app.cribbagecoach.rules.PlayerView

/** A dealer who needs no more than this can win on the turn of a jack, before the play. */
private const val HEELS = 2

/** How much of the chance of getting home may come from the play when the hand is said to do it. */
private const val HELP_FROM_THE_PLAY = 0.1

/**
 * Chooses and explains a toss near the end of a game, from the [options] in order of their averages.
 * An explanation is null when the usual reasons serve.
 */
internal class DiscardEndgame(
    private val view: PlayerView,
    private val options: List<DiscardOption>,
    private val facts: DiscardFacts,
) {
    private val chances = WinAnalyzer.tosses(view)
    private val starters = Starters(view)
    private val usual = options.first()
    private val ranking = Ranking(options, usual, { it.net }, { it.odds })
    val best: DiscardOption = ranking.best

    private val DiscardOption.odds: Odds get() = chances.getValue(toss.toSet())

    fun cost(yours: DiscardOption): Double = ranking.cost(yours)

    /** Why [choice] is a good toss. [name] is what to call it. */
    fun explain(choice: DiscardOption, name: String, youKeep: String): List<String>? {
        val race = ranking.temptation?.let { raceReasons(choice, name, youKeep, it) }
        val settled = settled(view, choice.odds.win, chances.values.map { it.win }, "whatever you toss")
        return when {
            race != null -> race + listOfNotNull(facts.asGoodAs(best).takeIf { choice != best })
            ranking.isUsual(choice) -> null
            settled != null -> listOf(settled)
            choice == best -> listOf(facts.held(youKeep, choice)) + overUsual(name)
            else -> listOf(facts.held(youKeep, choice), asGood(choice))
        }
    }

    private fun asGood(choice: DiscardOption): String {
        val points = best.net - choice.net
        return if (points > TOO_CLOSE_TO_MATTER) hardlyMoreGames("Tossing ${best.toss.named()}", points)
        else facts.asGoodAs(best)
    }

    private fun raceReasons(
        choice: DiscardOption,
        name: String,
        youKeep: String,
        rival: DiscardOption,
    ): List<String>? {
        if (choice == rival || !ranking.isChange && !choice.odds.endsNow) return null
        val rivalName = "tossing ${rival.toss.named()}"
        if (isInTheHand(choice, rival)) {
            val need = youCountFirst(view, choice.odds)
            return if (ranking.isChange) listOf(need, starters.contrast(choice, name, rival, rivalName).capitalized())
            else listOfNotNull(need, starters.inWords(choice, name).capitalized(), nothingElse(choice))
        }
        val race = race(choice, rival) ?: return null
        return when {
            !race.crux.isCount || !ranking.isUsual(choice) ->
                listOf(race.situation(), race.contrast(name, rivalName).capitalized())
            // What a hand holds says more about it than its odds do. The computer's crib comes too late to matter.
            race.crux.isYours ->
                listOfNotNull(race.situation(), facts.held(youKeep, choice), facts.outlook(choice).takeIf { choice == best })
            else -> null
        }
    }

    private fun nothingElse(choice: DiscardOption): String? = "Nothing else you could keep gets there as often."
        .takeIf { !starters.isSure(choice) && (options - choice).all { starters.enough(it) < starters.enough(choice) } }

    private fun overUsual(name: String): List<String> {
        val rivalName = "tossing ${usual.toss.named()}"
        return forTheNextHand(view, name.capitalized(), best.odds, usual.odds, than = " than $rivalName would")
            ?: listOf(NO_SIMPLE_RULE, gamesGained(name.capitalized(), rivalName, cost(usual)))
    }

    /** Why [yours] is not as good as the best toss. */
    fun correct(yours: DiscardOption): List<String>? {
        val name = "Tossing ${best.toss.named()}"
        val isWorthMore = best.net - yours.net > TOO_CLOSE_TO_MATTER
        val race = race(best, yours)
        return when {
            isWorthMore && !best.odds.endsNow -> null
            isInTheHand(best, yours) ->
                listOf(youCountFirst(view, best.odds), starters.contrast(best, name, yours, "your toss"))
            race != null -> {
                val hand = DiscardComparison(view.isDealer, best, yours).betterHand()
                listOf(race.situation(), hand.takeIf { race.crux == Crux.YOUR_COUNT } ?: race.advantage(name))
            }
            isWorthMore -> null
            else -> forTheNextHand(view, name, best.odds, yours.odds) ?: listOf(NO_SIMPLE_RULE)
        }
    }

    private fun race(choice: DiscardOption, rival: DiscardOption): Race? {
        val hasEnough = view.opponentNeed > HEELS && starters.isSure(choice) && starters.isSure(rival)
        return raceBetween(view, choice.odds, rival.odds, hasEnough)
    }

    /** Whether the cards kept, more than the play, are what wins with [choice] and not with [rival]. */
    private fun isInTheHand(choice: DiscardOption, rival: DiscardOption): Boolean {
        val edge = starters.share(choice) - starters.share(rival)
        val help = Crux.YOUR_COUNT.share(choice.odds) - starters.share(choice)
        return !view.isDealer && edge > 0 && edge >= (choice.odds.win - rival.odds.win) / 2 && help <= HELP_FROM_THE_PLAY
    }
}
