package app.cribbagecoach.ai

import app.cribbagecoach.rules.COUNT_LIMIT
import app.cribbagecoach.rules.GAME_POINTS
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Rank

/**
 * Finishes the hand in [view] as often as asked, each time with other cards for the opponent. With
 * [mindsGo], players are wary of replies that would leave them with no card that fits. [PlayAnalyzer]
 * does without that, or else the computer would play differently.
 */
internal class Playout(private val view: PlayerView, private val mindsGo: Boolean = false) {
    private val pile = Pile()
    private val me = Side()
    private val opponent = Side()

    /** Whoever laid the last card. Before the lead that is the dealer, because the other player starts. */
    private val laidLast = view.run {
        val last = (finished.flatten() + sequence).lastOrNull()?.seat ?: if (isDealer) seat else seat.other
        if (last == seat) me else opponent
    }

    private val myHand = countByRank(view.hand)
    private val unseenByMe = countByRank(view.unseen)

    /** Every card that is not face up on the table. */
    private val faceDown = countByRank(view.unseen + view.hand + view.tossed)

    /** What the opponent's answer to the first card pegged, or 0 if they could not answer. */
    var replyPoints = 0
        private set

    /** What each side has pegged. The hand stops as soon as one of them has won, so they never both have. */
    val myPoints: Int get() = me.points
    val opponentPoints: Int get() = opponent.points

    /**
     * My points less the opponent's. Mine stop counting once I have won. Theirs do not, so a card
     * that lets them win still looks as costly as it is.
     */
    val net: Int get() = minOf(me.points, GAME_POINTS - view.score) - opponent.points

    private val gameOver: Boolean
        get() = view.score + me.points >= GAME_POINTS || view.opponentScore + opponent.points >= GAME_POINTS

    /** Lays [first] for me, then lets both sides play until the hand or the game is over. */
    fun run(opponentHand: IntArray, first: Int) {
        reset(opponentHand)
        lay(first, me, opponent)
        playOn(last = me)
    }

    /** Lets both sides play on from the table as it is, until the hand or the game is over. */
    fun run(opponentHand: IntArray) {
        reset(opponentHand)
        playOn(laidLast)
    }

    /** The card that the opponent would lay next if they had [opponentHand]. */
    fun answer(opponentHand: IntArray): Int {
        reset(opponentHand)
        return choose(opponent, me, alone = view.sequence.lastOrNull()?.seat == view.seat.other)
    }

    /** Finishes the hand after a card from [last]. */
    private fun playOn(last: Side) {
        var before = last
        var mover = nextToPlay(before, otherThan(before))
        var isReply = mover === opponent && !pile.isEmpty
        while (mover != null && !gameOver) {
            val other = otherThan(mover)
            lay(choose(mover, other, alone = mover === before && !pile.isEmpty), mover, other)
            if (isReply) replyPoints = opponent.points
            isReply = false
            before = mover
            mover = nextToPlay(mover, other)
        }
    }

    private fun otherThan(side: Side): Side = if (side === me) opponent else me

    private fun reset(opponentHand: IntArray) {
        pile.clear()
        for (played in view.sequence) pile.lay(played.card.rank.order)
        replyPoints = 0
        me.reset(myHand) { unseenByMe[it] }
        opponent.reset(opponentHand) { faceDown[it] - opponentHand[it] }
    }

    private fun lay(order: Int, mover: Side, other: Side) {
        mover.points += pile.pointsFor(order)
        pile.lay(order)
        mover.hand[order]--
        mover.cards--
        other.unseen[order]--
        other.unseenTotal--
    }

    /** Who lays the next card, or null at the end of the hand. Pays for a go and for last card. */
    private fun nextToPlay(last: Side, other: Side): Side? {
        if (other.canPlay(pile)) return other
        if (last.canPlay(pile)) return last
        if (pile.count < COUNT_LIMIT) last.points++
        pile.clear()
        return if (other.cards > 0) other else last.takeIf { it.cards > 0 }
    }

