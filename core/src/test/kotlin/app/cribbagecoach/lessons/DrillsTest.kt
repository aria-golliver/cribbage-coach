package app.cribbagecoach.lessons

import app.cribbagecoach.ai.DiscardAnalyzer
import app.cribbagecoach.ai.PlayAnalyzer
import app.cribbagecoach.coach.Coach
import app.cribbagecoach.coach.Verdict
import app.cribbagecoach.rules.COUNT_LIMIT
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.GameEngine
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.rules.PegScorer
import app.cribbagecoach.rules.PlayedCard
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Rank
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.viewFor
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.measureTime

class DrillsTest {

    @Test
    fun `counting drills cover a good spread of hands`() {
        val drills = Drills(Random(3))
        val hands = List(2_000) { drills.nextCount() }
        hands.forEach {
            assertEquals(4, it.hand.size)
            assertEquals(5, (it.hand + it.starter).toSet().size)
            assertEquals(it.hand.sortedWith(Card.ByRank), it.hand)
        }

        val points = hands.map { HandScorer.points(it.hand, it.starter, it.isCrib) }
        fun share(range: IntRange) = points.count { it in range } / points.size.toDouble()
        assertTrue(share(4..29) in 0.8..0.95)
        assertTrue(share(0..3) in 0.05..0.2)
        assertTrue(share(10..29) in 0.2..0.4)
        assertTrue(points.toSet().size >= 15, "Only ${points.toSet().size} different scores")
        assertTrue(hands.count { it.isCrib } in 300..500)
    }

    @Test
    fun `counting drills give practice at flushes`() {
        val drills = Drills(Random(5))
        val oneSuit = List(2_000) { drills.nextCount() }.filter { it.hand.map(Card::suit).toSet().size == 1 }
        assertTrue(oneSuit.size in 150..260, "${oneSuit.size} hands are all one suit")
        val (longer, plain) = oneSuit.partition { it.starter.suit == it.hand.first().suit }
        assertTrue(longer.size in 20..80, "${longer.size} starters match")
        assertTrue(plain.any { it.isCrib } && longer.any { it.isCrib })
    }

    @Test
    fun `discard drills have a clear answer that is not handed over`() {
        val drills = Drills(Random(4))
        val hands = List(300) { drills.nextDiscard() }
        assertTrue(hands.count { it.isDealer } in 110..190)
        assertTrue(hands.toSet().size > 290)
        hands.forEach {
            assertEquals(6, it.hand.toSet().size)
            assertEquals(it.hand.sortedWith(Card.ByRank), it.hand)
            val net = DiscardAnalyzer.analyze(it.hand, it.isDealer).map { option -> option.net }
            assertTrue(net[0] - net[1] in 0.5..2.0, "$it")
            assertTrue(net[0] - net[7] >= 3.0, "$it")
        }
    }

    @Test
    fun `a discard drill looks like the first hand of a game`() {
        for (dealer in Seat.entries) {
            val dealt = GameEngine().newGame(dealer, FullDeck.shuffled(Random(6))).viewFor(Seat.YOU)
            assertEquals(dealt, DiscardDrill(dealt.hand, isDealer = dealer == Seat.YOU).view)
        }
    }

    @Test
    fun `a card to play is asked for in a hand that the rules allow`() {
        plays.forEach { view ->
            val (yours, theirs) = view.laid.partition { it.seat == Seat.YOU }
            assertEquals(Seat.YOU, view.seat)
            assertEquals(4, view.hand.size + yours.size, "$view")
            assertEquals(4, view.opponentCards + theirs.size, "$view")
            assertEquals(2, view.tossed.size, "$view")
            val seen = view.hand + view.tossed + listOfNotNull(view.starter) + view.laid.map { it.card }
            assertEquals(4 + 2 + 1 + theirs.size, seen.toSet().size, "$view")

            assertTrue(view.counts.all { it.total <= COUNT_LIMIT }, "$view")
            assertTrue(view.isYourTurn(), "$view")
            assertTrue(view.playable.toRanks().size > 1, "$view")
            assertEquals(view.pegged(Seat.YOU), view.score, "$view")
            assertEquals(view.pegged(Seat.COMPUTER), view.opponentScore, "$view")
        }
    }

    @Test
    fun `a card to play is asked for in a hand that has gone sensibly so far`() {
        plays.forEach { view ->
            val dealt = view.hand + view.laid.filter { it.seat == Seat.YOU }.map { it.card } + view.tossed
            val discard = DiscardDrill(dealt.sortedWith(Card.ByRank), view.isDealer).view
            assertEquals(Verdict.BEST, Coach.study(discard).feedback(view.tossed).verdict, "$view")
        }
        // The easy computer leads one in about one hand out of eight, though it is hardly ever right.
        val fives = plays.count { it.laid.firstOrNull()?.card?.rank == Rank.FIVE }
        assertTrue(fives <= 3, "$fives hands began with a five")
    }

    @Test
    fun `the cards you laid before a card to play were good ones too`() {
        val verdicts = plays.flatMap { it.earlierTurns() }
            .map { (view, card) -> Coach.study(view).feedback(listOf(card)).verdict }
        val spread = "${verdicts.groupingBy { it }.eachCount()}"
        assertTrue(verdicts.size >= 150 && Verdict.COSTLY !in verdicts, spread)
        assertTrue(verdicts.count { it == Verdict.BEST } >= verdicts.size * 0.95, spread)
    }

