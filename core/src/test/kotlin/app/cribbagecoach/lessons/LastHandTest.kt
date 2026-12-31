package app.cribbagecoach.lessons

import app.cribbagecoach.ai.DiscardAnalyzer
import app.cribbagecoach.ai.WinAnalyzer
import app.cribbagecoach.ai.WinTable
import app.cribbagecoach.coach.Coach
import app.cribbagecoach.coach.HintFollower
import app.cribbagecoach.coach.Players
import app.cribbagecoach.coach.Verdict
import app.cribbagecoach.coach.computerPlayers
import app.cribbagecoach.coach.stepsFrom
import app.cribbagecoach.review.choice
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.GameEngine
import app.cribbagecoach.rules.GameEvent
import app.cribbagecoach.rules.GameState
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.rules.PerSeat
import app.cribbagecoach.rules.Phase
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Rank
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.cardsOf
import app.cribbagecoach.rules.viewFor
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The last hands of the endgame level, and the game that closes it. */
class LastHandTest {

    @Test
    fun `progress is still found where it was saved`() {
        val ids = listOf("endgame-sure-points", "endgame-best-chance", "endgame-play-first", "endgame-count-second")
        assertEquals(ids, Endgame.hands.map { it.id })
        assertTrue(ids.all { Lessons.byId(it) == null })
    }

    @Test
    fun `a hand starts with a full deck and nothing tossed`() = Endgame.hands.forEach { hand ->
        val start = hand.start
        assertEquals(Phase.DISCARD, start.phase, hand.id)
        assertEquals(hand.dealer, start.dealer, hand.id)
        assertEquals(hand.scores, start.scores, hand.id)
        assertEquals(FullDeck.toSet(), (start.hands.you + start.hands.computer + start.deck).toSet(), hand.id)
        assertTrue(start.crib.isEmpty() && start.hands.you.containsAll(hand.best + hand.tempting), hand.id)
        assertTrue(Seat.entries.all { start.backPegs[it] in 1 until start.scores[it] }, hand.id)
    }

    @Test
    fun `the coach suggests the best toss and warns against the tempting one`() = Endgame.hands.forEach { hand ->
        val study = Coach.study(hand.view)
        assertEquals(hand.best, study.hint().cards, hand.id)
        assertEquals(Verdict.BEST, study.feedback(hand.best.toList()).verdict, hand.id)
        assertEquals(Verdict.COSTLY, study.feedback(hand.tempting.toList()).verdict, hand.id)
    }

    @Test
    fun `one toss is clearly best, though another is worth more on average`() = Endgame.hands.forEach { hand ->
        val chances = WinAnalyzer.tosses(hand.view).mapValues { it.value.win }
        val best = chances.getValue(hand.best)
        val others = chances.filterKeys { ranks(it) != ranks(hand.best) && ranks(it) != nearlyAsGood[hand.id] }.values
        assertTrue(best - others.max() >= CLEAR_MARGIN, "${hand.id} leads by ${best - others.max()}")
        assertTrue(best - chances.getValue(hand.tempting) >= WIDE_MARGIN, hand.id)

        val mostPoints = DiscardAnalyzer.analyze(hand.view.hand, hand.view.isDealer).first()
        assertEquals(hand.tempting, mostPoints.toss.toSet(), hand.id)
    }

    @Test
    fun `a toss that is nearly as good is not called a mistake`() {
        val feedback = Coach.study(playFirst.view).feedback(cardsOf("5S 6D"))
        assertEquals(Verdict.FINE, feedback.verdict)
        assertEquals(nearlyAsGood[playFirst.id], ranks(setOfCards("5S 6D")))
    }

    /** When these hands were played out, a 6 won at least 11 games in 100 more than any other card. */
    @Test
    fun `after a poor toss the coach still knows the best lead`() {
        for (toss in listOf("AS 4C", "4C 4D", "AS 5S")) assertEquals(Rank.SIX, leadAfter(setOfCards(toss)), toss)
    }

    @Test
    fun `after the best toss the coach leads what the lesson says`() {
        assertTrue("Lead a 4:" in playFirst.takeaway)
        assertEquals(Rank.FOUR, leadAfter(playFirst.best))
    }

