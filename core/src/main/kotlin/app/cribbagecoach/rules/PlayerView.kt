package app.cribbagecoach.rules

import kotlinx.serialization.Serializable

/**
 * What one player can see. The computer and the coach work from this alone, so neither can peek at
 * the other hand, the crib or the deck.
 */
@Serializable
data class PlayerView(
    val seat: Seat,
    val isDealer: Boolean,
    val score: Int,
    val opponentScore: Int,
    /** Cards still in hand: six before discarding, then whatever has not been played. */
    val hand: List<Card>,
    /** What this player threw to the crib. */
    val tossed: List<Card>,
    val starter: Card?,
    /** Cards laid since the count last restarted, oldest first. */
    val sequence: List<PlayedCard>,
    /** Completed sequences from earlier in the same hand. */
    val finished: List<List<PlayedCard>>,
    /** How many cards the opponent has left to play. */
    val opponentCards: Int,
    val opponentSaidGo: Boolean,
) {
    /** Whether two cards are to be tossed. Otherwise the starter has been cut, and one is to be played. */
    val isToss: Boolean get() = starter == null

    val count: Int get() = sequence.sumOf { it.card.rank.value }

    val playable: List<Card> get() = hand.filter { count + it.rank.value <= COUNT_LIMIT }

    /** Cards that could be in the opponent's hand, their half of the crib, or the deck. */
    val unseen: List<Card>
        get() {
            val seen = (finished.flatten() + sequence).mapTo(mutableSetOf()) { it.card }
            seen += hand
            seen += tossed
            starter?.let { seen += it }
            return FullDeck.filter { it !in seen }
        }
}

fun GameState.viewFor(seat: Seat) = PlayerView(
    seat = seat,
    isDealer = dealer == seat,
    score = scores[seat],
    opponentScore = scores[seat.other],
    hand = inHand(seat),
    tossed = tossed[seat],
    starter = starter,
    sequence = play?.sequence.orEmpty(),
    finished = play?.finished.orEmpty(),
    opponentCards = inHand(seat.other).size,
    opponentSaidGo = play?.saidGo == seat.other,
)
