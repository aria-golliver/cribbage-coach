package app.cribbagecoach.coach

import app.cribbagecoach.ai.DiscardOption
import app.cribbagecoach.ai.Odds
import app.cribbagecoach.ai.WinAnalyzer
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.PlayerView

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
    val best: DiscardOption = bestOf(options, usual) { it.odds.win }
    private val situation = Situation(view, best.odds, chances.values)

    private val DiscardOption.odds: Odds get() = chances.getValue(toss.toSet())

    /** How many games [yours] gives up, as a share of all games. */
    fun cost(yours: DiscardOption): Double = best.odds.win - yours.odds.win

    /** Why [choice] is a good toss. [name] is what to call it. */
    fun explain(choice: DiscardOption, name: String, youKeep: String): List<String>? {
        val held = facts.held(youKeep, choice)
        if (choice == best && best != usual) return overUsual(name, held)
        val last = if (choice == best) hope(name) else facts.nextTo(best, choice)
        return situation.opening?.let { listOfNotNull(it, held, last) }
    }

    /** What the best toss does for what you need, or null when it makes no difference. */
    private fun hope(name: String): String? {
        val keeps = starters.inWords(best, name).capitalized()
        return when {
            situation.isSettled -> null
            situation.isForPegging -> Crux.YOUR_PLAY.inWords(name, best.odds).capitalized()
            view.isDealer -> facts.cribReason(best)
            best.pointsNow >= view.need -> "That is enough, so the computer can only win before you count."
            starters.isSure(best) -> "${keeps.removeSuffix(".")}, so the computer can only win before you count."
            starters.enough(best) > 0 -> keeps
            else -> facts.outlook(best)
        }
    }

    private fun overUsual(name: String, held: String): List<String> {
        val rivalName = "tossing ${usual.toss.named()}"
        return if (situation.isSettled) listOf(situation.inWords(), held)
        else advantage(name, usual, rivalName, ofHand = held, isCorrection = false)
            ?: situation.nextHand(name.capitalized(), usual.odds, than = " than $rivalName would")?.plus(held)
            ?: listOf(
                situation.inWords(),
                savedSmallCard(usual) ?: held,
                gamesGained(name.capitalized(), rivalName, cost(usual)),
            )
    }

    /** Why [yours] is not as good as the best toss. */
    fun correct(yours: DiscardOption): List<String>? {
        val name = "Tossing ${best.toss.named()}"
        val comparison = DiscardComparison(view.isDealer, best, yours)
        val advantage = advantage(name, yours, "your toss", ofHand = comparison.betterHand(), isCorrection = true)
        return when {
            situation.isSettled -> listOf(situation.inWords())
            isWorthMoreThan(yours) -> situation.opening?.let { advantage ?: (listOf(it) + comparison.reasons()) }
            else -> advantage
                ?: situation.nextHand(name, yours.odds)
                ?: listOf(situation.inWords(), savedSmallCard(yours) ?: NO_SIMPLE_RULE)
        }
    }

    private fun isWorthMoreThan(rival: DiscardOption): Boolean = best.net - rival.net > TOO_CLOSE_TO_MATTER

    /**
     * What makes the best toss win more games than [rival] in this hand, or null if nothing does.
     * [ofHand] is what there is to say about the cards kept, for when your count matters most.
     */
    private fun advantage(
        name: String,
        rival: DiscardOption,
        rivalName: String,
        ofHand: String?,
        isCorrection: Boolean,
    ): List<String>? {
        if (isInTheHand(rival)) {
            return listOf(situation.inWords(), starters.contrast(best, name, rival, rivalName).capitalized())
        }
        val crux = situation.cruxAgainst(rival.odds) ?: return null
        val reason = if (crux == Crux.YOUR_COUNT) ofHand else savedSmallCard(rival)
        // When the odds are this close, what the cards are worth says more.
        if (reason == null && isWorthMoreThan(rival) && crux.isClose(best.odds, rival.odds)) return null
        val contrast =
            if (isCorrection) crux.preference(name, rivalName)
            else crux.contrast(name, best.odds, rivalName, rival.odds)
        return listOfNotNull(situation.inWords(crux), reason, contrast.capitalized())
    }

    /** Whether the cards kept, more than the play, are what wins with the best toss and not with [rival]. */
    private fun isInTheHand(rival: DiscardOption): Boolean {
        val edge = starters.share(best) - starters.share(rival)
        val help = Crux.YOUR_COUNT.share(best.odds) - starters.share(best)
        return !view.isDealer && edge > 0 && edge >= cost(rival) / 2 && help <= HELP_FROM_THE_PLAY
    }

    /** For the play, when the best toss leaves more small cards for it than [rival]. */
    private fun savedSmallCard(rival: DiscardOption): String? {
        fun small(cards: List<Card>) = cards.filter { it.rank.value <= LOW_CARD }
        return if (small(best.keep).size <= small(rival.keep).size) null
        else worthSaving((small(rival.toss) - best.toss.toSet()).minWith(Card.ByRank))
    }
}
