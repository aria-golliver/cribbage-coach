package app.cribbagecoach.ai

import app.cribbagecoach.coach.computerPlayers
import app.cribbagecoach.coach.lateChoices
import app.cribbagecoach.coach.randomPlayers
import app.cribbagecoach.coach.tossAt
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.PlayedCard
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Rank
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.cardsOf
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WinAnalyzerTest {

    @Test
    fun `every choice has its chances, whoever the opponent is`() {
        val views = lateChoices(10, seed = 1, ::computerPlayers) + lateChoices(20, seed = 2, ::randomPlayers)
        views.parallelStream().forEach { view ->
            val odds = if (view.starter == null) WinAnalyzer.tosses(view) else WinAnalyzer.plays(view)
            assertEquals(if (view.starter == null) 15 else view.playable.distinctBy { it.rank }.size, odds.size)
            for (choice in odds.values) {
                assertTrue(choice.win in 0.0..1.0, "$view")
                assertEquals(1.0, Stage.entries.sumOf { choice.won(it) + choice.lost(it) }, absoluteTolerance = 1e-9)
            }
        }
    }

    /** The app may work on several choices at the same moment. */
    @Test
    fun `the same view always gives the same answer, even on several threads at once`() {
        val toss = tossAt(117, 116, "2S 4C 5C 7D 9D 9H", isDealer = true)
        val answers = List(16) { it }.parallelStream().map {
            wins(WinAnalyzer.tosses(toss)) to wins(WinAnalyzer.plays(onJack))
        }.toList()
        assertEquals(1, answers.distinct().size)
    }

    /** What a choice gives up must not hang on the deals that happened to come up. */
    @Test
    fun `other deals give much the same answer`() {
        lateChoices(25, seed = 3, ::computerPlayers).parallelStream().forEach { view ->
            val (some, others) = listOf(1, 2).map { seed ->
                val odds = if (view.starter == null) WinAnalyzer.tosses(view, seed) else WinAnalyzer.plays(view, seed)
                odds.values.map { it.win }
            }
            val best = some.indices.maxBy { some[it] }
            for (choice in some.indices) {
                val (gap, otherGap) = listOf(some, others).map { it[best] - it[choice] }
                if (gap < 0.1) assertEquals(gap, otherGap, absoluteTolerance = 0.025, "$view")
            }
        }
    }

    @Test
    fun `hands are counted in turn, and the first to 121 wins`() {
        // Four cards worth at least 8 points, which is all that either player needs.
        val cards = "7H 7D 8S 8C 2D KH"
        val first = WinAnalyzer.tosses(tossAt(113, 113, cards, isDealer = false)).getValue(cardsOf("2D KH").toSet())
        assertTrue(first.won(Stage.PLAY) + first.won(Stage.FIRST_COUNT) > 0.97)
        assertEquals(0.0, first.lost(Stage.FIRST_COUNT) + first.lost(Stage.SECOND_COUNT) + first.won(Stage.LATER))

        val second = WinAnalyzer.tosses(tossAt(113, 113, cards, isDealer = true)).getValue(cardsOf("2D KH").toSet())
        assertTrue(second.lost(Stage.FIRST_COUNT) > 0.4)
        assertEquals(0.0, second.won(Stage.FIRST_COUNT) + second.lost(Stage.SECOND_COUNT) + second.won(Stage.LATER))
    }

    @Test
    fun `a jack as the starter counts before anything else`() {
        val odds = WinAnalyzer.tosses(tossAt(100, 119, "5H 5D 10S QC 2D 3H", isDealer = false)).values
        assertTrue(odds.all { it.lost(Stage.PLAY) > 4 / 46.0 })
    }

    /** The shares on the right are from thousands of hands between two Standard computers. */
    @Test
    fun `it agrees with games that were played out`() {
        fun assertWins(expected: Double, view: PlayerView, toss: String) {
            val win = WinAnalyzer.tosses(view).getValue(cardsOf(toss).toSet()).win
            assertEquals(expected, win, absoluteTolerance = 0.05, "$toss from $view")
        }
        val sure = tossAt(115, 110, "2D 4D 4S 6C 7D 9H")
        assertWins(1.00, sure, "6C 7D")
        assertWins(0.83, sure, "2D 9H")
        val race = tossAt(118, 119, "AS 4C 4D 5S 6D 6H")
        assertWins(0.59, race, "6D 6H")
        assertWins(0.16, race, "AS 6D")
        val dealing = tossAt(117, 116, "2S 4C 5C 7D 9D 9H", isDealer = true)
        assertWins(0.68, dealing, "9D 9H")
        assertWins(0.41, dealing, "5C 7D")

        val plays = wins(WinAnalyzer.plays(onJack))
        assertEquals(0.97, plays.getValue(Rank.NINE), absoluteTolerance = 0.03)
        assertEquals(0.72, plays.getValue(Rank.TWO), absoluteTolerance = 0.07)
    }

    /** In thousands of hands the 4 and the 5 won 83 and 27 times in 100 here, and then the 4 won 90 and the 3 only 12. */
    @Test
    fun `the cards that the opponent has laid say something about the rest`() {
        val withFive = onJack.copy(
            score = 112,
            hand = cardsOf("4H 5D 6H"),
            tossed = cardsOf("AH 10H"),
            starter = Card.parse("JS"),
            sequence = laid("3C 6C 8D"),
            opponentCards = 2,
        )
        val chances = wins(WinAnalyzer.plays(withFive))
        assertEquals(0.83, chances.getValue(Rank.FOUR), absoluteTolerance = 0.05)
        assertEquals(0.27, chances.getValue(Rank.FIVE), absoluteTolerance = 0.05)

        val withThree = onJack.copy(
            score = 114,
            opponentScore = 112,
            hand = cardsOf("3S 4H"),
            tossed = cardsOf("AD QH"),
            starter = Card.parse("10D"),
            finished = listOf(laid("7C 8D 8C 8H")),
            sequence = laid("5D"),
            opponentCards = 1,
        )
        val others = wins(WinAnalyzer.plays(withThree))
        assertTrue(others.getValue(Rank.FOUR) > others.getValue(Rank.THREE) + 0.25, "$others")
    }

    /** [cards] laid in turn, the computer's first. */
    private fun laid(cards: String): List<PlayedCard> =
        cardsOf(cards).mapIndexed { i, card -> PlayedCard(if (i % 2 == 0) Seat.COMPUTER else Seat.YOU, card) }

    @Test
    fun `it answers quickly`() {
        val toss = tossAt(110, 110, "AH 4D 6S 8C 10S JD")
        val lead = onJack.copy(hand = cardsOf("AH 4D 9S KD"), sequence = emptyList(), opponentCards = 4)
        repeat(20) {
            WinAnalyzer.tosses(toss)
            WinAnalyzer.plays(lead)
        }
        val forToss = averageMillis { WinAnalyzer.tosses(toss) }
        val forLead = averageMillis { WinAnalyzer.plays(lead) }
        assertTrue(forToss < 500 && forLead < 200, "Took $forToss ms and $forLead ms")
    }

    /** Leaves out the time that this thread had to wait for other programs. */
    private fun averageMillis(work: () -> Unit): Long {
        val threads = ManagementFactory.getThreadMXBean()
        val start = threads.currentThreadCpuTime
        repeat(10) { work() }
        return (threads.currentThreadCpuTime - start) / 10 / 1_000_000
    }

    private fun <T> wins(odds: Map<T, Odds>): Map<T, Double> = odds.mapValues { it.value.win }

    /** Two points from winning, with the computer eight short and its jack on the table. */
    private val onJack = PlayerView(
        seat = Seat.YOU,
        isDealer = true,
        score = 119,
        opponentScore = 113,
        hand = cardsOf("2D 2H 4S 9S"),
        tossed = cardsOf("QS KD"),
        starter = Card.parse("8H"),
        sequence = listOf(PlayedCard(Seat.COMPUTER, Card.parse("JC"))),
        finished = emptyList(),
        opponentCards = 3,
        opponentSaidGo = false,
    )
}
