package app.cribbagecoach.ai

import app.cribbagecoach.rules.COUNT_LIMIT
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.PlayedCard
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Seat

/**
 * The unseen cards that the opponent could still have. When they have said go, or stopped short of 31
 * with cards left, none of those cards would have fitted.
 */
internal fun PlayerView.hiddenCards(): List<Card> {
    val stuck = if (opponentSaidGo) finished + listOf(sequence) else finished
    val mostRoom = stuck.maxOfOrNull { COUNT_LIMIT - countWhenStuck(it) } ?: 0
    return unseen.filter { it.rank.value > mostRoom }
}

/** The cards that [seat] has laid so far this hand. */
internal fun PlayerView.laidBy(seat: Seat): List<Card> =
    (finished.flatten() + sequence).filter { it.seat == seat }.map { it.card }

/** The count after the opponent's last card and the one laid on it, if any: they could not play again. */
private fun PlayerView.countWhenStuck(laid: List<PlayedCard>): Int =
    laid.take(laid.indexOfLast { it.seat != seat } + 2).sumOf { it.card.rank.value }
