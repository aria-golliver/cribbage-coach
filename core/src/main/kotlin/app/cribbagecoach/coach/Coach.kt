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

/** Turns the analysis of a decision into a short explanation for someone learning the game. */
object Coach {
    fun discardHint(view: PlayerView): Advice = DiscardCoach(view).hint()

    /** [view] is from before the discard, with all six cards in hand. */
    fun discardFeedback(view: PlayerView, tossed: List<Card>): Feedback = DiscardCoach(view).feedback(tossed)

    fun playHint(view: PlayerView): Advice = PlayCoach(view).hint()

    /** [view] is from before the card was played. */
    fun playFeedback(view: PlayerView, played: Card): Feedback = PlayCoach(view).feedback(played)
}