    /** What the coach suggests to lead with in the third hand. */
    private fun leadAfter(toss: Set<Card>): Rank {
        val table = playFrom(playFirst.start, toss, HintFollower.play).first { it.phase == Phase.PLAY }
        return HintFollower.play(table.viewFor(Seat.YOU)).rank
    }

    @Test
    fun `with the coach's hints, the toss decides who wins`() {
        val afterBest = Endgame.hands.map { play(it, it.best, HintFollower.play) }
        val afterTempting = Endgame.hands.map { play(it, it.tempting, HintFollower.play) }
        assertTrue(afterBest.all { it.winner == Seat.YOU } && afterTempting.all { it.winner == Seat.COMPUTER })

        // Each is won and lost where its lesson says: with your count, or in the play before any count.
        assertEquals(listOf(1, 1, 0, 0), afterBest.map { it.counted })
        assertEquals(listOf(3, 2, 0, 1), afterTempting.map { it.counted })
    }

    @Test
    fun `the tempting toss always loses, and the best one wins in most orders of play`() =
        Endgame.hands.forEach { hand ->
            val won = playInEveryOrder(hand, hand.best).count { it.winner == Seat.YOU }
            assertTrue(won >= 18, "${hand.id} is won in $won of 24 orders")
            assertTrue(playInEveryOrder(hand, hand.tempting).all { it.winner == Seat.COMPUTER }, hand.id)
        }

    @Test
    fun `the computer holds nothing out of the ordinary`() = Endgame.hands.forEach { hand ->
        val pairs = hand.start.hands.computer.groupBy { it.rank }.values.map { it.size }
        assertTrue(pairs.max() <= 2, hand.id)
        val end = play(hand, hand.best, HintFollower.play)
        assertTrue(HandScorer.points(end.hands.computer, end.starter) in 4..8, hand.id)
        assertTrue(end.starter?.rank != Rank.JACK, hand.id)
    }

    @Test
    fun `a hand ends when somebody wins, or after the crib`() {
        val sure = Endgame.hands.first()
        assertEquals("You won, 121 to 111", sure.ending(play(sure, sure.best, HintFollower.play)))
        assertEquals("The computer won, 120 to 121", sure.ending(play(sure, sure.tempting, HintFollower.play)))

        val early = sure.start.withScores(PerSeat(60, 60))
        val states = playFrom(early, sure.best, HintFollower.play).takeWhile { it.dealer == sure.dealer }.toList()
        assertTrue(states.dropLast(1).none(sure::isOver))
        val end = states.last()
        assertNull(end.winner)
        assertTrue(sure.isOver(end))
        assertEquals("Nobody has won yet, ${end.scores.you} to ${end.scores.computer}", sure.ending(end))
    }

    @Test
    fun `a hand is done once it is won, or lost without a costly choice`() {
        val hand = Endgame.hands.first()
        val won = play(hand, hand.best, HintFollower.play)
        val lost = play(hand, hand.tempting, HintFollower.play)
        val slip = choice(1, Verdict.COSTLY)
        assertTrue(hand.isDone(won, listOf(slip)))
        assertFalse(hand.isDone(lost, listOf(choice(2, Verdict.BEST), slip)))
        assertTrue(hand.isDone(lost, listOf(choice(2, Verdict.FINE), slip.copy(takenBack = true))))
    }

    @Test
    fun `odds set your toss beside the best and the tempting one`() {
        Endgame.hands.forEach { hand ->
            assertEquals(listOf(hand.best, hand.tempting), hand.odds(hand.best).map { it.toss }, hand.id)
            assertEquals(hand.odds(hand.best), hand.odds(hand.tempting), hand.id)
        }
        val sure = Endgame.hands.first()
        val yours = setOfCards("2D 6C")
        assertEquals(listOf(sure.best, sure.tempting, yours), sure.odds(yours).map { it.toss })
        assertEquals(sure.odds(yours).sortedByDescending { it.wins }, sure.odds(yours))
    }

    @Test
    fun `cards of the same ranks are the same toss`() {
        val hand = Endgame.hands.last()
        val (best, tempting) = hand.odds(hand.best)
        val yours = setOfCards("KD KS")
        assertEquals(listOf(TossOdds(yours, best.wins), tempting), hand.odds(yours))
    }

