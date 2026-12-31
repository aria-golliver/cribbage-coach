package app.cribbagecoach.coach

import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.PlayerView
import kotlinx.serialization.Serializable

/** A choice the player made in a game, kept so that they can look at it again. */
@Serializable
data class Choice(
    /** What the player could see before the move. */
    val view: PlayerView,
    /** The two cards tossed, or the one card played. */
    val cards: List<Card>,
    /** What the coach makes of it, whether or not it was shown at the time. */
    val feedback: Feedback,
    /** Which hand of the game this was in, counting from 1. */
    val hand: Int,
    /** The player had been told what to choose: they asked for a hint, or had just taken a move back. */
    val hinted: Boolean = false,
    /** The player took this move back and made another. */
    val takenBack: Boolean = false,
)

/** The costly ones that the player let stand, costliest first. */
fun List<Choice>.costliest(): List<Choice> =
    filter { !it.takenBack && it.feedback.verdict == Verdict.COSTLY }.sortedByDescending { it.feedback.cost }
