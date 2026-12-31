package app.cribbagecoach.session

import app.cribbagecoach.rules.Card
import kotlin.time.Duration.Companion.milliseconds

// Choosing cards works the same at the table, in lessons and in practice.

/** The cards that are chosen for the crib after a tap on [card]. A third one takes the place of the first. */
fun List<Card>.afterTap(card: Card): List<Card> = if (card in this) this - card else takeLast(1) + card

/** What the button says once the player has chosen to lay [card] on [count]. */
fun layLabel(card: Card, count: Int): String = "Play $card to make ${count + card.rank.value}"

/**
 * How long a button does nothing when it takes the place of one that was just pressed. What the first tap brings up can
 * take a moment to work out. Without this pause, a second tap that comes just then would skip it unread.
 */
val SECOND_TAP = 400.milliseconds
