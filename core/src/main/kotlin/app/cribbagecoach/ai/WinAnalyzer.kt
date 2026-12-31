package app.cribbagecoach.ai

import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.GAME_POINTS
import app.cribbagecoach.rules.PegScorer
import app.cribbagecoach.rules.PlayedCard
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Rank
import app.cribbagecoach.rules.Seat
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
 *
 * Most cards are laid by the quick rules of a [Playout]. Their mistakes even out between one hand of the
 * opponent and the next, but not in the player's next card, which has to be the same for all of those
 * hands. So that one is chosen with more care, unless there are too many ways to get there.
 */
object WinAnalyzer {
    /** Enough for other deals to change the gap between two choices by only about 3 games in 1,000. */
    private const val DEALS = 8_000

    /** How many of them it takes to find the best lead after a toss. With fewer, that hangs on the deals. */
    private const val LEAD_DEALS = 1_000

    /** After so many deals, the leads that win clearly less are left out. */
    private const val LEAD_ROUND = 200
    private const val CLEARLY_LESS = 0.05

    /** What becomes of the game after each of the fifteen tosses, by the two cards tossed. */
    fun tosses(view: PlayerView, seed: Int = 1): Map<Set<Card>, Odds> {
        val dealing = Dealing(view, seed)
        val firstDeals = List(LEAD_DEALS) { dealing.next() }
        val pairs = view.hand.flatMapIndexed { i, first -> view.hand.drop(i + 1).map { listOf(first, it) } }
        val lines = pairs.associate { toss ->
            val table = view.copy(hand = view.hand - toss.toSet(), tossed = toss, opponentCards = 4)
            val tables = if (view.isDealer) listOf(table) else table.playableRanks().map { table.after(it, view.seat) }
            toss.toSet() to best(tables.map { Line(it) }, firstDeals)
        }
        return play(lines, dealing, DEALS - LEAD_DEALS)
    }

    /** What becomes of the game after each rank that could be laid. Suits do not matter in the play. */
    fun plays(view: PlayerView, seed: Int = 1): Map<Rank, Odds> {
        val lines = view.playableRanks().associate { it.rank to Line(view.after(it, view.seat), careful = true) }
        return play(lines, Dealing(view, seed), DEALS)
    }

    private fun best(lines: List<Line>, deals: List<Deal>): Line {
        var left = lines
        for (round in deals.chunked(LEAD_ROUND)) {
            for (line in left) round.forEach(line::play)
            val most = left.maxOf { it.odds.win }
            left = left.filter { it.odds.win > most - CLEARLY_LESS }
        }
        return left.maxBy { it.odds.win }
    }

    private fun <T> play(lines: Map<T, Line>, dealing: Dealing, deals: Int): Map<T, Odds> {
        repeat(deals) {
            val deal = dealing.next()
            for (line in lines.values) line.play(deal)
        }
        return lines.mapValues { it.value.odds }
    }

    /** One card of each rank that could be laid. */
    private fun PlayerView.playableRanks(): List<Card> = playable.distinctBy { it.rank }
}

/** What the player in this view sees once [by] has laid [card], which can be one of the opponent's. */
private fun PlayerView.after(card: Card, by: Seat): PlayerView {
    val laid = sequence + PlayedCard(by, card)
    val points = PegScorer.score(laid.map { it.card }).sumOf { it.points }
    return if (by == seat) copy(hand = hand - card, sequence = laid, score = score + points)
    else copy(opponentCards = opponentCards - 1, sequence = laid, opponentScore = opponentScore + points)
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

/**
 * One choice of the player, which led to the table in [view], played out against every [Deal]. If the opponent
 * lays the next card, a [careful] player answers it as the Standard computer would. A [Playout] lays all other
 * cards, and without that care it has to mind a go itself.
 */
private class Line(private val view: PlayerView, private val careful: Boolean = false) {
    val odds = Odds(view.isDealer)
    private val hand = HandTotals(view.hand + view.laidBy(view.seat))
    private val playout = Playout(view, mindsGo = !careful)

    /** How it goes on after each rank that the opponent has laid. */
    private val answered = HashMap<Int, Line>()

    /** Both scores after the play, the player's first, for the hands that have come up, by their [rankKey]. */
    private val scores = HashMap<Int, Pair<Int, Int>>()

    fun play(deal: Deal) {
        val (mine, theirs) = scores.getOrPut(deal.key) { finish(deal.held) }
        val crib = HandTotals(view.tossed + deal.toss, isCrib = true)
        for (starter in deal.starters) {
            val heels = if (view.isToss && starter.rank == Rank.JACK) 2 else 0
            odds.add(
                weight = deal.weight,
                me = mine + if (view.isDealer) heels else 0,
                opponent = theirs + if (view.isDealer) 0 else heels,
                myHand = hand.with(starter),
                opponentHand = deal.hand.with(starter),
                crib = crib.with(starter),
            )
        }
    }

    /** Both scores once the play is over, if the opponent has [held] left. */
    private fun finish(held: IntArray): Pair<Int, Int> {
        val reply = if (careful && view.score < GAME_POINTS) playout.answer(held) else 0
        if (reply == 0) {
            playout.run(held)
            return view.score + playout.myPoints to view.opponentScore + playout.opponentPoints
        }
        val left = held.copyOf().also { it[reply]-- }
        return answered.getOrPut(reply) { answer(reply) }.finish(left)
    }

    private fun answer(reply: Int): Line {
        val table = view.after(view.unseen.first { it.rank.order == reply }, view.seat.other)
        val next = if (table.opponentScore < GAME_POINTS) PlayAnalyzer.analyze(table).firstOrNull() else null
        return Line(if (next == null) table else table.after(next.card, view.seat))
    }
}
