package app.cribbagecoach.rules

/**
 * Keeps score and turns for a whole game straight from the rules of cribbage, so that every step
 * [GameEngine] takes can be compared with it. It knows nothing about how the engine works: the
 * cards are handed to it, and it says who acts next, what is legal and what everyone has scored.
 */
internal class ReferenceGame(dealer: Seat, start: PerSeat<Int>) {

    /** One move of the pegs, with the points broken down by what earned them. */
    data class Peg(val seat: Seat, val points: Map<PegKind, Int>)

    var dealer = dealer
        private set
    var phase = Phase.DISCARD
        private set
    var winner: Seat? = null
        private set
    val scores = mutableMapOf(Seat.YOU to start.you, Seat.COMPUTER to start.computer)
    val backPegs = mutableMapOf(Seat.YOU to 0, Seat.COMPUTER to 0)

    /** Each player's cards for the show: six until they discard, then four. */
    val kept = mutableMapOf<Seat, List<Card>>()
    val tossed = mutableMapOf<Seat, List<Card>>()
    var starter: Card? = null
        private set

    /** Every sequence of the play so far, the current one last. */
    val sequences = mutableListOf<MutableList<PlayedCard>>()
    val inHand = mutableMapOf<Seat, MutableList<Card>>()
    var turn: Seat? = null
        private set
    var saidGo: Seat? = null
        private set
    var counted = 0
        private set

    val nonDealer get() = dealer.other
    val count: Int get() = sequences.last().sumOf { it.card.rank.value }

    /** Losing with 60 or fewer is a double skunk, and with 61 to 90 a skunk. */
    val skunk: Skunk
        get() = when (scores.getValue((winner ?: return Skunk.NONE).other)) {
            in 0..60 -> Skunk.DOUBLE_SKUNK
            in 61..90 -> Skunk.SKUNK
            else -> Skunk.NONE
        }

    fun deal(hands: Map<Seat, List<Card>>) {
        if (phase == Phase.SHOW) dealer = dealer.other
        kept.putAll(hands)
        tossed.clear()
        starter = null
        sequences.clear()
        inHand.clear()
        saidGo = null
        counted = 0
        phase = Phase.DISCARD
    }

    fun discard(seat: Seat, cards: List<Card>) {
        kept[seat] = kept.getValue(seat) - cards.toSet()
        tossed[seat] = cards
        if (tossed.size == 2) phase = Phase.CUT_STARTER
    }

    fun cutStarter(card: Card): List<Peg> {
        starter = card
        kept.forEach { (seat, cards) -> inHand[seat] = cards.toMutableList() }
        sequences += mutableListOf<PlayedCard>()
        turn = nonDealer
        phase = Phase.PLAY
        return if (card.rank == Rank.JACK) listOf(peg(dealer, mapOf(PegKind.HEELS to 2))) else emptyList()
    }

    fun canPlay(seat: Seat): List<Card> = inHand.getValue(seat).filter { count + it.rank.value <= 31 }

    /** Lays a card and returns what it pegs: its own points first, then any point for being last. */
    fun play(seat: Seat, card: Card): List<Peg> {
        inHand.getValue(seat) -= card
        sequences.last() += PlayedCard(seat, card)

        val pegs = mutableListOf<Peg>()
        val points = ReferenceScoring.pegging(sequences.last().map { it.card })
        if (points.isNotEmpty()) pegs += peg(seat, points)
        if (winner != null) return pegs

        val opponentIsDone = saidGo == seat.other || inHand.getValue(seat.other).isEmpty()
        when {
            count == 31 -> closeSequence()
            opponentIsDone && canPlay(seat).isEmpty() -> pegs += lastCardOfSequence()
            !opponentIsDone -> turn = seat.other
        }
        return pegs
    }

    /** Says go and returns the point it gives away, unless the opponent can play on. */
    fun sayGo(seat: Seat): List<Peg> {
        saidGo = seat
        turn = seat.other
        return if (canPlay(seat.other).isEmpty()) listOf(lastCardOfSequence()) else emptyList()
    }

    fun shownCards(): List<Card> = when (counted) {
        0 -> kept.getValue(nonDealer)
        1 -> kept.getValue(dealer)
        else -> tossed.values.flatten()
    }

    /** Takes the next count, non-dealer first and crib last, and returns what it was worth. */
    fun countNext(): Int {
        val points = ReferenceScoring.show(shownCards(), starter, isCrib = counted == 2).sumOf { it.points }
        val seat = if (counted == 0) nonDealer else dealer
        counted++
        if (points > 0) score(seat, points)
        return points
    }

    private fun lastCardOfSequence(): Peg {
        val kind = if (inHand.values.all { it.isEmpty() }) PegKind.LAST_CARD else PegKind.GO
        val peg = peg(sequences.last().last().seat, mapOf(kind to 1))
        if (winner == null) closeSequence()
        return peg
    }

    /** Whoever did not lay the last card leads next, unless they have no cards left. */
    private fun closeSequence() {
        val last = sequences.last().last().seat
        val lead = listOf(last.other, last).firstOrNull { inHand.getValue(it).isNotEmpty() }
        if (lead == null) {
            phase = Phase.SHOW
        } else {
            turn = lead
            saidGo = null
            sequences += mutableListOf<PlayedCard>()
        }
    }

    private fun peg(seat: Seat, points: Map<PegKind, Int>): Peg {
        score(seat, points.values.sum())
        return Peg(seat, points)
    }

    private fun score(seat: Seat, points: Int) {
        val before = scores.getValue(seat)
        backPegs[seat] = before
        scores[seat] = minOf(before + points, 121)
        if (before + points >= 121) {
            winner = seat
            phase = Phase.GAME_OVER
        }
    }
}