    @Test
    fun `the odds agree with the coach's words`() = Endgame.hands.forEach { hand ->
        val (best, tempting) = hand.odds(hand.tempting).map { it.wins }
        val words = Coach.study(hand.view).feedback(hand.tempting.toList()).text
        val fewer = checkNotNull(Regex("about (\\d+) fewer games in 100").find(words), hand::id).groupValues[1].toInt()
        // The coach speaks in steps of 5.
        assertTrue(abs(best - tempting - fewer) <= 3, "${hand.id}: $best and $tempting, but $words")
    }

    /** The wins in 100 are from 12,000 hands after each toss, between the coach's hints and the Standard computer. */
    @Test
    fun `the odds are close to how these games really go`() {
        val played = listOf(
            "6-7 100, 2-9 82, 6-9 81, 2-7 78, 4-7 76, 4-4 75, 4-9 70, 2-6 69, 7-9 66, 2-4 59, 4-6 58",
            "7-8 37, 8-K 20, 8-J 20, 7-J 17, 7-K 16, J-K 8, 5-8 2, 5-7 2, 5-K 2, 5-J 1, 5-5 0",
            "6-6 59, 5-6 57, 4-6 50, 4-5 47, 4-4 36, A-4 30, A-5 27, A-6 23",
            "K-K 78, 2-K 64, 4-K 64, 5-K 53, 2-4 44, 2-5 34, 4-5 31",
        )
        for ((hand, results) in Endgame.hands.zip(played)) {
            val wins = results.split(", ").map { it.split(" ") }.associate { (toss, wins) -> toss to wins.toDouble() }
            val odds = WinAnalyzer.tosses(hand.view).entries.associate { (toss, odds) ->
                toss.map { it.rank }.sorted().joinToString("-") { it.label } to 100 * odds.win
            }
            assertEquals(wins.keys, odds.keys, hand.id)
            for ((toss, win) in wins) assertEquals(win, odds.getValue(toss), 10.0, "$toss in ${hand.id}")
        }
    }

    @Test
    fun `the closing game is fair whoever deals, and is over in a hand or two`() {
        val start = Endgame.closingGame()
        assertEquals(Phase.CUT_FOR_DEAL, start.phase)
        assertEquals(PerSeat(110, 110), start.scores)
        assertEquals(0.5, WinTable.chance(start.scores.you, start.scores.computer, isDealer = true), 0.05)
        val hands = List(60) { seed ->
            val random = Random(seed)
            val players = computerPlayers(random)
            val events = GameEngine(random).stepsFrom(start, players, players).flatMap { it.events }
            events.count { it is GameEvent.Dealt }
        }
        assertTrue(hands.average() < 1.2 && hands.max() <= 2, "$hands")
    }

    private val LastHand.view: PlayerView get() = start.viewFor(Seat.YOU)

    private fun ranks(toss: Set<Card>): Set<Rank> = toss.map { it.rank }.toSet()

    /** The end of [hand] against the Standard computer, after this toss and with cards laid as [lay] decides. */
    private fun play(hand: LastHand, toss: Set<Card>, lay: (PlayerView) -> Card): GameState =
        playFrom(hand.start, toss, lay).first(hand::isOver)

    private fun playFrom(start: GameState, toss: Set<Card>, lay: (PlayerView) -> Card): Sequence<GameState> =
        GameEngine().stepsFrom(start, Players({ toss.toList() }, lay), computerPlayers(Random(1))).map { it.state }

    /** The end of [hand] for each of the 24 orders of the cards you keep. You always lay the first one that fits. */
    private fun playInEveryOrder(hand: LastHand, toss: Set<Card>): List<GameState> =
        orders(hand.start.hands.you - toss).map { order ->
            play(hand, toss) { view -> order.first { it in view.playable } }
        }

    private fun orders(cards: List<Card>): List<List<Card>> =
        if (cards.isEmpty()) listOf(cards)
        else cards.flatMap { first -> orders(cards - first).map { listOf(first) + it } }

    private val playFirst = Endgame.hands.single { it.id == "endgame-play-first" }

    /** A second toss that does well. When these hands were played out, it won only 2 games in 100 fewer. */
    private val nearlyAsGood = mapOf(playFirst.id to setOf(Rank.FIVE, Rank.SIX))

    private companion object {
        /** A share of games. The coach calls it costly to give up this much. */
        const val CLEAR_MARGIN = 0.05

        /** The tempting toss should be this far behind, for anyone to see that it was not just bad luck. */
        const val WIDE_MARGIN = 0.15
    }
}
