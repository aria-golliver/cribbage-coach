package app.cribbagecoach.lessons

import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.PlayedCard
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.cardsOf

internal fun paragraphs(vararg paragraphs: String): String = paragraphs.joinToString("\n\n")

internal fun setOfCards(codes: String): Set<Card> = cardsOf(codes).toSet()

/** Cards laid by each player in turn, starting with [first]. */
internal fun laid(first: Seat, codes: String): List<PlayedCard> =
    cardsOf(codes).mapIndexed { i, card -> PlayedCard(if (i % 2 == 0) first else first.other, card) }
