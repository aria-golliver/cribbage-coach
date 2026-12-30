package app.cribbagecoach.rules

import kotlinx.serialization.Serializable

/** First to this many points wins, even in the middle of a hand. */
const val GAME_POINTS = 121

/** Losing with fewer points than this is a skunk. */
const val SKUNK_LINE = 91

/** Losing with fewer points than this is a double skunk. */
const val DOUBLE_SKUNK_LINE = 61

/** The count in the play can never go past this. */
const val COUNT_LIMIT = 31

@Serializable
enum class Seat {
    YOU, COMPUTER;

    val other: Seat get() = if (this == YOU) COMPUTER else YOU
}

@Serializable
data class PerSeat<T>(val you: T, val computer: T) {
    operator fun get(seat: Seat): T = if (seat == Seat.YOU) you else computer
    fun with(seat: Seat, value: T): PerSeat<T> =
        if (seat == Seat.YOU) copy(you = value) else copy(computer = value)
}

@Serializable
enum class Phase {
    /** Each player cuts a card and the lower one deals first. */
    CUT_FOR_DEAL,

    /** Both players hold six cards and owe two of them to the crib. */
    DISCARD,

    /** The crib is full and the starter is still to be cut. */
    CUT_STARTER,

    /** Cards are laid in turn, counting towards 31. */
    PLAY,

    /** Hands are counted: non-dealer, dealer, then the crib. */
    SHOW,

    GAME_OVER,
}

enum class Skunk { NONE, SKUNK, DOUBLE_SKUNK }

@Serializable
data class PlayedCard(val seat: Seat, val card: Card)

@Serializable
data class PlayState(
    val turn: Seat,
    /** Cards laid since the count last restarted, oldest first. */
    val sequence: List<PlayedCard> = emptyList(),
    /** Completed sequences from earlier in the same hand. */
    val finished: List<List<PlayedCard>> = emptyList(),
    /** Who has said "go" during [sequence], if anyone. */
    val saidGo: Seat? = null,
) {
    val count: Int get() = sequence.sumOf { it.card.rank.value }
    val played: List<PlayedCard> get() = finished.flatten() + sequence
}

/** The three counts of the show, in the order they are always taken. */
enum class ShowTurn { NON_DEALER_HAND, DEALER_HAND, CRIB }

/** A hand laid out for counting in the show. */
data class ShownHand(val turn: ShowTurn, val owner: Seat, val cards: List<Card>, val score: HandScore) {
    val isCrib: Boolean get() = turn == ShowTurn.CRIB
}

/** A whole game between two players, as it stands. Change it with [GameEngine.apply]. */
@Serializable
data class GameState(
    val phase: Phase,
    /** Who deals this hand and owns its crib. Not settled until the cut for deal is. */
    val dealer: Seat,
    val scores: PerSeat<Int> = PerSeat(0, 0),
    /** Where each player's trailing peg stands: their score before they last pegged. */
    val backPegs: PerSeat<Int> = PerSeat(0, 0),
    val dealCut: PerSeat<Card>? = null,
    /** Six cards each until that player discards, then the four they kept, played or not. */
    val hands: PerSeat<List<Card>> = PerSeat(emptyList(), emptyList()),
    val tossed: PerSeat<List<Card>> = PerSeat(emptyList(), emptyList()),
    /** Cards that were not dealt. The starter comes off the top. */
    val deck: List<Card> = emptyList(),
    val starter: Card? = null,
    val play: PlayState? = null,
    /** How many of the three counts in [ShowTurn] have been taken. */
    val counted: Int = 0,
    val winner: Seat? = null,
) {
    val nonDealer: Seat get() = dealer.other

    val crib: List<Card> get() = tossed.you + tossed.computer

    /** True once both players have cut and the cards differ, so there is a first dealer. */
    val dealSettled: Boolean get() = dealCut != null && dealCut.you.rank != dealCut.computer.rank

    fun hasTossed(seat: Seat): Boolean = tossed[seat].isNotEmpty()

    /** The cards [seat] has not played yet. */
    fun inHand(seat: Seat): List<Card> {
        val played = play?.played.orEmpty().mapTo(mutableSetOf()) { it.card }
        return hands[seat].filter { it !in played }
    }

    /** The cards [seat] could lay without taking the count past 31. */
    fun playable(seat: Seat): List<Card> {
        val room = COUNT_LIMIT - (play?.count ?: 0)
        return inHand(seat).filter { it.rank.value <= room }
    }

    /** True when it is [seat]'s turn and nothing they hold fits under 31. */
    fun mustSayGo(seat: Seat): Boolean =
        phase == Phase.PLAY && play?.turn == seat && playable(seat).isEmpty()

    /** The next count in the show, or null when all three have been taken. */
    val nextCount: ShowTurn?
        get() = if (phase == Phase.SHOW) ShowTurn.entries.getOrNull(counted) else null

    /** The count most recently taken in this hand's show, or null if there has not been one. */
    val lastCounted: ShownHand?
        get() = ShowTurn.entries.getOrNull(counted - 1)?.let(::shownHand)

    fun shownHand(turn: ShowTurn): ShownHand {
        val owner = if (turn == ShowTurn.NON_DEALER_HAND) nonDealer else dealer
        val cards = if (turn == ShowTurn.CRIB) crib else hands[owner]
        return ShownHand(turn, owner, cards, HandScorer.score(cards, starter, turn == ShowTurn.CRIB))
    }

    /** How badly the loser lost. [Skunk.NONE] while the game is still going. */
    val skunk: Skunk
        get() {
            val losing = scores[(winner ?: return Skunk.NONE).other]
            return when {
                losing < DOUBLE_SKUNK_LINE -> Skunk.DOUBLE_SKUNK
                losing < SKUNK_LINE -> Skunk.SKUNK
                else -> Skunk.NONE
            }
        }
}
