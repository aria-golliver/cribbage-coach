package app.cribbagecoach.coach

import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.PlayerView
import kotlinx.serialization.Serializable

/** A suggestion before a move. [cards] are the ones to throw or play. */
data class Advice(val title: String, val text: String, val cards: Set<Card>)

enum class Verdict {
    /** The best choice, or too close to it to matter. */
    BEST,

    /** Costs a little on average. */
    FINE,

    /** Something else was clearly better. */
    COSTLY,
}

/** Average points given up that still count as [Verdict.BEST]. */
internal const val TOO_CLOSE_TO_MATTER = 0.4

/** Judges what a move gives up, against the most that still counts as [Verdict.BEST] and [Verdict.FINE]. */
internal fun verdictOn(cost: Double, best: Double, fine: Double): Verdict = when {
    cost <= best -> Verdict.BEST
    cost <= fine -> Verdict.FINE
    else -> Verdict.COSTLY
}

/** A comment after a move. */
@Serializable
data class Feedback(
    val verdict: Verdict,
    val title: String,
    val text: String,
    /** The cards to have thrown or played, empty for [Verdict.BEST]. */
    val better: Set<Card>,
    /** Roughly how many games this move gives up, as a share of all games: 0.1 is ten in a hundred. */
    val cost: Double = 0.0,
)

/** What the coach makes of one choice, before it is made and after. */
interface Study {
    fun hint(): Advice

    /** [cards] are the two that were tossed, or the one that was played. */
    fun feedback(cards: List<Card>): Feedback

    /** What every toss comes to on average, best first. Empty if that is not what the coach goes by. */
    val averages: List<TossAverage> get() = emptyList()
}

/** What the hand and the crib average with [toss], as a [sum] in words. */
data class TossAverage(val toss: List<Card>, val sum: String)

/** Turns the analysis of a decision into a short explanation for someone learning the game. */
object Coach {
    /**
     * Thinks through the choice that [view] faces: which two of six cards to toss, or which card to play.
     * This is the slow part, so keep the result for both the hint and the comment.
     */
    fun study(view: PlayerView): Study = if (view.starter == null) DiscardCoach(view) else PlayCoach(view)

    fun discardHint(view: PlayerView): Advice = DiscardCoach(view).hint()

    /** [view] is from before the discard, with all six cards in hand. */
    fun discardFeedback(view: PlayerView, tossed: List<Card>): Feedback = DiscardCoach(view).feedback(tossed)

    fun playHint(view: PlayerView): Advice = PlayCoach(view).hint()

    /** [view] is from before the card was played. */
    fun playFeedback(view: PlayerView, played: Card): Feedback = PlayCoach(view).feedback(listOf(played))
}
