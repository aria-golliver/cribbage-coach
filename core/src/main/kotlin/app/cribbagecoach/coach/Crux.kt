package app.cribbagecoach.coach

import app.cribbagecoach.ai.Odds
import app.cribbagecoach.ai.Stage
import kotlin.math.abs

/** Shares are said to the nearest 5 in 100, so a smaller difference than this has to be put in words. */
private const val STEP = 0.05

/** What can make one choice win more games than another in this hand. [deed] is what a choice does about it. */
internal enum class Crux(val isYours: Boolean, private val deed: String, private vararg val stages: Stage) {
    /** The computer may win before any hand is counted. */
    THEIR_PLAY(isYours = false, "lets the computer win in the play", Stage.PLAY),

    /** You count first, and may win by then. */
    YOUR_COUNT(isYours = true, "gets you there", Stage.PLAY, Stage.FIRST_COUNT),

    /** The computer counts first, so you may have to win in the play. */
    YOUR_PLAY(isYours = true, "gets you there", Stage.PLAY),

    /** The computer counts first, and may win by then. */
    THEIR_COUNT(isYours = false, "lets the computer win before you count", Stage.PLAY, Stage.FIRST_COUNT),
    ;

    /** How often it goes the way of the player it is about. */
    fun share(odds: Odds): Double = stages.sumOf { if (isYours) odds.won(it) else odds.lost(it) }

    /**
     * How much of what [choice] wins over [rival] comes from this. Stopping the computer counts only
     * as far as you go on to win, and getting home only as far as you would not have done later.
     */
    fun edge(choice: Odds, rival: Odds): Double {
        val (more, less) = if (isYours) choice to rival else rival to choice
        val otherwise = if (isYours) 1 - less.win else less.win
        return (share(more) - share(less)) * otherwise / (1 - share(less))
    }

    /** Whether the numbers would make too much of the difference. */
    fun isClose(choice: Odds, rival: Odds): Boolean = abs(share(choice) - share(rival)) < STEP

    /** "9♠ gets you there about 95 times in 100." */
    fun inWords(name: String, odds: Odds): String {
        val often = share(odds).inWords()
        return if (often.endsWith(TIMES)) "$name $deed $often." else "$name $often $deed."
    }

    /** "9♠ gets you there more often than 2♦.", for a correction, which goes on to say how much that matters. */
    fun preference(name: String, rivalName: String): String =
        "$name ${if (isYours) deed else "stops the computer"} more often than $rivalName."

    /** "9♠ gets you there about 95 times in 100, and 2♦ only about 65." */
    fun contrast(name: String, choice: Odds, rivalName: String, rival: Odds): String {
        val start = inWords(name, choice).removeSuffix(".")
        if (isClose(choice, rival)) {
            val difference = "a little ${if (isYours) "more" else "less"} often than $rivalName."
            return if (start.endsWith(TIMES)) "$start, $difference" else "$name $deed $difference"
        }
        val often = share(rival).inWords()
        val only = if (isYours && often != HARDLY_EVER) "only " else ""
        return "$start, and $rivalName $only${if (start.endsWith(TIMES)) often.removeSuffix(TIMES) else often}."
    }
}
