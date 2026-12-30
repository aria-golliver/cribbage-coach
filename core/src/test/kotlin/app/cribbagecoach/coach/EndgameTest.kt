package app.cribbagecoach.coach

import app.cribbagecoach.ai.DiscardAnalyzer
import app.cribbagecoach.ai.Odds
import app.cribbagecoach.ai.PlayAnalyzer
import app.cribbagecoach.ai.WinAnalyzer
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.GAME_POINTS
import app.cribbagecoach.rules.PlayedCard
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.cardsOf
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the coach makes of choices near the end of a game, when the score can matter more than the points. */
class EndgameTest {

    @Test
    fun `a hand that is sure to be enough beats a bigger one`() {
        val lead = tossAt(115, 110, "2D 4D 4S 6C 7D 9H")
        assertHint(
            lead, "6C 7D",
            "You need 6 and count first. This toss keeps 6 or more whatever the starter is, " +
                "and tossing 2♦ and 9♥ with only 26 of the 46 starters.",
        )
        assertCostly(
            lead, "2D 9H",
            "You need 6 and count first. Tossing 6♣ and 7♦ keeps 6 or more whatever the starter is, " +
                "and your toss with only 26 of the 46 starters. Your toss wins about 15 fewer games in 100.",
        )

        val close = tossAt(115, 112, "AS 3C 3H 4C 4D KH")
        assertHint(
            close, "3C 3H",
            "You need 6 and count first. This toss keeps 6 or more whatever the starter is, " +
                "and tossing A♠ and K♥ with only 27 of the 46 starters.",
        )
        assertEquals(Verdict.COSTLY, Coach.discardFeedback(close, cardsOf("AS KH")).verdict)
    }

    @Test
    fun `a last count needs the hand that gets there most often`() {
        val view = tossAt(107, 117, "5C 5H 7C 8D JS KS")
        val lastCount = "You need 14 and count first, and the computer needs 4, so this is probably your last count."
        assertHint(
            view, "7C 8D",
            "$lastCount This toss keeps 14 or more with 16 of the 46 starters, and tossing 8♦ and K♠ with only 2.",
        )
        assertCostly(
            view, "8D KS",
            "$lastCount Tossing 7♣ and 8♦ keeps 14 or more with 16 of the 46 starters, and your toss with only 2. " +
                "Your toss wins about 20 fewer games in 100.",
        )
    }

    @Test
    fun `what you need comes first even when the usual toss is best`() {
        assertHint(
            tossAt(116, 117, "4D 4S 9D QC QD KH"), "9D KH",
            "You need 5 and count first, and the computer needs 4, so this is probably your last count. " +
                "You keep 4 points: a pair of 4s and a pair of queens. " +
                "If the starter is an ace, this hand is worth 12 points.",
        )
    }

    @Test
    fun `the play matters most when the computer can win in it`() {
        val view = tossAt(118, 119, "AS 4C 4D 5S 6D 6H")
        val danger = "The computer needs 2 and can win before any hand is counted, so choose for the play."
        assertHint(
            view, "6D 6H",
            "$danger This toss lets it win that way about 40 times in 100, and tossing A♠ and 6♦ about 85.",
        )
        assertCostly(
            view, "AS 6D",
            "$danger Tossing 6♦ and 6♥ stops it more often. Your toss wins about 45 fewer games in 100.",
        )
    }

    @Test
    fun `a dealer about to be beaten to it has to win in the play`() {
        val toss = tossAt(117, 116, "2S 4C 5C 7D 9D 9H", isDealer = true)
        assertHint(
            toss, "9D 9H",
            "The computer needs 5 and counts before you, so try to peg 4 in the play. " +
                "This toss gets you there about 65 times in 100, and tossing 5♣ and 7♦ only about 30.",
        )
        assertEquals(Verdict.COSTLY, Coach.discardFeedback(toss, cardsOf("5C 7D")).verdict)

        val situation = "The computer needs 8 and counts before you, so try to peg 2 in the play."
        assertHint(
            onJack, "9S",
            "$situation 9♠ gets you there about 95 times in 100, and 2♦ only about 65. " +
                "If the computer plays a 10, J, Q or K, your 2♦ makes 31.",
        )
        assertCostly(
            onJack, "2D",
            "$situation Small cards like 2♦ are worth saving for when nothing else fits under 31. " +
                "2♦ wins about 25 fewer games in 100.",
        )
    }

    private fun assertHint(view: PlayerView, best: String, why: String) {
        val hint = Coach.study(view).hint()
        assertEquals(cardsOf(best).toSet(), hint.cards)
        assertEquals(why, hint.text.plainSuits())
    }

    private fun assertCostly(view: PlayerView, choice: String, why: String) {
        val feedback = Coach.study(view).feedback(cardsOf(choice))
        assertEquals(Verdict.COSTLY, feedback.verdict)
        assertEquals(why, feedback.text.plainSuits())
    }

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

