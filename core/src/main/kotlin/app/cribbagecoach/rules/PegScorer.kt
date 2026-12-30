package app.cribbagecoach.rules

enum class PegKind {
    FIFTEEN,
    THIRTY_ONE,
    PAIR,

    /** Three of a kind in a row. */
    PAIR_ROYAL,

    /** Four of a kind in a row. */
    DOUBLE_PAIR_ROYAL,
    RUN,
    GO,
    LAST_CARD,

    /** Two for the dealer when the starter is a jack. */
    HEELS,
}

/** Something pegged outside the show, with the [cards] that earned it. */
data class PegItem(val kind: PegKind, val points: Int, val cards: List<Card>)

/** Scores cards as they are laid down in the play. */
object PegScorer {

    /**
     * What the last card of [sequence] pegs. [sequence] holds the cards laid since the count last
     * restarted, oldest first. Points for a go or last card depend on what happens next, so
     * [GameEngine] awards those.
     */
    fun score(sequence: List<Card>): List<PegItem> {
        val items = mutableListOf<PegItem>()

        when (sequence.sumOf { it.rank.value }) {
            15 -> items += PegItem(PegKind.FIFTEEN, 2, sequence)
            31 -> items += PegItem(PegKind.THIRTY_ONE, 2, sequence)
        }

        val alike = sequence.takeLastWhile { it.rank == sequence.last().rank }
        when (alike.size) {
            2 -> items += PegItem(PegKind.PAIR, 2, alike)
            3 -> items += PegItem(PegKind.PAIR_ROYAL, 6, alike)
            4 -> items += PegItem(PegKind.DOUBLE_PAIR_ROYAL, 12, alike)
        }

        // The longest set of most recent cards that lines up in order, however it was laid.
        for (length in sequence.size downTo 3) {
            val latest = sequence.takeLast(length)
            if (isRun(latest)) {
                items += PegItem(PegKind.RUN, length, latest)
                break
            }
        }
        return items
    }

    private fun isRun(cards: List<Card>): Boolean {
        val orders = cards.map { it.rank.order }
        return orders.distinct().size == orders.size && orders.max() - orders.min() == orders.size - 1
    }
}
