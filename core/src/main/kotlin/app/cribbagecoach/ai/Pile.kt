package app.cribbagecoach.ai

import app.cribbagecoach.rules.COUNT_LIMIT
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.PegScorer
import app.cribbagecoach.rules.Rank

/** One more than the highest [Rank.order], so that ranks can index an array directly. */
internal const val ORDERS = 14

/** What a card adds to the count, by [Rank.order]. */
internal val ValueOf = IntArray(ORDERS) { minOf(it, 10) }

internal fun countByRank(cards: List<Card>): IntArray =
    IntArray(ORDERS).also { counts -> for (card in cards) counts[card.rank.order]++ }

/**
 * The cards laid since the count last restarted, each as a [Rank.order]. It scores the same as
 * [PegScorer], but fast enough to try thousands of ways a hand could go.
 */
internal class Pile {
    private val orders = IntArray(COUNT_LIMIT)
    private var size = 0
    var count = 0
        private set

    val isEmpty: Boolean get() = size == 0

    fun fits(order: Int): Boolean = count + ValueOf[order] <= COUNT_LIMIT

    fun lay(order: Int) {
        orders[size++] = order
        count += ValueOf[order]
    }

    fun takeBack() {
        count -= ValueOf[orders[--size]]
    }

    fun clear() {
        size = 0
        count = 0
    }

    /** What laying [order] next would peg, leaving out any point for a go or last card. */
    fun pointsFor(order: Int): Int {
        val newCount = count + ValueOf[order]
        val target = if (newCount == 15 || newCount == COUNT_LIMIT) 2 else 0
        if (size == 0) return target
        return target + if (orders[size - 1] == order) pairPoints(order) else runPoints(order)
    }

    private fun pairPoints(order: Int): Int {
        var alike = 1
        while (alike <= size && orders[size - alike] == order) alike++
        return alike * (alike - 1)
    }

    private fun runPoints(order: Int): Int {
        var longest = 0
        var seen = 1 shl order
        var low = order
        var high = order
        for (i in size - 1 downTo 0) {
            val next = orders[i]
            if (seen and (1 shl next) != 0) break
            seen = seen or (1 shl next)
            low = minOf(low, next)
            high = maxOf(high, next)
            // Too spread out for even the whole pile to be one run.
            if (high - low > size) break
            val length = size - i + 1
            if (length >= 3 && high - low == length - 1) longest = length
        }
        return longest
    }
}
