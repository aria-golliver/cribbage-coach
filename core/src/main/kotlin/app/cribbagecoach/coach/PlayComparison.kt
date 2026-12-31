package app.cribbagecoach.coach

import app.cribbagecoach.rules.COUNT_LIMIT

/**
 * The share of a card's cost that has to come from the computer's reply before the reply gets the
 * blame: less when more cards score on it, and more when only the averages say so.
 */
private const val BLAME_WITH_CARDS = 0.25
private const val BLAME_ON_AVERAGE = 0.5

/** What speaks for the [best] card against [yours]. Each reason is null unless it is true of the position. */
internal class PlayComparison(
    private val facts: PlayFacts,
    private val best: CardOutlook,
    private val yours: CardOutlook,
) {
    /** The points that the better card is worth on average, or close to nothing if it is not. */
    private val cost = maxOf(best.net - yours.net, TOO_CLOSE_TO_MATTER)

    /** The most telling ones first. */
    fun reasons(): List<String> = listOfNotNull(gain(), problem(), benefit(), wasted(), toSave()).distinct()

    /** Only what helps the player to peg more, for when the computer's points do not matter. */
    fun reasonToScore(): String? = gain() ?: benefit(isToScore = true) ?: wasted()

    /** What the best card pegs that this one did not. */
    private fun gain(): String? {
        val scoring = facts.scoring(best).takeIf { best.pointsNow > yours.pointsNow } ?: return null
        return if (yours.pointsNow == 0) scoring
        else "You scored ${points(yours.pointsNow)}, but there was more: $scoring"
    }

    /** That the computer could win at once after this card, but not after the best one. */
    fun gameAtStake(): String? {
        if (yours.fatalReplies.isEmpty() || best.fatalReplies.isNotEmpty()) return null
        val winners = facts.winners(yours).capitalized()
        return "$winners would win the computer the game right away, and nothing on ${best.card} would."
    }

    /** What the computer can do with this card that it could not do with the best one. */
    fun problem(): String? = when {
        yours.invitesTenCard && !best.invitesTenCard -> facts.tenCardThreat(yours)
        yours.pointsNow > best.pointsNow && yours.threats.isNotEmpty() -> {
            val (rank, worth) = yours.threats.maxBy { it.value }
            "You scored ${points(yours.pointsNow)}, but then ${rank.one} gives the computer $worth " +
                "(${yours.pegsFor(rank).asReason()})."
        }
        !isMoreExposed() -> averageReply()
        yours.threats.size <= 3 -> "The computer can score on ${yours.card} with ${facts.scorers(yours)}."
        else -> safety()
    }

    /** Whether clearly more cards score on this one, and that accounts for a good part of the [cost]. */
    private fun isMoreExposed(): Boolean =
        yours.danger > best.danger + 1 && yours.replyPoints - best.replyPoints >= cost * BLAME_WITH_CARDS

    /** For when the computer has shown that it is likely to hold the few cards that score. */
    private fun averageReply(): String? =
        "On average, the computer's next card scores more on ${yours.card} than on ${best.card}."
            .takeIf { yours.replyPoints - best.replyPoints >= cost * BLAME_ON_AVERAGE }

    /** How much safer the best card was. */
    private fun safety(): String? =
        if (best.danger == 0) facts.fewThreats(best)
        else "Of the cards the computer could have, ${yours.danger} score on ${yours.card} " +
            "and only ${best.danger} on ${best.card}."

    /** Something other than points now that speaks for the best card and not for this one. */
    fun benefit(isToScore: Boolean = false): String? {
        fun edge(fact: (CardOutlook) -> String?) = fact(best).takeIf { fact(yours) == null }
        return listOfNotNull(
            edge(facts::safeLead).takeIf { !isToScore },
            facts.followOn(best).takeIf { compareValues(best.followUp, yours.followUp) > 0 },
            edge(facts::pairTrap),
            edge(facts::answerToTenCard),
            facts.readyForGo(best).takeIf { yours.finisher == null },
            facts.highCount(best).takeIf { isHarderToAnswer() },
            safety().takeIf { !isToScore && isMoreExposed() },
            edge(facts::answerToThreat),
        ).firstOrNull()?.let {
            if (best.card.toString() in it) it else "After ${best.card}, ${it.replaceFirstChar(Char::lowercase)}"
        }
    }

    /** Whether the best card leaves the computer less room, and not just for ten-cards that did not fit anyway. */
    private fun isHarderToAnswer(): Boolean =
        best.count > yours.count && (best.count + 5 >= COUNT_LIMIT || yours.count + 10 <= COUNT_LIMIT)

    fun wasted(): String? = facts.wastedLowCard(yours).takeIf { best.card.rank.value > LOW_CARD }

    /** When either card ends the count for the same points, all that differs is the card left over. */
    private fun toSave(): String? =
        "${yours.card} is the better card to save for the next count."
            .takeIf { best.earnsGo && yours.earnsGo && best.pointsNow == yours.pointsNow }
}
