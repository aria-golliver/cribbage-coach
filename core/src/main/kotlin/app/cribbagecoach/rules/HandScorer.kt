package app.cribbagecoach.rules

enum class ShowKind { FIFTEEN, PAIR, RUN, FLUSH, NOBS }

/**
 * One line of a count. Three or four of a kind is a single [ShowKind.PAIR] item worth 6 or 12,
 * and every distinct run in a double run is its own item.
 */
data class ShowItem(val kind: ShowKind, val points: Int, val cards: List<Card>)

/** A hand's score, itemised in the order players count aloud: fifteens, pairs, runs, flush, nobs. */
data class HandScore(val items: List<ShowItem>) {
    val total: Int = items.sumOf { it.points }
}

/** Counts a hand or crib in the show. */
object HandScorer {

    /**
     * Scores the four cards in [hand] with the [starter]. A null starter gives the value the hand
     * already has before the cut. In the crib ([isCrib]) a flush needs the starter's suit too.
     */
    fun score(hand: List<Card>, starter: Card?, isCrib: Boolean = false): HandScore {
        val all = (hand + listOfNotNull(starter)).sortedWith(Card.ByRank)
        return HandScore(
            fifteens(all) + pairs(all) + runs(all) +
                listOfNotNull(flush(hand, starter, isCrib), nobs(hand, starter)),
        )
    }

    /** The same total as [score] without building the breakdown, for code that counts many hands. */
    fun points(hand: List<Card>, starter: Card?, isCrib: Boolean = false): Int {
        val size = hand.size + if (starter == null) 0 else 1
        fun cardAt(i: Int) = if (i < hand.size) hand[i] else starter!!

        var total = 0
        var points = 0
        var countsByRank = 0L // four bits per rank
        for (i in 0 until size) {
            total += cardAt(i).rank.value
            countsByRank += 1L shl (4 * cardAt(i).rank.order)
        }

        // Every subset of three or more cards is the whole hand or what is left without one or two.
        if (size > 2 && total == 15) points += 2
        for (i in 0 until size) {
            val a = cardAt(i).rank
            if (size > 3 && total - a.value == 15) points += 2
            for (j in i + 1 until size) {
                val b = cardAt(j).rank
                if (a.value + b.value == 15) points += 2
                if (size > 4 && total - a.value - b.value == 15) points += 2
                if (a == b) points += 2
            }
        }

        var length = 0
        var ways = 1
        for (order in 1..14) {
            val n = (countsByRank shr (4 * order) and 0xF).toInt()
            if (n > 0) {
                length++
                ways *= n
            } else {
                if (length >= 3) points += length * ways
                length = 0
                ways = 1
            }
        }

        return points + (flush(hand, starter, isCrib)?.points ?: 0) + (nobs(hand, starter)?.points ?: 0)
    }

    private fun fifteens(cards: List<Card>): List<ShowItem> =
        (1 until (1 shl cards.size))
            .map { mask -> cards.filterIndexed { i, _ -> mask and (1 shl i) != 0 } }
            .filter { subset -> subset.sumOf { it.rank.value } == 15 }
            .sortedBy { it.size }
            .map { ShowItem(ShowKind.FIFTEEN, 2, it) }

    private fun pairs(cards: List<Card>): List<ShowItem> =
        cards.groupBy { it.rank }.values
            .filter { it.size >= 2 }
            .map { ShowItem(ShowKind.PAIR, it.size * (it.size - 1), it) }

    private fun runs(cards: List<Card>): List<ShowItem> {
        val byOrder = cards.groupBy { it.rank.order }
        // Five cards cannot hold two separate runs of three, so the longest stretch is the only one.
        val stretch = byOrder.keys
            .filter { it - 1 !in byOrder }
            .map { start -> generateSequence(start) { it + 1 }.takeWhile { it in byOrder }.toList() }
            .maxByOrNull { it.size }
            .orEmpty()
        if (stretch.size < 3) return emptyList()
        return stretch
            .fold(listOf(emptyList<Card>())) { partial, order ->
                partial.flatMap { run -> byOrder.getValue(order).map { run + it } }
            }
            .map { ShowItem(ShowKind.RUN, it.size, it) }
    }

    private fun flush(hand: List<Card>, starter: Card?, isCrib: Boolean): ShowItem? {
        if (hand.size < 4) return null
        val suit = hand[0].suit
        for (i in 1 until hand.size) if (hand[i].suit != suit) return null
        return when {
            starter?.suit == suit -> ShowItem(ShowKind.FLUSH, 5, hand + starter)
            isCrib -> null
            else -> ShowItem(ShowKind.FLUSH, 4, hand)
        }
    }

    private fun nobs(hand: List<Card>, starter: Card?): ShowItem? {
        if (starter == null) return null
        for (card in hand) {
            if (card.rank == Rank.JACK && card.suit == starter.suit) {
                return ShowItem(ShowKind.NOBS, 1, listOf(card))
            }
        }
        return null
    }
}
