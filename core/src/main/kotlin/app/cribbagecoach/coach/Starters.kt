package app.cribbagecoach.coach

import app.cribbagecoach.ai.DiscardOption
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.rules.PlayerView

/** How many of the starters bring a hand to the points that the player needs. This is exact, not simulated. */
internal class Starters(private val view: PlayerView) {
    private val all = FullDeck - view.hand.toSet()

    fun enough(option: DiscardOption): Int = all.count { HandScorer.points(option.keep, it) >= view.need }

    fun share(option: DiscardOption): Double = enough(option) / all.size.toDouble()

    fun isSure(option: DiscardOption): Boolean = enough(option) == all.size

    /** "This toss keeps 14 or more with 16 of the 46 starters." */
    fun inWords(option: DiscardOption, name: String): String =
        "$name keeps ${view.need} or more " +
            if (isSure(option)) "whatever the starter is." else "with ${enough(option)} of the ${all.size} starters."

    /** "This toss keeps 6 or more whatever the starter is, and tossing 2♦ and 9♥ with only 26 of the 46 starters." */
    fun contrast(option: DiscardOption, name: String, rival: DiscardOption, rivalName: String): String {
        val rivalOften = if (enough(rival) == 0) "with none" else "with only ${enough(rival)}"
        val total = if (isSure(option)) " of the ${all.size} starters" else ""
        return "${inWords(option, name).removeSuffix(".")}, and $rivalName $rivalOften$total."
    }
}
