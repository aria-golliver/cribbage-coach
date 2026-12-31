package app.cribbagecoach.session

import app.cribbagecoach.coach.Advice
import app.cribbagecoach.coach.Feedback
import app.cribbagecoach.coach.Study
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.PlayerView
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.withContext

/** A choice the player is facing, and what the coach has said about it so far. */
internal class OpenChoice(
    val view: PlayerView,
    private val scope: CoroutineScope,
    private val thinking: CoroutineContext,
    think: suspend (PlayerView) -> Study,
) {
    /** The coach thinks while the player does, so that it is usually done by the time it has to say something. */
    private val study: Deferred<Study> = scope.workOut(thinking) { think(view) }

    var hint: Advice? = null
        private set

    /** The comment on a costly move from here, which the player took back or still can. */
    var correction: Feedback? = null
        private set

    /** The cards the coach has told the player to choose, if it has. */
    val advice: Set<Card>? get() = correction?.better ?: hint?.cards

    suspend fun askForHint() {
        hint = withContext(thinking) { study.await().hint() }
    }

    /** From now on [comment] takes the place of any hint, because it says what would have been better. */
    fun correct(comment: Feedback) {
        correction = comment
        hint = null
    }

    fun choose(cards: List<Card>) =
        MadeChoice(view, cards, advice, scope.workOut(thinking) { study.await().feedback(cards) })
}

/** A choice the player has made, while the coach may still be working out what to make of it. */
internal class MadeChoice(
    val view: PlayerView,
    val cards: List<Card>,
    private val advice: Set<Card>?,
    val feedback: Deferred<Feedback>,
) {
    val isHinted: Boolean get() = advice != null
    val followsAdvice: Boolean get() = cards.toSet() == advice

    /** False when there was nothing to choose, because all the cards that could be played were of one rank. */
    val isReal: Boolean get() = view.isToss || view.playable.distinctBy { it.rank }.size > 1

    /** True when the player had only this card left, or only others of the same rank. */
    val hadNothingElse: Boolean get() = view.hand.distinctBy { it.rank }.size == 1
}
