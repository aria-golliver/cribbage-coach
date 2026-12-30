package app.cribbagecoach.ai

import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.rules.Rank
import java.util.stream.IntStream
import kotlin.random.Random

/** Crib averages by the [Rank.order] of the two cards. Only `[higher][lower]` is filled in. */
typealias CribTable = Array<DoubleArray>

/** One table for a pair thrown to your own crib and one for a pair thrown to the other player's. */
data class CribTables(val own: CribTable, val theirs: CribTable) {
    fun of(a: Rank, b: Rank, ownCrib: Boolean): Double =
        (if (ownCrib) own else theirs)[maxOf(a, b).order][minOf(a, b).order]

    companion object {
        /** The tables as they stand in [CribAverages]. */
        fun embedded(): CribTables {
            fun table(ownCrib: Boolean) = emptyTable().also { table ->
                for ((a, b) in RankPairs) table[a.order][b.order] = CribAverages.of(a, b, ownCrib)
            }
            return CribTables(table(ownCrib = true), table(ownCrib = false))
        }
    }
}

/** All 91 pairs of ranks, the higher one first. */
val RankPairs: List<Pair<Rank, Rank>> =
    Rank.entries.flatMap { a -> Rank.entries.filter { it <= a }.map { b -> a to b } }

private fun emptyTable(): CribTable = Array(14) { DoubleArray(14) }

/** Estimates crib averages by dealing the other player random hands and letting them discard. */
object CribSimulation {
    private const val CHUNK = 1_000

    /**
     * Deals [deals] six-card hands and throws the best two cards from each, judged with [policy].
     * Each deal is then tried with all 91 pairs. A deal that holds some of a pair's cards leaves
     * fewer ways to be thrown that pair, so it counts for less in that pair's average.
     */
    fun run(policy: CribTables, deals: Int, seed: Int): CribTables {
        val total = IntStream.range(0, deals / CHUNK).parallel()
            .mapToObj { chunk -> Totals().apply { addDeals(policy, CHUNK, Random(seed + chunk)) } }
            .reduce { a, b -> a + b }
            .get()
        return CribTables(total.own.averages(), total.theirs.averages())
    }

    private class Sums(val points: CribTable = emptyTable(), val weights: CribTable = emptyTable()) {
        fun add(a: Rank, b: Rank, points: Int, weight: Int) {
            this.points[a.order][b.order] += points.toDouble() * weight
            weights[a.order][b.order] += weight.toDouble()
        }

        operator fun plus(other: Sums) = Sums(points + other.points, weights + other.weights)

        fun averages(): CribTable = emptyTable().also { table ->
            for ((a, b) in RankPairs) table[a.order][b.order] = points[a.order][b.order] / weights[a.order][b.order]
        }

        private operator fun CribTable.plus(other: CribTable): CribTable =
            Array(size) { i -> DoubleArray(size) { j -> this[i][j] + other[i][j] } }
    }

    private class Totals(val own: Sums = Sums(), val theirs: Sums = Sums()) {
        operator fun plus(other: Totals) = Totals(own + other.own, theirs + other.theirs)

        fun addDeals(policy: CribTables, deals: Int, random: Random) = repeat(deals) {
            val shuffled = FullDeck.shuffled(random)
            val hand = shuffled.take(6)
            val rest = shuffled.drop(6)
            val options = DiscardAnalyzer.analyze(hand, isDealer = true)
            fun thrown(isDealer: Boolean): List<Card> = options.maxBy { option ->
                val crib = policy.of(option.toss[0].rank, option.toss[1].rank, ownCrib = isDealer)
                if (isDealer) option.averageHand + crib else option.averageHand - crib
            }.toss
            // The pair in your own crib joins two cards from the non-dealer, and the other way round.
            addPairs(own, rest, thrown(isDealer = false))
            addPairs(theirs, rest, thrown(isDealer = true))
        }

        private fun addPairs(sums: Sums, rest: List<Card>, thrown: List<Card>) {
            // The starter comes first. Finding the pair first would take the earliest cards of its
            // ranks out of the shuffle, and hardly any starters would then match the pair.
            val starter = rest.first()
            val left = rest.drop(1).groupBy { it.rank }
            for ((a, b) in RankPairs) {
                val first = left[a]?.first() ?: continue
                val second = left[b]?.firstOrNull { it != first } ?: continue
                val ways = left.getValue(a).size * (left.getValue(b).size - if (a == b) 1 else 0)
                sums.add(a, b, HandScorer.points(listOf(first, second) + thrown, starter, isCrib = true), ways)
            }
        }
    }
}
