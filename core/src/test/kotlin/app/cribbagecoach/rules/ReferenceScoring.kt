package app.cribbagecoach.rules

/**
 * Scoring worked out the slow, literal way from the rules of cribbage. It exists only to check the
 * real scorers, so it favours being obviously right over being quick.
 */
internal object ReferenceScoring {

    /** One scoring combination. Pairs are counted two cards at a time, as the rules define them. */
    data class Combination(val kind: ShowKind, val points: Int, val cards: Set<Card>)

    fun show(hand: List<Card>, starter: Card?, isCrib: Boolean): List<Combination> {
        val groups = subsetsOf(hand + listOfNotNull(starter))
        val fifteens = groups.filter { group -> group.sumOf { it.rank.value } == 15 }
        val pairs = groups.filter { group -> group.size == 2 && group.distinctBy { it.rank }.size == 1 }
        val runs = groups.filter(::isRun)
        val longestRun = runs.maxOfOrNull { it.size }
        return fifteens.map { Combination(ShowKind.FIFTEEN, 2, it) } +
            pairs.map { Combination(ShowKind.PAIR, 2, it) } +
            runs.filter { it.size == longestRun }.map { Combination(ShowKind.RUN, it.size, it) } +
            flush(hand, starter, isCrib) +
            hand.filter { it.rank == Rank.JACK && it.suit == starter?.suit }
                .map { Combination(ShowKind.NOBS, 1, setOf(it)) }
    }

    /** Points for the card just laid, which is the last one in [sequence]. */
    fun pegging(sequence: List<Card>): Map<PegKind, Int> {
        val points = mutableMapOf<PegKind, Int>()
        when (sequence.sumOf { it.rank.value }) {
            15 -> points[PegKind.FIFTEEN] = 2
            31 -> points[PegKind.THIRTY_ONE] = 2
        }
        val endings = (sequence.size downTo 2).map { sequence.takeLast(it) }
        when (endings.firstOrNull { ending -> ending.all { it.rank == sequence.last().rank } }?.size) {
            2 -> points[PegKind.PAIR] = 2
            3 -> points[PegKind.PAIR_ROYAL] = 6
            4 -> points[PegKind.DOUBLE_PAIR_ROYAL] = 12
        }
        endings.firstOrNull { isRun(it) }?.let { points[PegKind.RUN] = it.size }
        return points
    }

    /** Three or more cards that can be named by starting at some rank and going up one at a time. */
    private fun isRun(cards: Collection<Card>): Boolean =
        cards.size >= 3 && (1..13).any { low ->
            cards.map { it.rank.order }.sorted() == (low until low + cards.size).toList()
        }

    private fun flush(hand: List<Card>, starter: Card?, isCrib: Boolean): List<Combination> {
        val everything = hand + listOfNotNull(starter)
        return when {
            hand.size < 4 -> emptyList()
            everything.size == 5 && everything.all { it.suit == hand[0].suit } ->
                listOf(Combination(ShowKind.FLUSH, 5, everything.toSet()))
            !isCrib && hand.all { it.suit == hand[0].suit } ->
                listOf(Combination(ShowKind.FLUSH, 4, hand.toSet()))
            else -> emptyList()
        }
    }

    private fun subsetsOf(cards: List<Card>): List<Set<Card>> =
        cards.fold(listOf(emptySet())) { subsets, card -> subsets + subsets.map { it + card } }
}