    /** A choice that could be made, with its points on average. */
    private class Option(val cards: List<Card>, val average: Double, val odds: Odds)

    /** Every choice in [view], best on average first. */
    private fun options(view: PlayerView, seed: Int = 1): List<Option> =
        if (view.starter == null) {
            val odds = WinAnalyzer.tosses(view, seed)
            DiscardAnalyzer.analyze(view.hand, view.isDealer).map { Option(it.toss, it.net, odds.getValue(it.toss.toSet())) }
        } else {
            val odds = WinAnalyzer.plays(view, seed)
            PlayAnalyzer.analyze(view).map { Option(listOf(it.card), it.net, odds.getValue(it.card.rank)) }
        }

    private fun someLateChoices(seed: Int): List<PlayerView> =
        lateChoices(60, seed, ::computerPlayers) + lateChoices(40, seed + 1_000, ::randomPlayers)

    @Test
    fun `the best on average is suggested unless another choice wins more games`() {
        someLateChoices(seed = 51).parallelStream().forEach { view ->
            val options = options(view)
            val hinted = options.first { it.cards.toSet() == Coach.study(view).hint().cards }.odds.win
            val usual = options.first().odds.win
            val most = options.maxOf { it.odds.win }
            assertEquals(if (most - usual > 0.01) most else usual, hinted, "$view")
        }
    }

    @Test
    fun `verdicts and costs go by the games given up`() {
        someLateChoices(seed = 61).parallelStream().forEach { view ->
            val study = Coach.study(view)
            val options = options(view)
            val best = options.first { it.cards.toSet() == study.hint().cards }
            val canWinNow = "wins the game" in study.hint().text
            for (option in options) {
                val feedback = study.feedback(option.cards)
                val cost = best.odds.win - option.odds.win
                val allowed = when (feedback.verdict) {
                    Verdict.BEST -> cost <= 0.015
                    Verdict.FINE -> cost > 0.015 && cost <= 0.05
                    Verdict.COSTLY -> cost > 0.05 || canWinNow
                }
                assertTrue(allowed, "${option.cards} costs $cost: $feedback\n$view")
                assertEquals(if (feedback.verdict == Verdict.BEST) 0.0 else cost, feedback.cost)
            }
        }
    }

    @Test
    fun `passing up a win is always costly`() {
        val chances = lateChoices(800, 71, ::randomPlayers).filter { it.starter != null }.mapNotNull { view ->
            val (winning, others) = PlayAnalyzer.analyze(view).partition { view.score + it.pointsNow >= GAME_POINTS }
            if (winning.isEmpty() || others.isEmpty()) null else Triple(view, winning, others)
        }
        assertTrue(chances.size > 50, "Only ${chances.size} chances to win at once")
        for ((view, winning, others) in chances) {
            val study = Coach.study(view)
            assertTrue(winning.any { it.card in study.hint().cards }, "$view")
            for (other in others) {
                assertEquals(Verdict.COSTLY, study.feedback(listOf(other.card)).verdict, "${other.card} on $view")
            }
        }
    }

    /** The chances are simulated, but what the coach tells a player must not hang on the deals that came up. */
    @Test
    fun `other deals lead to the same advice, or to a choice as good`() {
        val views = someLateChoices(seed = 81)
        val changes = views.parallelStream().map { view ->
            val rankings = listOf(1, 2).map { seed ->
                val options = options(view, seed)
                val ranking = Ranking(options, options.first(), { it.average }, { it.odds })
                options.indexOf(ranking.best) to options.map { ranking.cost(it) }
            }
            val (best, costs) = rankings.first()
            val (otherBest, otherCosts) = rankings.last()
            assertTrue(otherCosts[best] < 0.03, "$view")
            val steps = costs.zip(otherCosts) { one, other ->
                abs(verdictOnGames(one).ordinal - verdictOnGames(other).ordinal)
            }
            assertTrue(steps.max() <= 1, "$view")
            (if (best == otherBest) 0 else 1) to steps.average()
        }.toList()
        val suggestions = changes.map { it.first }.average()
        val verdicts = changes.map { it.second }.average()
        assertTrue(suggestions < 0.04 && verdicts < 0.04, "Suggestions change in $suggestions, verdicts in $verdicts")
    }

    @Test
    fun `below 100 points the score makes no difference`() {
        val views = discardPositions(300, Random(91)) + playPositions(1_000, Random(92))
        views.toList().parallelStream().forEach { view ->
            val (start, middle) = listOf(0, 99).map { Coach.study(view.copy(score = it, opponentScore = it)) }
            assertEquals(start.hint(), middle.hint())
            val choices = if (view.starter == null) view.hand.chunked(2) else view.playable.map { listOf(it) }
            for (choice in choices) {
                assertEquals(start.feedback(choice).copy(cost = 0.0), middle.feedback(choice).copy(cost = 0.0))
            }
        }
    }
}
