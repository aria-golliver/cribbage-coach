package app.cribbagecoach.ai

import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.rules.Rank
import app.cribbagecoach.rules.Suit
import java.util.concurrent.ConcurrentHashMap

/**
 * What four cards are worth with one starter or another. The totals are the same as those of
 * [HandScorer], but fast enough to count hundreds of thousands of hands.
 */
internal class HandTotals(cards: List<Card>, isCrib: Boolean = false) {
    private val byRank = RankTotals.of(cards)

    /** The points that depend on the starter's suit: a flush, and nobs. */
    private val bySuit = IntArray(Suit.entries.size)

    init {
        val suit = cards.first().suit
        if (cards.all { it.suit == suit }) {
            if (!isCrib) bySuit.fill(4)
            bySuit[suit.ordinal] = 5
        }
        for (card in cards) if (card.rank == Rank.JACK) bySuit[card.suit.ordinal]++
    }

    fun with(starter: Card): Int = byRank[starter.rank.order] + bySuit[starter.suit.ordinal]

    /** The sum of [with] over many starters, given how many there are of each rank and of each suit. */
    fun over(ranks: IntArray, suits: IntArray): Int {
        var total = 0
        for (order in 1 until ORDERS) total += byRank[order] * ranks[order]
        for (suit in suits.indices) total += bySuit[suit] * suits[suit]
        return total
    }
}

/** Fifteens, pairs and runs. Suits do not matter to them, so each set of four ranks is counted only once. */
private object RankTotals {
    private val known = ConcurrentHashMap<Int, IntArray>()

    /** The points in [cards] with each starter, by its [Rank.order]. */
    fun of(cards: List<Card>): IntArray = known.getOrPut(rankKey(cards)) {
        // Two suits in the hand and a third for the starter leave no room for a flush or nobs.
        val plain = cards.mapIndexed { i, card -> Card(card.rank, if (i == 0) Suit.CLUBS else Suit.DIAMONDS) }
        IntArray(ORDERS) { order ->
            if (order == 0) 0 else HandScorer.points(plain, Card(Rank.entries[order - 1], Suit.HEARTS))
        }
    }
}

/** A number that stands for the ranks of up to four cards, in whatever order they come. */
internal fun rankKey(cards: List<Card>): Int = cards.sumOf { PowersOfFive[it.rank.ordinal] }

/** No rank comes up more than four times, so in base five no two sets add up to the same number. */
private val PowersOfFive = generateSequence(1) { it * 5 }.take(Rank.entries.size).toList()
