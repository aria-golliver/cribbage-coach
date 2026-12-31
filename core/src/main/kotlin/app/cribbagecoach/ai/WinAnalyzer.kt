package app.cribbagecoach.ai

import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Rank
import kotlin.math.pow
import kotlin.random.Random

/**
 * Works out how often each choice wins the game. Close to 121 that can be another matter altogether
 * than how many points it is worth.
 *
 * It deals out the cards that the player cannot see, thousands of times. Each time the opponent tosses
 * as the Standard computer would, both sides play the hand sensibly, and the points are counted until
 * someone has won. If nobody has by the end of the hand, [WinTable] says how the rest tends to go.
 * Hands that do not explain the cards that the opponent has laid count for less. Every choice meets the
 * same deals, and the same view always gives the same answer.
 */
object WinAnalyzer {
    /** Enough for other deals to change the gap between two choices by only about 3 games in 1,000. */
    private const val DEALS = 8_000

    /** What becomes of the game after each of the fifteen tosses, by the two cards tossed. */
    fun tosses(view: PlayerView, seed: Int = 1): Map<Set<Card>, Odds> {
        val pairs = view.hand.flatMapIndexed { i, first -> view.hand.drop(i + 1).map { listOf(first, it) } }
        val lines = pairs.associate { toss ->
            toss.toSet() to Line(view.copy(hand = view.hand - toss.toSet(), tossed = toss, opponentCards = 4))
        }
        return play(view, seed, lines)
    }

    /** What becomes of the game after each rank that could be laid. Suits do not matter in the play. */
    fun plays(view: PlayerView, seed: Int = 1): Map<Rank, Odds> =
        play(view, seed, view.playable.map { it.rank }.distinct().associateWith { Line(view, first = it) })

    private fun <T> play(view: PlayerView, seed: Int, lines: Map<T, Line>): Map<T, Odds> {
        val dealing = Dealing(view, seed)
        repeat(DEALS) {
            val deal = dealing.next()
            for (line in lines.values) line.play(deal)
        }
        return lines.mapValues { it.value.odds }
    }
}

/** One way that the unseen cards could lie. The opponent has [held] left out of the four cards in [kept]. */
private class Deal(
    kept: List<Card>,
    held: List<Card>,
    val toss: List<Card>,
    val starters: List<Card>,
    val weight: Double,
) {
    val hand = HandTotals(kept)
    val held = countByRank(held)
    val key = rankKey(held)
}

/** Deals the cards that the player in [view] cannot see, in ways that fit what the opponent has done. */
private class Dealing(private val view: PlayerView, seed: Int) {
    private val random = Random(seed)
    private val unseen = view.unseen
    private val possible = view.hiddenCards()
    private val shown = view.laidBy(view.seat.other)

    /** The opponent's turns so far: the table before each one, and the rank that they laid. */
    private val turns = view.opponentTurns().map { (before, card) -> Playout(before) to card.rank.order }

    /** What [likelihood] has worked out for the hands that have come up, by their [rankKey]. */
    private val likelihoods = HashMap<Int, Double>()

    fun next(): Deal {
        val cards = unseen.shuffled(random)
        val drawn = cards.take(6 - shown.size)
        val toss = DiscardAnalyzer.bestToss(shown + drawn, isDealer = !view.isDealer)
        val held = drawn - toss.toSet()
        val starters = view.starter?.let(::listOf) ?: cards.subList(drawn.size, drawn.size + STARTERS)
        val fits = held.size == 4 - shown.size && possible.containsAll(held)
        if (fits) return Deal(shown + held, held, toss, starters, weight = likelihood(held))

        val others = possible.shuffled(random).take(4 - shown.size)
        val weight = MISFIT * likelihood(others)
        return Deal(shown + others, others, (cards - others.toSet()).take(2), starters, weight)
    }

    /** What a deal counts for that leaves the opponent with [held], going by the cards they laid before. */
    private fun likelihood(held: List<Card>): Double = likelihoods.getOrPut(rankKey(held)) {
        val surprises = turns.indices.count { turn ->
            val (playout, laid) = turns[turn]
            playout.answer(countByRank(held + shown.drop(turn))) != laid
        }
        SURPRISE.pow(surprises)
    }

    private companion object {
        /** One hand played out can be counted with several starters, which costs next to nothing. */
        const val STARTERS = 5

        /**
         * What a deal counts for when the Standard computer would have tossed a card that was laid, and
         * the opponent gets any cards instead. They may not be as good as the Standard computer.
         */
        const val MISFIT = 0.02

        /**
         * What a hand counts for when a [Playout] would have laid another card from it. The two choose
         * the same card about 7 times in 10, so this makes a hand less likely but does not rule it out.
         */
        const val SURPRISE = 0.2
    }
}

/** One choice of the player in [view], played out against every [Deal]. [first] is the card laid, if any was. */
private class Line(private val view: PlayerView, private val first: Rank? = null) {
    val odds = Odds(view.isDealer)
    private val hand = HandTotals(view.hand + view.laidBy(view.seat))
    private val playout = Playout(view)

    /** What each side pegs against the hands that have come up, by their [rankKey]. */
    private val pegged = HashMap<Int, Pair<Int, Int>>()

    fun play(deal: Deal) {
        val (mine, theirs) = pegged.getOrPut(deal.key) {
            if (first == null) playout.runFromLead(deal.held) else playout.run(deal.held, first.order)
            playout.myPoints to playout.opponentPoints
        }
        val crib = HandTotals(view.tossed + deal.toss, isCrib = true)
        for (starter in deal.starters) {
            val heels = if (view.starter == null && starter.rank == Rank.JACK) 2 else 0
            odds.add(
                weight = deal.weight,
                me = view.score + mine + if (view.isDealer) heels else 0,
                opponent = view.opponentScore + theirs + if (view.isDealer) 0 else heels,
                myHand = hand.with(starter),
                opponentHand = deal.hand.with(starter),
                crib = crib.with(starter),
            )
        }
    }
}