    @Test
    fun `a card to play has one good answer and at least one bad one, and the coach agrees`() {
        plays.forEach { view ->
            val options = PlayAnalyzer.analyze(view)
            val best = options.first()
            val others = options.filter { it.card.rank != best.card.rank }
            assertTrue(others.all { best.net - it.net >= 0.5 }, "$view")

            val study = Coach.study(view)
            val (good, notGood) = view.playable.partition { study.feedback(listOf(it)).verdict == Verdict.BEST }
            assertEquals(setOf(best.card.rank), good.toRanks(), "$view")
            assertTrue(notGood.any { study.feedback(listOf(it)).verdict == Verdict.COSTLY }, "$view")
        }
    }

    @Test
    fun `most cards to play take more than spotting the points`() {
        val scoresMost = plays.count { view ->
            val laid = view.sequence.map { it.card }
            val points = view.playable.associateWith { card -> PegScorer.score(laid + card).sumOf { it.points } }
            val most = points.values.max()
            most > 0 && points[PlayAnalyzer.analyze(view).first().card] == most
        }
        assertTrue(scoresMost in plays.size / 10..plays.size / 3, "$scoresMost of ${plays.size}")
    }

    @Test
    fun `cards to play come from every part of a hand`() {
        val (leads, others) = plays.partition { it.sequence.isEmpty() }
        val (afterGo, answers) = others.partition { it.opponentSaidGo }
        val sizes = plays.groupingBy { it.hand.size }.eachCount()
        val spread = "${leads.size} leads, ${answers.size} answers, ${afterGo.size} after a go, by cards in hand $sizes"
        assertTrue(leads.size >= 30 && answers.size >= 150 && afterGo.size >= 6, spread)
        assertEquals(setOf(2, 3, 4), sizes.keys)
        assertTrue(sizes.values.all { it >= 45 }, spread)
        assertTrue(plays.count { it.isDealer } in 110..190)
        assertTrue(plays.toSet().size > 290)
    }

    @Test
    fun `a card to play is found without a wait`() {
        val drills = Drills(Random(7))
        val each = measureTime { repeat(100) { drills.nextPlay() } } / 100
        // About 10 milliseconds when the machine is free. A phone takes several times as long.
        assertTrue(each < 100.milliseconds, "$each")
    }

    @Test
    fun `the same seed gives the same drills`() {
        fun some(seed: Int) = Drills(Random(seed)).run { List(5) { Triple(nextCount(), nextDiscard(), nextPlay()) } }
        assertEquals(some(9), some(9))
    }

    private fun List<Card>.toRanks(): Set<Rank> = mapTo(mutableSetOf()) { it.rank }

    private val List<PlayedCard>.total: Int get() = sumOf { it.card.rank.value }

    private val PlayerView.counts: List<List<PlayedCard>> get() = finished + listOf(sequence)

    private val PlayerView.laid: List<PlayedCard> get() = counts.flatten()

    /** The players take turns, unless the computer cannot go on. The non-dealer leads. */
    private fun PlayerView.isYourTurn(): Boolean = when (laid.lastOrNull()?.seat) {
        null -> !isDealer
        Seat.COMPUTER -> true
        Seat.YOU -> opponentSaidGo || opponentCards == 0
    }

    /** What you saw before each card that you have laid in this hand, and the card. Only the scores are later ones. */
    private fun PlayerView.earlierTurns(): List<Pair<PlayerView, Card>> =
        counts.flatMapIndexed { index, count ->
            count.indices.filter { count[it].seat == Seat.YOU }
                .map { turn -> goingBackTo(counts.take(index), count.take(turn)) to count[turn].card }
        }

    /** The same hand when these were all the cards on the table. */
    private fun PlayerView.goingBackTo(finished: List<List<PlayedCard>>, sequence: List<PlayedCard>): PlayerView {
        val laidSince = laid.drop(finished.flatten().size + sequence.size)
        val (yours, theirs) = laidSince.partition { it.seat == Seat.YOU }
        val cardsLeft = opponentCards + theirs.size
        return copy(
            hand = (hand + yours.map { it.card }).sortedWith(Card.ByRank),
            sequence = sequence,
            finished = finished,
            opponentCards = cardsLeft,
            opponentSaidGo = sequence.lastOrNull()?.seat == Seat.YOU && cardsLeft > 0,
        )
    }

    /** What [seat] has scored in this hand so far, worked out from the cards on the table. */
    private fun PlayerView.pegged(seat: Seat): Int {
        val heels = if (starter?.rank == Rank.JACK && isDealer == (seat == Seat.YOU)) 2 else 0
        val cards = counts.sumOf { count ->
            count.indices.filter { count[it].seat == seat }.sumOf { last ->
                PegScorer.score(count.take(last + 1).map { it.card }).sumOf { it.points }
            }
        }
        val goes = finished.count { it.last().seat == seat && it.total < COUNT_LIMIT }
        return heels + cards + goes
    }

    private companion object {
        val plays: List<PlayerView> = Drills(Random(8)).run { List(300) { nextPlay() } }
    }
}