    /**
     * A sensible card for [mover], going by their own hand and the cards on the table. They play
     * [alone] when the other player has said "go".
     */
    private fun choose(mover: Side, other: Side, alone: Boolean): Int {
        var best = 0
        var bestRating = Double.NaN
        for (order in 1 until ORDERS) {
            if (mover.hand[order] == 0) continue
            if (!pile.fits(order)) break
            // Often only one card fits, and then there is no need to rate it.
            if (best == 0) {
                best = order
                continue
            }
            if (bestRating.isNaN()) bestRating = rate(best, mover, other, alone)
            val rating = rate(order, mover, other, alone)
            if (rating > bestRating) {
                best = order
                bestRating = rating
            }
        }
        return best
    }

    private fun rate(order: Int, mover: Side, other: Side, alone: Boolean): Double {
        val gain = pile.pointsFor(order) + HOLD_LOW * ValueOf[order]
        return if (alone || other.cards == 0) gain else gain + prospects(order, mover, other)
    }

    /** What laying [order] is worth beyond its own points: the chance of a go, less the likely reply. */
    private fun prospects(order: Int, mover: Side, other: Side): Double {
        pile.lay(order)
        mover.hand[order]--
        // From this count on none of the mover's other cards fits, which is a point for the other player.
        val stuckFrom = if (mindsGo && mover.cards > 1) COUNT_LIMIT + 1 - ValueOf[mover.lowest()] else COUNT_LIMIT
        var risk = 0.0
        var answers = 0
        for (reply in 1 until ORDERS) {
            if (!pile.fits(reply)) break
            val unseen = mover.unseen[reply]
            if (unseen == 0) continue
            answers += unseen
            val go = if (pile.count + ValueOf[reply] in stuckFrom until COUNT_LIMIT) 1 else 0
            val points = pile.pointsFor(reply) + go
            if (points == 0) continue
            val caution = if (reply == order && points >= PAIR_ROYAL) PAIR_CAUTION else 1.0
            risk += unseen * caution * (points - ANSWER_SHARE * bestAnswer(mover, reply))
        }
        mover.hand[order]++
        pile.takeBack()

        val stuck = 1 - answers.toDouble() / mover.unseenTotal
        var goChance = 1.0
        repeat(other.cards) { goChance *= stuck }
        return goChance - risk * other.cards / mover.unseenTotal
    }

    /** The most [mover] could peg straight after [reply]. */
    private fun bestAnswer(mover: Side, reply: Int): Int {
        pile.lay(reply)
        var most = 0
        for (order in 1 until ORDERS) {
            if (mover.hand[order] == 0) continue
            if (!pile.fits(order)) break
            most = maxOf(most, pile.pointsFor(order))
        }
        pile.takeBack()
        return most
    }

    private companion object {
        /** A nudge towards the higher of two equal cards, which keeps low ones back for a go. */
        const val HOLD_LOW = 0.02

        /** How much of the best answer to set against a reply, since there may be no chance to give it. */
        const val ANSWER_SHARE = 0.5

        const val PAIR_ROYAL = 6

        /** Players like to lead from a pair, so a card they led is likelier than most to have a twin. */
        const val PAIR_CAUTION = 2.0
    }
}

/** One player in a [Playout]. Both arrays count cards by [Rank.order]. */
private class Side {
    val hand = IntArray(ORDERS)
    var cards = 0

    /** Every card that could be in the other hand, as far as this player can tell. */
    val unseen = IntArray(ORDERS)
    var unseenTotal = 0
    var points = 0

    inline fun reset(newHand: IntArray, newUnseen: (order: Int) -> Int) {
        cards = 0
        unseenTotal = 0
        points = 0
        for (order in 1 until ORDERS) {
            hand[order] = newHand[order]
            cards += hand[order]
            unseen[order] = newUnseen(order)
            unseenTotal += unseen[order]
        }
    }

    fun canPlay(pile: Pile): Boolean = cards > 0 && pile.fits(lowest())

    /** The lowest rank in hand. There has to be a card left. */
    fun lowest(): Int {
        var order = 1
        while (hand[order] == 0) order++
        return order
    }
}
